package io.github.a7exturcan.metroreborn.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.icu.lang.UCharacter
import android.icu.lang.UScript
import android.icu.text.AlphabeticIndex
import android.icu.text.Collator
import android.net.Uri
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.github.a7exturcan.metroreborn.ui.theme.Glyphs
import io.github.a7exturcan.metroreborn.ui.theme.Mr
import io.github.a7exturcan.metroreborn.ui.theme.darkenedForWhiteText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.Normalizer
import java.util.Locale

/** The three kinds of icon from the "real apps" board. */
sealed interface AppIcon {
    /** One of the six standard jobs: our glyph on our colour. */
    data class Ours(val glyph: String, val color: Color) : AppIcon

    /**
     * The app offers a single-colour icon: white glyph on a tile in the icon's own colour.
     * [color] is null when the icon has no one colour to take: the tile then takes the accent.
     */
    data class Mono(val mask: ImageBitmap, val color: Color?) : AppIcon

    /** Full-colour icon only: shown as it is, on dark grey. */
    data class Full(val image: ImageBitmap) : AppIcon

    fun tileColor(accent: Color): Color = when (this) {
        is Ours -> color
        is Mono -> color ?: accent
        is Full -> Mr.TileOff
    }
}

data class AppEntry(
    val component: String,
    val pkg: String,
    /** As shown: the app's own casing, or our lower-case name for the six standard jobs. */
    val label: String,
    val user: UserHandle,
    val role: Role?,
    val icon: AppIcon,
    /** Letter the app files under in the list and the letter grid. */
    val letter: String,
    val folded: String,
    val isSelf: Boolean = false,
)

data class LetterGroup(val letter: String, val apps: List<AppEntry>)

fun roleGlyph(role: Role): String = when (role) {
    Role.Phone -> Glyphs.Phone
    Role.Messages -> Glyphs.Chat
    Role.Camera -> Glyphs.Camera
    Role.Calendar -> Glyphs.Calendar
    Role.Mail -> Glyphs.Mail
    Role.Settings -> Glyphs.Settings
}

fun roleColor(role: Role): Color = when (role) {
    Role.Phone -> Mr.Emerald
    Role.Messages -> Mr.Violet
    Role.Camera -> Mr.TileOff
    Role.Calendar -> Mr.Cobalt
    Role.Mail -> Mr.Orange
    Role.Settings -> Mr.Line
}

/** Lower case with accents removed, so "st" finds "Știri". */
fun fold(s: String): String =
    Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()

/** True when any word of [foldedName] starts with [foldedQuery]. */
fun matchesWords(foldedName: String, foldedQuery: String): Boolean {
    if (foldedQuery.isEmpty()) return false
    if (foldedName.startsWith(foldedQuery)) return true
    var i = foldedName.indexOf(foldedQuery)
    while (i > 0) {
        if (!foldedName[i - 1].isLetterOrDigit()) return true
        i = foldedName.indexOf(foldedQuery, i + 1)
    }
    return false
}

