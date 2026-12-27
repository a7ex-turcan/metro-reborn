package io.github.a7exturcan.metropeople

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private val Bg = Color(0xFF0B0B0C)
private val Surface = Color(0xFF1A1A1D)
private val Line = Color(0xFF26262A)
private val BorderDim = Color(0xFF3A3A40)
private val Muted = Color(0xFFA0A0A6)
private val Dim = Color(0xFF5A5A60)

private val TilePalette = listOf(
    Color(0xFF1F4FE0),
    Color(0xFF0A6E8A),
    Color(0xFF6A2BD9),
    Color(0xFF0A7A4F),
    Color(0xFFC24A00),
)

data class PersonItem(
    val id: Long,
    val name: String,
    val phone: String?,
    val starred: Boolean,
) {
    val letter: Char
        get() {
            val c = name.trim().firstOrNull()?.lowercaseChar() ?: '#'
            return if (c in 'a'..'z') c else '#'
        }

    val initials: String
        get() {
            val parts = name.trim().split(" ").filter { it.isNotBlank() }
            return when {
                parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase(Locale.US)
                parts.isNotEmpty() -> parts[0].take(2).uppercase(Locale.US)
                else -> "?"
            }
        }
}

private enum class PeoplePivot(val label: String) {
    Contacts("contacts"),
    Favourites("favourites"),
}

class PeopleActivity : ComponentActivity() {
    private var reloadTick by mutableIntStateOf(0)

    private val permLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { reloadTick++ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            permLauncher.launch(Manifest.permission.READ_CONTACTS)
        }
        setContent { MetroPeopleApp(reloadTick = reloadTick) }
    }
}

@Composable
private fun rememberMetroAccent(): Color {
    val context = LocalContext.current
    fun read(): Color {
        val raw = runCatching {
            Settings.Secure.getString(context.contentResolver, "metro_accent_color")
        }.getOrNull()?.trim()
        return if (!raw.isNullOrEmpty()) {
            runCatching { Color(android.graphics.Color.parseColor(raw)) }.getOrDefault(Color(0xFFE3007D))
        } else {
            Color(0xFFE3007D)
        }
    }
    var accent by remember { mutableStateOf(read()) }
    DisposableEffect(context) {
        val obs = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { accent = read() }
        }
        runCatching {
            context.contentResolver.registerContentObserver(
                Settings.Secure.getUriFor("metro_accent_color"),
                false,
                obs,
            )
        }
        onDispose { runCatching { context.contentResolver.unregisterContentObserver(obs) } }
    }
    return accent
}

