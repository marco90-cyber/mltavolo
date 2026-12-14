package com.marco90.mltavolo

import android.app.AlertDialog
import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import java.util.concurrent.Executors
import kotlin.random.Random

/** Il tavolo verde: disegna la partita e gestisce turni, computer e punteggi. */
class TableView(
    context: Context,
    private val mode: Mode,
    private val level: Int,
    private val art: CardArt,
    private val onResult: (Int) -> Unit, // 1 vinta, -1 persa, 0 pari
    private val onExit: () -> Unit
) : View(context) {

    private val random = Random(System.nanoTime())
    private val worker = Executors.newSingleThreadExecutor()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private lateinit var game: Game
    private var dealer = mode.players - 1
    private val matchScore = IntArray(2)
    /** Mossa mostrata sul tavolo prima di essere applicata. */
    private var pending: Move? = null
    private var message = ""
    private var generation = 0
    private val handRects = mutableListOf<Pair<RectF, Int>>()
    private var dialog: AlertDialog? = null

    init { newHand() }

    private fun newHand() {
        generation++
        pending = null
        message = ""
        dealer = (dealer + 1) % mode.players
        val first = (dealer + 1) % mode.players
        game = if (mode.briscola) Briscola(mode).also { it.deal(first, random) }
        else Scopa(mode).also { it.deal(first, random) }
        invalidate()
        next()
    }

    fun stop() {
        generation++
        dialog?.dismiss()
        worker.shutdownNow()
    }

    private fun next() {
        if (game.over) { finishHand(); return }
        if (game.turn == 0) return
        val gen = generation
        val snapshot = game.copy()
        worker.execute {
            val start = System.currentTimeMillis()
            val move = Ai.choose(snapshot, level)
            val wait = (550 - (System.currentTimeMillis() - start)).coerceAtLeast(0)
            postDelayed({ if (gen == generation) show(move) }, wait)
        }
    }

    /** Mostra la carta giocata (e la presa), poi applica la mossa. */
    private fun show(move: Move) {
        pending = move
        val g = game
        val who = name(g.turn)
        val trickEnds = g is Briscola && g.table.size == mode.players - 1
        message = when {
            move.take.isNotEmpty() -> "$who: ${if (g.turn == 0) "prendi" else "prende"} con ${cardName(move.card)}"
            trickEnds -> {
                val b = g as Briscola
                val leader = (g.turn + 1) % mode.players
                val win = (leader + b.best(g.table + move.card)) % mode.players
                "Presa: ${name(win)}"
            }
            else -> ""
        }
        invalidate()
        val gen = generation
        val delay = if (move.take.isNotEmpty()) 1300L else if (trickEnds) 1200L else 700L
        postDelayed({
            if (gen != generation) return@postDelayed
            val before = (game as? Scopa)?.scope?.sum() ?: 0
            game.play(move)
            pending = null
            message = if (((game as? Scopa)?.scope?.sum() ?: 0) > before) "Scopa! ($who)" else ""
            invalidate()
            next()
        }, delay)
    }

    private fun name(player: Int) = when {
        player == 0 -> "Tu"
        mode.players == 2 -> "Computer"
        player == 2 -> "Compagno"
        player == 1 -> "Destra"
        else -> "Sinistra"
    }

    private fun finishHand() {
        val g = game
        val team = if (mode.players == 4) "Voi" else "Tu"
        val other = if (mode.players == 4) "Loro" else "Computer"
        val title: String
        val text: String
        var matchOver = true
        var result = 0
        if (g is Briscola) {
            result = g.points[0].compareTo(g.points[1]).coerceIn(-1, 1)
            title = if (result > 0) "Hai vinto!" else if (result < 0) "Hai perso" else "Pareggio"
            text = "$team: ${g.points[0]}\n$other: ${g.points[1]}"
        } else {
            val s = (g as Scopa).score()
            for (t in 0..1) matchScore[t] += s.total(t)
            matchOver = matchScore.max() >= 11 && matchScore[0] != matchScore[1]
            result = matchScore[0].compareTo(matchScore[1]).coerceIn(-1, 1)
            fun who(a: IntArray) = if (a[0] > a[1]) team else if (a[1] > a[0]) other else "nessuno"
            title = if (!matchOver) "Fine mano" else if (result > 0) "Hai vinto!" else "Hai perso"
            text = "Carte: ${who(s.carte)} (${s.carte[0]}-${s.carte[1]})\n" +
                "Denari: ${who(s.denari)} (${s.denari[0]}-${s.denari[1]})\n" +
                "Settebello: ${if (s.settebello == 0) team else other}\n" +
                "Primiera: ${who(s.primiera)} (${s.primiera[0]}-${s.primiera[1]})\n" +
                "Scope: ${s.scope[0]}-${s.scope[1]}\n\n" +
                "Questa mano: ${s.total(0)}-${s.total(1)}\n" +
                "Totale: $team ${matchScore[0]} - $other ${matchScore[1]}"
        }
        if (matchOver) onResult(result)
        dialog = AlertDialog.Builder(context)
            .setTitle(title)
            .setMessage(text)
            .setCancelable(false)
            .setPositiveButton(if (matchOver) "Nuova partita" else "Prossima mano") { _, _ ->
                if (matchOver) matchScore.fill(0)
                newHand()
            }
            .setNegativeButton("Menu") { _, _ -> onExit() }
            .show()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action != MotionEvent.ACTION_UP) return true
        if (pending != null || game.over || game.turn != 0) return true
        val card = handRects.lastOrNull { it.first.contains(e.x, e.y) }?.second ?: return true
        val moves = game.legal().filter { it.card == card }
        if (moves.size == 1) show(moves[0])
        else if (moves.size > 1) {
            val labels = moves.map { m -> m.take.joinToString(" + ") { cardName(it) } }.toTypedArray()
            dialog = AlertDialog.Builder(context).setTitle("Cosa prendi?")
                .setItems(labels) { _, i -> show(moves[i]) }.show()
        }
        performClick()
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    private fun text(cv: Canvas, s: String, x: Float, y: Float, size: Float, color: Int = Color.WHITE, align: Paint.Align = Paint.Align.CENTER) {
        p.style = Paint.Style.FILL; p.color = color; p.textSize = size; p.textAlign = align; p.typeface = Typeface.DEFAULT_BOLD
        cv.drawText(s, x, y, p)
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(w / 2, h / 2, h * 0.65f, 0xFF1F7A45.toInt(), 0xFF0B3D22.toInt(), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w, h, p)
        p.shader = null

        val cw = w * 0.205f
        val ch = cw * 1.65f
        val small = cw * 0.55f
        val g = game
        val team = if (mode.players == 4) "Voi" else "Tu"
        val other = if (mode.players == 4) "Loro" else "PC"

        // punteggio
        val score = if (g is Briscola) "${mode.title}  ·  $team ${g.points[0]}  $other ${g.points[1]}"
        else {
            val s = (g as Scopa)
            "$team ${matchScore[0]}  $other ${matchScore[1]}  ·  scope ${s.scope[0]}-${s.scope[1]}"
        }
        text(cv, score, w / 2, h * 0.045f, w * 0.042f, 0xFFFFE9A8.toInt())

        // carte coperte degli altri
        for (pl in 1 until mode.players) {
            val n = g.hands[pl].size - if (pending != null && g.turn == pl) 1 else 0
            val top = mode.players == 2 || pl == 2
            val step = if (top) small * 0.45f else small * 0.28f
            val span = small + step * (n - 1).coerceAtLeast(0)
            for (i in 0 until n) {
                val r = if (top) {
                    val x = (w - span) / 2 + i * step
                    RectF(x, h * 0.075f, x + small, h * 0.075f + small * 1.65f)
                } else {
                    val x = if (pl == 1) w - small * 0.9f else -small * 0.1f
                    val y = h * 0.30f + i * step
                    RectF(x, y, x + small, y + small * 1.65f)
                }
                art.drawBack(cv, r)
            }
            val label = name(pl) + if (g.turn == pl && !g.over) " •" else ""
            if (top) text(cv, label, w / 2, h * 0.075f + small * 1.65f + w * 0.045f, w * 0.033f)
            else text(cv, label, if (pl == 1) w - w * 0.02f else w * 0.02f, h * 0.285f, w * 0.033f,
                align = if (pl == 1) Paint.Align.RIGHT else Paint.Align.LEFT)
        }

        if (g is Briscola) drawBriscola(cv, g, cw, ch) else drawScopa(cv, g as Scopa, cw, ch)

        // la tua mano
        handRects.clear()
        val hand = g.hands[0].filter { !(pending != null && g.turn == 0 && it == pending!!.card) }
        if (hand.isNotEmpty()) {
            val perRow = 5
            val rows = hand.chunked(perRow)
            val hw = if (hand.size > 3) w * 0.175f else cw
            val hh = hw * 1.65f
            rows.forEachIndexed { row, cards ->
                val gap = hw * 0.08f
                val total = cards.size * hw + (cards.size - 1) * gap
                val y = h - (rows.size - row) * (hh * (if (rows.size > 1) 0.72f else 1f)) - h * 0.02f -
                    (if (rows.size > 1) hh * 0.28f else 0f)
                cards.forEachIndexed { i, c ->
                    val x = (w - total) / 2 + i * (hw + gap)
                    val r = RectF(x, y, x + hw, y + hh)
                    art.draw(cv, c, r)
                    handRects.add(r to c)
                }
            }
        }
        val turnText = if (message.isNotEmpty()) message else if (g.turn == 0 && !g.over && pending == null) "Tocca a te" else ""
        if (turnText.isNotEmpty()) text(cv, turnText, w / 2, h * 0.665f, w * 0.045f)
    }

    private fun drawBriscola(cv: Canvas, g: Briscola, cw: Float, ch: Float) {
        val w = width.toFloat()
        val h = height.toFloat()
        // mazzo con la briscola scoperta sotto (più in alto se si gioca in quattro)
        val y = if (mode.players == 2) h * 0.40f else h * 0.22f
        val x = if (mode.players == 2) w * 0.05f else w * 0.20f
        val dw = cw * if (mode.players == 2) 1f else 0.7f
        val dh = dw * 1.65f
        if (g.deck.isNotEmpty()) {
            cv.save()
            cv.rotate(90f, x + dw / 2 + dw * .25f, y + dh / 2)
            art.draw(cv, g.trumpCard, RectF(x + dw * .25f, y, x + dw * 1.25f, y + dh))
            cv.restore()
            if (g.deck.size > 1) art.drawBack(cv, RectF(x, y - dh * .12f, x + dw, y + dh * .88f))
            text(cv, "${g.deck.size} carte", x + dw / 2, y + dh * 1.12f, w * 0.032f)
        }
        text(cv, "Briscola: ${SUITS[g.trump]}", w * 0.5f, h * 0.60f + w * 0.01f, w * 0.033f, 0xFFFFE9A8.toInt())

        // carte della presa, ognuna davanti a chi l'ha giocata
        val played = g.table + listOfNotNull(pending?.card)
        val leader = (g.turn - g.table.size + mode.players) % mode.players
        played.forEachIndexed { i, c ->
            val pl = (leader + i) % mode.players
            val seat = if (mode.players == 2) pl * 2 else pl
            val cx = if (mode.players == 2) w * 0.62f else w * 0.55f
            val cy = h * 0.43f
            val (dx, dy) = when (seat) {
                0 -> 0f to ch * .40f
                1 -> cw * .85f to 0f
                2 -> 0f to -ch * .40f
                else -> -cw * .85f to 0f
            }
            art.draw(cv, c, RectF(cx + dx - cw / 2, cy + dy - ch / 2, cx + dx + cw / 2, cy + dy + ch / 2))
        }
    }

    private fun drawScopa(cv: Canvas, g: Scopa, cw: Float, ch: Float) {
        val w = width.toFloat()
        val h = height.toFloat()
        val m = pending
        val cards = g.table.toList()
        val tw = w * if (cards.size > 8) 0.135f else 0.16f
        val th = tw * 1.65f
        val rows = cards.chunked(if (cards.size > 8) 5 else 4)
        val startY = h * 0.42f - rows.size * th / 2
        rows.forEachIndexed { row, list ->
            val total = list.size * tw * 1.08f
            list.forEachIndexed { i, c ->
                val x = (w - total) / 2 + i * tw * 1.08f
                val y = startY + row * th * 1.05f
                val r = RectF(x, y, x + tw, y + th)
                art.draw(cv, c, r)
                if (m != null && c in m.take) highlight(cv, r)
            }
        }
        if (m != null) {
            val y = h * 0.66f - th * 1.15f
            val r = RectF((w - tw) / 2, y, (w + tw) / 2, y + th)
            art.draw(cv, m.card, r)
            highlight(cv, r)
        }
        if (g.deck.isNotEmpty()) text(cv, "Mazzo: ${g.deck.size}", w / 2, h * 0.205f, w * 0.032f)
    }

    private fun highlight(cv: Canvas, r: RectF) {
        p.style = Paint.Style.STROKE; p.strokeWidth = r.width() * 0.07f; p.color = 0xFFFFD33D.toInt()
        cv.drawRoundRect(r, r.width() * 0.09f, r.width() * 0.09f, p)
    }
}
