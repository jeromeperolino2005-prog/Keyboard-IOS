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
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        kv?.cancelAll()
    }

    // ------------------------------------------------------------ KeyboardView.Listener

    override fun onText(text: String) {
        currentInputConnection?.commitText(text, 1)
    }

    override fun onBackspace() {
        sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
    }

    override fun onSwitchKeyboard() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            if (!switchToNextInputMethod(false)) imm.showInputMethodPicker()
        } else {
            imm.showInputMethodPicker()
        }
    }

    override fun onEnter() {
        if (!sendDefaultEditorAction(true)) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        }
    }

    // ------------------------------------------------------------ helpers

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
                if (color == 0xFFD5D5DA.toInt()) currentFlags or lightNavigationBar
                else currentFlags and lightNavigationBar.inv()
        }
    }
}
