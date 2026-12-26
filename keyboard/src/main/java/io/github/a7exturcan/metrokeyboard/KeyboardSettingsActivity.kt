package io.github.a7exturcan.metrokeyboard

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat

/**
 * Clean Metro keyboard settings + live test pad (enables Metro Keyboard, picks accent color,
 * and provides a Metro-bordered test input field).
 */
class KeyboardSettingsActivity : Activity() {

    private val accents = listOf(
        Color.parseColor("#E3007D"),
        Color.parseColor("#1F4FE0"),
        Color.parseColor("#6A2BD9"),
        Color.parseColor("#0A7A4F"),
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        val inter = ResourcesCompat.getFont(this, R.font.inter) ?: Typeface.SANS_SERIF
        val prefs = getSharedPreferences(MetroImeService.PREFS_NAME, Context.MODE_PRIVATE)
        var accent = prefs.getInt(MetroImeService.KEY_ACCENT, accents[0])

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B0B0C"))
            setPadding(dp(20), dp(48), dp(20), dp(24))
        }

        val header = TextView(this).apply {
            text = "KEYBOARD"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            letterSpacing = 0.08f
            typeface = Typeface.create(inter, Typeface.BOLD)
        }
        val title = TextView(this).apply {
            text = "metro keys"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 44f)
            typeface = inter
            setPadding(0, dp(2), 0, dp(10))
        }
        val subtitle = TextView(this).apply {
            text = "Slide the space bar for English, Română, Русский. Hold a letter for diacritics (ș ț ă â î)."
            setTextColor(Color.parseColor("#B5B5BA"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = inter
            setPadding(0, 0, 0, dp(20))
        }

        val inputBorder = GradientDrawable().apply {
            setColor(Color.parseColor("#0B0B0C"))
            setStroke(dp(2), Color.WHITE)
        }
        val edit = EditText(this).apply {
            hint = "try typing here…"
            setHintTextColor(Color.parseColor("#8E8E95"))
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = inter
            background = inputBorder
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(52),
            ).apply { bottomMargin = dp(18) }
        }

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = dp(22) }
        }

        fun makeBtn(label: String, filled: Boolean, onClick: () -> Unit): TextView {
            return TextView(this).apply {
                text = label
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = Typeface.create(inter, if (filled) Typeface.BOLD else Typeface.NORMAL)
                if (filled) {
                    setBackgroundColor(accent)
                } else {
                    background = GradientDrawable().apply {
                        setColor(Color.TRANSPARENT)
                        setStroke(dp(2), Color.WHITE)
                    }
                }
                setOnClickListener { onClick() }
                layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f)
            }
        }

        val enableBtn = makeBtn("choose keyboard", true) {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        }
        val settingsBtn = makeBtn("input settings", false) {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }.apply {
            (layoutParams as LinearLayout.LayoutParams).marginStart = dp(10)
        }
        btnRow.addView(enableBtn)
        btnRow.addView(settingsBtn)

        val swatchLabel = TextView(this).apply {
            text = "ACCENT COLOUR"
            setTextColor(Color.parseColor("#8E8E95"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            letterSpacing = 0.08f
            typeface = Typeface.create(inter, Typeface.BOLD)
            setPadding(0, 0, 0, dp(10))
        }

        val swatchRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val swatches = mutableListOf<View>()
        fun refreshSwatches() {
            swatches.forEachIndexed { idx, v ->
                val c = accents[idx]
                v.background = GradientDrawable().apply {
                    setColor(c)
                    if (c == accent) setStroke(dp(3), Color.WHITE)
                }
            }
            enableBtn.setBackgroundColor(accent)
        }
        accents.forEachIndexed { idx, col ->
            val box = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(dp(48), dp(48)).apply {
                    if (idx > 0) marginStart = dp(12)
                }
                setOnClickListener {
                    accent = col
                    prefs.edit().putInt(MetroImeService.KEY_ACCENT, col).apply()
                    refreshSwatches()
                }
            }
            swatches.add(box)
            swatchRow.addView(box)
        }
        refreshSwatches()

        root.addView(header)
        root.addView(title)
        root.addView(subtitle)
        root.addView(edit)
        root.addView(btnRow)
        root.addView(swatchLabel)
        root.addView(swatchRow)
        setContentView(root)

        edit.requestFocus()
    }
}
