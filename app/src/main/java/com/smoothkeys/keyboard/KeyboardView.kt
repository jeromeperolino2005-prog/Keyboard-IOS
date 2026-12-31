package com.smoothkeys.keyboard

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.AttributeSet
import android.util.SparseArray
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.ViewConfiguration
import android.view.View

private const val T_SPACER = 0
private const val T_CHAR = 1
private const val T_SHIFT = 2
private const val T_DEL = 3
private const val T_LAYER = 4
private const val T_SPACE = 5
private const val T_ENTER = 6
private const val T_GLOBE = 7
private const val T_EMOJI = 8

private const val LAYER_LETTERS = 0
private const val LAYER_NUMBERS = 1
private const val LAYER_SYMBOLS = 2
private const val LAYER_EMOJI = 3

// Sukat (dp)
private const val TOP_STRIP = 52f      // lugar para sa popup bubble ng top row
private const val ROW_H = 43f
private const val V_GAP = 9f
private const val H_GAP = 5.5f
private const val SIDE = 3.5f
private const val BOTTOM_PAD = 8f
private const val KEY_RADIUS = 6f

private const val FADE_MS = 110f
private const val PRESS_IN_MS = 55f
private const val PRESS_OUT_MS = 170f
private const val DOUBLE_TAP_SHIFT_MS = 350L
private const val DEL_FIRST_DELAY = 400L

private class Key(
    val type: Int,
    val lower: String,
    val upper: String,
    val weight: Float,
    val target: Int = 0
) {
    // visual rect
    var l = 0f
    var t = 0f
    var r = 0f
    var b = 0f

    // hit rect (walang dead zone sa pagitan ng keys)
    var hl = 0f
    var ht = 0f
    var hr = 0f
    var hb = 0f

    var pressed = 0
    var anim = 0f   // 0..1, makinis na press animation
    var bubbleUpper = false
}

private fun chars(s: String, cased: Boolean = false, weight: Float = 1f): List<Key> =
    s.map { ch ->
        val str = ch.toString()
        Key(T_CHAR, str, if (cased) str.uppercase() else str, weight)
    }

private fun spacer(w: Float) = Key(T_SPACER, "", "", w)

private fun bottomRow(layerLabel: String, target: Int, showEnter: Boolean): List<Key> =
    if (showEnter) {
        listOf(
            Key(T_LAYER, layerLabel, layerLabel, 1.2f, target),
            Key(T_EMOJI, "", "", 1.2f),
            Key(T_GLOBE, "", "", 1.2f),
            Key(T_SPACE, "space", "space", 4.4f),
            Key(T_ENTER, "return", "return", 2.0f)
        )
    } else {
        // walang return key: mas malapad ang space bar
        listOf(
            Key(T_LAYER, layerLabel, layerLabel, 1.2f, target),
            Key(T_EMOJI, "", "", 1.2f),
            Key(T_GLOBE, "", "", 1.2f),
            Key(T_SPACE, "space", "space", 6.4f)
        )
    }

private fun buildEmoji(): Array<List<Key>> = arrayOf(
    emptyList(),
    emptyList(),
    emptyList(),
    listOf(
        Key(T_LAYER, "ABC", "ABC", 2.0f, LAYER_LETTERS),
        Key(T_SPACE, "space", "space", 5.8f),
        Key(T_DEL, "", "", 2.2f)
    )
)

private fun cps(a: Int, b: Int): List<String> = (a..b).map { String(Character.toChars(it)) }
private fun cp(vararg v: Int): List<String> = v.map { String(Character.toChars(it)) }

private fun buildEmojiCats(): Array<List<String>> = arrayOf(
    // smileys
    cps(0x1F600, 0x1F64F) + cps(0x1F910, 0x1F917) + cps(0x1F920, 0x1F927),
    // tao at kamay
    cps(0x1F44A, 0x1F450) + cp(0x1F4AA, 0x1F440, 0x1F442, 0x1F443, 0x1F444, 0x1F445) +
        cps(0x1F466, 0x1F487) + cps(0x1F918, 0x1F91E),
    // hayop at halaman
    cps(0x1F400, 0x1F43E) + cps(0x1F980, 0x1F991) + cps(0x1F330, 0x1F344),
    // pagkain
    cps(0x1F345, 0x1F37C) + cps(0x1F32D, 0x1F32F) + cps(0x1F950, 0x1F95E),
    // sports at aktibidad
    cp(0x26BD, 0x26BE) + cps(0x1F3A0, 0x1F3CA) + cps(0x1F3CF, 0x1F3D3),
    // biyahe
    cps(0x1F680, 0x1F6A4) + cps(0x1F30D, 0x1F320) + cps(0x1F3E0, 0x1F3F0),
    // gamit
    cp(0x1F4A1) + cps(0x1F4B0, 0x1F4BF) + cps(0x1F4DA, 0x1F4FC) + cps(0x1F50A, 0x1F52E),
    // puso at simbolo
    listOf(String(Character.toChars(0x1F1F5)) + String(Character.toChars(0x1F1ED))) +
        cps(0x1F493, 0x1F49F) + cp(0x1F4AF, 0x1F4A5, 0x1F4A9, 0x1F525, 0x1F31F, 0x2728, 0x2B50, 0x26A1,
        0x2705, 0x274C, 0x2753, 0x2757)
)

