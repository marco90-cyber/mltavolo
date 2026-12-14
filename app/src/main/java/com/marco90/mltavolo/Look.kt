package com.marco90.mltavolo

import android.content.Context
import android.content.res.Configuration
import android.graphics.*
import android.graphics.drawable.Drawable
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Livello delle animazioni scelto nelle impostazioni. */
enum class Motion(val title: String, private val speed: Float) {
    OFF("Disattivate", 0f), NORMAL("Normali", 1f), SMOOTH("Fluide", 1.2f);

    val on get() = this != OFF
    val rich get() = this == SMOOTH
    /** Durata in millisecondi di un movimento che di base ne dura [ms]. */
    fun time(ms: Int) = (ms * speed).toLong()
}

val THEMES = listOf("Scuro", "Chiaro", "Auto")

/** Colori del tema. */
class Palette(
    val dark: Boolean,
    val bgTop: Int, val bgMid: Int, val bgBottom: Int,
    val text: Int, val soft: Int,
    val feltIn: Int, val feltOut: Int,
    val onFelt: Int,
    val buttonTop: Int, val buttonBottom: Int,
    val panel: Int
) {
    companion object {
        const val GOLD = 0xFFF3CF7A.toInt()
        const val GOLD_DEEP = 0xFFB98A2E.toInt()
        const val CREAM = 0xFFFFF3D6.toInt()
        const val INK = 0xFF10281A.toInt()

        val DARK = Palette(
            true, 0xFF0F5A32.toInt(), 0xFF0C4627.toInt(), 0xFF05210F.toInt(),
            CREAM, 0xFFB9D6C2.toInt(), 0xFF1F7D47.toInt(), 0xFF0A4525.toInt(), CREAM,
            0xFF0F4729.toInt(), 0xFF062615.toInt(), 0x55041A0D
        )
        val LIGHT = Palette(
            false, 0xFFFBF4E2.toInt(), 0xFFF0E5C8.toInt(), 0xFFDFCFA6.toInt(),
            0xFF17402A.toInt(), 0xFF56705F.toInt(), 0xFFF6EBCB.toInt(), 0xFFDFC999.toInt(), 0xFF17402A.toInt(),
            0xFF1C6B41.toInt(), 0xFF0E4428.toInt(), 0x66FFFFFF
        )

        fun of(context: Context, theme: Int): Palette = when (theme) {
            0 -> DARK
            1 -> LIGHT
            else -> if (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_NO) LIGHT else DARK
        }
    }
}

/** Grana del panno: una piastrella calcolata una volta sola. */
private val grain: Bitmap by lazy {
    val n = 128
    val r = Random(7)
    val px = IntArray(n * n) {
        val v = r.nextInt(-22, 23)
        if (v > 0) Color.argb(v, 255, 255, 255) else Color.argb(-v, 0, 0, 0)
    }
    Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
}

fun grainPaint() = Paint().apply { shader = BitmapShader(grain, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT) }

/** Sfondo dei menu: panno con riflessi e nastro dorato in basso. */
class FeltBackground(private val pal: Palette, private val ribbon: Boolean = true) : Drawable() {
    private val base = Paint()
    private val cloth = grainPaint()
    private val sheen = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gold = Paint(Paint.ANTI_ALIAS_FLAG)
    private val wave = Path()

    override fun onBoundsChange(b: Rect) {
        base.shader = LinearGradient(0f, 0f, 0f, b.height().toFloat(), intArrayOf(pal.bgTop, pal.bgMid, pal.bgBottom), null, Shader.TileMode.CLAMP)
        sheen.shader = LinearGradient(0f, 0f, b.width().toFloat(), b.height() * 0.5f,
            intArrayOf(0, 0x16FFFFFF, 0, 0x10FFFFFF, 0), floatArrayOf(0f, 0.22f, 0.45f, 0.7f, 1f), Shader.TileMode.CLAMP)
        gold.shader = LinearGradient(0f, 0f, b.width().toFloat(), 0f,
            intArrayOf(Palette.GOLD_DEEP, 0xFFFFE9AE.toInt(), Palette.GOLD_DEEP), null, Shader.TileMode.CLAMP)
    }

