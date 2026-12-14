package com.marco90.mltavolo

import android.content.Context
import android.graphics.*

val DECKS = listOf("Napoletane", "Piacentine", "Siciliane", "Trevigiane")
val BACKS = listOf("Rosso", "Blu", "Verde", "Nero", "Rombi")

/**
 * Carte disegnate dall'app. Se in assets/mazzi/<mazzo>/<seme>_<valore>.png c'è
 * un'immagine (es. mazzi/napoletane/denari_1.png) viene usata quella.
 */
class CardArt(private val context: Context) {
    var deck = 0
    var back = 0
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cache = HashMap<String, Bitmap?>()

    private fun image(c: Int): Bitmap? {
        val name = "mazzi/${DECKS[deck].lowercase()}/${SUITS[suitOf(c)]}_${valueOf(c)}.png"
        if (name !in cache) { // si ricorda anche che un'immagine non c'è
            cache[name] = try { context.assets.open(name).use { BitmapFactory.decodeStream(it) } } catch (e: java.io.IOException) { null }
        }
        return cache[name]
    }

    private fun paper() = intArrayOf(0xFFFFFDF6.toInt(), 0xFFF7EBD2.toInt(), 0xFFFFF4C9.toInt(), 0xFFF4F4EE.toInt())[deck]
    private fun frame() = intArrayOf(0xFF1F5FA8.toInt(), 0xFF7A4B22.toInt(), 0xFFC0392B.toInt(), 0xFF333333.toInt())[deck]

    private fun fill(color: Int) = p.apply { style = Paint.Style.FILL; this.color = color }
    private fun line(color: Int, w: Float) = p.apply { style = Paint.Style.STROKE; this.color = color; strokeWidth = w; strokeCap = Paint.Cap.ROUND }

    private fun base(cv: Canvas, r: RectF, color: Int) {
        val rad = r.width() * 0.09f
        cv.drawRoundRect(r.left + 2, r.top + 4, r.right + 3, r.bottom + 5, rad, rad, fill(0x55000000))
        cv.drawRoundRect(r, rad, rad, fill(color))
    }

    fun drawBack(cv: Canvas, r: RectF) {
        base(cv, r, 0xFFF7F2E4.toInt())
        val w = r.width()
        val m = w * 0.065f
        val inner = RectF(r.left + m, r.top + m, r.right - m, r.bottom - m)
        if (back == 4) { diamonds(cv, inner, w); return }
        val color = intArrayOf(0xFFA51D24.toInt(), 0xFF1B4C9A.toInt(), 0xFF17673A.toInt(), 0xFF17171C.toInt())[back]
        val ink = if (back == 3) 0xFFE3BC62.toInt() else 0xFFF4EEDD.toInt()
        cv.drawRoundRect(inner, m, m, fill(color))
        val g = w * 0.045f
        cv.drawRoundRect(inner.left + g, inner.top + g, inner.right - g, inner.bottom - g, g, g, line(ink, w * 0.016f))
        val cx = r.centerX()
        val cy = r.centerY()
        // fiore centrale
        for (i in 0 until 8) {
            cv.save()
            cv.rotate(i * 45f, cx, cy)
            val long = if (i % 2 == 0) w * 0.32f else w * 0.22f
            if (back == 2 && i % 2 == 0) { // quadrifoglio
                cv.drawCircle(cx - w * 0.055f, cy - w * 0.17f, w * 0.07f, fill(ink))
                cv.drawCircle(cx + w * 0.055f, cy - w * 0.17f, w * 0.07f, fill(ink))
                cv.drawLine(cx, cy, cx, cy - w * 0.16f, line(ink, w * 0.05f))
            } else cv.drawOval(cx - w * 0.045f, cy - long, cx + w * 0.045f, cy - w * 0.07f, line(ink, w * 0.018f))
            cv.drawCircle(cx, cy - long - w * 0.045f, w * 0.018f, fill(ink))
            cv.restore()
        }
        cv.drawCircle(cx, cy, w * 0.055f, fill(ink))
        cv.drawCircle(cx, cy, w * 0.026f, fill(color))
        // fregi in alto, in basso e agli angoli
        for (turn in 0..1) {
            cv.save()
            if (turn == 1) cv.rotate(180f, cx, cy)
            val top = inner.top + w * 0.14f
            for (side in intArrayOf(-1, 1)) {
                line(ink, w * 0.018f)
                cv.drawArc(cx + side * w * 0.14f - w * 0.14f, top, cx + side * w * 0.14f + w * 0.14f, top + w * 0.24f, 200f, 140f, false, p)
                cv.drawCircle(cx + side * w * 0.27f, inner.top + w * 0.13f, w * 0.055f, line(ink, w * 0.016f))
                cv.drawCircle(cx + side * w * 0.27f, inner.top + w * 0.13f, w * 0.018f, fill(ink))
                for (k in 0..2) cv.drawCircle(cx + side * w * 0.33f, top + w * (0.14f + k * 0.085f), w * 0.016f, fill(ink))
            }
            cv.drawOval(cx - w * 0.035f, inner.top + w * 0.09f, cx + w * 0.035f, top + w * 0.11f, fill(ink))
            cv.restore()
        }
    }

