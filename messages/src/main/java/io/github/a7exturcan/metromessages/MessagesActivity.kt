package io.github.a7exturcan.metromessages

import android.content.Context
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.provider.Telephony
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Bg = Color(0xFF0B0B0C)
private val InputBg = Color(0xFF1A1A1D)
private val BubbleOut = Color(0xFF2A2A2E)
private val Line = Color(0xFF3A3A40)
private val Muted = Color(0xFFB5B5BA)
private val Subtle = Color(0xFF8E8E95)

private data class ChatMsg(
    val text: String,
    val time: String,
    val incoming: Boolean,
    val status: String = "",
)

private data class ThreadModel(
    val id: String,
    val name: String,
    val subtitle: String,
    val unread: Int,
    val messages: List<ChatMsg>,
)

private val DefaultThreads = listOf(
    ThreadModel(
        id = "ana",
        name = "ana marin",
        subtitle = "mobile · typing…",
        unread = 1,
        messages = listOf(
            ChatMsg("did you see the snow? the park looks unreal", "07:31", incoming = true),
            ChatMsg("walked through it on the way in. ten minutes of pure quiet", "07:33", incoming = false),
            ChatMsg("coffee at 9? my treat", "07:40", incoming = true),
            ChatMsg("deal. the usual place", "07:41", incoming = false, status = "seen"),
        ),
    ),
    ThreadModel(
        id = "dan",
        name = "dan popa",
        subtitle = "mobile",
        unread = 0,
        messages = listOf(
            ChatMsg("see you at the trail head", "07:12", incoming = true),
            ChatMsg("bringing the 950 XL for winter shots", "07:14", incoming = false, status = "sent"),
        ),
    ),
    ThreadModel(
        id = "irina",
        name = "irina",
        subtitle = "mobile",
        unread = 0,
        messages = listOf(
            ChatMsg("room 4 at 09:30 instead of 10:00", "06:58", incoming = true),
            ChatMsg("got it, thanks!", "07:01", incoming = false, status = "seen"),
        ),
    ),
)

class MessagesActivity : ComponentActivity() {
    private var openThreadId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        openThreadId = intent?.getStringExtra("thread")
        setContent {
            MetroMessagesApp(initialThreadId = openThreadId, onClearInitial = { openThreadId = null })
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        openThreadId = intent.getStringExtra("thread")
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

private fun loadSmsThreads(context: Context): List<ThreadModel> {
    val byAddr = LinkedHashMap<String, MutableList<ChatMsg>>()
    val fmt = SimpleDateFormat("HH:mm", Locale.US)
    runCatching {
        context.contentResolver.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.TYPE),
            null,
            null,
            "${Telephony.Sms.DATE} ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                val addr = c.getString(0)?.takeIf { it.isNotBlank() } ?: continue
                val body = c.getString(1) ?: ""
                val ts = fmt.format(Date(c.getLong(2)))
                val incoming = c.getInt(3) == Telephony.Sms.MESSAGE_TYPE_INBOX
                byAddr.getOrPut(addr) { ArrayList() }.add(ChatMsg(body, ts, incoming))
            }
        }
    }
    if (byAddr.isEmpty()) return DefaultThreads
    return byAddr.entries.map { (addr, msgs) ->
        ThreadModel(id = addr, name = addr.lowercase(Locale.US), subtitle = "sms", unread = 0, messages = msgs)
    } + DefaultThreads
}

@Composable
private fun MetroMessagesApp(initialThreadId: String?, onClearInitial: () -> Unit) {
    val context = LocalContext.current
    val accent = rememberMetroAccent()
    val threads = remember { mutableStateListOf<ThreadModel>().apply { addAll(loadSmsThreads(context)) } }
    var activeId by remember(initialThreadId) { mutableStateOf(initialThreadId) }

    BackHandler(enabled = activeId != null) {
        activeId = null
        onClearInitial()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .imePadding(),
    ) {
        val current = activeId?.let { id -> threads.firstOrNull { it.id == id } }
        if (current == null) {
            ThreadListPane(
                threads = threads,
                accent = accent,
                onOpen = { activeId = it.id },
            )
        } else {
            ConversationPane(
                thread = current,
                accent = accent,
                onSend = { text ->
                    val now = SimpleDateFormat("HH:mm", Locale.US).format(Date())
                    val idx = threads.indexOfFirst { it.id == current.id }
                    if (idx >= 0) {
                        val updated = threads[idx].copy(
                            unread = 0,
                            messages = threads[idx].messages + ChatMsg(text, now, incoming = false, status = "sent"),
                        )
                        threads[idx] = updated
                    }
                },
            )
        }
    }
}