    override fun draw(cv: Canvas) {
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        cv.drawRect(bounds, base)
        cv.drawRect(bounds, sheen)
        cv.drawRect(bounds, cloth)
        if (!ribbon) return
        val u = w / 100f
        for (i in 0..1) {
            wave.reset()
            val y = h - u * (if (i == 0) 9f else 4f)
            wave.moveTo(0f, y - u * 7f)
            wave.cubicTo(w * 0.22f, y + u * 6f, w * 0.7f, y + u * 7f, w, y - u * 9f)
            wave.lineTo(w, y - u * 9f + u * (1.6f - i))
            wave.cubicTo(w * 0.7f, y + u * 9f, w * 0.22f, y + u * 8f, 0f, y - u * 7f + u * 0.3f)
            wave.close()
            cv.drawPath(wave, gold)
        }
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(filter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.OPAQUE
}

enum class Icon { SPADE, CLUB, DIAMOND, STATS, GEAR, INFO, BACK, NEXT, MENU, TROPHY, CARDS, DOWN, EQUAL, FLAME }

/** Icone disegnate dall'app, centrate in (x, y) con lato [s]. */
class Icons {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    private fun fill(color: Int) = p.apply { style = Paint.Style.FILL; this.color = color }
    private fun line(color: Int, width: Float) = p.apply {
        style = Paint.Style.STROKE; this.color = color; strokeWidth = width; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }

    fun draw(cv: Canvas, icon: Icon, x: Float, y: Float, s: Float, color: Int) {
        val u = s / 2
        path.reset()
        when (icon) {
            Icon.SPADE -> {
                path.moveTo(x, y - u)
                path.cubicTo(x + u * .3f, y - u * .5f, x + u, y - u * .2f, x + u * .9f, y + u * .25f)
                path.cubicTo(x + u * .8f, y + u * .7f, x + u * .25f, y + u * .65f, x + u * .08f, y + u * .35f)
                path.lineTo(x + u * .3f, y + u); path.lineTo(x - u * .3f, y + u); path.lineTo(x - u * .08f, y + u * .35f)
                path.cubicTo(x - u * .25f, y + u * .65f, x - u * .8f, y + u * .7f, x - u * .9f, y + u * .25f)
                path.cubicTo(x - u, y - u * .2f, x - u * .3f, y - u * .5f, x, y - u)
                cv.drawPath(path, fill(color))
            }
            Icon.CLUB -> {
                fill(color)
                cv.drawCircle(x, y - u * .5f, u * .44f, p)
                cv.drawCircle(x - u * .48f, y + u * .14f, u * .44f, p)
                cv.drawCircle(x + u * .48f, y + u * .14f, u * .44f, p)
                path.moveTo(x, y - u * .2f); path.lineTo(x + u * .3f, y + u); path.lineTo(x - u * .3f, y + u); path.close()
                cv.drawPath(path, p)
            }
            Icon.DIAMOND -> {
                path.moveTo(x, y - u); path.lineTo(x + u * .72f, y); path.lineTo(x, y + u); path.lineTo(x - u * .72f, y); path.close()
                cv.drawPath(path, fill(color))
            }
            Icon.STATS -> {
                fill(color)
                for (i in 0..2) {
                    val left = x - u * .85f + i * u * .65f
                    cv.drawRoundRect(left, y + u * .8f - u * (0.7f + i * .45f), left + u * .42f, y + u * .8f, u * .1f, u * .1f, p)
                }
            }
            Icon.GEAR -> {
                line(color, u * .34f)
                for (i in 0 until 8) {
                    val a = i * Math.PI / 4
                    cv.drawLine(x + u * .55f * cos(a).toFloat(), y + u * .55f * sin(a).toFloat(),
                        x + u * .82f * cos(a).toFloat(), y + u * .82f * sin(a).toFloat(), p)
                }
                cv.drawCircle(x, y, u * .48f, line(color, u * .34f))
            }
            Icon.INFO -> {
                cv.drawCircle(x, y, u * .9f, line(color, u * .18f))
                cv.drawCircle(x, y - u * .42f, u * .13f, fill(color))
                cv.drawLine(x, y - u * .08f, x, y + u * .48f, line(color, u * .22f))
            }
            Icon.BACK, Icon.NEXT -> {
                val d = if (icon == Icon.BACK) -1f else 1f
                line(color, u * .24f)
                path.moveTo(x - d * u * .25f, y - u * .55f); path.lineTo(x + d * u * .3f, y); path.lineTo(x - d * u * .25f, y + u * .55f)
                cv.drawPath(path, p)
                if (icon == Icon.BACK) cv.drawLine(x - u * .2f, y, x + u * .6f, y, p)
            }
            Icon.MENU -> {
                line(color, u * .2f)
                for (i in -1..1) cv.drawLine(x - u * .7f, y + i * u * .48f, x + u * .7f, y + i * u * .48f, p)
            }
            Icon.TROPHY -> {
                path.moveTo(x - u * .55f, y - u * .85f); path.lineTo(x + u * .55f, y - u * .85f)
                path.cubicTo(x + u * .55f, y + u * .25f, x + u * .2f, y + u * .25f, x + u * .1f, y + u * .3f)
                path.lineTo(x + u * .1f, y + u * .6f); path.lineTo(x + u * .45f, y + u * .9f); path.lineTo(x - u * .45f, y + u * .9f)
                path.lineTo(x - u * .1f, y + u * .6f); path.lineTo(x - u * .1f, y + u * .3f)
                path.cubicTo(x - u * .2f, y + u * .25f, x - u * .55f, y + u * .25f, x - u * .55f, y - u * .85f)
                path.close()
                cv.drawPath(path, fill(color))
                line(color, u * .13f)
                cv.drawArc(x - u * .92f, y - u * .7f, x - u * .28f, y, 90f, 180f, false, p)
                cv.drawArc(x + u * .28f, y - u * .7f, x + u * .92f, y, 270f, 180f, false, p)
            }
            Icon.CARDS -> {
                line(color, u * .14f)
                cv.save(); cv.rotate(-14f, x, y)
                cv.drawRoundRect(x - u * .7f, y - u * .7f, x + u * .1f, y + u * .7f, u * .15f, u * .15f, p)
                cv.restore()
                cv.save(); cv.rotate(10f, x, y)
                cv.drawRoundRect(x - u * .2f, y - u * .7f, x + u * .65f, y + u * .7f, u * .15f, u * .15f, fill(color))
                cv.restore()
            }
            Icon.DOWN -> {
                line(color, u * .26f)
                path.moveTo(x - u * .65f, y - u * .2f); path.lineTo(x, y + u * .45f); path.lineTo(x + u * .65f, y - u * .2f)
                cv.drawPath(path, p)
            }
            Icon.EQUAL -> {
                line(color, u * .24f)
                cv.drawLine(x - u * .6f, y - u * .28f, x + u * .6f, y - u * .28f, p)
                cv.drawLine(x - u * .6f, y + u * .28f, x + u * .6f, y + u * .28f, p)
            }
            Icon.FLAME -> {
                path.moveTo(x, y - u)
                path.cubicTo(x + u * .2f, y - u * .4f, x + u * .8f, y - u * .1f, x + u * .65f, y + u * .4f)
                path.cubicTo(x + u * .5f, y + u, x - u * .5f, y + u, x - u * .65f, y + u * .4f)
                path.cubicTo(x - u * .75f, y - u * .1f, x - u * .25f, y - u * .2f, x, y - u)
                cv.drawPath(path, fill(color))
            }
        }
    }
}
