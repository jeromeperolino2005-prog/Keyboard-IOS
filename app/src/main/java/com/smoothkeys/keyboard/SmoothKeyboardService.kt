package com.smoothkeys.keyboard

import android.graphics.Color
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.core.view.WindowCompat

class SmoothKeyboardService : InputMethodService(), KeyboardView.Listener {

    private var kv: KeyboardView? = null
    private val uiHandler = Handler(Looper.getMainLooper())
    private val shiftRunnable = Runnable { updateShiftNow() }

    override fun onCreateInputView(): View {
        val v = KeyboardView(this)
        v.listener = this
        v.loadPrefs()
        kv = v
        return v
    }

    // huwag mag-fullscreen kahit landscape
    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        val v = kv ?: return
        v.refreshTheme()
        v.loadPrefs()
        if (!restarting) {
            val cls = info.inputType and InputType.TYPE_MASK_CLASS
            v.resetState(cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE)
        }
        v.setEnterLabel(enterLabelFor(info))
        applyNavBar(v)
        updateShift()
    }

    // kulayan ang navigation bar sa ilalim para walang itim na guhit
    private fun applyNavBar(v: KeyboardView) {
        val w = window?.window ?: return
        w.navigationBarColor = v.navBarColor
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            w.navigationBarDividerColor = Color.TRANSPARENT
        }
        WindowCompat.getInsetsController(w, w.decorView).isAppearanceLightNavigationBars = !v.isNight
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        kv?.cancelAll()
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int,
        newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int
    ) {
        super.onUpdateSelection(
            oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd
        )
        updateShift()
    }

    // ------------------------------------------------------------ KeyboardView.Listener

    override fun onText(text: String) {
        currentInputConnection?.commitText(text, 1)
        updateShift()
    }

    override fun onBackspace() {
        sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        updateShift()
    }

    override fun onEnter() {
        val info = currentInputEditorInfo
        if (info == null) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
            return
        }
        val action = info.imeOptions and EditorInfo.IME_MASK_ACTION
        val noAction = info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0
        if (noAction || action == EditorInfo.IME_ACTION_NONE || action == EditorInfo.IME_ACTION_UNSPECIFIED) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        } else {
            currentInputConnection?.performEditorAction(action)
        }
    }

    override fun onSwitchKeyboard() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            if (!switchToNextInputMethod(false)) imm.showInputMethodPicker()
        } else {
            imm.showInputMethodPicker()
        }
    }

    // ------------------------------------------------------------ helpers

    // pinagsasama ang sunod-sunod na tawag para hindi bumagal ang pag-type (binder call ang getCursorCapsMode)
    private fun updateShift() {
        uiHandler.removeCallbacks(shiftRunnable)
        uiHandler.postDelayed(shiftRunnable, 40L)
    }

    private fun updateShiftNow() {
        val info = currentInputEditorInfo ?: return
        val ic = currentInputConnection ?: return
        val caps = if (info.inputType != InputType.TYPE_NULL) ic.getCursorCapsMode(info.inputType) else 0
        kv?.setAutoShift(caps != 0)
    }

    private fun enterLabelFor(info: EditorInfo): String {
        if (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) return "return"
        return when (info.imeOptions and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_GO -> "go"
            EditorInfo.IME_ACTION_SEARCH -> "search"
            EditorInfo.IME_ACTION_SEND -> "send"
            EditorInfo.IME_ACTION_NEXT -> "next"
            EditorInfo.IME_ACTION_DONE -> "done"
            EditorInfo.IME_ACTION_PREVIOUS -> "prev"
            else -> "return"
        }
    }
}
