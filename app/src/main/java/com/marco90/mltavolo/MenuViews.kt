package com.marco90.mltavolo

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

/** Anima un valore da 0 a 1 quando la vista compare. */
private fun View.intro(ms: Int, bounce: Boolean, step: (Float) -> Unit) {
    if (!Ui.motion.on) { step(1f); return }
    ValueAnimator.ofFloat(0f, 1f).apply {
        duration = Ui.motion.time(ms)
        interpolator = if (bounce) OvershootInterpolator(1.4f) else DecelerateInterpolator()
        addUpdateListener { step(it.animatedValue as Float); invalidate() }
        start()
    }
}

/** Ventaglio di carte, titolo dorato e motto in cima al menu. */
class LogoView(context: Context, private val art: CardArt, private val animate: Boolean) : View(context) {
    private var open = if (animate && Ui.motion.on) 0f else 1f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val swoosh = Path()
    private val r = RectF()
    private var cards: FaceCache? = null

    init { contentDescription = "MLTavolo. I classici giochi di carte sempre con te!" }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (w > 0 && h > 0) cards = FaceCache(context, art.deck, art.back, (h * 0.23f).toInt().coerceAtLeast(8))
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (animate) intro(650, true) { open = it }
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val ch = h * 0.40f
        val cw = ch / 1.65f
        for ((i, card) in FAN.withIndex()) {
            cv.save()
            cv.rotate((i - 1) * 17f * open, w / 2, h * 0.78f)
            r.set(w / 2 - cw / 2, h * 0.03f, w / 2 + cw / 2, h * 0.03f + ch)
            cards?.draw(cv, card, r)
            cv.restore()
        }
        // titolo
        var size = h * 0.265f
        p.typeface = SERIF_TITLE; p.textAlign = Paint.Align.CENTER; p.textSize = size
        val wide = p.measureText("MLTavolo")
        if (wide > w * 0.94f) size *= w * 0.94f / wide
        p.textSize = size
        val y = h * 0.62f
        p.style = Paint.Style.FILL_AND_STROKE; p.strokeJoin = Paint.Join.ROUND
        p.strokeWidth = size * 0.13f; p.color = 0x88000000.toInt()
        cv.drawText("MLTavolo", w / 2, y + size * 0.07f, p)
        p.color = 0xFF08301B.toInt()
        cv.drawText("MLTavolo", w / 2, y, p)
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, y - size * 0.75f, 0f, y + size * 0.1f, 0xFFFFFCF0.toInt(), 0xFFF2D595.toInt(), Shader.TileMode.CLAMP)
        cv.drawText("MLTavolo", w / 2, y, p)
        p.shader = LinearGradient(w * 0.1f, 0f, w * 0.9f, 0f,
            intArrayOf(Palette.GOLD_DEEP, 0xFFFFE9AE.toInt(), Palette.GOLD_DEEP), null, Shader.TileMode.CLAMP)
        swoosh.reset()
        swoosh.moveTo(w * 0.12f, y + h * 0.115f)
        swoosh.quadTo(w * 0.42f, y + h * 0.015f, w * 0.90f, y + h * 0.035f)
        swoosh.quadTo(w * 0.46f, y + h * 0.065f, w * 0.12f, y + h * 0.115f)
        cv.drawPath(swoosh, p)
        p.shader = null
        // motto
        p.typeface = SERIF_ITALIC; p.color = Ui.pal.text; p.textSize = h * 0.07f
        cv.drawText("I classici giochi di carte", w / 2, h * 0.84f, p)
        cv.drawText("sempre con te!", w / 2, h * 0.925f, p)
        p.strokeWidth = h * 0.008f; p.color = Palette.GOLD_DEEP
        val half = p.apply { textSize = h * 0.07f }.measureText("I classici giochi di carte") / 2
        cv.drawLine(w * 0.04f, h * 0.875f, w / 2 - half - w * 0.02f, h * 0.875f, p)
        cv.drawLine(w / 2 + half + w * 0.02f, h * 0.875f, w * 0.96f, h * 0.875f, p)
    }

    companion object { private val FAN = intArrayOf(16, 39, 26) }
}

/** Titoletto fra due filetti dorati. */
class Heading(context: Context, private val title: String) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    init { contentDescription = title }
    override fun onDraw(cv: Canvas) {
        p.typeface = SERIF_TITLE; p.textAlign = Paint.Align.CENTER; p.color = Ui.pal.text; p.textSize = height * 0.62f
        cv.drawText(title, width / 2f, height * 0.72f, p)
        val half = p.measureText(title) / 2
        p.strokeWidth = height * 0.06f; p.color = Palette.GOLD_DEEP
        cv.drawLine(width * 0.01f, height / 2f, width / 2f - half - height * 0.5f, height / 2f, p)
        cv.drawLine(width / 2f + half + height * 0.5f, height / 2f, width * 0.99f, height / 2f, p)
    }
}

/** Riquadro "Mazzi" o "Dorsi" del menu. */
class BoxButton(context: Context, private val art: CardArt, private val backs: Boolean, private val title: String) : TapView(context) {
    private val box = GoldBox()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()
    private var cards: FaceCache? = null

