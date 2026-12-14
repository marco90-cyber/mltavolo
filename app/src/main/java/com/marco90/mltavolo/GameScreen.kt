package com.marco90.mltavolo

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

enum class Overlay { NONE, CHOOSE, END, PAUSE }

/** La partita: il tavolo e, sopra, i riquadri di scelta, pausa e fine mano. */
class GameScreen(
    context: Context,
    mode: Mode,
    level: Int,
    private val art: CardArt,
    onResult: (Int) -> Unit,
    private val onExit: () -> Unit,
    private val onMotion: (Motion) -> Unit
) : FrameLayout(context) {

    val table: TableView = TableView(context, mode, level, art, onResult, ::showEnd, ::showChoose, ::showPause)
    var overlay = Overlay.NONE
        private set
    private var panel: View? = null

    init { addView(table, LayoutParams(-1, -1)) }

    private fun dp(v: Int) = context.dp(v.toFloat()).toInt()

    private fun show(kind: Overlay, view: View) {
        close()
        overlay = kind
        panel = view
        view.isClickable = true // il tavolo sotto non riceve tocchi
        addView(view, LayoutParams(-1, -1))
        if (Ui.motion.on && kind != Overlay.NONE) {
            view.alpha = 0f
            view.animate().alpha(1f).setDuration(Ui.motion.time(220)).start()
        }
    }

    private fun close() {
        panel?.let { removeView(it) }
        panel = null
        overlay = Overlay.NONE
    }

    /** Riquadro centrale con sfondo scurito. */
    private fun dialog(kind: Overlay, build: LinearLayout.() -> Unit) {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xF20B3420.toInt()); cornerRadius = dp(22).toFloat(); setStroke(dp(2), Palette.GOLD_DEEP)
            }
            build()
        }
        val scroll = ScrollView(context).apply { addView(box) }
        val dim = FrameLayout(context).apply {
            setBackgroundColor(0x99000000.toInt())
            addView(scroll, LayoutParams(minOf(dp(340), resources.displayMetrics.widthPixels - dp(32)), -2, Gravity.CENTER).apply {
                topMargin = dp(24); bottomMargin = dp(24)
            })
        }
        show(kind, dim)
        if (Ui.motion.on) {
            box.translationY = dp(40).toFloat()
            box.animate().translationY(0f).setDuration(Ui.motion.time(260)).setInterpolator(DecelerateInterpolator()).start()
        }
    }

    private fun LinearLayout.line(view: View, height: Int, top: Int = 10) =
        addView(view, LinearLayout.LayoutParams(-1, height).apply { topMargin = dp(top) })

    private fun title(s: String) = context.label(s, 24f, Palette.GOLD).apply { typeface = SERIF_TITLE }

    private fun showChoose(moves: List<Move>) = dialog(Overlay.CHOOSE) {
        line(title("Cosa prendi?"), -2, 0)
        for (move in moves) {
            val row = LinearLayout(context).apply {
                gravity = Gravity.CENTER
                isClickable = true; isFocusable = true
                setPadding(dp(6), dp(6), dp(6), dp(6))
                contentDescription = move.take.joinToString(" più ") { cardName(it) }
                background = android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(0x66F3CF7A),
                    android.graphics.drawable.GradientDrawable().apply { setColor(0x33000000); cornerRadius = dp(14).toFloat(); setStroke(dp(1), Palette.GOLD_DEEP) }, null)
                setOnClickListener { close(); table.choose(move) }
                for (c in move.take) addView(CardThumb(context, art, c, null).apply {
                    isClickable = false; isFocusable = false
                }, LinearLayout.LayoutParams(0, dp(96), 1f).apply { if (move.take.size == 1) { width = dp(70); weight = 0f } })
            }
            line(row, -2)
        }
        line(PillButton(context, null, "Annulla", false).apply { setOnClickListener { close(); table.choose(null) } }, dp(48), 14)
    }

    private fun showPause() {
        if (overlay != Overlay.NONE) return
        table.paused = true
        dialog(Overlay.PAUSE) {
            line(title("Pausa"), -2, 0)
            line(context.label("Animazioni", 13f, Palette.CREAM), -2, 14)
            line(Segmented(context, Motion.values().map { it.title }, table.motion.ordinal) {
                val m = Motion.values()[it]
                table.motion = m
                onMotion(m)
            }, dp(44), 6)
            line(PillButton(context, null, "Riprendi", false, true).apply { setOnClickListener { resume() } }, dp(52), 18)
            line(PillButton(context, null, "Abbandona partita", false).apply { setOnClickListener { onExit() } }, dp(52), 8)
        }
    }

    private fun resume() {
        close()
        table.paused = false
    }

    private fun showEnd(info: EndInfo) {
        val view = FrameLayout(context)
        view.addView(Celebration(context, info.result, info.matchOver), LayoutParams(-1, -1))
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(24), dp(28), dp(24))
            addView(context.label(info.title, 42f, Palette.GOLD).apply {
                typeface = SERIF_TITLE
                setShadowLayer(12f, 0f, 4f, 0xCC000000.toInt())
                if (Ui.motion.on) {
                    scaleX = 0.3f; scaleY = 0.3f
                    animate().scaleX(1f).scaleY(1f).setDuration(Ui.motion.time(500))
                        .setInterpolator(android.view.animation.OvershootInterpolator(2f)).start()
                }
            })
            val score = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(12))
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(0xD9072414.toInt()); cornerRadius = dp(20).toFloat(); setStroke(dp(1), Palette.GOLD_DEEP)
                }
                addView(context.label(info.scoreTitle, 15f, Palette.CREAM))
                addView(context.label(info.score, 40f, Palette.CREAM, true))
                for ((name, value) in info.rows) addView(LinearLayout(context).apply {
                    setPadding(0, dp(3), 0, dp(3))
                    addView(context.label(name, 14f, 0xFFB9D6C2.toInt()).apply { gravity = Gravity.START }, LinearLayout.LayoutParams(0, -2, 1f))
                    addView(context.label(value, 14f, Palette.CREAM, true))
                })
            }
            line(score, -2, 18)
            line(PillButton(context, null, if (info.matchOver) "Nuova partita" else "Prossima mano", false, true).apply {
                setOnClickListener { close(); table.newHand(info.matchOver) }
            }, dp(54), 22)
            line(PillButton(context, null, "Menu", false).apply { setOnClickListener { onExit() } }, dp(50), 8)
        }
        val scroll = ScrollView(context).apply { isFillViewport = true; addView(content) }
        view.addView(scroll, LayoutParams(minOf(dp(380), resources.displayMetrics.widthPixels), -1, Gravity.CENTER_HORIZONTAL))
        show(Overlay.END, view)
    }

    /** Tasto indietro del telefono. */
    fun back() {
        when (overlay) {
            Overlay.NONE -> showPause()
            Overlay.PAUSE -> resume()
            Overlay.CHOOSE -> { close(); table.choose(null) }
            Overlay.END -> onExit()
        }
    }

    /** L'app va in secondo piano o torna davanti. */
    fun hostPause() { table.paused = true }
    fun hostResume() { if (overlay != Overlay.PAUSE) table.paused = false }

    fun stop() = table.stop()
}