@Composable
private fun ThreadListPane(
    threads: List<ThreadModel>,
    accent: Color,
    onOpen: (ThreadModel) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        BasicText(
            text = "MESSAGES",
            style = TextStyle(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp),
        )
        BasicText(
            text = "messages",
            style = TextStyle(
                color = Color.White,
                fontSize = 48.sp,
                fontWeight = FontWeight.ExtraLight,
                letterSpacing = (-2).sp,
                lineHeight = 52.sp,
            ),
        )
        Spacer(Modifier.height(14.dp))
        threads.forEach { t ->
            val last = t.messages.lastOrNull()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpen(t) }
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(if (t.unread > 0) accent else Color(0xFF26262A)),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        text = t.name.take(1).uppercase(Locale.US),
                        style = TextStyle(color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Light),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BasicText(
                            text = t.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                color = if (t.unread > 0) accent else Color.White,
                                fontSize = 20.sp,
                                fontWeight = if (t.unread > 0) FontWeight.SemiBold else FontWeight.Light,
                            ),
                        )
                        BasicText(
                            text = last?.time.orEmpty(),
                            style = TextStyle(color = Subtle, fontSize = 12.sp),
                        )
                    }
                    BasicText(
                        text = last?.text.orEmpty(),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(color = Muted, fontSize = 14.sp, lineHeight = 19.sp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ConversationPane(
    thread: ThreadModel,
    accent: Color,
    onSend: (String) -> Unit,
) {
    var draft by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(
                text = "MESSAGES",
                style = TextStyle(
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp,
                ),
            )
            BasicText(
                text = thread.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    color = Color.White,
                    fontSize = 48.sp,
                    fontWeight = FontWeight.Light,
                    letterSpacing = (-2).sp,
                    lineHeight = 52.sp,
                ),
            )
            BasicText(
                text = thread.subtitle,
                style = TextStyle(color = Muted, fontSize = 14.sp),
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Bottom),
        ) {
            thread.messages.forEach { msg ->
                if (msg.incoming) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.Start,
                    ) {
                        Column(
                            modifier = Modifier
                                .widthIn(max = 310.dp)
                                .background(accent)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            BasicText(
                                text = msg.text,
                                style = TextStyle(color = Color.White, fontSize = 16.sp, lineHeight = 22.sp),
                            )
                            BasicText(
                                text = msg.time,
                                style = TextStyle(color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp),
                            )
                        }
                        // Authentic Metro bottom-left speech tail
                        Canvas(modifier = Modifier.padding(start = 14.dp).size(14.dp, 12.dp)) {
                            val p = Path().apply {
                                moveTo(0f, 0f)
                                lineTo(size.width, 0f)
                                lineTo(0f, size.height)
                                close()
                            }
                            drawPath(p, accent)
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.End,
                    ) {
                        // Authentic Metro top-right speech tail
                        Canvas(modifier = Modifier.padding(end = 14.dp).size(14.dp, 12.dp)) {
                            val p = Path().apply {
                                moveTo(size.width, 0f)
                                lineTo(size.width, size.height)
                                lineTo(0f, size.height)
                                close()
                            }
                            drawPath(p, BubbleOut)
                        }
                        Column(
                            modifier = Modifier
                                .widthIn(max = 310.dp)
                                .background(BubbleOut)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            BasicText(
                                text = msg.text,
                                style = TextStyle(color = Color.White, fontSize = 16.sp, lineHeight = 22.sp),
                            )
                            val meta = if (msg.status.isNotEmpty()) "${msg.time} · ${msg.status}" else msg.time
                            BasicText(
                                text = meta,
                                style = TextStyle(color = Muted, fontSize = 12.sp),
                            )
                        }
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .background(InputBg)
                    .border(2.dp, Line)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (draft.isEmpty()) {
                    BasicText("type a message", style = TextStyle(color = Subtle, fontSize = 16.sp))
                }
                BasicTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    singleLine = true,
                    cursorBrush = SolidColor(accent),
                    textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .border(2.dp, Color.White, CircleShape)
                        .clip(CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    ClipGlyph(Modifier.size(20.dp))
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .border(2.dp, Color.White, CircleShape)
                        .clip(CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    MicGlyph(Modifier.size(20.dp))
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(accent)
                        .clickable {
                            val trimmed = draft.trim()
                            if (trimmed.isNotEmpty()) {
                                onSend(trimmed)
                                draft = ""
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    SendGlyph(Modifier.size(20.dp))
                }
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText("···", style = TextStyle(color = Color.White, fontSize = 22.sp, letterSpacing = 2.sp))
                }
            }
        }
    }
}

@Composable
private fun ClipGlyph(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val st = Stroke(w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val p = Path().apply {
            moveTo(w * 0.66f, h * 0.28f)
            lineTo(w * 0.66f, h * 0.66f)
            cubicTo(w * 0.66f, h * 0.86f, w * 0.34f, h * 0.86f, w * 0.34f, h * 0.66f)
            lineTo(w * 0.34f, h * 0.24f)
            cubicTo(w * 0.34f, h * 0.12f, w * 0.56f, h * 0.12f, w * 0.56f, h * 0.24f)
            lineTo(w * 0.56f, h * 0.62f)
        }
        drawPath(p, Color.White, style = st)
    }
}

@Composable
private fun MicGlyph(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val st = Stroke(w * 0.09f, cap = StrokeCap.Round)
        drawRoundRect(
            Color.White,
            Offset(w * 0.36f, h * 0.12f),
            androidx.compose.ui.geometry.Size(w * 0.28f, h * 0.44f),
            androidx.compose.ui.geometry.CornerRadius(w * 0.14f),
            style = st,
        )
        drawArc(
            Color.White,
            0f, 180f, false,
            Offset(w * 0.20f, h * 0.26f),
            androidx.compose.ui.geometry.Size(w * 0.60f, h * 0.46f),
            style = st,
        )
        drawLine(Color.White, Offset(w * 0.50f, h * 0.72f), Offset(w * 0.50f, h * 0.88f), w * 0.09f, StrokeCap.Round)
    }
}

@Composable
private fun SendGlyph(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val st = Stroke(w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val p = Path().apply {
            moveTo(w * 0.14f, h * 0.50f)
            lineTo(w * 0.86f, h * 0.16f)
            lineTo(w * 0.66f, h * 0.84f)
            lineTo(w * 0.48f, h * 0.54f)
            close()
        }
        drawPath(p, Color.White, style = st)
        drawLine(Color.White, Offset(w * 0.48f, h * 0.54f), Offset(w * 0.86f, h * 0.16f), w * 0.09f, StrokeCap.Round)
    }
}
