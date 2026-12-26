package io.github.a7exturcan.metrokeyboard

import android.content.Context
import android.graphics.Color
import android.inputmethodservice.InputMethodService
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo

class MetroImeService : InputMethodService(), MetroKeyboardView.Listener {

    private var keyboardView: MetroKeyboardView? = null

    private fun readAccent(): Int {
        val secure = runCatching {
            Settings.Secure.getString(contentResolver, "metro_accent_color")
        }.getOrNull()
        if (!secure.isNullOrBlank()) {
            runCatching { return Color.parseColor(secure.trim()) }
        }
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_ACCENT, Color.parseColor("#E3007D"))
    }

    override fun onCreateInputView(): View {
        val v = MetroKeyboardView(this, this)
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        v.setAccent(readAccent())
        val savedLang = prefs.getString(KEY_LANG, KeyboardLang.ENGLISH.name)
        v.lang = runCatching { KeyboardLang.valueOf(savedLang ?: "") }.getOrDefault(KeyboardLang.ENGLISH)
        keyboardView = v
        return v
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        keyboardView?.setAccent(readAccent())
        refreshSuggestions()
    }

    override fun onCommitText(text: String) {
        val ic = currentInputConnection ?: return
        ic.commitText(text, 1)
        refreshSuggestions()
    }

    override fun onReplaceCurrentWord(word: String) {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(32, 0)?.toString().orEmpty()
        val curWord = extractTailWord(before)
        if (curWord.isNotEmpty()) {
            ic.deleteSurroundingText(curWord.length, 0)
        }
        ic.commitText("$word ", 1)
        refreshSuggestions()
    }

    override fun onBackspace() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
        } else {
            ic.deleteSurroundingText(1, 0)
        }
        refreshSuggestions()
    }

    override fun onEnter() {
        val ic = currentInputConnection ?: return
        val imeAction = currentInputEditorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_NONE
        val handled = when (imeAction) {
            EditorInfo.IME_ACTION_GO,
            EditorInfo.IME_ACTION_SEARCH,
            EditorInfo.IME_ACTION_SEND,
            EditorInfo.IME_ACTION_NEXT,
            EditorInfo.IME_ACTION_DONE,
            -> ic.performEditorAction(imeAction)
            else -> false
        }
        if (!handled) {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        }
    }

    override fun onLanguageChanged(lang: KeyboardLang) {
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANG, lang.name)
            .apply()
        refreshSuggestions()
    }

    private fun refreshSuggestions() {
        val before = currentInputConnection?.getTextBeforeCursor(32, 0)?.toString().orEmpty()
        keyboardView?.updateSuggestions(extractTailWord(before))
    }

    private fun extractTailWord(text: String): String {
        var i = text.length
        while (i > 0 && text[i - 1].isLetter()) i--
        return text.substring(i)
    }

    companion object {
        const val PREFS_NAME = "metro_keyboard"
        const val KEY_ACCENT = "accent"
        const val KEY_LANG = "lang"
    }
}
