package io.github.a7exturcan.metrophone

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.CallLog
import android.provider.ContactsContract
import android.telecom.TelecomManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class RecentEntry(val name: String, val number: String, val kind: String, val time: String)
data class ContactEntry(val name: String, val number: String)

class PhoneActivity : ComponentActivity() {
    private val permLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PhoneMetro.syncAccent(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        ensurePerms()
        val initialDigits = intent?.data?.schemeSpecificPart.orEmpty()
        setContent { MetroPhoneHub(initialDigits = initialDigits) }
    }

    override fun onResume() {
        super.onResume()
        PhoneMetro.syncAccent(this)
    }

    private fun ensurePerms() {
        val perms = listOf(
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_CALL_LOG,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.READ_PHONE_STATE,
        ).filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (perms.isNotEmpty()) permLauncher.launch(perms.toTypedArray())
    }
}

private val PhonePivots = listOf("keypad", "recents", "contacts")

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MetroPhoneHub(initialDigits: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(initialPage = 0, pageCount = { PhonePivots.size })
    var digits by remember { mutableStateOf(initialDigits) }

    val recents by produceState<List<RecentEntry>>(emptyList()) {
        value = withContext(Dispatchers.IO) { loadRecents(context) }
    }
    val contacts by produceState<List<ContactEntry>>(emptyList()) {
        value = withContext(Dispatchers.IO) { loadContacts(context) }
    }

    @SuppressLint("MissingPermission")
    fun dialNumber(num: String, forceDemo: Boolean = false) {
        val clean = num.trim()
        if (forceDemo || clean.isEmpty()) {
            context.startActivity(
                Intent(context, CallActivity::class.java).apply {
                    putExtra("demo", true)
                    putExtra("name", if (clean.isEmpty()) "ana marin" else clean)
                    putExtra("number", if (clean.isEmpty()) "+373 69 ••• 412" else clean)
                },
            )
            return
        }
        val tm = context.getSystemService(TelecomManager::class.java)
        val hasSim = runCatching { tm?.callCapablePhoneAccounts?.isNotEmpty() == true }.getOrDefault(false)
        if (hasSim && ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
            runCatching { tm.placeCall(Uri.fromParts("tel", clean, null), Bundle()) }
        } else {
            context.startActivity(
                Intent(context, CallActivity::class.java).apply {
                    putExtra("demo", true)
                    putExtra("active", true)
                    putExtra("name", clean)
                    putExtra("number", clean)
                },
            )
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(PhoneMetro.Bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = 16.dp, top = 12.dp),
    ) {
        PhoneText("PHONE", 13f, weight = FontWeight.SemiBold, trackingSp = 1f)
        Row(
            Modifier.padding(top = 4.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            PhonePivots.forEachIndexed { i, title ->
                PhoneText(
                    text = title,
                    sizeSp = 26f,
                    weight = FontWeight.Light,
                    color = if (pager.currentPage == i) PhoneMetro.Text else PhoneMetro.TextDim,
                    modifier = Modifier.clickable(remember { MutableInteractionSource() }, indication = null) {
                        scope.launch { pager.animateScrollToPage(i) }
                    },
                )
            }
        }

        HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { page ->
            when (page) {
                0 -> KeypadPage(
                    digits = digits,
                    onAppend = { digits += it },
                    onBackspace = { if (digits.isNotEmpty()) digits = digits.dropLast(1) },
                    onClear = { digits = "" },
                    onCall = { dialNumber(digits) },
                    onDemoIncoming = { dialNumber("", forceDemo = true) },
                )
                1 -> RecentsPage(recents = recents, onCall = { dialNumber(it) })
                else -> ContactsPage(contacts = contacts, onCall = { dialNumber(it) })
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KeypadPage(
    digits: String,
    onAppend: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onCall: () -> Unit,
    onDemoIncoming: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(end = 16.dp, bottom = 18.dp),
    ) {
        Spacer(Modifier.weight(1f))

        Row(
            Modifier
                .fillMaxWidth()
                .height(76.dp)
                .padding(bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            PhoneText(
                text = digits.ifEmpty { "enter number" },
                sizeSp = if (digits.isEmpty()) 26f else 42f,
                weight = FontWeight.ExtraLight,
                trackingSp = if (digits.isEmpty()) 0f else -1.5f,
                color = if (digits.isEmpty()) PhoneMetro.TextDim else PhoneMetro.Text,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            if (digits.isNotEmpty()) {
                Box(
                    Modifier
                        .size(48.dp)
                        .combinedClickable(onClick = onBackspace, onLongClick = onClear),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(Modifier.size(22.dp)) { drawBackspaceIcon(Color.White) }
                }
            }
        }

        val keys = listOf(
            listOf("1" to "", "2" to "ABC", "3" to "DEF"),
            listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
            listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"),
            listOf("*" to "", "0" to "+", "#" to ""),
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            keys.forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { (d, sub) ->
                        Column(
                            Modifier
                                .weight(1f)
                                .height(68.dp)
                                .background(PhoneMetro.Card)
                                .combinedClickable(
                                    onClick = { onAppend(d) },
                                    onLongClick = { if (d == "0") onAppend("+") },
                                ),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            PhoneText(d, 30f, weight = FontWeight.Light)
                            if (sub.isNotEmpty()) {
                                PhoneText(sub, 11f, color = PhoneMetro.TextMuted, trackingSp = 1f)
                            }
                        }
                    }
                }
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier
                    .weight(1f)
                    .height(58.dp)
                    .background(PhoneMetro.AnswerGreen)
                    .clickable { onCall() },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            ) {
                Canvas(Modifier.size(22.dp)) { drawHandsetIcon(Color.White) }
                PhoneText("call", 17f, weight = FontWeight.SemiBold)
            }
            Box(
                Modifier
                    .height(58.dp)
                    .border(2.dp, Color.White)
                    .clickable { onDemoIncoming() }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                PhoneText("preview", 14f, align = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun RecentsPage(recents: List<RecentEntry>, onCall: (String) -> Unit) {
    val shown = recents.ifEmpty {
        listOf(
            RecentEntry("ana marin", "+373 69 ••• 412", "incoming · mobile", "07:42"),
            RecentEntry("dan popa", "+373 68 ••• 109", "outgoing · mobile", "yesterday"),
            RecentEntry("irina", "+373 60 ••• 882", "missed · mobile", "thu"),
        )
    }
    LazyColumn(Modifier.fillMaxSize().padding(end = 16.dp)) {
        items(shown) { r ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onCall(r.number) }
                    .padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f)) {
                    PhoneText(r.name, 22f, weight = FontWeight.Light)
                    PhoneText(
                        "${r.kind} · ${r.time}",
                        13f,
                        color = if (r.kind.startsWith("missed")) PhoneMetro.Accent else PhoneMetro.TextMuted,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                PhoneCircleButton(40.dp, null, onClick = { onCall(r.number) }) { drawHandsetIcon(it) }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(PhoneMetro.Line))
        }
    }
}

@Composable
private fun ContactsPage(contacts: List<ContactEntry>, onCall: (String) -> Unit) {
    val shown = contacts.ifEmpty {
        listOf(
            ContactEntry("ana marin", "+373 69 ••• 412"),
            ContactEntry("dan popa", "+373 68 ••• 109"),
            ContactEntry("irina", "+373 60 ••• 882"),
        )
    }
    LazyColumn(Modifier.fillMaxSize().padding(end = 16.dp)) {
        items(shown) { c ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onCall(c.number) }
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(Modifier.size(44.dp).background(PhoneMetro.Accent), contentAlignment = Alignment.Center) {
                    PhoneText(c.name.take(1).uppercase(), 20f, weight = FontWeight.Light)
                }
                Column(Modifier.weight(1f)) {
                    PhoneText(c.name, 20f, weight = FontWeight.Light)
                    PhoneText(c.number, 13f, color = PhoneMetro.TextMuted)
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(PhoneMetro.Line))
        }
    }
}

private fun loadRecents(context: android.content.Context): List<RecentEntry> {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) {
        return emptyList()
    }
    val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
    val out = mutableListOf<RecentEntry>()
    runCatching {
        context.contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            arrayOf(CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE),
            null,
            null,
            "${CallLog.Calls.DATE} DESC",
        )?.use { c ->
            var n = 0
            while (c.moveToNext() && n < 30) {
                val num = c.getString(1).orEmpty()
                val name = c.getString(0)?.takeIf { it.isNotBlank() } ?: num.ifBlank { "unknown" }
                val kind = when (c.getInt(2)) {
                    CallLog.Calls.INCOMING_TYPE -> "incoming"
                    CallLog.Calls.OUTGOING_TYPE -> "outgoing"
                    CallLog.Calls.MISSED_TYPE -> "missed"
                    else -> "call"
                }
                out.add(RecentEntry(name, num, kind, fmt.format(Date(c.getLong(3)))))
                n++
            }
        }
    }
    return out
}

private fun loadContacts(context: android.content.Context): List<ContactEntry> {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
        return emptyList()
    }
    val out = mutableListOf<ContactEntry>()
    runCatching {
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
            null,
            null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC",
        )?.use { c ->
            var n = 0
            while (c.moveToNext() && n < 60) {
                val name = c.getString(0).orEmpty()
                val num = c.getString(1).orEmpty()
                if (name.isNotBlank() && num.isNotBlank()) {
                    out.add(ContactEntry(name, num))
                    n++
                }
            }
        }
    }
    return out
}