/** Sfondo di fine mano: raggi, alloro, corona e coriandoli quando si vince. */
class Celebration(context: Context, private val result: Int, private val matchOver: Boolean) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ray = Path()
    private val crown = Path()
    private val count = if (result > 0 && Ui.motion.on) { if (Ui.motion.rich) 110 else 50 } else 0
    private val rnd = Random(3)
    private val px = FloatArray(count) { rnd.nextFloat() }
    private val py = FloatArray(count) { rnd.nextFloat() }
    private val speed = FloatArray(count) { 0.5f + rnd.nextFloat() }
    private val colors = IntArray(count) { TINTS[rnd.nextInt(TINTS.size)] }
    private var clock = 0f
    private var loop: ValueAnimator? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (result > 0 && Ui.motion.on) loop = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 6000
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { clock = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        loop?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        cv.drawColor(if (result > 0) 0xE0062012.toInt() else 0xEA04140B.toInt())
        if (result <= 0) return
        val cx = w / 2
        val cy = h * 0.2f
        p.style = Paint.Style.FILL; p.color = 0x14F3CF7A
        for (i in 0 until 14) {
            val a = (i / 14f + clock / 7f) * 2 * PI
            ray.reset()
            ray.moveTo(cx, cy)
            ray.lineTo(cx + (cos(a) * h).toFloat(), cy + (sin(a) * h).toFloat())
            ray.lineTo(cx + (cos(a + 0.16) * h).toFloat(), cy + (sin(a + 0.16) * h).toFloat())
            ray.close()
            cv.drawPath(ray, p)
        }
        val u = minOf(w, h * 0.55f)
        if (matchOver) {
            // alloro ai lati del titolo
            p.color = Palette.GOLD_DEEP
            for (side in intArrayOf(-1, 1)) for (i in 0 until 9) {
                val a = (100 + i * 14) * PI / 180
                val lx = cx + side * (-cos(a)).toFloat() * u * 0.45f
                val ly = h * 0.16f - sin(a).toFloat() * u * 0.2f + u * 0.1f
                cv.save()
                cv.rotate(side * (i * 12f - 40f), lx, ly)
                cv.drawOval(lx - u * 0.016f, ly - u * 0.04f, lx + u * 0.016f, ly + u * 0.04f, p)
                cv.restore()
            }
            val y = h * 0.075f
            crown.reset()
            crown.moveTo(cx - u * 0.1f, y + u * 0.06f); crown.lineTo(cx - u * 0.12f, y - u * 0.05f); crown.lineTo(cx - u * 0.045f, y)
            crown.lineTo(cx, y - u * 0.08f); crown.lineTo(cx + u * 0.045f, y); crown.lineTo(cx + u * 0.12f, y - u * 0.05f)
            crown.lineTo(cx + u * 0.1f, y + u * 0.06f); crown.close()
            p.color = Palette.GOLD
            cv.drawPath(crown, p)
        }
        for (i in 0 until count) {
            val y = (py[i] + clock * speed[i] * 2f) % 1f * (h + 40) - 20
            val x = px[i] * w + sin(clock * 12 * speed[i] + i).toFloat() * u * 0.03f
            p.color = colors[i]
            cv.save()
            cv.rotate(clock * 720 * speed[i] + i * 31, x, y)
            cv.drawRect(x - u * 0.008f, y - u * 0.015f, x + u * 0.008f, y + u * 0.015f, p)
            cv.restore()
        }
    }

    companion object {
        private val TINTS = intArrayOf(0xFFF3CF7A.toInt(), 0xFFE0453D.toInt(), 0xFF3FD062.toInt(), 0xFFFFF3D6.toInt(), 0xFF4A90E2.toInt())
    }
}