class AppsRepository(private val context: Context, private val scope: CoroutineScope) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val pm: PackageManager = context.packageManager
    private val mutex = Mutex()
    private val iconCache = HashMap<String, AppIcon>()

    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())
    val apps: StateFlow<List<AppEntry>> = _apps

    private val _groups = MutableStateFlow<List<LetterGroup>>(emptyList())
    val groups: StateFlow<List<LetterGroup>> = _groups

    /** Every letter the grid shows, in order, including ones with no apps. */
    private val _letters = MutableStateFlow<List<String>>(emptyList())
    val letters: StateFlow<List<String>> = _letters

    private val _roles = MutableStateFlow<Map<Role, AppEntry>>(emptyMap())
    val roles: StateFlow<Map<Role, AppEntry>> = _roles

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) = reload(packageName)
        override fun onPackageAdded(packageName: String, user: UserHandle) = reload(packageName)
        override fun onPackageChanged(packageName: String, user: UserHandle) = reload(packageName)
        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = reload(null)
        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = reload(null)
    }

    init {
        launcherApps.registerCallback(callback)
        reload(null)
    }

    fun reload(changedPackage: String?) {
        scope.launch(Dispatchers.Default) {
            mutex.withLock {
                if (changedPackage != null) {
                    synchronized(iconCache) { iconCache.keys.removeAll { it.startsWith("$changedPackage/") } }
                }
                load()
            }
        }
    }

    private fun load() {
        val rolePkgs = resolveRoles()
        val roleTaken = HashSet<Role>()
        val infos = launcherApps.profiles.flatMap { user ->
            try {
                launcherApps.getActivityList(null, user)
            } catch (_: Exception) {
                emptyList()
            }
        }
        val raw = infos.map { info ->
            val component = info.componentName.flattenToString()
            val pkg = info.componentName.packageName
            val isSelf = pkg == context.packageName
            val role = if (isSelf) null else rolePkgs.entries.firstOrNull { it.value == pkg && roleTaken.add(it.key) }?.key
            val label = when {
                isSelf -> "metro reborn settings"
                role != null -> role.label
                else -> info.label?.toString()?.trim().orEmpty().ifEmpty { pkg }
            }
            val icon = when {
                isSelf -> AppIcon.Ours(Glyphs.Settings, Mr.Line)
                role != null -> AppIcon.Ours(roleGlyph(role), roleColor(role))
                else -> synchronized(iconCache) { iconCache[component] } ?: loadIcon(info).also {
                    synchronized(iconCache) { iconCache[component] = it }
                }
            }
            AppEntry(component, pkg, label, info.user, role, icon, "", fold(label), isSelf)
        }

        val locale = context.resources.configuration.locales[0] ?: Locale.getDefault()
        val index = AlphabeticIndex<Any>(locale)
        index.addLabels(Locale.ENGLISH)
        val locales = context.resources.configuration.locales
        for (i in 0 until locales.size()) index.addLabels(locales[i])
        // Other alphabets get their own block after the Latin one.
        raw.mapNotNull { scriptLocale(it.label) }.distinct().forEach { index.addLabels(it) }
        val immutable = index.buildImmutableIndex()

        fun letterOf(label: String): String {
            val b = immutable.getBucket(immutable.getBucketIndex(label))
            return if (b.labelType == AlphabeticIndex.Bucket.LabelType.NORMAL) UCharacter.toLowerCase(locale, b.label) else "#"
        }

        val collator = Collator.getInstance(locale).apply { strength = Collator.SECONDARY }
        val entries = raw.map { it.copy(letter = letterOf(it.label)) }
            .sortedWith { a, b -> collator.compare(a.label, b.label) }

        val order = ArrayList<String>()
        order.add("#")
        for (i in 0 until immutable.bucketCount) {
            val b = immutable.getBucket(i)
            if (b.labelType == AlphabeticIndex.Bucket.LabelType.NORMAL) order.add(UCharacter.toLowerCase(locale, b.label))
        }
        val byLetter = entries.groupBy { it.letter }
        _letters.value = order
        _groups.value = order.mapNotNull { l -> byLetter[l]?.let { LetterGroup(l, it) } }
        _apps.value = entries
        _roles.value = entries.filter { it.role != null }.associateBy { it.role!! }
    }

    private fun scriptLocale(label: String): Locale? {
        val cp = label.codePoints().filter { Character.isLetter(it) }.findFirst()
        if (!cp.isPresent) return null
        return when (UScript.getScript(cp.asInt)) {
            UScript.CYRILLIC -> Locale.forLanguageTag("ru")
            UScript.GREEK -> Locale.forLanguageTag("el")
            UScript.ARABIC -> Locale.forLanguageTag("ar")
            UScript.HEBREW -> Locale.forLanguageTag("he")
            UScript.HANGUL -> Locale.forLanguageTag("ko")
            UScript.HIRAGANA, UScript.KATAKANA -> Locale.forLanguageTag("ja")
            UScript.HAN -> Locale.forLanguageTag("zh")
            UScript.THAI -> Locale.forLanguageTag("th")
            UScript.DEVANAGARI -> Locale.forLanguageTag("hi")
            UScript.ARMENIAN -> Locale.forLanguageTag("hy")
            UScript.GEORGIAN -> Locale.forLanguageTag("ka")
            else -> null
        }
    }

    private fun resolveRoles(): Map<Role, String> {
        val out = HashMap<Role, String>()
        fun put(role: Role, pkg: String?) {
            if (!pkg.isNullOrEmpty() && pkg != "android" && pkg != context.packageName) out.putIfAbsent(role, pkg)
        }
        fun resolve(intent: Intent): String? {
            val best = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
            if (best != null && best != "android") return best
            return pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY).firstOrNull()?.activityInfo?.packageName
        }
        try {
            put(Role.Phone, context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage)
        } catch (_: Exception) {
        }
        put(Role.Phone, resolve(Intent(Intent.ACTION_DIAL)))
        try {
            put(Role.Messages, Telephony.Sms.getDefaultSmsPackage(context))
        } catch (_: Exception) {
        }
        put(Role.Messages, resolve(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING)))
        put(Role.Messages, resolve(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"))))
        put(Role.Camera, resolve(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)))
        put(Role.Calendar, resolve(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR)))
        put(Role.Mail, resolve(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_EMAIL)))
        put(Role.Mail, resolve(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))))
        put(Role.Settings, resolve(Intent(Settings.ACTION_SETTINGS)))
        return out
    }

    private fun loadIcon(info: LauncherActivityInfo): AppIcon {
        val d: Drawable = try {
            info.getIcon(0)
        } catch (_: Exception) {
            pm.defaultActivityIcon
        }
        if (Build.VERSION.SDK_INT >= 33 && d is AdaptiveIconDrawable) {
            val mono = d.monochrome
            if (mono != null) {
                // The layer is 108 dp with the glyph inside the middle 66: draw it enlarged so
                // the glyph fills our square.
                val size = 96
                val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                val full2 = (size * 108f / 60f).toInt()
                val off = (size - full2) / 2
                val m = mono.mutate()
                m.setBounds(off, off, off + full2, off + full2)
                m.setTint(android.graphics.Color.WHITE)
                m.draw(Canvas(bmp))
                return AppIcon.Mono(bmp.asImageBitmap(), measureColour(d)?.let { Color(it).darkenedForWhiteText() })
            }
        }
        return AppIcon.Full(render(d, 144).asImageBitmap())
    }

    private fun render(d: Drawable, size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, size, size)
        d.draw(Canvas(bmp))
        return bmp
    }

    /**
     * The icon's one colour, if it has one. Both layers are drawn square at a fixed size, without
     * the phone's own icon shape, so every phone measures the same picture.
     */
    private fun measureColour(d: AdaptiveIconDrawable): Int? {
        val bmp = Bitmap.createBitmap(IconMeasure, IconMeasure, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        // A layer is 108 dp of which the middle 72 show.
        val layer = IconMeasure * 108 / 72
        val off = (IconMeasure - layer) / 2
        for (part in listOf(d.background, d.foreground)) {
            if (part == null) continue
            try {
                part.setBounds(off, off, off + layer, off + layer)
                part.draw(canvas)
            } catch (_: Exception) {
            }
        }
        val pixels = IntArray(IconMeasure * IconMeasure)
        bmp.getPixels(pixels, 0, IconMeasure, 0, 0, IconMeasure, IconMeasure)
        bmp.recycle()
        return iconColour(pixels)
    }

    fun find(component: String): AppEntry? = _apps.value.firstOrNull { it.component == component }

    fun launch(app: AppEntry): Boolean = try {
        launcherApps.startMainActivity(ComponentName.unflattenFromString(app.component), app.user, null, null)
        true
    } catch (_: Exception) {
        false
    }

    fun appInfo(app: AppEntry) {
        try {
            launcherApps.startAppDetailsActivity(ComponentName.unflattenFromString(app.component), app.user, null, null)
        } catch (_: Exception) {
        }
    }

    fun uninstall(app: AppEntry) {
        try {
            context.startActivity(
                Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.pkg}"))
                    .putExtra(Intent.EXTRA_USER, app.user)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (_: Exception) {
        }
    }

    /** Opens whichever app does [role]'s job, even when it has no icon in the app list. */
    fun launchRole(role: Role): Boolean {
        _roles.value[role]?.let { return launch(it) }
        val intent = when (role) {
            Role.Phone -> Intent(Intent.ACTION_DIAL)
            Role.Messages -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING)
            Role.Camera -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            Role.Calendar -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR)
            Role.Mail -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_EMAIL)
            Role.Settings -> Intent(Settings.ACTION_SETTINGS)
        }
        return try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: Exception) {
            false
        }
    }

    fun launchPackage(pkg: String): Boolean {
        _apps.value.firstOrNull { it.pkg == pkg }?.let { return launch(it) }
        val intent = pm.getLaunchIntentForPackage(pkg) ?: return false
        return try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: Exception) {
            false
        }
    }

    @Suppress("unused")
    private val myUser: UserHandle = Process.myUserHandle()
}