private fun buildEmojiTabs(): Array<String> = arrayOf(
    String(Character.toChars(0x1F600)),
    String(Character.toChars(0x1F44B)),
    String(Character.toChars(0x1F436)),
    String(Character.toChars(0x1F354)),
    String(Character.toChars(0x26BD)),
    String(Character.toChars(0x1F680)),
    String(Character.toChars(0x1F4A1)),
    String(Character.toChars(0x1F493))
)

private fun buildLetters(showEnter: Boolean): Array<List<Key>> = arrayOf(
    chars("qwertyuiop", cased = true),
    listOf(spacer(0.5f)) + chars("asdfghjkl", cased = true) + listOf(spacer(0.5f)),
    listOf(spacer(0.1f), Key(T_SHIFT, "", "", 1.4f)) +
        chars("zxcvbnm", cased = true) +
        listOf(Key(T_DEL, "", "", 1.4f), spacer(0.1f)),
    bottomRow("123", LAYER_NUMBERS, showEnter)
)

private fun buildNumbers(showEnter: Boolean): Array<List<Key>> = arrayOf(
    chars("1234567890"),
    chars("-/:;()$&@\""),
    listOf(spacer(0.1f), Key(T_LAYER, "#+=", "#+=", 1.4f, LAYER_SYMBOLS)) +
        chars(".,?!'", weight = 1.4f) +
        listOf(Key(T_DEL, "", "", 1.4f), spacer(0.1f)),
    bottomRow("ABC", LAYER_LETTERS, showEnter)
)

private fun buildSymbols(showEnter: Boolean): Array<List<Key>> = arrayOf(
    chars("[]{}#%^*+="),
    chars("_\\|~<>€£¥•"),
    listOf(spacer(0.1f), Key(T_LAYER, "123", "123", 1.4f, LAYER_NUMBERS)) +
        chars(".,?!'", weight = 1.4f) +
        listOf(Key(T_DEL, "", "", 1.4f), spacer(0.1f)),
    bottomRow("ABC", LAYER_LETTERS, showEnter)
)

private fun lerpColor(a: Int, b: Int, t: Float): Int {
    if (t <= 0f) return a
    if (t >= 1f) return b
    val aa = Color.alpha(a) + ((Color.alpha(b) - Color.alpha(a)) * t).toInt()
    val rr = Color.red(a) + ((Color.red(b) - Color.red(a)) * t).toInt()
    val gg = Color.green(a) + ((Color.green(b) - Color.green(a)) * t).toInt()
    val bb = Color.blue(a) + ((Color.blue(b) - Color.blue(a)) * t).toInt()
    return Color.argb(aa, rr, gg, bb)
}

/**
 * iOS-style na glass keyboard, direct Canvas rendering (walang allocation sa onDraw),
 * multi-touch, makinis na press animation, popup bubble na may pop-in at fade, haptics.
 */
class KeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    interface Listener {
        fun onText(text: String)
        fun onBackspace()
        fun onEnter()
        fun onSwitchKeyboard()
    }

    var listener: Listener? = null
    var hapticsEnabled = true
    var previewEnabled = true

    /** Kulay para sa navigation bar sa ilalim, para walang itim na guhit. */
    var navBarColor = 0
        private set
    var isNight = true
        private set

    private val d = resources.displayMetrics.density

    private var showEnter = false
    private var layouts: Array<Array<List<Key>>> = buildAll()
    private var flat: Array<Array<Key>> = flatten(layouts)

    private val totalHeight = (TOP_STRIP + 4 * ROW_H + 3 * V_GAP + BOTTOM_PAD) * d

    // state
    private var layer = LAYER_LETTERS
    private var shiftState = 0          // 0 off, 1 shift, 2 caps lock
    private var autoShifted = false
    private var lastShiftTap = 0L
    private var enterLabel = "return"
    private var lastFrame = 0L

    private val active = SparseArray<Key>(4)
    private var delPointer = -1
    private var delCount = 0
    private val ui = Handler(Looper.getMainLooper())
    private val delRepeat = object : Runnable {
        override fun run() {
            if (delPointer == -1) return
            listener?.onBackspace()
            delCount++
            if (delCount % 3 == 0) haptic()
            ui.postDelayed(this, if (delCount > 12) 35L else 60L)
        }
    }

    private var fadeKey: Key? = null
    private var fadeStart = 0L

    // emoji panel
    private val emojiCats: Array<List<String>> = buildEmojiCats()
    private val emojiTabs: Array<String> = buildEmojiTabs()
    private var emojiCat = 0
    private var emojiScroll = 0f
    private var emojiFling = 0f
    private var emojiPointer = -1
    private var emojiDownX = 0f
    private var emojiLastX = 0f
    private var emojiDragging = false
    private var emojiPressCell = -1
    private var emojiPressTab = -1
    private var velocity: VelocityTracker? = null
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    // paints (isang beses lang ginawa)
    private val bgPaint = Paint()
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hiPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * d
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 1.7f * d
    }
    private val rect = RectF()
    private val rect2 = RectF()
    private val fm = Paint.FontMetrics()
    private var hiShader: Shader? = null
    private var rimShader: Shader? = null

    // icons (naka-scale na sa pixels, naka-center sa 0,0)
    private val shiftIcon = Path()
    private val delIcon = Path()
    private val delX = Path()

    // theme
    private var charColor = 0
    private var specialColor = 0
    private var pressedCharColor = 0
    private var labelColor = 0
    private var shadowColor = 0
    private var popupColor = 0
    private var borderColor = 0

    init {
        val s = 9f * d
        shiftIcon.apply {
            moveTo(0f, -s)
            lineTo(s, 0.05f * s)
            lineTo(0.45f * s, 0.05f * s)
            lineTo(0.45f * s, 0.85f * s)
            lineTo(-0.45f * s, 0.85f * s)
            lineTo(-0.45f * s, 0.05f * s)
            lineTo(-s, 0.05f * s)
            close()
        }
        delIcon.apply {
            moveTo(-1.1f * s, 0f)
            lineTo(-0.4f * s, -0.8f * s)
            lineTo(1.1f * s, -0.8f * s)
            lineTo(1.1f * s, 0.8f * s)
            lineTo(-0.4f * s, 0.8f * s)
            close()
        }
        delX.apply {
            moveTo(0.1f * s, -0.3f * s)
            lineTo(0.7f * s, 0.3f * s)
            moveTo(0.1f * s, 0.3f * s)
            lineTo(0.7f * s, -0.3f * s)
        }
        refreshTheme()
    }

    private fun buildAll(): Array<Array<List<Key>>> =
        arrayOf(buildLetters(showEnter), buildNumbers(showEnter), buildSymbols(showEnter), buildEmoji())

    private fun flatten(l: Array<Array<List<Key>>>): Array<Array<Key>> = Array(4) { i ->
        l[i].flatMap { it }.filter { it.type != T_SPACER }.toTypedArray()
    }

    // ---------------------------------------------------------------- public API

    fun refreshTheme() {
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        isNight = night
        val bgTop: Int
        val bgBottom: Int
        if (night) {
            bgTop = 0xFF2B2D3A.toInt()
            bgBottom = 0xFF17171C.toInt()
            charColor = 0xFF4C4C50.toInt()
            specialColor = 0xFF333337.toInt()
            pressedCharColor = 0xFF6E6E73.toInt()
            labelColor = Color.WHITE
            shadowColor = 0xFF000000.toInt()
            popupColor = 0xFF626267.toInt()
            borderColor = 0x2EFFFFFF
            // salamin: maliwanag sa taas, dumidilim sa baba
            hiShader = LinearGradient(
                0f, 0f, 0f, ROW_H * d,
                intArrayOf(0x3CFFFFFF, 0x10FFFFFF, 0x00FFFFFF, 0x30000000),
                floatArrayOf(0f, 0.35f, 0.62f, 1f),
                Shader.TileMode.CLAMP
            )
            // rim light: maliwanag sa taas na gilid, may kaunting kislap sa baba
            rimShader = LinearGradient(
                0f, 0f, 0f, ROW_H * d,
                intArrayOf(0x8CFFFFFF.toInt(), 0x22FFFFFF, 0x14FFFFFF, 0x44FFFFFF),
                floatArrayOf(0f, 0.3f, 0.7f, 1f),
                Shader.TileMode.CLAMP
            )
        } else {
            bgTop = 0xFFE4E9F4.toInt()
            bgBottom = 0xFFCDD3E0.toInt()
            charColor = 0xFFFDFDFE.toInt()
            specialColor = 0xFFB4BAC6.toInt()
            pressedCharColor = 0xFFB4BAC6.toInt()
            labelColor = Color.BLACK
            shadowColor = 0xFF7F838B.toInt()
            popupColor = Color.WHITE
            borderColor = 0x1A000000
            hiShader = LinearGradient(
                0f, 0f, 0f, ROW_H * d,
                intArrayOf(0xB0FFFFFF.toInt(), 0x30FFFFFF, 0x00FFFFFF, 0x16000000),
                floatArrayOf(0f, 0.35f, 0.62f, 1f),
                Shader.TileMode.CLAMP
            )
            rimShader = LinearGradient(
                0f, 0f, 0f, ROW_H * d,
                intArrayOf(0xFFFFFFFF.toInt(), 0x66FFFFFF, 0x14000000, 0x2A000000),
                floatArrayOf(0f, 0.3f, 0.7f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        navBarColor = bgBottom
        bgPaint.shader = LinearGradient(0f, 0f, 0f, totalHeight, bgTop, bgBottom, Shader.TileMode.CLAMP)
        hiPaint.shader = hiShader
        borderPaint.color = borderColor
        borderPaint.shader = rimShader
        borderPaint.strokeWidth = 1.3f * d
        invalidate()
    }

    fun loadPrefs() {
        val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        hapticsEnabled = p.getBoolean(PREF_HAPTICS, true)
        previewEnabled = p.getBoolean(PREF_PREVIEW, true)
        val se = p.getBoolean(PREF_RETURN, false)
        if (se != showEnter) {
            showEnter = se
            cancelAll()
            layouts = buildAll()
            flat = flatten(layouts)
            if (width > 0) layoutKeys(width.toFloat())
            invalidate()
        }
    }

    fun setEnterLabel(s: String) {
        if (s != enterLabel) {
            enterLabel = s
            invalidate()
        }
    }

    fun resetState(startOnNumbers: Boolean) {
        cancelAll()
        layer = if (startOnNumbers) LAYER_NUMBERS else LAYER_LETTERS
        shiftState = 0
        autoShifted = false
        invalidate()
    }

    /** Tinatawag ng service: kailangan ba ng capital sa susunod na letra (simula ng sentence, etc.) */
    fun setAutoShift(on: Boolean) {
        if (on && shiftState == 0) {
            shiftState = 1
            autoShifted = true
            invalidate()
        } else if (!on && shiftState == 1 && autoShifted) {
            shiftState = 0
            autoShifted = false
            invalidate()
        }
    }

    fun cancelAll() {
        stopRepeat()
        endEmojiTouch()
        for (i in 0 until active.size()) active.valueAt(i).pressed = 0
        active.clear()
        for (arr in flat) for (k in arr) {
            k.pressed = 0
            k.anim = 0f
        }
        fadeKey = null
        invalidate()
    }

    // ---------------------------------------------------------------- layout

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), totalHeight.toInt())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        layoutKeys(w.toFloat())
    }

    private fun layoutKeys(w: Float) {
        val side = SIDE * d
        val unit = (w - 2 * side) / 10f
        val hGap = H_GAP * d
        val rowH = ROW_H * d
        val vGap = V_GAP * d
        val top = TOP_STRIP * d

        for (layout in layouts) {
            for (ri in layout.indices) {
                val row = layout[ri]
                val rt = top + ri * (rowH + vGap)
                val rb = rt + rowH
                var x = side
                var first: Key? = null
                var last: Key? = null
                for (k in row) {
                    val x1 = x + k.weight * unit
                    if (k.type != T_SPACER) {
                        k.l = x + hGap / 2f
                        k.r = x1 - hGap / 2f
                        k.t = rt
                        k.b = rb
                        k.hl = x
                        k.hr = x1
                        k.ht = if (ri == 0) rt - 10f * d else rt - vGap / 2f
                        k.hb = if (ri == layout.lastIndex) totalHeight else rb + vGap / 2f
                        if (first == null) first = k
                        last = k
                    }
                    x = x1
                }
                first?.hl = 0f
                last?.hr = w
            }
        }
    }

    // ---------------------------------------------------------------- drawing

    override fun onDraw(c: Canvas) {
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // update ng animation (frame-time based, kaya pareho ang bilis sa 60/90/120Hz)
        val now = SystemClock.uptimeMillis()
        val dt = minOf(now - lastFrame, 40L).toFloat()
        lastFrame = now
        var animating = false

        val keys = flat[layer]
        for (i in keys.indices) {
            val k = keys[i]
            val target = if (k.pressed > 0) 1f else 0f
            if (k.anim != target) {
                k.anim = if (target > k.anim) {
                    minOf(target, k.anim + dt / PRESS_IN_MS)
                } else {
                    maxOf(target, k.anim - dt / PRESS_OUT_MS)
                }
                if (k.anim != target) animating = true
            }
        }

        for (i in keys.indices) drawKey(c, keys[i])

        if (layer == LAYER_EMOJI) {
            if (emojiFling != 0f) {
                emojiScroll -= emojiFling * dt / 1000f
                val max = emojiMaxScroll()
                if (emojiScroll < 0f) {
                    emojiScroll = 0f
                    emojiFling = 0f
                } else if (emojiScroll > max) {
                    emojiScroll = max
                    emojiFling = 0f
                }
                emojiFling *= (1f - dt / 420f).coerceAtLeast(0f)
                if (kotlin.math.abs(emojiFling) < 30f) emojiFling = 0f
                if (emojiFling != 0f) animating = true
            }
            drawEmojiPanel(c)
        }

        if (previewEnabled) {
            for (i in 0 until active.size()) {
                val k = active.valueAt(i)
                if (k.type == T_CHAR) drawBubble(c, k, 1f)
            }
            val fk = fadeKey
            if (fk != null) {
                val a = 1f - (now - fadeStart) / FADE_MS
                if (a > 0f) {
                    drawBubble(c, fk, a)
                    animating = true
                } else {
                    fadeKey = null
                }
            }
        }

        if (animating) postInvalidateOnAnimation()
    }

    private fun colorA(color: Int, a: Float): Int =
        (color and 0x00FFFFFF) or ((Color.alpha(color) * a).toInt() shl 24)

    private fun label(c: Canvas, s: String, cx: Float, cy: Float, size: Float, color: Int) {
        textPaint.textSize = size
        textPaint.color = color
        textPaint.getFontMetrics(fm)
        c.drawText(s, cx, cy - (fm.ascent + fm.descent) / 2f, textPaint)
    }

    private fun drawKey(c: Canvas, k: Key) {
        val special = k.type != T_CHAR && k.type != T_SPACE
        val shiftOn = k.type == T_SHIFT && shiftState > 0
        val ease = k.anim * k.anim * (3f - 2f * k.anim)   // smoothstep

        val base = if (special) specialColor else charColor
        val pressedC = if (special) charColor else pressedCharColor
        var fill = lerpColor(base, pressedC, ease)
        if (shiftOn) fill = Color.WHITE
        val ink = if (shiftOn) Color.BLACK else labelColor

        val radius = KEY_RADIUS * d
        val ins = ease * 1.2f * d
        rect.set(k.l + ins, k.t + ins, k.r - ins, k.b - ins)

        // anino sa ilalim
        rect.offset(0f, 1.2f * d)
        fillPaint.color = colorA(shadowColor, if (isNight) 0.55f else 0.55f)
        c.drawRoundRect(rect, radius, radius, fillPaint)
        rect.offset(0f, -1.2f * d)

        // katawan ng key
        fillPaint.color = fill
        c.drawRoundRect(rect, radius, radius, fillPaint)

        // glass: highlight sa taas at lilim sa baba
        c.save()
        c.translate(0f, k.t)
        rect.offset(0f, -k.t)
        c.drawRoundRect(rect, radius, radius, hiPaint)
        rect.offset(0f, k.t)
        c.restore()

        // manipis na gilid
        rect.inset(0.6f * d, 0.6f * d)
        c.save()
        c.translate(0f, k.t)
        rect.offset(0f, -k.t)
        c.drawRoundRect(rect, radius, radius, borderPaint)
        rect.offset(0f, k.t)
        c.restore()

        val cx = (k.l + k.r) / 2f
        val cy = (k.t + k.b) / 2f
        when (k.type) {
            T_CHAR -> label(c, if (shiftState > 0) k.upper else k.lower, cx, cy, 23f * d, labelColor)
            T_SPACE -> label(c, "space", cx, cy, 15f * d, labelColor)
            T_ENTER -> label(c, enterLabel, cx, cy, 16f * d, labelColor)
            T_LAYER -> label(c, k.lower, cx, cy, 16f * d, labelColor)
            T_SHIFT -> {
                c.save()
                c.translate(cx, cy - 1f * d)
                if (shiftState > 0) {
                    fillPaint.color = ink
                    c.drawPath(shiftIcon, fillPaint)
                    if (shiftState == 2) {
                        c.drawRect(-4f * d, 9.4f * d, 4f * d, 10.9f * d, fillPaint)
                    }
                } else {
                    strokePaint.color = ink
                    c.drawPath(shiftIcon, strokePaint)
                }
                c.restore()
            }
            T_DEL -> {
                c.save()
                c.translate(cx, cy)
                strokePaint.color = ink
                c.drawPath(delIcon, strokePaint)
                c.drawPath(delX, strokePaint)
                c.restore()
            }
            T_EMOJI -> {
                val s = 8.5f * d
                c.save()
                c.translate(cx, cy)
                strokePaint.color = ink
                strokePaint.strokeWidth = 1.5f * d
                c.drawCircle(0f, 0f, s, strokePaint)
                fillPaint.color = ink
                c.drawCircle(-0.38f * s, -0.28f * s, 1.1f * d, fillPaint)
                c.drawCircle(0.38f * s, -0.28f * s, 1.1f * d, fillPaint)
                rect2.set(-0.55f * s, -0.35f * s, 0.55f * s, 0.6f * s)
                c.drawArc(rect2, 20f, 140f, false, strokePaint)
                strokePaint.strokeWidth = 1.7f * d
                c.restore()
            }
            T_GLOBE -> {
                val s = 9f * d
                c.save()
                c.translate(cx, cy)
                strokePaint.color = ink
                strokePaint.strokeWidth = 1.5f * d
                c.drawCircle(0f, 0f, s, strokePaint)
                rect2.set(-0.42f * s, -s, 0.42f * s, s)
                c.drawOval(rect2, strokePaint)
                c.drawLine(-s, 0f, s, 0f, strokePaint)
                strokePaint.strokeWidth = 1.7f * d
                c.restore()
            }
        }
    }

    private fun drawBubble(c: Canvas, k: Key, a: Float) {
        val kw = k.r - k.l
        val extra = kw * 0.30f
        val edge = 2f * d
        var bl = k.l - extra
        var br = k.r + extra
        if (bl < edge) {
            br += edge - bl
            bl = edge
        }
        if (br > width - edge) {
            bl -= br - (width - edge)
            br = width - edge
        }
        val bt = k.t - 50f * d
        val bb = k.t + 2f * d
        val r1 = 11f * d
        val r2 = KEY_RADIUS * d
        val neckTop = bb - 14f * d
        val shadowDy = 1.5f * d

        // pop-in: lumalaki mula 88% papuntang 100%, nakaangkla sa ilalim ng key
        val ease = k.anim * k.anim * (3f - 2f * k.anim)
        val sc = 0.88f + 0.12f * ease
        c.save()
        c.scale(sc, sc, (k.l + k.r) / 2f, k.b)

        // anino
        fillPaint.color = colorA(shadowColor, 0.45f * a)
        rect.set(bl, bt + shadowDy, br, bb + shadowDy)
        c.drawRoundRect(rect, r1, r1, fillPaint)
        rect.set(k.l, neckTop + shadowDy, k.r, k.b + shadowDy)
        c.drawRoundRect(rect, r2, r2, fillPaint)

        // katawan ng bubble + leeg (iisang kulay, kaya magkadugtong)
        fillPaint.color = colorA(popupColor, a)
        rect.set(bl, bt, br, bb)
        c.drawRoundRect(rect, r1, r1, fillPaint)
        rect.set(k.l, neckTop, k.r, k.b)
        c.drawRoundRect(rect, r2, r2, fillPaint)

        // glass highlight sa taas ng bubble
        hiPaint.alpha = (255 * a).toInt()
        c.save()
        c.translate(0f, bt)
        rect.set(bl, 0f, br, bb - bt)
        c.drawRoundRect(rect, r1, r1, hiPaint)
        c.restore()
        hiPaint.alpha = 255

        label(
            c,
            if (k.bubbleUpper) k.upper else k.lower,
            (bl + br) / 2f,
            bt + (k.t - bt) / 2f,
            32f * d,
            colorA(labelColor, a)
        )
        c.restore()
    }

    // ---------------------------------------------------------------- emoji panel

    private fun gridTop() = TOP_STRIP * d
    private fun gridBottom() = TOP_STRIP * d + 3f * (ROW_H * d + V_GAP * d) - V_GAP * d / 2f
    private fun cellH() = (gridBottom() - gridTop()) / 4f
    private fun cellW() = width / 9f
    private fun emojiCols() = (emojiCats[emojiCat].size + 3) / 4
    private fun emojiMaxScroll() = maxOf(0f, emojiCols() * cellW() - width)

    private fun emojiCellAt(x: Float, y: Float): Int {
        val col = ((x + emojiScroll) / cellW()).toInt()
        val row = ((y - gridTop()) / cellH()).toInt().coerceIn(0, 3)
        val idx = col * 4 + row
        return if (idx in emojiCats[emojiCat].indices) idx else -1
    }

    private fun emojiTabAt(x: Float): Int =
        (x / (width.toFloat() / emojiTabs.size)).toInt().coerceIn(0, emojiTabs.size - 1)

    private fun drawEmojiPanel(c: Canvas) {
        val w = width.toFloat()
        val tw = w / emojiTabs.size
        val ty = gridTop() * 0.5f

        // mga tab ng category
        rect.set(emojiCat * tw + 3f * d, ty - 17f * d, (emojiCat + 1) * tw - 3f * d, ty + 17f * d)
        fillPaint.color = colorA(labelColor, 0.14f)
        c.drawRoundRect(rect, 10f * d, 10f * d, fillPaint)
        for (i in emojiTabs.indices) {
            val big = if (i == emojiPressTab) 1.15f else 1f
            label(c, emojiTabs[i], i * tw + tw / 2f, ty, 21f * d * big, labelColor)
        }

        // grid ng emoji, naka-clip para hindi tumapon sa tab at sa ilalim na row
        val list = emojiCats[emojiCat]
        val cw = cellW()
        val ch = cellH()
        val top = gridTop()
        c.save()
        c.clipRect(0f, top, w, gridBottom())
        val firstCol = maxOf(0, (emojiScroll / cw).toInt())
        val lastCol = minOf(emojiCols() - 1, ((emojiScroll + w) / cw).toInt())
        for (col in firstCol..lastCol) {
            for (row in 0 until 4) {
                val idx = col * 4 + row
                if (idx >= list.size) break
                val cx = col * cw - emojiScroll + cw / 2f
                val cy = top + row * ch + ch / 2f
                var size = 26f * d
                if (idx == emojiPressCell) {
                    rect.set(cx - cw / 2f + 2f * d, cy - ch / 2f + 2f * d, cx + cw / 2f - 2f * d, cy + ch / 2f - 2f * d)
                    fillPaint.color = colorA(labelColor, 0.16f)
                    c.drawRoundRect(rect, 9f * d, 9f * d, fillPaint)
                    size *= 1.22f
                }
                label(c, list[idx], cx, cy, size, labelColor)
            }
        }
        c.restore()
    }

    /** true kung ang event ay para sa emoji grid / tabs (hindi na dadaan sa normal na keys). */
    private fun handleEmojiTouch(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                val x = e.getX(i)
                val y = e.getY(i)
                if (emojiPointer == -1 && y < gridBottom()) {
                    emojiPointer = e.getPointerId(i)
                    emojiDownX = x
                    emojiLastX = x
                    emojiDragging = false
                    emojiFling = 0f
                    velocity?.recycle()
                    velocity = VelocityTracker.obtain().also { it.addMovement(e) }
                    if (y < gridTop()) {
                        emojiPressTab = emojiTabAt(x)
                        emojiPressCell = -1
                    } else {
                        emojiPressTab = -1
                        emojiPressCell = emojiCellAt(x, y)
                    }
                    haptic()
                    kickAnimation()
                    return true
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (emojiPointer != -1) {
                    velocity?.addMovement(e)
                    val i = e.findPointerIndex(emojiPointer)
                    if (i >= 0) {
                        val x = e.getX(i)
                        if (!emojiDragging && kotlin.math.abs(x - emojiDownX) > touchSlop) {
                            emojiDragging = true
                            emojiPressCell = -1
                            emojiPressTab = -1
                        }
                        if (emojiDragging) {
                            emojiScroll = (emojiScroll - (x - emojiLastX)).coerceIn(0f, emojiMaxScroll())
                        }
                        emojiLastX = x
                        invalidate()
                    }
                    // tuloy pa rin sa normal na handling para sa ibang daliri (hal. backspace)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val i = e.actionIndex
                if (emojiPointer != -1 && e.getPointerId(i) == emojiPointer) {
                    velocity?.addMovement(e)
                    velocity?.computeCurrentVelocity(1000)
                    val vx = velocity?.getXVelocity(emojiPointer) ?: 0f
                    if (emojiDragging) {
                        emojiFling = if (kotlin.math.abs(vx) > 200f) vx else 0f
                    } else if (emojiPressTab >= 0) {
                        emojiCat = emojiPressTab
                        emojiScroll = 0f
                    } else if (emojiPressCell >= 0) {
                        listener?.onText(emojiCats[emojiCat][emojiPressCell])
                    }
                    endEmojiTouch()
                    kickAnimation()
                    return true
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                endEmojiTouch()
            }
        }
        return false
    }

    private fun endEmojiTouch() {
        emojiPointer = -1
        emojiDragging = false
        emojiPressCell = -1
        emojiPressTab = -1
        velocity?.recycle()
        velocity = null
    }

    // ---------------------------------------------------------------- touch

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (layer == LAYER_EMOJI && handleEmojiTouch(e)) return true
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                onDown(e.getPointerId(i), e.getX(i), e.getY(i))
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until e.pointerCount) onMove(e.getPointerId(i), e.getX(i), e.getY(i))
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val i = e.actionIndex
                onUp(e.getPointerId(i), e.getX(i), e.getY(i), false)
            }
            MotionEvent.ACTION_CANCEL -> cancelAll()
        }
        return true
    }

    private fun findKey(x: Float, y: Float): Key? {
        val keys = flat[layer]
        for (i in keys.indices) {
            val k = keys[i]
            if (x >= k.hl && x < k.hr && y >= k.ht && y < k.hb) return k
        }
        return null
    }

    private fun kickAnimation() {
        lastFrame = SystemClock.uptimeMillis() - 8L
        invalidate()
    }

    private fun onDown(id: Int, x: Float, y: Float) {
        val k = findKey(x, y) ?: return
        active.put(id, k)
        k.pressed++
        if (fadeKey === k) fadeKey = null
        haptic()
        if (k.type == T_CHAR || k.type == T_SPACE) {
            k.bubbleUpper = shiftState > 0
            commit(k)
        }
        if (k.type == T_DEL) {
            delPointer = id
            delCount = 0
            listener?.onBackspace()
            ui.postDelayed(delRepeat, DEL_FIRST_DELAY)
        }
        kickAnimation()
    }

    private fun onMove(id: Int, x: Float, y: Float) {
        val old = active.get(id) ?: return
        if (old.type == T_DEL || old.type == T_CHAR || old.type == T_SPACE) return
        val k = findKey(x, y) ?: return
        if (k !== old) {
            old.pressed = maxOf(0, old.pressed - 1)
            if (old.type == T_CHAR) startFade(old)
            k.pressed++
            active.put(id, k)
            if (fadeKey === k) fadeKey = null
            kickAnimation()
        }
    }

    private fun onUp(id: Int, x: Float, y: Float, cancel: Boolean) {
        val old = active.get(id) ?: return
        active.remove(id)
        old.pressed = maxOf(0, old.pressed - 1)

        if (old.type == T_DEL) {
            if (id == delPointer) stopRepeat()
            kickAnimation()
            return
        }
        if (old.type == T_CHAR) startFade(old)
        if (!cancel && old.type != T_CHAR && old.type != T_SPACE) commit(findKey(x, y) ?: old)
        kickAnimation()
    }

    private fun startFade(k: Key) {
        if (!previewEnabled) return
        fadeKey = k
        fadeStart = SystemClock.uptimeMillis()
    }

    private fun stopRepeat() {
        delPointer = -1
        ui.removeCallbacks(delRepeat)
    }

    private fun commit(k: Key) {
        when (k.type) {
            T_CHAR -> {
                val s = if (shiftState > 0) k.upper else k.lower
                if (shiftState == 1) {
                    shiftState = 0
                    autoShifted = false
                }
                listener?.onText(s)
            }
            // tapat lang: space = isang space, wala nang kusang dagdag
            T_SPACE -> listener?.onText(" ")
            T_ENTER -> listener?.onEnter()
            T_GLOBE -> listener?.onSwitchKeyboard()
            T_EMOJI -> {
                cancelAll()
                emojiScroll = 0f
                emojiFling = 0f
                layer = LAYER_EMOJI
            }
            T_SHIFT -> toggleShift()
            T_LAYER -> {
                cancelAll()
                layer = k.target
            }
        }
    }

    private fun toggleShift() {
        val now = SystemClock.uptimeMillis()
        shiftState = when {
            shiftState == 2 -> 0
            shiftState == 1 && now - lastShiftTap < DOUBLE_TAP_SHIFT_MS -> 2
            shiftState == 1 -> 0
            else -> 1
        }
        lastShiftTap = now
        autoShifted = false
    }

    @Suppress("DEPRECATION")
    private fun haptic() {
        if (hapticsEnabled) {
            performHapticFeedback(
                HapticFeedbackConstants.KEYBOARD_TAP,
                HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
            )
        }
    }

    override fun onDetachedFromWindow() {
        stopRepeat()
        super.onDetachedFromWindow()
    }
}
