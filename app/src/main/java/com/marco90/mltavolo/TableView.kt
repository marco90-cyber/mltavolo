package com.marco90.mltavolo

import android.app.AlertDialog
import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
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
    private val sprites = List(40) { Sprite() }
    private var animationEnd = 0L
    /** Posto di chi ha fatto l'ultima presa. */
    private var collector = 0
    private var banner = ""
    private var bannerStart = 0L
    var animations = true
    private var dialog: AlertDialog? = null

    init { newHand() }

    private fun newHand() {
        generation++
        pending = null
        message = ""
        banner = ""
        dealer = (dealer + 1) % mode.players
        val first = (dealer + 1) % mode.players
        game = if (mode.briscola) Briscola(mode).also { it.deal(first, random) }
        else Scopa(mode).also { it.deal(first, random) }
        gather()
        arrange()
        next()
    }

    fun stop() {
        generation++
        dialog?.dismiss()
        worker.shutdownNow()
    }

    /** Millisecondi che mancano alla fine delle animazioni in corso. */
    private fun remaining() = (animationEnd - SystemClock.uptimeMillis()).coerceAtLeast(0)

    private fun later(delay: Long, action: () -> Unit) {
        val gen = generation
        postDelayed({ if (gen == generation) action() }, delay)
    }

    private fun next() {
        if (game.over) { later(remaining() + 300) { finishHand() }; return }
        if (game.turn == 0) return
        val gen = generation
        val snapshot = game.copy()
        worker.execute {
            val start = System.currentTimeMillis()
            val move = Ai.choose(snapshot, level)
            val spent = System.currentTimeMillis() - start
            post { if (gen == generation) later(maxOf(remaining() + 250, 500 - spent)) { show(move) } }
        }
    }

    /** La carta vola sul tavolo, resta un momento (con la presa evidenziata), poi la mossa si applica. */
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
                "Presa: ${name((leader + b.best(g.table + move.card)) % mode.players)}"
            }
            else -> ""
        }
        arrange()
        val pause = if (move.take.isNotEmpty()) 900L else if (trickEnds) 850L else 80L
        later(remaining() + pause) {
            val mover = game.turn
            val before = (game as? Scopa)?.scope?.sum() ?: 0
            game.play(move)
            pending = null
            val current = game
            collector = if (current is Briscola) current.lastWinner
            else if (move.take.isNotEmpty()) mover else (current as Scopa).lastTaker
            message = ""
            if (((current as? Scopa)?.scope?.sum() ?: 0) > before) {
                banner = "Scopa!"
                message = who
                bannerStart = SystemClock.uptimeMillis()
                animationEnd = maxOf(animationEnd, bannerStart + BANNER)
            }
            arrange()
            next()
        }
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
        if (pending != null || game.over || game.turn != 0 || remaining() > 0) return true
        val card = game.hands[0].lastOrNull { sprites[it].rect().contains(e.x, e.y) } ?: return true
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

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (oldw == 0) gather() // primo disegno: le carte partono dal mazzo
        arrange()
    }

    /* ---------- posizioni e animazioni ---------- */

    private val cardW get() = width * 0.205f
    private val smallW get() = cardW * 0.55f

    private fun seat(player: Int) = if (mode.players == 2) player * 2 else player

    private fun deckPlace(): Place {
        val w = width.toFloat()
        val h = height.toFloat()
        return when (mode) {
            Mode.BRISCOLA2 -> Place(w * 0.05f + cardW / 2, h * 0.40f + cardW * 0.6f, cardW)
            Mode.BRISCOLA4 -> Place(w * 0.20f + cardW * 0.35f, h * 0.22f + cardW * 0.42f, cardW * 0.7f)
            Mode.SCOPA -> Place(w * 0.11f, h * 0.17f, smallW)
            Mode.SCOPONE -> Place(w / 2, h * 0.42f, smallW)
        }
    }

    /** Mette tutte le carte coperte nel mazzo, pronte per la distribuzione. */
    private fun gather() {
        if (width == 0) return
        val d = deckPlace()
        sprites.forEach { it.set(d, false); it.zone = Zone.DECK }
        animationEnd = 0
    }

    /** Calcola dove deve stare ogni carta e avvia gli spostamenti. */
    private fun arrange() {
        if (width == 0) return
        val w = width.toFloat()
        val h = height.toFloat()
        val g = game
        val move = pending
        val ch = cardW * 1.65f
        var order = 0
        val now = SystemClock.uptimeMillis()

        fun send(card: Int, to: Place, face: Boolean, zone: Zone, layer: Int) {
            val sp = sprites[card]
            sp.layer = layer
            val dealt = sp.zone == Zone.DECK && zone != Zone.DECK
            sp.zone = zone
            if (sp.goal == to && sp.faceGoal == face) return
            val delay = if (dealt) order++ * (if (mode == Mode.SCOPONE) 35L else 110L) else 0L
            sp.moveTo(to, face, now + delay, if (animations) 360L else 0L, now)
            if (animations) animationEnd = maxOf(animationEnd, now + delay + 360L)
        }

        // le mani, distribuite una carta a testa
        val hands = g.hands.mapIndexed { p, hand -> hand.filter { !(move != null && g.turn == p && it == move.card) } }
        for (i in 0 until 10) for (p in 0 until mode.players) {
            val hand = hands[p]
            if (i >= hand.size) continue
            val c = hand[i]
            if (p == 0) {
                val perRow = 5
                val hw = if (hand.size > 3) w * 0.175f else cardW
                val hh = hw * 1.65f
                val rows = (hand.size + perRow - 1) / perRow
                val row = i / perRow
                val inRow = minOf(perRow, hand.size - row * perRow)
                val total = inRow * hw * 1.08f - hw * 0.08f
                val x = (w - total) / 2 + (i % perRow) * hw * 1.08f
                val y = h - (rows - row) * hh * 1.03f - h * 0.015f
                send(c, Place(x + hw / 2, y + hh / 2, hw), true, Zone.HAND, 20 + i)
            } else {
                val top = seat(p) == 2
                val step = if (top) smallW * 0.45f else smallW * 0.28f
                val to = if (top) {
                    val span = smallW + step * (hand.size - 1)
                    Place((w - span) / 2 + i * step + smallW / 2, h * 0.075f + smallW * 0.825f, smallW)
                } else {
                    val x = if (p == 1) w - smallW * 0.4f else smallW * 0.4f
                    Place(x, h * 0.30f + i * step + smallW * 0.825f, smallW)
                }
                send(c, to, false, Zone.HAND, 20 + i)
            }
        }

        // il tavolo
        if (g is Briscola) {
            val played = g.table + listOfNotNull(move?.card)
            val leader = (g.turn - g.table.size + mode.players) % mode.players
            played.forEachIndexed { i, c ->
                val cx = if (mode.players == 2) w * 0.62f else w * 0.55f
                val cy = h * 0.43f
                val (dx, dy) = when (seat((leader + i) % mode.players)) {
                    0 -> 0f to ch * .40f
                    1 -> cardW * .85f to 0f
                    2 -> 0f to -ch * .40f
                    else -> -cardW * .85f to 0f
                }
                send(c, Place(cx + dx, cy + dy, cardW), true, Zone.TABLE, 40 + i)
            }
        } else {
            val cards = g.table
            val tw = w * if (cards.size > 8) 0.135f else 0.16f
            val th = tw * 1.65f
            val perRow = if (cards.size > 8) 5 else 4
            val rows = (cards.size + perRow - 1) / perRow
            val startY = h * 0.42f - rows * th / 2
            cards.forEachIndexed { i, c ->
                val row = i / perRow
                val inRow = minOf(perRow, cards.size - row * perRow)
                val x = (w - inRow * tw * 1.08f) / 2 + (i % perRow) * tw * 1.08f
                send(c, Place(x + tw / 2, startY + row * th * 1.05f + th / 2, tw), true, Zone.TABLE, 40 + i)
            }
            if (move != null) send(move.card, Place(w / 2, h * 0.66f - th * 0.65f, tw), true, Zone.TABLE, 80)
        }

        // il mazzo, con la briscola scoperta sotto
        val d = deckPlace()
        g.deck.forEachIndexed { i, c ->
            if (g is Briscola && i == g.deck.lastIndex)
                send(c, Place(d.x + d.w * 0.5f, d.y + d.w * 0.12f, d.w, 90f), true, Zone.DECK, 1)
            else send(c, d, false, Zone.DECK, 2)
        }

        // tutto il resto va a chi ha preso
        val used = (hands.flatten() + g.table + g.deck + listOfNotNull(move?.card)).toHashSet()
        val target = when (seat(collector.coerceAtLeast(0))) {
            0 -> Place(w / 2, h + ch, smallW)
            1 -> Place(w + cardW, h * 0.42f, smallW)
            2 -> Place(w / 2, -ch, smallW)
            else -> Place(-cardW, h * 0.42f, smallW)
        }
        for (c in 0 until 40) if (c !in used && sprites[c].zone != Zone.GONE) send(c, target, false, Zone.GONE, 90)
        invalidate()
    }

    private fun drawCards(cv: Canvas) {
        val now = SystemClock.uptimeMillis()
        val g = game
        val topDeck = g.deck.firstOrNull()
        val move = pending
        val moving = sprites.indices.filter { !sprites[it].arrived(now) }.toHashSet()
        // prima le carte ferme, poi quelle in volo
        val visible = sprites.indices.filter { c ->
            val sp = sprites[c]
            c in moving || when (sp.zone) {
                Zone.GONE -> false
                Zone.DECK -> c == topDeck || (g is Briscola && c == g.deck.lastOrNull())
                else -> true
            }
        }.sortedWith(compareBy<Int> { if (it in moving) 1 else 0 }.thenBy { sprites[it].layer })
        for (c in visible) {
            val sp = sprites[c]
            val t = sp.progress(now)
            val place = sp.at(t)
            val lift = if (c in moving) 1f + 0.14f * sin(Math.PI * t).toFloat() else 1f
            val flip = sp.faceFrom != sp.faceGoal
            val squeeze = if (flip) abs(cos(Math.PI * t)).toFloat().coerceAtLeast(0.04f) else 1f
            val face = if (flip && t < 0.5f) sp.faceFrom else sp.faceGoal
            val cw = place.w * lift
            val r = RectF(place.x - cw / 2, place.y - cw * 0.825f, place.x + cw / 2, place.y + cw * 0.825f)
            cv.save()
            cv.rotate(place.angle, place.x, place.y)
            cv.scale(squeeze, 1f, place.x, place.y)
            if (face) art.draw(cv, c, r) else art.drawBack(cv, r)
            cv.restore()
            if (move != null && c !in moving && g is Scopa && (c in move.take || c == move.card)) highlight(cv, r)
        }
    }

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

        val g = game
        val team = if (mode.players == 4) "Voi" else "Tu"
        val other = if (mode.players == 4) "Loro" else "PC"
        val score = if (g is Briscola) "${mode.title}  ·  $team ${g.points[0]}  $other ${g.points[1]}"
        else "$team ${matchScore[0]}  $other ${matchScore[1]}  ·  scope ${(g as Scopa).scope[0]}-${g.scope[1]}"
        text(cv, score, w / 2, h * 0.045f, w * 0.042f, 0xFFFFE9A8.toInt())

        for (pl in 1 until mode.players) {
            val label = name(pl) + if (g.turn == pl && !g.over) " •" else ""
            when (seat(pl)) {
                2 -> text(cv, label, w / 2, h * 0.075f + smallW * 1.65f + w * 0.045f, w * 0.033f)
                1 -> text(cv, label, w - w * 0.02f, h * 0.285f, w * 0.033f, align = Paint.Align.RIGHT)
                else -> text(cv, label, w * 0.02f, h * 0.285f, w * 0.033f, align = Paint.Align.LEFT)
            }
        }
        val d = deckPlace()
        if (g is Briscola) {
            if (g.deck.isNotEmpty()) text(cv, "${g.deck.size} carte", d.x, d.y + d.w * 1.05f, w * 0.032f)
            text(cv, "Briscola: ${SUITS[g.trump]}", w * 0.5f, h * 0.60f + w * 0.01f, w * 0.033f, 0xFFFFE9A8.toInt())
        } else if (g.deck.isNotEmpty()) text(cv, "Mazzo: ${g.deck.size}", d.x, d.y + d.w * 1.1f, w * 0.032f)

        drawCards(cv)

        val turnText = if (message.isNotEmpty()) message
        else if (g.turn == 0 && !g.over && pending == null) "Tocca a te" else ""
        if (turnText.isNotEmpty()) text(cv, turnText, w / 2, h * 0.675f, w * 0.045f)

        val now = SystemClock.uptimeMillis()
        val since = now - bannerStart
        if (banner.isNotEmpty() && since < BANNER) {
            val grow = minOf(1f, since / 250f)
            val size = w * 0.17f * (grow + 0.25f * sin(Math.PI * grow).toFloat())
            text(cv, banner, w / 2 + 4, h * 0.45f + 4, size, 0x99000000.toInt())
            text(cv, banner, w / 2, h * 0.45f, size, 0xFFFFD33D.toInt())
        }
        if (now < animationEnd) postInvalidateOnAnimation()
    }

    private fun highlight(cv: Canvas, r: RectF) {
        p.style = Paint.Style.STROKE; p.strokeWidth = r.width() * 0.07f; p.color = 0xFFFFD33D.toInt()
        cv.drawRoundRect(r, r.width() * 0.09f, r.width() * 0.09f, p)
    }

    companion object { private const val BANNER = 1300L }
}
