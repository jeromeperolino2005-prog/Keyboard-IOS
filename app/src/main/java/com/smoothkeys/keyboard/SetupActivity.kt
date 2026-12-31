package com.smoothkeys.keyboard

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

const val PREFS_NAME = "smoothkeys_prefs"
const val PREF_HAPTICS = "haptics"
const val PREF_PREVIEW = "preview"
const val PREF_RETURN = "show_return"

class SetupActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val d = resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(24), px(56), px(24), px(24))
        }

        root.addView(TextView(this).apply {
            text = "SmoothKeys"
            textSize = 30f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        root.addView(TextView(this).apply {
            text = "iOS-style keyboard. Sundin ang 2 steps sa ibaba."
            textSize = 15f
            setPadding(0, px(6), 0, px(20))
        })

        root.addView(button("1. I-enable ang SmoothKeys") {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        })
        root.addView(button("2. Piliin bilang active keyboard") {
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
        })

        root.addView(TextView(this).apply {
            text = "Settings"
            textSize = 18f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, px(24), 0, px(4))
        })
        root.addView(CheckBox(this).apply {
            text = "Vibration kapag pumipindot"
            isChecked = prefs.getBoolean(PREF_HAPTICS, true)
            setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean(PREF_HAPTICS, on).apply() }
        })
        root.addView(CheckBox(this).apply {
            text = "Popup bubble sa letra"
            isChecked = prefs.getBoolean(PREF_PREVIEW, true)
            setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean(PREF_PREVIEW, on).apply() }
        })

        root.addView(CheckBox(this).apply {
            text = "Ipakita ang return key (naka-off = mas malapad ang space bar)"
            isChecked = prefs.getBoolean(PREF_RETURN, false)
            setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean(PREF_RETURN, on).apply() }
        })

        root.addView(TextView(this).apply {
            text = "Test dito:"
            textSize = 18f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, px(24), 0, px(4))
        })
        root.addView(EditText(this).apply {
            hint = "Mag-type dito para i-test"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 3
            gravity = Gravity.TOP or Gravity.START
        })

        setContentView(
            ScrollView(this).apply {
                addView(
                    root,
                    ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                )
            }
        )
    }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setOnClickListener { onClick() }
    }
}