@Composable
private fun MetroPeopleApp(reloadTick: Int) {
    val context = LocalContext.current
    val accent = rememberMetroAccent()
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var pivot by remember { mutableStateOf(PeoplePivot.Contacts) }
    var query by remember { mutableStateOf("") }
    var jumpGridOpen by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<PersonItem?>(null) }

    val contacts by produceState<List<PersonItem>>(emptyList(), reloadTick) {
        value = withContext(Dispatchers.IO) { loadContacts(context) }
    }

    if (selected != null) {
        BackHandler { selected = null }
        PersonDetailScreen(
            person = selected!!,
            accent = accent,
            onBack = { selected = null },
        )
        return
    }

    if (jumpGridOpen) {
        BackHandler { jumpGridOpen = false }
        val lettersPresent = remember(contacts) { contacts.map { it.letter }.toSet() }
        val alphabet = listOf('#') + ('a'..'z').toList()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Bg)
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(16.dp),
        ) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(alphabet) { ch ->
                    val has = ch in lettersPresent
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .background(if (has) accent else Surface)
                            .clickable(enabled = has) {
                                jumpGridOpen = false
                                val idx = contacts.indexOfFirst { it.letter == ch }
                                if (idx >= 0) scope.launch { listState.animateScrollToItem(idx) }
                            }
                            .padding(10.dp),
                        contentAlignment = Alignment.BottomStart,
                    ) {
                        BasicText(
                            ch.toString(),
                            style = TextStyle(
                                color = if (has) Color.White else Dim,
                                fontSize = 30.sp,
                                fontWeight = FontWeight.Light,
                            ),
                        )
                    }
                }
            }
        }
        return
    }

    val visible = remember(contacts, pivot, query) {
        val base = if (pivot == PeoplePivot.Favourites) contacts.filter { it.starred } else contacts
        val q = query.trim().lowercase(Locale.US)
        if (q.isEmpty()) base else base.filter {
            it.name.lowercase(Locale.US).contains(q) || (it.phone?.contains(q) == true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                "PEOPLE",
                style = TextStyle(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp),
            )
            BasicText(
                "+ new",
                style = TextStyle(color = accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                modifier = Modifier.clickable {
                    val i = Intent(ContactsContract.Intents.Insert.ACTION).apply {
                        type = ContactsContract.RawContacts.CONTENT_TYPE
                    }
                    runCatching { context.startActivity(i) }
                },
            )
        }

        Row(
            modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            PeoplePivot.entries.forEach { p ->
                val active = p == pivot
                BasicText(
                    p.label,
                    style = TextStyle(
                        color = if (active) Color.White else Dim,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraLight,
                    ),
                    modifier = Modifier.clickable(remember { MutableInteractionSource() }, indication = null) { pivot = p },
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .border(2.dp, BorderDim)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (query.isEmpty()) {
                BasicText("search people", style = TextStyle(color = Dim, fontSize = 15.sp))
            }
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                cursorBrush = SolidColor(accent),
                textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(10.dp))

        if (visible.isEmpty()) {
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.Center,
            ) {
                BasicText(
                    if (pivot == PeoplePivot.Favourites) "no favourites yet" else "no contacts yet",
                    style = TextStyle(color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraLight),
                )
                Spacer(Modifier.height(6.dp))
                BasicText(
                    "tap + new above to add someone to People",
                    style = TextStyle(color = Muted, fontSize = 14.sp),
                )
            }
        } else {
            val grouped = remember(visible) {
                val out = mutableListOf<Any>()
                var lastLetter: Char? = null
                visible.forEach { p ->
                    if (p.letter != lastLetter) {
                        out.add(p.letter)
                        lastLetter = p.letter
                    }
                    out.add(p)
                }
                out
            }
            LazyColumn(state = listState, modifier = Modifier.weight(1f)) {
                items(grouped) { entry ->
                    when (entry) {
                        is Char -> {
                            Box(
                                modifier = Modifier
                                    .padding(top = 12.dp, bottom = 6.dp)
                                    .size(38.dp)
                                    .border(2.dp, accent)
                                    .clickable { jumpGridOpen = true },
                                contentAlignment = Alignment.Center,
                            ) {
                                BasicText(
                                    entry.toString(),
                                    style = TextStyle(color = accent, fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
                                )
                            }
                        }
                        is PersonItem -> {
                            val tileColor = TilePalette[(entry.id.toInt().and(0x7fffffff)) % TilePalette.size]
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selected = entry }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier.size(48.dp).background(tileColor),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    BasicText(
                                        entry.initials,
                                        style = TextStyle(color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
                                    )
                                }
                                Column(Modifier.weight(1f)) {
                                    BasicText(
                                        entry.name,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = TextStyle(color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Light),
                                    )
                                    entry.phone?.let {
                                        BasicText(it, style = TextStyle(color = Muted, fontSize = 12.sp))
                                    }
                                }
                            }
                            Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PersonDetailScreen(person: PersonItem, accent: Color, onBack: () -> Unit) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText("PERSON", style = TextStyle(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp))
            BasicText("back", style = TextStyle(color = accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold), modifier = Modifier.clickable(onClick = onBack))
        }
        Spacer(Modifier.height(16.dp))
        Box(
            modifier = Modifier.size(104.dp).background(accent),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(person.initials, style = TextStyle(color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Light))
        }
        Spacer(Modifier.height(16.dp))
        BasicText(person.name, style = TextStyle(color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.ExtraLight))
        person.phone?.let { num ->
            Spacer(Modifier.height(6.dp))
            BasicText(num, style = TextStyle(color = Muted, fontSize = 16.sp))
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .background(accent)
                        .clickable {
                            runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", num, null))) }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText("call", style = TextStyle(color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold))
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .border(2.dp, Color.White)
                        .clickable {
                            runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", num, null))) }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText("message", style = TextStyle(color = Color.White, fontSize = 16.sp))
                }
            }
        }
    }
}

private fun loadContacts(context: Context): List<PersonItem> {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
        return emptyList()
    }
    val map = LinkedHashMap<Long, PersonItem>()
    val proj = arrayOf(
        ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
        ContactsContract.CommonDataKinds.Phone.NUMBER,
        ContactsContract.CommonDataKinds.Phone.STARRED,
    )
    runCatching {
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            proj,
            null,
            null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} COLLATE NOCASE ASC",
        )?.use { c ->
            val iId = c.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
            val iName = c.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val iNum = c.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val iStar = c.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.STARRED)
            while (c.moveToNext()) {
                val id = c.getLong(iId)
                if (!map.containsKey(id)) {
                    val name = c.getString(iName)?.takeIf { it.isNotBlank() } ?: continue
                    map[id] = PersonItem(
                        id = id,
                        name = name,
                        phone = c.getString(iNum),
                        starred = c.getInt(iStar) == 1,
                    )
                }
            }
        }
    }
    return map.values.toList()
}
