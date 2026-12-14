package com.marco90.mltavolo

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.TextView

/** Tema e livello delle animazioni in uso. */
object Ui {
    var motion = Motion.NORMAL
    var pal = Palette.DARK
}

fun Context.dp(v: Float) = v * resources.displayMetrics.density

val SERIF_TITLE: Typeface by lazy { Typeface.create("serif", Typeface.BOLD_ITALIC) }
val SERIF_ITALIC: Typeface by lazy { Typeface.create("serif", Typeface.ITALIC) }
val MEDIUM_BOLD: Typeface by lazy { Typeface.create("sans-serif-medium", Typeface.BOLD) }

fun Context.label(s: String, sp: Float, color: Int = Ui.pal.text, bold: Boolean = false) = TextView(this).apply {
    text = s; setTextColor(color); gravity = Gravity.CENTER
    setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
    if (bold) typeface = MEDIUM_BOLD
}

/** Vista toccabile che si schiaccia un po' quando la si preme. */
open class TapView(context: Context) : View(context) {
    init { isClickable = true; isFocusable = true }

    override fun drawableStateChanged() {
        super.drawableStateChanged()
        val k = if (isPressed) 0.95f else 1f
        if (Ui.motion.on) animate().scaleX(k).scaleY(k).setDuration(Ui.motion.time(90)).start()
        invalidate()
    }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.className = "android.widget.Button"
    }
}

/** Disegna il riquadro verde col bordo dorato dei pulsanti. */
class GoldBox {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val r = RectF()
    private var shaded = 0f
    private var shadedFor: Palette? = null

    fun draw(cv: Canvas, w: Float, h: Float, radius: Float, pressed: Boolean, strong: Boolean = false) {
        val pal = Ui.pal
        if (shaded != h || shadedFor !== pal) {
            shaded = h; shadedFor = pal
            fill.shader = LinearGradient(0f, 0f, 0f, h, pal.buttonTop, pal.buttonBottom, Shader.TileMode.CLAMP)
        }
        val s = h * 0.035f + 1.5f
        r.set(s, s, w - s, h - s * 2)
        fill.alpha = 255
        cv.drawRoundRect(r.left, r.top + s, r.right, r.bottom + s, radius, radius, shadow)
        cv.drawRoundRect(r, radius, radius, fill)
        if (pressed) cv.drawRoundRect(r, radius, radius, glow)
        rim.strokeWidth = if (strong) s * 1.6f else s * 0.9f
        rim.color = if (pressed || strong) Palette.GOLD else Palette.GOLD_DEEP
        cv.drawRoundRect(r, radius, radius, rim)
    }

    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x55000000 }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33F3CF7A }
}

/** Pulsante a capsula: icona, scritta e freccia. */
class PillButton(
    context: Context,
    private val icon: Icon?,
    private val title: String,
    private val chevron: Boolean = true,
    private val primary: Boolean = false,
    /** Voce di elenco: icona e scritta allineate a sinistra. */
    private val row: Boolean = false
) : TapView(context) {
    private val box = GoldBox()
    private val icons = Icons()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = MEDIUM_BOLD }

    init { contentDescription = title }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        box.draw(cv, w, h, h * 0.45f, isPressed, primary)
        val cy = h * 0.47f
        if (icon != null) icons.draw(cv, icon, h * 0.75f, cy, h * 0.48f, Palette.GOLD)
        if (chevron) icons.draw(cv, Icon.NEXT, w - h * 0.6f, cy, h * 0.42f, Palette.GOLD)
        p.color = Palette.CREAM
        p.textSize = h * if (row) 0.38f else 0.4f
        p.textAlign = if (row) Paint.Align.LEFT else Paint.Align.CENTER
        val room = if (row) w - h * 2.5f else w - (if (icon != null) h * 2.1f else h * 0.6f)
        val wide = p.measureText(title)
        if (wide > room) p.textSize *= room / wide
        cv.drawText(title, if (row) h * 1.45f else w / 2, cy + p.textSize * 0.35f, p)
    }
}

/** Pulsante tondo con un'icona. */
class RoundButton(context: Context, private val icon: Icon, description: String) : TapView(context) {
    private val box = GoldBox()
    private val icons = Icons()
    init { contentDescription = description }
    override fun onDraw(cv: Canvas) {
        val s = minOf(width, height).toFloat()
        box.draw(cv, s, s, s / 2, isPressed)
        icons.draw(cv, icon, s / 2, s * 0.47f, s * 0.48f, Palette.GOLD)
    }
}

