package com.marco90.mltavolo

import android.content.Context
import android.graphics.*
import android.view.View

/** Ventaglio di carte del mazzo scelto, in cima al menu. */
class FanView(context: Context, private val art: CardArt) : View(context) {
    override fun onDraw(cv: Canvas) {
        val h = height * 0.80f
        val w = h / 1.65f
        val cards = listOf(9, 10, SETTEBELLO, 20, 39)
        cards.forEachIndexed { i, c ->
            val k = i - 2
            cv.save()
            cv.rotate(k * 11f, width / 2f, height * 1.7f)
            art.draw(cv, c, RectF((width - w) / 2, height * 0.10f, (width + w) / 2, height * 0.10f + h))
            cv.restore()
        }
    }
}

/** Una carta (o un dorso) come miniatura; quella scelta ha il bordo dorato. */
class CardThumb(context: Context, private val art: CardArt, private val card: Int?, private val selectedNow: Boolean) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(cv: Canvas) {
        val pad = width * 0.07f
        val w = minOf(width - 2 * pad, (height - 2 * pad) / 1.65f)
        val r = RectF((width - w) / 2, (height - w * 1.65f) / 2, (width + w) / 2, (height + w * 1.65f) / 2)
        if (card == null) art.drawBack(cv, r) else art.draw(cv, card, r)
        if (selectedNow) {
            p.style = Paint.Style.STROKE; p.strokeWidth = pad * 0.7f; p.color = 0xFFFFD33D.toInt()
            val o = pad * 0.5f
            cv.drawRoundRect(r.left - o, r.top - o, r.right + o, r.bottom + o, w * 0.12f, w * 0.12f, p)
        }
    }
}

/** Uno o due semi, come icona di un gioco. */
class SuitIcon(context: Context, private val art: CardArt, private val suits: List<Int>) : View(context) {
    override fun onDraw(cv: Canvas) {
        val size = minOf(height * 0.95f, width / suits.size.toFloat())
        suits.forEachIndexed { i, s -> art.suit(cv, s, size / 2 + i * size * 0.9f, height / 2f, size * 0.9f) }
    }
}