    init { contentDescription = title }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (h > 0) cards = FaceCache(context, art.deck, art.back, (h * 0.36f).toInt().coerceAtLeast(8))
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        box.draw(cv, w, h, h * 0.16f, isPressed)
        val ch = h * 0.55f
        val cw = ch / 1.65f
        r.set(w / 2 - cw / 2, h * 0.09f, w / 2 + cw / 2, h * 0.09f + ch)
        if (backs) cards?.draw(cv, 40, r)
        else for ((i, card) in intArrayOf(38, 39, 16).withIndex()) {
            cv.save()
            cv.rotate((i - 1) * 16f, w / 2, h * 0.95f)
            cards?.draw(cv, card, r)
            cv.restore()
        }
        p.typeface = MEDIUM_BOLD; p.textAlign = Paint.Align.CENTER; p.color = Palette.CREAM; p.textSize = h * 0.155f
        cv.drawText(title, w / 2, h * 0.88f, p)
    }
}

/** Anteprima del mazzo: le carte si girano in tre dimensioni. */
class FlipPreview(context: Context, private val art: CardArt) : TapView(context) {
    private var turn = 1f
    private var faceUp = true
    private var spin: ValueAnimator? = null
    private var cards: FaceCache? = null
    private val camera = Camera()
    private val matrix3d = Matrix()
    private val r = RectF()

    init {
        contentDescription = "Anteprima del mazzo: tocca per girare le carte"
        setOnClickListener { flip() }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (w > 0 && h > 0) cards = FaceCache(context, art.deck, art.back, cardWidth(w, h).toInt().coerceAtLeast(8))
    }

    private fun cardWidth(w: Int, h: Int) = minOf(w * 0.36f, h * 0.45f / 1.65f)

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        flip(false)
    }

    private fun flip(change: Boolean = true) {
        if (change) faceUp = !faceUp
        spin?.cancel()
        if (!Ui.motion.on) { turn = 1f; invalidate(); return }
        spin = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = Ui.motion.time(800)
            addUpdateListener { turn = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onDraw(cv: Canvas) {
        val cw = cardWidth(width, height)
        val ch = cw * 1.65f
        for ((i, card) in SHOWN.withIndex()) {
            val x = width / 2f + (i % 2 - 0.5f) * cw * 1.2f
            val y = height / 2f + (i / 2 - 0.5f) * ch * 1.1f
            // ogni carta parte un attimo dopo la precedente
            val t = ((turn - i * 0.12f) / 0.64f).coerceIn(0f, 1f)
            val face = if (t < 0.5f) !faceUp else faceUp
            r.set(x - cw / 2, y - ch / 2, x + cw / 2, y + ch / 2)
            cv.save()
            if (t < 1f) {
                if (Ui.motion.rich) {
                    camera.save()
                    camera.rotateY(if (t < 0.5f) t * 180f else (t - 1f) * 180f)
                    camera.getMatrix(matrix3d)
                    camera.restore()
                    matrix3d.preTranslate(-x, -y)
                    matrix3d.postTranslate(x, y)
                    cv.concat(matrix3d)
                } else cv.scale(abs(cos(PI * t)).toFloat().coerceAtLeast(0.04f), 1f, x, y)
            }
            cards?.draw(cv, if (face) card else 40, r)
            cv.restore()
        }
    }

    companion object { private val SHOWN = intArrayOf(SETTEBELLO, 9, 10, 38) }
}

/** Anello con la percentuale di vittorie. */
class Ring(context: Context, private val percent: Int) : View(context) {
    private var shown = if (Ui.motion.on) 0f else 1f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()

    init { contentDescription = "$percent% di vittorie" }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        intro(700, false) { shown = it }
    }

    override fun onDraw(cv: Canvas) {
        val s = minOf(width, height).toFloat()
        val thick = s * 0.09f
        r.set(width / 2f - s / 2 + thick, height / 2f - s / 2 + thick, width / 2f + s / 2 - thick, height / 2f + s / 2 - thick)
        p.style = Paint.Style.STROKE; p.strokeWidth = thick; p.strokeCap = Paint.Cap.ROUND
        p.color = if (Ui.pal.dark) 0x33FFFFFF else 0x2217402A
        cv.drawArc(r, 0f, 360f, false, p)
        p.color = 0xFF3FD062.toInt()
        cv.drawArc(r, -90f, 360f * percent / 100f * shown, false, p)
        p.style = Paint.Style.FILL; p.textAlign = Paint.Align.CENTER; p.typeface = MEDIUM_BOLD; p.color = Ui.pal.text
        p.textSize = s * 0.23f
        cv.drawText("${(percent * shown).toInt()}%", width / 2f, height / 2f + s * 0.04f, p)
        p.textSize = s * 0.095f
        cv.drawText("Vittorie", width / 2f, height / 2f + s * 0.18f, p)
    }
}

/** Riga con icona, nome e numero. */
class StatLine(context: Context, private val icon: Icon, private val tint: Int, private val title: String, private val value: Int) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val icons = Icons()
    init { contentDescription = "$title: $value" }
    override fun onDraw(cv: Canvas) {
        val h = height.toFloat()
        icons.draw(cv, icon, h * 0.5f, h * 0.5f, h * 0.62f, tint)
        p.typeface = MEDIUM_BOLD; p.color = Ui.pal.text; p.textSize = h * 0.4f; p.textAlign = Paint.Align.LEFT
        cv.drawText(title, h * 1.1f, h * 0.64f, p)
        p.textAlign = Paint.Align.RIGHT; p.textSize = h * 0.5f
        cv.drawText(value.toString(), width - h * 0.1f, h * 0.67f, p)
        p.color = 0x33B98A2E
        cv.drawRect(0f, h - 2f, width.toFloat(), h, p)
    }
}
