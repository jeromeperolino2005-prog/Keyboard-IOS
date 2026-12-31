package com.smoothkeys.keyboard

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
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
import android.view.View

private const val T_SPACER = 0
private const val T_CHAR = 1
private const val T_SHIFT = 2
private const val T_DEL = 3
private const val T_LAYER = 4
private const val T_SPACE = 5
private const val T_GLOBE = 6
private const val T_EMOJI = 7
private const val T_ENTER = 8

private const val LAYER_LETTERS = 0
private const val LAYER_NUMBERS = 1
private const val LAYER_SYMBOLS = 2
private const val LAYER_EMOJI = 3

// Sukat (dp)
private const val TOP_STRIP = 52f      // lugar para sa popup bubble ng top row
private const val ROW_H = 48f
private const val V_GAP = 10f
private const val H_GAP = 5.5f
private const val SIDE = 3.5f
private const val BOTTOM_PAD = 0f
private const val KEY_RADIUS = 14f

private const val FADE_MS = 150f
private const val PRESS_ANIM_MS = 180f
private const val DOUBLE_TAP_SHIFT_MS = 350L
private const val DEL_FIRST_DELAY = 400L
private const val ACCENT_HOLD_DELAY = 400L
private const val ACCENT_ITEM_WIDTH = 34f
private const val ACCENT_POPUP_HEIGHT = 42f

private val ACCENT_VARIANTS = mapOf(
    "a" to listOf("á", "à", "â", "ä", "ã", "å", "æ"),
    "c" to listOf("ç"),
    "e" to listOf("é", "è", "ê", "ë"),
    "i" to listOf("í", "ì", "î", "ï"),
    "n" to listOf("ñ"),
    "o" to listOf("ó", "ò", "ô", "ö", "õ", "œ"),
    "u" to listOf("ú", "ù", "û", "ü"),
    "y" to listOf("ý", "ÿ")
)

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
    var pressFrom = 0f
    var pressTo = 0f
    var pressStartedAt = 0L
}

private fun chars(s: String, cased: Boolean = false, weight: Float = 1f): List<Key> =
    s.map { ch ->
        val str = ch.toString()
        Key(T_CHAR, str, if (cased) str.uppercase() else str, weight)
    }

private fun spacer(w: Float) = Key(T_SPACER, "", "", w)

private fun bottomRow(layerLabel: String, target: Int): List<Key> = listOf(
    Key(T_EMOJI, "😊", "😊", 1.2f, LAYER_EMOJI),
    Key(T_LAYER, layerLabel, layerLabel, 1.2f, target),
    Key(T_GLOBE, "", "", 1.2f),
    Key(T_SPACE, "space", "space", 4.8f),
    Key(T_ENTER, "return", "return", 1.6f)
)

private fun emojiRow(vararg emojis: String): List<Key> =
    emojis.map { Key(T_CHAR, it, it, 1f) }

private fun buildLetters(): Array<List<Key>> = arrayOf(
    chars("qwertyuiop", cased = true),
    listOf(spacer(0.5f)) + chars("asdfghjkl", cased = true) + listOf(spacer(0.5f)),
    listOf(spacer(0.1f), Key(T_SHIFT, "", "", 1.4f)) +
        chars("zxcvbnm", cased = true) +
        listOf(Key(T_DEL, "", "", 1.4f), spacer(0.1f)),
    bottomRow("123", LAYER_NUMBERS)
)

private fun buildNumbers(): Array<List<Key>> = arrayOf(
    chars("1234567890"),
    chars("-/:;()$&@\""),
    listOf(spacer(0.1f), Key(T_LAYER, "#+=", "#+=", 1.4f, LAYER_SYMBOLS)) +
        chars(".,?!'", weight = 1.4f) +
        listOf(Key(T_DEL, "", "", 1.4f), spacer(0.1f)),
    bottomRow("ABC", LAYER_LETTERS)
)

private fun buildSymbols(): Array<List<Key>> = arrayOf(
    chars("[]{}#%^*+="),
    chars("_\\|~<>€£¥•"),
    listOf(spacer(0.1f), Key(T_LAYER, "123", "123", 1.4f, LAYER_NUMBERS)) +
        chars(".,?!'", weight = 1.4f) +
        listOf(Key(T_DEL, "", "", 1.4f), spacer(0.1f)),
    bottomRow("ABC", LAYER_LETTERS)
)