/** Scelta fra poche voci: l'evidenziatore dorato scivola sulla voce toccata. */
class Segmented(
    context: Context,
    private val options: List<String>,
    index: Int,
    private val onPick: (Int) -> Unit
) : View(context) {
    var index = index
        private set
    private var shown = index.toFloat()
    private var slide: ValueAnimator? = null
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = MEDIUM_BOLD; textAlign = Paint.Align.CENTER }
    private val r = RectF()

    init { isClickable = true; isFocusable = true; describe() }

    private fun describe() { contentDescription = "${options[index]} selezionato. Scelte: ${options.joinToString()}" }

    fun pick(i: Int) {
        if (i == index) return
        index = i
        describe()
        slide?.cancel()
        if (Ui.motion.on && isAttachedToWindow) {
            slide = ValueAnimator.ofFloat(shown, i.toFloat()).apply {
                duration = Ui.motion.time(220)
                interpolator = DecelerateInterpolator()
                addUpdateListener { shown = it.animatedValue as Float; invalidate() }
                start()
            }
        } else { shown = i.toFloat(); invalidate() }
        onPick(i)
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: android.view.MotionEvent): Boolean {
        if (e.action == android.view.MotionEvent.ACTION_UP) pick((e.x / width * options.size).toInt().coerceIn(0, options.size - 1))
        return true
    }

    override fun performClick(): Boolean { pick((index + 1) % options.size); return true }

    override fun onDraw(cv: Canvas) {
        val h = height.toFloat()
        val cell = width.toFloat() / options.size
        r.set(0f, 0f, width.toFloat(), h)
        p.style = Paint.Style.FILL
        p.color = 0xCC06200F.toInt()
        cv.drawRoundRect(r, h / 2, h / 2, p)
        r.set(shown * cell + 3, 3f, (shown + 1) * cell - 3, h - 3)
        p.color = Palette.GOLD
        cv.drawRoundRect(r, h / 2, h / 2, p)
        for ((i, s) in options.withIndex()) {
            p.color = if (kotlin.math.abs(shown - i) < 0.5f) Palette.INK else Palette.CREAM
            p.textSize = h * 0.34f
            val wide = p.measureText(s)
            if (wide > cell * 0.92f) p.textSize *= cell * 0.92f / wide
            cv.drawText(s, (i + 0.5f) * cell, h / 2 + p.textSize * 0.35f, p)
        }
    }
}

/** Una carta (o un dorso se [card] è null) da scegliere; quella scelta ha il bordo dorato. */
class CardThumb(
    context: Context,
    private val art: CardArt,
    private val card: Int?,
    private val title: String?
) : TapView(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()
    private var glow = 0f

    init { contentDescription = title ?: card?.let { cardName(it) } ?: "Dorso" }

    var chosen = false
        set(value) {
            if (field == value) return
            field = value
            isSelected = value
            glow = if (value) 1f else 0f
            if (value && Ui.motion.on && isAttachedToWindow) {
                ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = Ui.motion.time(320)
                    interpolator = OvershootInterpolator(3f)
                    addUpdateListener { glow = it.animatedValue as Float; invalidate() }
                    start()
                }
            }
            invalidate()
        }

    override fun onDraw(cv: Canvas) {
        val pad = width * 0.08f
        val foot = if (title != null) context.dp(18f) else 0f
        var w = minOf(width - 2 * pad, (height - foot - 2 * pad) / 1.65f)
        if (w <= 0) return
        w *= 0.94f + 0.06f * glow
        val cy = (height - foot) / 2f
        r.set((width - w) / 2, cy - w * 0.825f, (width + w) / 2, cy + w * 0.825f)
        if (chosen) {
            p.style = Paint.Style.STROKE
            for (i in 3 downTo 1) {
                p.strokeWidth = pad * 0.5f * i * glow
                p.color = if (i == 1) Palette.GOLD else 0x33F3CF7A
                cv.drawRoundRect(r, w * 0.1f, w * 0.1f, p)
            }
        }
        if (card == null) art.drawBack(cv, r) else art.draw(cv, card, r)
        if (title != null) {
            p.style = Paint.Style.FILL; p.typeface = MEDIUM_BOLD; p.textAlign = Paint.Align.CENTER
            p.color = if (chosen) Ui.pal.text else Ui.pal.soft
            p.textSize = context.dp(12f)
            val wide = p.measureText(title)
            if (wide > width) p.textSize *= width / wide
            cv.drawText(title, width / 2f, height - context.dp(4f), p)
        }
    }
}
