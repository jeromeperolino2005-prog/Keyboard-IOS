package com.smoothkeys.keyboard

import android.inputmethodservice.InputMethodService
import android.os.Build
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager

class SmoothKeyboardService : InputMethodService(), KeyboardView.Listener {

    private var kv: KeyboardView? = null

    override fun onCreateInputView(): View {
        val v = KeyboardView(this)
        v.listener = this
        v.loadPrefs()
        v.refreshTheme()
        updateNavigationBar(v)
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
        updateNavigationBar(v)
        if (!restarting) {
            val cls = info.inputType and InputType.TYPE_MASK_CLASS
            v.resetState(cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE)
        }
        updateShift()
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

    override fun onSwitchKeyboard() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            if (!switchToNextInputMethod(false)) imm.showInputMethodPicker()
        } else {
            imm.showInputMethodPicker()
        }
    }

    // ------------------------------------------------------------ helpers

    private fun updateShift() {
        val info = currentInputEditorInfo ?: return
        val ic = currentInputConnection ?: return
        val caps = if (info.inputType != InputType.TYPE_NULL) ic.getCursorCapsMode(info.inputType) else 0
        kv?.setAutoShift(caps != 0)
    }

    @Suppress("DEPRECATION")
    private fun updateNavigationBar(keyboard: KeyboardView) {
        val imeWindow = window.window ?: return
        val color = keyboard.keyboardBackgroundColor()
        imeWindow.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        imeWindow.navigationBarColor = color
        imeWindow.decorView.setBackgroundColor(color)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            imeWindow.isNavigationBarContrastEnforced = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val lightNavigationBar = View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            val currentFlags = imeWindow.decorView.systemUiVisibility
            imeWindow.decorView.systemUiVisibility =
                if (color == 0xFFD2D5DB.toInt()) currentFlags or lightNavigationBar
                else currentFlags and lightNavigationBar.inv()
        }
    }
}