private fun buildEmoji(): Array<List<Key>> = arrayOf(
    emojiRow("😀", "😃", "😄", "😁", "😆", "😉", "😊", "😍", "🥰", "😘"),
    emojiRow("😋", "😎", "🤩", "🥳", "😭", "😂", "🤣", "🥹", "😡", "🤔"),
    emojiRow("🐶", "🐱", "🐭", "🐹", "🐰", "🦊", "🐻", "🐼", "🐨", "🐯"),
    emojiRow("👍", "👎", "👏", "🙏", "❤️", "💔", "🔥", "✨", "🎉", "💯"),
    listOf(
        Key(T_LAYER, "ABC", "ABC", 1f, LAYER_LETTERS),
        Key(T_GLOBE, "", "", 1f),
        Key(T_SPACE, "space", "space", 5f),
        Key(T_DEL, "", "", 1.2f),
        Key(T_ENTER, "return", "return", 1.8f)
    )
)

/**
 * iOS-style na keyboard, direct Canvas rendering (walang allocation sa onDraw),
 * multi-touch, popup bubble na may fade, haptics, shift / caps lock.
 */
class KeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    interface Listener {
        fun onText(text: String)
        fun onBackspace()
        fun onSwitchKeyboard()
        fun onEnter()
    }

    var listener: Listener? = null
    var hapticsEnabled = true
    var previewEnabled = true

    private val d = resources.displayMetrics.density

    // layouts (rows) para sa geometry, flat arrays para sa draw / hit-test
    private val layouts: Array<Array<List<Key>>> =
        arrayOf(buildLetters(), buildNumbers(), buildSymbols(), buildEmoji())
    private val flat: Array<Array<Key>> = Array(4) { i ->
        layouts[i].flatMap { it }.filter { it.type != T_SPACER }.toTypedArray()
    }

    private val maxRows = layouts.maxOf { it.size }
    private val maxHeight = heightForRows(maxRows)

    private fun heightForRows(rows: Int): Float =
        (TOP_STRIP + rows * ROW_H + (rows - 1) * V_GAP + BOTTOM_PAD) * d

    // state
    private var layer = LAYER_LETTERS
    private var shiftState = 0          // 0 off, 1 shift, 2 caps lock
    private var lastShiftTap = 0L

    private val active = SparseArray<Key>(4)
    private var delPointer = -1
    private var delCount = 0
    private var longPressPointer = -1
    private var longPressKey: Key? = null
    private var accentPointer = -1
    private var accentKey: Key? = null
    private var accentVariants: List<String> = emptyList()
    private var accentSelectedIndex = 0
    private val ui = Handler(Looper.getMainLooper())
    private val accentHold = object : Runnable {
        override fun run() {
            val key = longPressKey ?: return
            val variants = ACCENT_VARIANTS[key.lower] ?: return
            if (active.get(longPressPointer) !== key) return
            accentPointer = longPressPointer
            accentKey = key
            accentVariants = variants
            accentSelectedIndex = accentIndexAt(key, key.centerX())
            invalidate()
        }
    }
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

    // paints (isang beses lang ginawa)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glassPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glassEdgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 0.8f * d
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
    private val accentRect = RectF()
    private val keyShaderMatrix = Matrix()
    private val fm = Paint.FontMetrics()

    // icons (naka-scale na sa pixels, naka-center sa 0,0)
    private val shiftIcon = Path()
    private val delIcon = Path()
    private val delX = Path()

    // theme
    private var bgColor = 0
    private var specialColor = 0
    private var labelColor = 0
    private var shadowColor = 0
    private var popupColor = 0
    private var glassEdgeColor = 0
    private var pressGlassColor = 0
    private var normalGlassShader: LinearGradient? = null
    private var specialGlassShader: LinearGradient? = null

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

    // ---------------------------------------------------------------- public API

    fun refreshTheme() {
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        if (night) {
            bgColor = 0xFF1C1C1E.toInt()
            specialColor = 0xFF303034.toInt()
            labelColor = Color.WHITE
            shadowColor = 0xFF000000.toInt()
            popupColor = 0xFF45454A.toInt()
            glassEdgeColor = 0x8FFFFFFF.toInt()
            pressGlassColor = Color.WHITE
            backgroundPaint.shader = LinearGradient(
                0f, 0f, 0f, maxHeight,
                0xFF29292D.toInt(), 0xFF17171A.toInt(), Shader.TileMode.CLAMP
            )
            normalGlassShader = LinearGradient(
                0f, 0f, 0f, ROW_H * d,
                0x5DFFFFFF, 0x26FFFFFF, Shader.TileMode.CLAMP
            )
            specialGlassShader = LinearGradient(
                0f, 0f, 0f, ROW_H * d,
                0x48FFFFFF, 0x21FFFFFF, Shader.TileMode.CLAMP
            )
        } else {
            bgColor = 0xFFD5D5DA.toInt()
            specialColor = 0xFFC7C7CC.toInt()
            labelColor = 0xFF1C1C1E.toInt()
            shadowColor = 0xFF7F7F85.toInt()
            popupColor = 0xFFF2F2F7.toInt()
            glassEdgeColor = 0xBFFFFFFF.toInt()
            pressGlassColor = Color.WHITE
            backgroundPaint.shader = LinearGradient(
                0f, 0f, 0f, maxHeight,
                0xFFE4E4E8.toInt(), 0xFFC8C8CE.toInt(), Shader.TileMode.CLAMP
            )
            normalGlassShader = LinearGradient(
                0f, 0f, 0f, ROW_H * d,
                0xF7FFFFFF.toInt(), 0xDDD9D9E0.toInt(), Shader.TileMode.CLAMP
            )
            specialGlassShader = LinearGradient(
                0f, 0f, 0f, ROW_H * d,
                0xEAF7F7FA.toInt(), 0xC8C8CDD6.toInt(), Shader.TileMode.CLAMP
            )
        }
        backgroundPaint.color = bgColor
        invalidate()
    }

    fun keyboardBackgroundColor(): Int = bgColor

    fun loadPrefs() {
        val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        hapticsEnabled = p.getBoolean(PREF_HAPTICS, true)
        previewEnabled = p.getBoolean(PREF_PREVIEW, true)
    }

    fun resetState(startOnNumbers: Boolean) {
        cancelAll()
        layer = if (startOnNumbers) LAYER_NUMBERS else LAYER_LETTERS
        shiftState = 0
        requestLayout()
        invalidate()
    }

    fun cancelAll() {
        stopRepeat()
        cancelAccentHold()
        clearAccentPopup()
        for (i in 0 until active.size()) setKeyPressed(active.valueAt(i), 0)
        active.clear()
        fadeKey = null
        invalidate()
    }

    // ---------------------------------------------------------------- layout

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        setMeasuredDimension(
            MeasureSpec.getSize(widthSpec),
            heightForRows(layouts[layer].size).toInt()
        )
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
                        k.hb = if (ri == layout.lastIndex) heightForRows(layout.size) else rb + vGap / 2f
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
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), backgroundPaint)
        rect2.set(3f * d, 3f * d, width - 3f * d, height - 3f * d)
        fillPaint.color = colorA(Color.WHITE, if (bgColor == 0xFF1C1C1E.toInt()) 0.045f else 0.14f)
        c.drawRoundRect(rect2, 22f * d, 22f * d, fillPaint)
        glassEdgePaint.color = colorA(
            Color.WHITE,
            if (bgColor == 0xFF1C1C1E.toInt()) 0.11f else 0.34f
        )
        c.drawRoundRect(rect2, 22f * d, 22f * d, glassEdgePaint)

        val keys = flat[layer]
        for (i in keys.indices) drawKey(c, keys[i])

        if (previewEnabled) {
            for (i in 0 until active.size()) {
                val k = active.valueAt(i)
                if (k.type == T_CHAR && active.keyAt(i) != accentPointer) drawBubble(c, k, 1f)
            }
            val fk = fadeKey
            if (fk != null) {
                val a = 1f - (SystemClock.uptimeMillis() - fadeStart) / FADE_MS
                if (a > 0f) {
                    drawBubble(c, fk, a)
                    postInvalidateOnAnimation()
                } else {
                    fadeKey = null
                }
            }
        }
        drawAccentPopup(c)
    }

    private fun colorA(color: Int, a: Float): Int =
        (color and 0x00FFFFFF) or ((Color.alpha(color) * a).toInt() shl 24)

    private fun pressProgress(k: Key, now: Long): Float {
        if (k.pressStartedAt == 0L) return 0f
        val t = ((now - k.pressStartedAt) / PRESS_ANIM_MS).coerceIn(0f, 1f)
        if (t < 1f) postInvalidateOnAnimation()
        val remaining = 1f - t
        val eased = 1f - remaining * remaining * remaining
        return k.pressFrom + (k.pressTo - k.pressFrom) * eased
    }

    private fun label(c: Canvas, s: String, cx: Float, cy: Float, size: Float, color: Int) {
        textPaint.textSize = size
        textPaint.color = color
        textPaint.getFontMetrics(fm)
        c.drawText(s, cx, cy - (fm.ascent + fm.descent) / 2f, textPaint)
    }

    private fun drawKey(c: Canvas, k: Key) {
        val special = k.type != T_CHAR && k.type != T_SPACE
        val shiftOn = k.type == T_SHIFT && shiftState > 0
        val press = pressProgress(k, SystemClock.uptimeMillis())
        val ink = if (shiftOn) Color.BLACK else labelColor

        val cx = (k.l + k.r) / 2f
        val cy = (k.t + k.b) / 2f
        c.save()
        c.translate(0f, 1.5f * d * press)
        val scale = 1f - 0.055f * press
        c.scale(scale, scale, cx, cy)

        val radius = KEY_RADIUS * d
        rect.set(k.l, k.t, k.r, k.b)

        rect.offset(0f, 2f * d)
        fillPaint.color = colorA(shadowColor, if (shadowColor == 0xFF000000.toInt()) 0.34f else 0.28f)
        c.drawRoundRect(rect, radius, radius, fillPaint)
        rect.offset(0f, -2f * d)

        keyShaderMatrix.setTranslate(0f, k.t)
        val shader = if (special) specialGlassShader else normalGlassShader
        shader?.setLocalMatrix(keyShaderMatrix)
        glassPaint.shader = shader
        c.drawRoundRect(rect, radius, radius, glassPaint)
        glassPaint.shader = null

        if (press > 0f) {
            fillPaint.color = colorA(pressGlassColor, 0.44f * press)
            c.drawRoundRect(rect, radius, radius, fillPaint)
        }

        glassEdgePaint.color = if (press > 0.05f) Color.WHITE else glassEdgeColor
        c.drawRoundRect(rect, radius, radius, glassEdgePaint)
        rect2.set(rect.left + 5f * d, rect.top + 1.5f * d, rect.right - 5f * d, rect.top + 2.3f * d)
        fillPaint.color = colorA(Color.WHITE, if (bgColor == 0xFF1C1C1E.toInt()) 0.30f else 0.72f)
        c.drawRoundRect(rect2, 1f * d, 1f * d, fillPaint)

        when (k.type) {
            T_CHAR -> label(c, if (shiftState > 0) k.upper else k.lower, cx, cy, 25f * d, labelColor)
            T_SPACE -> label(c, "space", cx, cy, 16f * d, labelColor)
            T_LAYER -> label(c, k.lower, cx, cy, 16f * d, labelColor)
            T_EMOJI -> label(c, k.lower, cx, cy, 21f * d, labelColor)
            T_ENTER -> label(c, k.lower, cx, cy, 15f * d, labelColor)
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
        c.restore()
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
        val r1 = 10f * d
        val r2 = KEY_RADIUS * d
        val neckTop = bb - 14f * d
        val shadowDy = 1.5f * d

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

        label(
            c,
            if (shiftState > 0) k.upper else k.lower,
            (bl + br) / 2f,
            bt + (k.t - bt) / 2f,
            32f * d,
            colorA(labelColor, a)
        )
    }

    private fun drawAccentPopup(c: Canvas) {
        val key = accentKey ?: return
        if (accentVariants.isEmpty()) return
        val itemWidth = ACCENT_ITEM_WIDTH * d
        val bounds = accentRectFor(key)
        fillPaint.color = popupColor
        c.drawRoundRect(bounds, 8f * d, 8f * d, fillPaint)
        for (i in accentVariants.indices) {
            val left = bounds.left + i * itemWidth
            if (i == accentSelectedIndex) {
                rect2.set(left + 1f * d, bounds.top + 1f * d, left + itemWidth - 1f * d, bounds.bottom - 1f * d)
                fillPaint.color = specialColor
                c.drawRoundRect(rect2, 6f * d, 6f * d, fillPaint)
            }
            val letter = accentVariants[i]
            label(
                c,
                if (shiftState > 0) letter.uppercase() else letter,
                left + itemWidth / 2f,
                (bounds.top + bounds.bottom) / 2f,
                21f * d,
                labelColor
            )
        }
    }

    private fun accentRectFor(key: Key): RectF {
        val itemWidth = ACCENT_ITEM_WIDTH * d
        val popupWidth = itemWidth * accentVariants.size
        val minLeft = 2f * d
        val maxLeft = maxOf(minLeft, width - popupWidth - 2f * d)
        val left = (key.centerX() - popupWidth / 2f).coerceIn(minLeft, maxLeft)
        val top = maxOf(2f * d, key.t - (ACCENT_POPUP_HEIGHT + 10f) * d)
        accentRect.set(left, top, left + popupWidth, top + ACCENT_POPUP_HEIGHT * d)
        return accentRect
    }

    private fun accentIndexAt(key: Key, x: Float): Int {
        val bounds = accentRectFor(key)
        return ((x - bounds.left) / (ACCENT_ITEM_WIDTH * d)).toInt()
            .coerceIn(0, accentVariants.lastIndex)
    }

    // ---------------------------------------------------------------- touch

    override fun onTouchEvent(e: MotionEvent): Boolean {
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

    private fun onDown(id: Int, x: Float, y: Float) {
        val k = findKey(x, y) ?: return
        active.put(id, k)
        setKeyPressed(k, k.pressed + 1)
        if (k.type == T_CHAR) {
            longPressPointer = id
            longPressKey = k
            ui.postDelayed(accentHold, ACCENT_HOLD_DELAY)
        }
        if (fadeKey === k) fadeKey = null
        haptic()
        if (k.type == T_DEL) {
            delPointer = id
            delCount = 0
            listener?.onBackspace()
            ui.postDelayed(delRepeat, DEL_FIRST_DELAY)
        }
        invalidate()
    }

    private fun onMove(id: Int, x: Float, y: Float) {
        val old = active.get(id) ?: return
        if (id == accentPointer) {
            val key = accentKey ?: return
            accentSelectedIndex = accentIndexAt(key, x)
            invalidate()
            return
        }
        if (old.type == T_DEL) return
        val k = findKey(x, y)
        if (id == longPressPointer && k !== old) cancelAccentHold()
        if (k == null) return
        if (k !== old) {
            setKeyPressed(old, old.pressed - 1)
            if (old.type == T_CHAR) startFade(old)
            setKeyPressed(k, k.pressed + 1)
            active.put(id, k)
            if (fadeKey === k) fadeKey = null
            invalidate()
        }
    }

    private fun onUp(id: Int, x: Float, y: Float, cancel: Boolean) {
        val old = active.get(id) ?: return
        active.remove(id)
        setKeyPressed(old, old.pressed - 1)

        if (id == accentPointer) {
            val variant = accentVariants[accentSelectedIndex]
            cancelAccentHold()
            clearAccentPopup()
            commitAccent(variant)
            invalidate()
            return
        }
        if (id == longPressPointer) cancelAccentHold()
        if (old.type == T_DEL) {
            if (id == delPointer) stopRepeat()
            invalidate()
            return
        }
        if (old.type == T_CHAR) startFade(old)
        if (!cancel) commit(findKey(x, y) ?: old)
        invalidate()
    }

    private fun setKeyPressed(key: Key, count: Int) {
        val now = SystemClock.uptimeMillis()
        val progress = pressProgress(key, now)
        val wasPressed = key.pressed > 0
        key.pressed = maxOf(0, count)
        val isPressed = key.pressed > 0
        if (wasPressed != isPressed) {
            key.pressFrom = progress
            key.pressTo = if (isPressed) 1f else 0f
            key.pressStartedAt = now
        }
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

    private fun cancelAccentHold() {
        ui.removeCallbacks(accentHold)
        longPressPointer = -1
        longPressKey = null
    }

    private fun clearAccentPopup() {
        accentPointer = -1
        accentKey = null
        accentVariants = emptyList()
        accentSelectedIndex = 0
    }

    private fun commitAccent(variant: String) {
        val text = if (shiftState > 0) variant.uppercase() else variant
        if (shiftState == 1) {
            shiftState = 0
        }
        listener?.onText(text)
    }

    private fun commit(k: Key) {
        when (k.type) {
            T_CHAR -> {
                val s = if (shiftState > 0) k.upper else k.lower
                if (shiftState == 1) {
                    shiftState = 0
                }
                listener?.onText(s)
            }
            // tapat lang: space = isang space, wala nang kusang dagdag
            T_SPACE -> listener?.onText(" ")
            T_GLOBE -> listener?.onSwitchKeyboard()
            T_EMOJI -> {
                changeLayer(k.target)
            }
            T_SHIFT -> toggleShift()
            T_LAYER -> {
                changeLayer(k.target)
            }
            T_ENTER -> listener?.onEnter()
        }
    }

    private fun changeLayer(target: Int) {
        cancelAll()
        layer = target
        requestLayout()
        invalidate()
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
        cancelAccentHold()
        super.onDetachedFromWindow()
    }

    private fun Key.centerX(): Float = (l + r) / 2f
}
