package io.github.a7exturcan.metrokeyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import androidx.core.content.res.ResourcesCompat
import kotlin.math.abs

/**
 * High-speed flat Metro keyboard view faithful to designs/Keys.dc.html:
 * - #141416 canvas, #2B2B30 flat letter keys (0dp radius), #1E1E22 fn keys, accent Enter
 * - Instant solid white flash on key press
 * - 3-word suggestion strip (bold center candidate + mic icon)
 * - Slide spacebar horizontally to switch English <-> Română <-> Русский
 * - Hold key for crisp white floating diacritics popup with accent selection
 */
class MetroKeyboardView(
    context: Context,
    private val listener: Listener,
) : View(context) {

    interface Listener {
        fun onCommitText(text: String)
        fun onReplaceCurrentWord(word: String)
        fun onBackspace()
        fun onEnter()
        fun onLanguageChanged(lang: KeyboardLang)
    }

    private data class KeyRect(
        val rect: RectF,
        val action: KeyAction,
        val rowIndex: Int,
    )

    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density

    private val interRegular: Typeface =
        ResourcesCompat.getFont(context, R.font.inter) ?: Typeface.SANS_SERIF
    private val interBold: Typeface =
        Typeface.create(interRegular, Typeface.BOLD)

    private val bgColor = Color.parseColor("#141416")
    private val keyColor = Color.parseColor("#2B2B30")
    private val fnColor = Color.parseColor("#1E1E22")
    private val textSoft = Color.parseColor("#C8C8CC")
    private val textDim = Color.parseColor("#B5B5BA")
    private var accentColor = Color.parseColor("#E3007D")

    var lang: KeyboardLang = KeyboardLang.ENGLISH
        set(value) {
            if (field != value) {
                field = value
                page = KeyboardPage.LETTERS
                rebuildLayout()
                invalidate()
            }
        }

    var page: KeyboardPage = KeyboardPage.LETTERS
        set(value) {
            field = value
            rebuildLayout()
            invalidate()
        }

    var shiftState: Int = 0 // 0=off, 1=single, 2=caps lock
    private var suggestions: List<String> = KeyboardLayouts.suggestions(KeyboardLang.ENGLISH, "")
    private val keyRects = mutableListOf<KeyRect>()
    private val suggestionRects = mutableListOf<RectF>()

    private var pressedKey: KeyRect? = null
    private var spaceDragging = false
    private var spaceStartX = 0f
    private var spaceSwitched = false

    // Diacritics popup state drawn directly inside top overlay band so zero WindowToken issues!
    private var popupKey: KeyRect? = null
    private var popupAlts: List<String> = emptyList()
    private var popupSelectedIdx: Int = 1
    private var popupRects: List<RectF> = emptyList()
    private var popupBox: RectF? = null

    private val handler = Handler(Looper.getMainLooper())
    private var longPressRunnable: Runnable? = null
    private var repeatDeleteRunnable: Runnable? = null

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = interRegular
    }

    private val suggestH get() = dp(40f)
    private val keyH get() = dp(48f)
    private val rowGap get() = dp(7f)
    private val sidePad get() = dp(4f)
    private val bottomPad get() = dp(24f)

    fun setAccent(color: Int) {
        accentColor = color
        invalidate()
    }

    fun updateSuggestions(currentWord: String) {
        suggestions = KeyboardLayouts.suggestions(lang, currentWord)
        invalidate()
    }

    /** Programmatically show a diacritics popup (useful for demos & accessibility). */
    fun showDiacriticsForChar(ch: String) {
        val target = keyRects.firstOrNull { (it.action as? KeyAction.CharKey)?.lower == ch } ?: return
        openPopupFor(target)
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val totalH = (suggestH + 4 * keyH + 4 * rowGap + bottomPad).toInt()
        setMeasuredDimension(w, totalH)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildLayout()
    }

    private fun rebuildLayout() {
        keyRects.clear()
        suggestionRects.clear()
        if (width <= 0) return

        // Suggestion strip: 3 candidates + right mic area
        val micW = dp(34f)
        val candArea = (width - dp(12f) - micW).coerceAtLeast(1f)
        val candW = candArea / 3f
        for (i in 0 until 3) {
            suggestionRects.add(RectF(dp(6f) + i * candW, 0f, dp(6f) + (i + 1) * candW, suggestH))
        }

        val rows = KeyboardLayouts.rows(lang, page)
        val isCyrillic = (lang == KeyboardLang.RUSSIAN && page == KeyboardPage.LETTERS)
        val keyGap = dp(if (isCyrillic) 4f else 5f)
        var top = suggestH + dp(2f)

        rows.forEachIndexed { rowIndex, row ->
            when (rowIndex) {
                0 -> {
                    val avail = width - sidePad * 2f
                    val kw = (avail - keyGap * (row.size - 1)) / row.size
                    var x = sidePad
                    for (action in row) {
                        keyRects.add(KeyRect(RectF(x, top, x + kw, top + keyH), action, rowIndex))
                        x += kw + keyGap
                    }
                }
                1 -> {
                    val inset = if (isCyrillic) sidePad else dp(20f)
                    val avail = width - inset * 2f
                    val kw = (avail - keyGap * (row.size - 1)) / row.size
                    var x = inset
                    for (action in row) {
                        keyRects.add(KeyRect(RectF(x, top, x + kw, top + keyH), action, rowIndex))
                        x += kw + keyGap
                    }
                }
                2 -> {
                    val fnW = dp(if (isCyrillic) 42f else 52f)
                    val midKeys = row.size - 2
                    val availMid = width - sidePad * 2f - fnW * 2f - keyGap * 2f
                    val kw = (availMid - keyGap * (midKeys - 1)) / midKeys
                    var x = sidePad
                    row.forEachIndexed { idx, action ->
                        val w = if (idx == 0 || idx == row.lastIndex) fnW else kw
                        keyRects.add(KeyRect(RectF(x, top, x + w, top + keyH), action, rowIndex))
                        x += w + keyGap
                    }
                }
                3 -> {
                    val symW = dp(64f)
                    val emojiW = dp(44f)
                    val dotW = dp(44f)
                    val enterW = dp(64f)
                    val gap5 = dp(5f)
                    val spaceW = width - sidePad * 2f - symW - emojiW - dotW - enterW - gap5 * 4f
                    val widths = listOf(symW, emojiW, spaceW, dotW, enterW)
                    var x = sidePad
                    row.forEachIndexed { idx, action ->
                        val w = widths[idx]
                        keyRects.add(KeyRect(RectF(x, top, x + w, top + keyH), action, rowIndex))
                        x += w + gap5
                    }
                }
            }
            top += keyH + rowGap
        }
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(bgColor)

        // Suggestion strip
        suggestions.forEachIndexed { i, word ->
            val r = suggestionRects.getOrNull(i) ?: return@forEachIndexed
            textPaint.typeface = if (i == 1) interBold else interRegular
            textPaint.color = if (i == 1) Color.WHITE else textSoft
            textPaint.textSize = dp(16f)
            val cy = r.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(word, r.centerX(), cy, textPaint)
        }
        drawMicIcon(canvas, width - dp(20f), suggestH / 2f, dp(18f))

        // Keys
        val isCyrillic = (lang == KeyboardLang.RUSSIAN && page == KeyboardPage.LETTERS)
        for (kr in keyRects) {
            val isPressed = kr == pressedKey
            val bg = when {
                isPressed -> Color.WHITE
                kr.action is KeyAction.Enter -> accentColor
                kr.action is KeyAction.Shift -> if (shiftState > 0) accentColor else fnColor
                kr.action is KeyAction.Backspace || kr.action is KeyAction.ToggleSymbols || kr.action is KeyAction.ToggleEmoji -> fnColor
                kr.action is KeyAction.CharKey && kr.rowIndex == 3 -> fnColor
                else -> keyColor
            }
            fillPaint.color = bg
            canvas.drawRect(kr.rect, fillPaint)

            val fg = if (isPressed) Color.parseColor("#0B0B0C") else Color.WHITE
            when (val a = kr.action) {
                is KeyAction.CharKey -> {
                    val label = if (shiftState > 0 && page == KeyboardPage.LETTERS) a.upper else a.lower
                    textPaint.typeface = interRegular
                    textPaint.color = fg
                    textPaint.textSize = dp(if (isCyrillic && kr.rowIndex < 3) 18f else 20f)
                    val cy = kr.rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
                    canvas.drawText(label, kr.rect.centerX(), cy, textPaint)
                }
                is KeyAction.ToggleSymbols -> {
                    textPaint.typeface = interRegular
                    textPaint.color = fg
                    textPaint.textSize = dp(15f)
                    val label = if (page == KeyboardPage.SYMBOLS) "abc" else "&123"
                    val cy = kr.rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
                    canvas.drawText(label, kr.rect.centerX(), cy, textPaint)
                }
                is KeyAction.Space -> {
                    textPaint.typeface = interRegular
                    textPaint.color = if (isPressed) fg else textDim
                    textPaint.textSize = dp(14f)
                    val cy = kr.rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
                    canvas.drawText(lang.spaceLabel, kr.rect.centerX(), cy, textPaint)
                }
                is KeyAction.Shift -> drawShiftIcon(canvas, kr.rect.centerX(), kr.rect.centerY(), dp(19f), fg, shiftState == 2)
                is KeyAction.Backspace -> drawBackspaceIcon(canvas, kr.rect.centerX(), kr.rect.centerY(), dp(19f), fg)
                is KeyAction.ToggleEmoji -> drawEmojiIcon(canvas, kr.rect.centerX(), kr.rect.centerY(), dp(19f), fg)
                is KeyAction.Enter -> drawEnterIcon(canvas, kr.rect.centerX(), kr.rect.centerY(), dp(20f), fg)
            }
        }

        // Floating white diacritics popup (matching Keys.dc.html board 3!)
        val box = popupBox
        if (box != null && popupAlts.isNotEmpty()) {
            // Subtle shadow under popup
            fillPaint.color = Color.parseColor("#55000000")
            canvas.drawRect(box.left, box.top + dp(5f), box.right, box.bottom + dp(5f), fillPaint)

            fillPaint.color = Color.WHITE
            canvas.drawRect(box, fillPaint)

            popupAlts.forEachIndexed { idx, ch ->
                val r = popupRects[idx]
                val sel = idx == popupSelectedIdx
                if (sel) {
                    fillPaint.color = accentColor
                    canvas.drawRect(r, fillPaint)
                }
                textPaint.typeface = interRegular
                textPaint.color = if (sel) Color.WHITE else Color.parseColor("#0B0B0C")
                textPaint.textSize = dp(22f)
                val label = if (shiftState > 0) ch.uppercase() else ch
                val cy = r.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(label, r.centerX(), cy, textPaint)
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                clearTimers()
                // Suggestion tap
                if (y <= suggestH) {
                    suggestionRects.forEachIndexed { idx, r ->
                        if (r.contains(x, y)) {
                            suggestions.getOrNull(idx)?.let { listener.onReplaceCurrentWord(it) }
                            return true
                        }
                    }
                    return true
                }
                val kr = findKey(x, y)
                pressedKey = kr
                spaceDragging = false
                spaceSwitched = false
                if (kr != null) {
                    when (val a = kr.action) {
                        is KeyAction.Space -> {
                            spaceDragging = true
                            spaceStartX = x
                        }
                        is KeyAction.Backspace -> {
                            listener.onBackspace()
                            val rep = object : Runnable {
                                override fun run() {
                                    listener.onBackspace()
                                    handler.postDelayed(this, 65L)
                                }
                            }
                            repeatDeleteRunnable = rep
                            handler.postDelayed(rep, 380L)
                        }
                        is KeyAction.CharKey -> {
                            if (a.alts.size > 1) {
                                val lp = Runnable {
                                    openPopupFor(kr)
                                    invalidate()
                                }
                                longPressRunnable = lp
                                handler.postDelayed(lp, 320L)
                            }
                        }
                        else -> Unit
                    }
                }
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (popupBox != null) {
                    popupRects.forEachIndexed { idx, r ->
                        if (x >= r.left && x <= r.right) {
                            if (popupSelectedIdx != idx) {
                                popupSelectedIdx = idx
                                invalidate()
                            }
                        }
                    }
                    return true
                }
                if (spaceDragging && !spaceSwitched) {
                    val dx = x - spaceStartX
                    if (abs(dx) > dp(42f)) {
                        spaceSwitched = true
                        val all = KeyboardLang.entries
                        val dir = if (dx > 0) 1 else -1
                        val next = all[(all.indexOf(lang) + dir + all.size) % all.size]
                        lang = next
                        listener.onLanguageChanged(next)
                    }
                    return true
                }
                val cur = pressedKey
                if (cur != null && !cur.rect.contains(x, y) && cur.action !is KeyAction.Space) {
                    clearTimers()
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                clearTimers()
                if (popupBox != null) {
                    val chosen = popupAlts.getOrNull(popupSelectedIdx)
                    dismissPopup()
                    pressedKey = null
                    if (event.actionMasked == MotionEvent.ACTION_UP && chosen != null) {
                        val out = if (shiftState > 0) chosen.uppercase() else chosen
                        listener.onCommitText(out)
                        if (shiftState == 1) shiftState = 0
                    }
                    invalidate()
                    return true
                }
                val kr = pressedKey
                pressedKey = null
                if (event.actionMasked == MotionEvent.ACTION_UP && kr != null) {
                    when (val a = kr.action) {
                        is KeyAction.CharKey -> {
                            val out = if (shiftState > 0 && page == KeyboardPage.LETTERS) a.upper else a.lower
                            listener.onCommitText(out)
                            if (shiftState == 1) shiftState = 0
                        }
                        is KeyAction.Shift -> {
                            shiftState = (shiftState + 1) % 3
                        }
                        is KeyAction.Backspace -> Unit // already fired on DOWN
                        is KeyAction.ToggleSymbols -> {
                            page = if (page == KeyboardPage.SYMBOLS) KeyboardPage.LETTERS else KeyboardPage.SYMBOLS
                        }
                        is KeyAction.ToggleEmoji -> {
                            page = if (page == KeyboardPage.EMOJI) KeyboardPage.LETTERS else KeyboardPage.EMOJI
                        }
                        is KeyAction.Space -> {
                            if (!spaceSwitched) listener.onCommitText(" ")
                        }
                        is KeyAction.Enter -> listener.onEnter()
                    }
                }
                spaceDragging = false
                spaceSwitched = false
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun openPopupFor(kr: KeyRect) {
        val a = kr.action as? KeyAction.CharKey ?: return
        if (a.alts.isEmpty()) return
        popupKey = kr
        popupAlts = a.alts
        popupSelectedIdx = if (a.alts.size > 1) 1 else 0
        val cellW = dp(42f)
        val cellH = dp(52f)
        val totalW = cellW * a.alts.size
        val left = (kr.rect.centerX() - totalW * 0.35f).coerceIn(dp(6f), width - totalW - dp(6f))
        val top = (kr.rect.top - cellH - dp(8f)).coerceAtLeast(dp(4f))
        popupBox = RectF(left, top, left + totalW, top + cellH)
        popupRects = a.alts.indices.map { i ->
            RectF(left + i * cellW, top, left + (i + 1) * cellW, top + cellH)
        }
    }

    private fun dismissPopup() {
        popupKey = null
        popupAlts = emptyList()
        popupRects = emptyList()
        popupBox = null
    }

    private fun clearTimers() {
        longPressRunnable?.let { handler.removeCallbacks(it) }
        longPressRunnable = null
        repeatDeleteRunnable?.let { handler.removeCallbacks(it) }
        repeatDeleteRunnable = null
    }

    private fun findKey(x: Float, y: Float): KeyRect? {
        keyRects.firstOrNull { it.rect.contains(x, y) }?.let { return it }
        // Nearest key fallback for crisp edge tapping
        return keyRects.minByOrNull { kr ->
            val dx = (kr.rect.centerX() - x)
            val dy = (kr.rect.centerY() - y)
            dx * dx + dy * dy
        }
    }

    private fun drawShiftIcon(c: Canvas, cx: Float, cy: Float, s: Float, color: Int, locked: Boolean) {
        val h = s / 2f
        val p = Path().apply {
            moveTo(cx, cy - h * 0.85f)
            lineTo(cx - h * 0.8f, cy + h * 0.05f)
            lineTo(cx - h * 0.38f, cy + h * 0.05f)
            lineTo(cx - h * 0.38f, cy + h * 0.75f)
            lineTo(cx + h * 0.38f, cy + h * 0.75f)
            lineTo(cx + h * 0.38f, cy + h * 0.05f)
            lineTo(cx + h * 0.8f, cy + h * 0.05f)
            close()
        }
        strokePaint.color = color
        strokePaint.strokeWidth = dp(1.75f)
        if (locked) {
            fillPaint.color = color
            c.drawPath(p, fillPaint)
        } else {
            c.drawPath(p, strokePaint)
        }
    }

    private fun drawBackspaceIcon(c: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
        val h = s / 2f
        val p = Path().apply {
            moveTo(cx + h * 0.9f, cy - h * 0.65f)
            lineTo(cx - h * 0.25f, cy - h * 0.65f)
            lineTo(cx - h * 0.9f, cy)
            lineTo(cx - h * 0.25f, cy + h * 0.65f)
            lineTo(cx + h * 0.9f, cy + h * 0.65f)
            close()
        }
        strokePaint.color = color
        strokePaint.strokeWidth = dp(1.75f)
        c.drawPath(p, strokePaint)
        c.drawLine(cx + h * 0.05f, cy - h * 0.3f, cx + h * 0.55f, cy + h * 0.3f, strokePaint)
        c.drawLine(cx + h * 0.55f, cy - h * 0.3f, cx + h * 0.05f, cy + h * 0.3f, strokePaint)
    }

    private fun drawEmojiIcon(c: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
        val r = s * 0.44f
        strokePaint.color = color
        strokePaint.strokeWidth = dp(1.75f)
        c.drawCircle(cx, cy, r, strokePaint)
        fillPaint.color = color
        c.drawCircle(cx - r * 0.35f, cy - r * 0.2f, dp(1.4f), fillPaint)
        c.drawCircle(cx + r * 0.35f, cy - r * 0.2f, dp(1.4f), fillPaint)
        c.drawArc(RectF(cx - r * 0.48f, cy - r * 0.1f, cx + r * 0.48f, cy + r * 0.52f), 15f, 150f, false, strokePaint)
    }

    private fun drawEnterIcon(c: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
        val h = s / 2f
        strokePaint.color = color
        strokePaint.strokeWidth = dp(2f)
        val p = Path().apply {
            moveTo(cx + h * 0.75f, cy - h * 0.6f)
            lineTo(cx + h * 0.75f, cy + h * 0.1f)
            lineTo(cx - h * 0.65f, cy + h * 0.1f)
        }
        c.drawPath(p, strokePaint)
        c.drawLine(cx - h * 0.25f, cy - h * 0.3f, cx - h * 0.65f, cy + h * 0.1f, strokePaint)
        c.drawLine(cx - h * 0.25f, cy + h * 0.5f, cx - h * 0.65f, cy + h * 0.1f, strokePaint)
    }

    private fun drawMicIcon(c: Canvas, cx: Float, cy: Float, s: Float) {
        val h = s / 2f
        strokePaint.color = textDim
        strokePaint.strokeWidth = dp(1.75f)
        c.drawRoundRect(RectF(cx - h * 0.32f, cy - h * 0.78f, cx + h * 0.32f, cy + h * 0.15f), h * 0.32f, h * 0.32f, strokePaint)
        c.drawArc(RectF(cx - h * 0.62f, cy - h * 0.35f, cx + h * 0.62f, cy + h * 0.45f), 0f, 180f, false, strokePaint)
        c.drawLine(cx, cy + h * 0.45f, cx, cy + h * 0.85f, strokePaint)
    }
}