    private fun diamonds(cv: Canvas, inner: RectF, w: Float) {
        cv.save()
        cv.clipRect(inner)
        cv.drawRect(inner, fill(0xFFF7F2E4.toInt()))
        val dx = w * 0.16f
        val dy = w * 0.22f
        val path = Path()
        var row = 0
        var y = inner.top
        fill(0xFFB3202A.toInt())
        while (y < inner.bottom + dy) {
            var x = inner.left + if (row % 2 == 0) 0f else dx / 2
            while (x < inner.right + dx) {
                path.reset()
                path.moveTo(x, y - dy * 0.46f); path.lineTo(x + dx * 0.46f, y); path.lineTo(x, y + dy * 0.46f); path.lineTo(x - dx * 0.46f, y); path.close()
                cv.drawPath(path, p)
                x += dx
            }
            y += dy / 2
            row++
        }
        cv.restore()
        cv.drawRect(inner, line(0xFFB3202A.toInt(), w * 0.02f))
    }

    fun draw(cv: Canvas, c: Int, r: RectF) {
        val img = image(c)
        base(cv, r, if (img != null) 0xFFFFFFFF.toInt() else paper())
        if (img != null) { // intera dentro la carta, senza deformarla
            val k = minOf(r.width() / img.width, r.height() / img.height) * 0.97f
            val dw = img.width * k / 2
            val dh = img.height * k / 2
            p.isFilterBitmap = true
            cv.drawBitmap(img, null, RectF(r.centerX() - dw, r.centerY() - dh, r.centerX() + dw, r.centerY() + dh), p)
            return
        }
        val w = r.width()
        val m = w * 0.06f
        cv.drawRoundRect(RectF(r.left + m, r.top + m, r.right - m, r.bottom - m), m, m, line(frame(), w * 0.018f))
        val v = valueOf(c)
        val s = suitOf(c)
        // numero in alto a sinistra e, capovolto, in basso a destra
        for (turn in 0..1) {
            cv.save()
            if (turn == 1) cv.rotate(180f, r.centerX(), r.centerY())
            fill(0xFF222222.toInt()).apply { textSize = w * 0.17f; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
            val x = r.left + w * 0.17f
            val y = r.top + w * 0.23f
            cv.drawRect(x - w * 0.11f, r.top + m * 1.3f, x + w * 0.11f, y + w * 0.04f, Paint().apply { color = paper() })
            cv.drawText(v.toString(), x, y, p)
            cv.restore()
        }
        val treviso = deck == 3
        when {
            v >= 8 && treviso -> doubleFigure(cv, s, v, r)
            v >= 8 -> figure(cv, s, v, r)
            treviso && v > 1 && s >= 2 -> woven(cv, s, v, r)
            else -> pips(cv, s, v, r)
        }
    }

    /** Figure speculari, come nelle carte trevisane. */
    private fun doubleFigure(cv: Canvas, s: Int, v: Int, r: RectF) {
        for (half in 0..1) {
            cv.save()
            if (half == 1) cv.rotate(180f, r.centerX(), r.centerY())
            cv.clipRect(r.left, r.top, r.right, r.centerY())
            cv.translate(0f, r.top + r.height() * 0.035f)
            cv.scale(0.82f, 0.56f, r.centerX(), 0f)
            cv.translate(0f, -r.top)
            figure(cv, s, v, r)
            cv.restore()
        }
        cv.drawLine(r.left + r.width() * 0.08f, r.centerY(), r.right - r.width() * 0.08f, r.centerY(), line(0xFF222222.toInt(), r.width() * 0.015f))
    }

    /** Spade curve intrecciate e bastoni lunghi incrociati. */
    private fun woven(cv: Canvas, s: Int, v: Int, r: RectF) {
        val w = r.width()
        val h = r.height()
        val top = r.top + h * 0.19f
        val bottom = r.top + h * 0.81f
        val pairs = v / 2
        val shapes = mutableListOf<Path>()
        for (i in 0 until pairs) {
            val off = (i - (pairs - 1) / 2f) * w * 0.12f
            for (side in floatArrayOf(-1f, 1f)) shapes.add(Path().apply {
                if (s == 2) {
                    moveTo(r.centerX() + side * w * 0.06f, top + i * h * 0.02f)
                    quadTo(r.centerX() + side * (w * 0.46f - i * w * 0.11f), r.centerY(), r.centerX() + side * w * 0.06f, bottom - i * h * 0.02f)
                } else {
                    moveTo(r.centerX() + off + side * w * 0.2f, top)
                    lineTo(r.centerX() + off - side * w * 0.2f, bottom)
                }
            })
        }
        if (v % 2 == 1) shapes.add(Path().apply { moveTo(r.centerX(), top - h * 0.03f); lineTo(r.centerX(), bottom + h * 0.03f) })
        val color = if (s == 2) 0xFF5B8FC4.toInt() else 0xFFB03A2E.toInt()
        val thick = if (s == 2) w * 0.05f else w * 0.075f
        val ends = PathMeasure()
        val point = FloatArray(2)
        for (shape in shapes) {
            cv.drawPath(shape, line(0xFF222222.toInt(), thick + w * 0.02f))
            cv.drawPath(shape, line(color, thick))
            ends.setPath(shape, false)
            for (d in floatArrayOf(0.08f, 0.92f)) {
                if (s == 2 && d < 0.5f) continue
                ends.getPosTan(ends.length * d, point, null)
                cv.drawCircle(point[0], point[1], thick * 0.6f, fill(0xFFE8B11C.toInt()))
            }
        }
    }

    private fun pips(cv: Canvas, s: Int, v: Int, r: RectF) {
        val w = r.width()
        val h = r.height()
        if (v == 1) {
            suit(cv, s, r.centerX(), r.centerY(), w * 0.62f)
            return
        }
        val pos = when (v) {
            2 -> listOf(.5f to .27f, .5f to .73f)
            3 -> listOf(.5f to .21f, .5f to .5f, .5f to .79f)
            4 -> listOf(.3f to .29f, .7f to .29f, .3f to .71f, .7f to .71f)
            5 -> listOf(.3f to .25f, .7f to .25f, .5f to .5f, .3f to .75f, .7f to .75f)
            6 -> listOf(.3f to .23f, .7f to .23f, .3f to .5f, .7f to .5f, .3f to .77f, .7f to .77f)
            else -> listOf(.3f to .21f, .7f to .21f, .5f to .355f, .3f to .5f, .7f to .5f, .3f to .79f, .7f to .79f)
        }
        val size = if (v <= 3) w * 0.34f else if (v <= 5) w * 0.29f else w * 0.25f
        for ((x, y) in pos) suit(cv, s, r.left + w * x, r.top + h * y, size)
        if (s == 0 && v == 7) cv.drawCircle(r.left + w * .7f, r.top + h * .5f, size * .62f, line(0xFFD4A017.toInt(), w * 0.02f))
    }

    private fun figure(cv: Canvas, s: Int, v: Int, r: RectF) {
        val w = r.width()
        val h = r.height()
        val cx = r.centerX()
        val top = r.top + h * 0.17f
        val robe = intArrayOf(0xFFC0392B.toInt(), 0xFF1F5FA8.toInt(), 0xFF2E7D4F.toInt(), 0xFF8E3B8E.toInt())[(s + deck) % 4]
        if (v == 9) { // cavallo
            val y = r.top + h * 0.58f
            fill(0xFF8B5A2B.toInt())
            cv.drawOval(cx - w * .30f, y, cx + w * .22f, y + h * .17f, p)
            val neck = Path().apply {
                moveTo(cx + w * .08f, y + h * .06f); lineTo(cx + w * .22f, y - h * .11f)
                lineTo(cx + w * .36f, y - h * .04f); lineTo(cx + w * .30f, y); lineTo(cx + w * .23f, y - h * .02f)
                lineTo(cx + w * .20f, y + h * .10f); close()
            }
            cv.drawPath(neck, p)
            line(0xFF8B5A2B.toInt(), w * .05f)
            for (dx in floatArrayOf(-.22f, -.12f, .08f, .17f)) cv.drawLine(cx + w * dx, y + h * .13f, cx + w * dx, y + h * .26f, p)
        }
        val bodyBottom = if (v == 9) r.top + h * 0.62f else r.top + h * 0.82f
        val half = if (v == 10) w * .27f else w * .19f
        val body = Path().apply {
            moveTo(cx - w * .09f, top + h * .17f); lineTo(cx + w * .09f, top + h * .17f)
            lineTo(cx + half, bodyBottom); lineTo(cx - half, bodyBottom); close()
        }
        cv.drawPath(body, fill(robe))
        cv.drawRect(cx - w * .025f, top + h * .17f, cx + w * .025f, bodyBottom, fill(0xFFE8B93C.toInt()))
        cv.drawCircle(cx, top + h * .11f, w * .12f, fill(0xFFF1C9A0.toInt()))
        fill(0xFF222222.toInt())
        cv.drawCircle(cx - w * .04f, top + h * .10f, w * .014f, p)
        cv.drawCircle(cx + w * .04f, top + h * .10f, w * .014f, p)
        val hat = Path()
        val hy = top + h * .11f - w * .09f
        if (v == 10) { // corona
            hat.moveTo(cx - w * .13f, hy); hat.lineTo(cx - w * .15f, hy - w * .15f); hat.lineTo(cx - w * .06f, hy - w * .07f)
            hat.lineTo(cx, hy - w * .18f); hat.lineTo(cx + w * .06f, hy - w * .07f); hat.lineTo(cx + w * .15f, hy - w * .15f)
            hat.lineTo(cx + w * .13f, hy); hat.close()
            cv.drawPath(hat, fill(0xFFE8B93C.toInt()))
        } else { // berretto
            cv.drawArc(cx - w * .14f, hy - w * .09f, cx + w * .14f, hy + w * .09f, 180f, 180f, true, fill(frame()))
        }
        suit(cv, s, r.left + w * .77f, r.top + h * .17f, w * .28f)
    }

    /** Disegna un seme di lato [size] centrato in (x, y). */
    fun suit(cv: Canvas, s: Int, x: Float, y: Float, size: Float) {
        val u = size / 2
        val curved = deck == 3 // semi "italiani" del nord: spade curve
        when (s) {
            0 -> { // denari
                cv.drawCircle(x, y, u * .92f, fill(0xFFE8B11C.toInt()))
                cv.drawCircle(x, y, u * .92f, line(0xFF8A6100.toInt(), u * .09f))
                cv.drawCircle(x, y, u * .60f, line(0xFFB03A2E.toInt(), u * .11f))
                if (deck == 1 || deck == 3) for (i in 0 until 8) {
                    val a = i * Math.PI / 4
                    cv.drawLine(x, y, x + (u * .55f * Math.cos(a)).toFloat(), y + (u * .55f * Math.sin(a)).toFloat(), line(0xFF8A6100.toInt(), u * .07f))
                }
                cv.drawCircle(x, y, u * .22f, fill(0xFF1F5FA8.toInt()))
            }
            1 -> { // coppe
                val cup = Path().apply {
                    moveTo(x - u * .7f, y - u * .8f); lineTo(x + u * .7f, y - u * .8f)
                    cubicTo(x + u * .7f, y - u * .05f, x + u * .4f, y + u * .2f, x + u * .13f, y + u * .25f)
                    lineTo(x + u * .13f, y + u * .6f); lineTo(x + u * .5f, y + u * .9f); lineTo(x - u * .5f, y + u * .9f)
                    lineTo(x - u * .13f, y + u * .6f); lineTo(x - u * .13f, y + u * .25f)
                    cubicTo(x - u * .4f, y + u * .2f, x - u * .7f, y - u * .05f, x - u * .7f, y - u * .8f); close()
                }
                cv.drawPath(cup, fill(if (deck == 2) 0xFF1F5FA8.toInt() else 0xFFC0392B.toInt()))
                cv.drawPath(cup, line(0xFF5E1B14.toInt(), u * .08f))
                cv.drawRect(x - u * .66f, y - u * .62f, x + u * .66f, y - u * .45f, fill(0xFFE8B93C.toInt()))
            }
            2 -> { // spade
                val blade = Path().apply {
                    if (curved) {
                        moveTo(x - u * .1f, y + u * .4f); quadTo(x - u * .5f, y - u * .35f, x + u * .2f, y - u * .95f)
                        quadTo(x - u * .1f, y - u * .3f, x + u * .2f, y + u * .4f)
                    } else {
                        moveTo(x - u * .18f, y + u * .4f); lineTo(x - u * .18f, y - u * .65f); lineTo(x, y - u * .95f)
                        lineTo(x + u * .18f, y - u * .65f); lineTo(x + u * .18f, y + u * .4f)
                    }
                    close()
                }
                cv.drawPath(blade, fill(0xFF8FB4D9.toInt()))
                cv.drawPath(blade, line(0xFF234A73.toInt(), u * .08f))
                cv.drawRoundRect(x - u * .5f, y + u * .36f, x + u * .5f, y + u * .55f, u * .1f, u * .1f, fill(0xFFE8B11C.toInt()))
                cv.drawRect(x - u * .11f, y + u * .55f, x + u * .11f, y + u * .86f, fill(0xFFB03A2E.toInt()))
                cv.drawCircle(x, y + u * .9f, u * .13f, fill(0xFFE8B11C.toInt()))
            }
            else -> { // bastoni
                val club = Path().apply {
                    moveTo(x - u * .13f, y + u * .9f); lineTo(x - u * .28f, y - u * .65f)
                    quadTo(x, y - u * 1.1f, x + u * .28f, y - u * .65f); lineTo(x + u * .13f, y + u * .9f); close()
                }
                val wood = if (curved) 0xFFB03A2E.toInt() else 0xFF5E8C31.toInt()
                cv.drawPath(club, fill(wood))
                cv.drawPath(club, line(0xFF3B2A14.toInt(), u * .08f))
                cv.drawCircle(x - u * .3f, y - u * .2f, u * .15f, fill(wood))
                cv.drawCircle(x + u * .27f, y + u * .25f, u * .15f, fill(wood))
                cv.drawRect(x - u * .17f, y + u * .5f, x + u * .17f, y + u * .66f, fill(0xFFE8B93C.toInt()))
            }
        }
    }
}

/**
 * Le carte già disegnate come immagini della grandezza giusta: durante le animazioni
 * si copiano soltanto. [prepare] può girare fuori dal thread principale.
 */
class FaceCache(context: Context, deck: Int, back: Int, private val width: Int) {
    private val art = CardArt(context).also { it.deck = deck; it.back = back }
    private val done = java.util.concurrent.atomic.AtomicReferenceArray<Bitmap>(41)
    private val height = (width * 1.65f).toInt()
    /** Margine per l'ombra, in frazione della larghezza. */
    private val pad = 6

    private fun render(i: Int): Bitmap = synchronized(art) {
        done.get(i) ?: Bitmap.createBitmap(width + pad * 2, height + pad * 2, Bitmap.Config.ARGB_8888).also {
            val r = RectF(pad.toFloat(), pad.toFloat(), (pad + width).toFloat(), (pad + height).toFloat())
            if (i == 40) art.drawBack(Canvas(it), r) else art.draw(Canvas(it), i, r)
            done.set(i, it)
        }
    }

    fun prepare() { for (i in 0..40) render(i) }

    private val dst = RectF()
    private val smooth = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    /** Disegna la carta [card] (40 = dorso) in modo che il suo rettangolo sia [r]. */
    fun draw(cv: Canvas, card: Int, r: RectF) {
        val bmp = done.get(card) ?: render(card)
        val k = r.width() / width
        dst.set(r.left - pad * k, r.top - pad * k, r.right + pad * k, r.bottom + pad * k)
        cv.drawBitmap(bmp, null, dst, smooth)
    }
}
