package com.marco90.mltavolo

import android.content.Context
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Riassunto di fine mano, mostrato dalla schermata di vittoria. */
class EndInfo(
    val title: String,
    /** 1 vinta, -1 persa, 0 pari. */
    val result: Int,
    val matchOver: Boolean,
    val scoreTitle: String,
    val score: String,
    val rows: List<Pair<String, String>>
)

/** Il tavolo: disegna la partita, la anima e gestisce turni, computer e punteggi. */
class TableView(
    context: Context,
    private val mode: Mode,
    private val level: Int,
    private val art: CardArt,
    private val onResult: (Int) -> Unit, // 1 vinta, -1 persa, 0 pari
    private val onEnd: (EndInfo) -> Unit,
    private val onChoose: (List<Move>) -> Unit,
    private val onMenu: () -> Unit
) : View(context) {

    private val random = Random(System.nanoTime())
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val icons = Icons()
    lateinit var game: Game
        private set
    private var dealer = mode.players - 1
    private val matchScore = IntArray(2)
    /** Carte prese da ogni squadra in questa mano (per il mucchietto). */
    private val takenCount = IntArray(2)
    /** Mossa mostrata sul tavolo prima di essere applicata. */
    private var pending: Move? = null
    private var message = ""
    private var generation = 0
    private val sprites = Array(40) { Sprite() }
    private var animationEnd = 0L
    /** Posto di chi ha fatto l'ultima presa. */
    private var collector = 0
    private var banner = ""
    private var bannerStart = 0L
    private var turnStart = 0L
    /** Carta tenuta sotto il dito. */
    private var selected = -1
    private var selectedAt = 0L
    /** Carta che l'avversario sta per giocare. */
    private var raised = -1
    private var raisedAt = 0L
    private var choosing = false
    private val held = ArrayList<Runnable>()

    var motion = Ui.motion
        set(value) { field = value; invalidate() }

    /** Mentre è in pausa nessuna mossa va avanti. */
    var paused = false
        set(value) {
            if (field == value) return
            field = value
            if (!value) {
                val again = ArrayList(held)
                held.clear()
                again.forEach { main.postDelayed(it, 150) }
                invalidate()
            }
        }

    init { newHand(false) }

    fun newHand(newMatch: Boolean) {
        generation++
        main.removeCallbacksAndMessages(null)
        held.clear()
        if (newMatch) matchScore.fill(0)
        takenCount.fill(0)
        pending = null
        message = ""
        banner = ""
        selected = -1
        raised = -1
        choosing = false
        dealer = (dealer + 1) % mode.players
        val first = (dealer + 1) % mode.players
        game = if (mode.briscola) Briscola(mode).also { it.deal(first, random) }
        else Scopa(mode).also { it.deal(first, random) }
        turnStart = SystemClock.uptimeMillis()
        gather()
        arrange()
        next()
    }

    fun stop() {
        generation++
        main.removeCallbacksAndMessages(null)
        held.clear()
        worker.shutdownNow()
    }

    /** Millisecondi che mancano alla fine delle animazioni in corso. */
    private fun remaining() = (animationEnd - SystemClock.uptimeMillis()).coerceAtLeast(0)

    private fun later(delay: Long, action: () -> Unit) {
        val gen = generation
        val run = object : Runnable {
            override fun run() {
                if (gen != generation) return
                if (paused) held.add(this) else action()
            }
        }
        main.postDelayed(run, delay)
    }

    private fun next() {
        if (game.over) { later(remaining() + 450) { finishHand() }; return }
        if (game.turn == 0) return
        val gen = generation
        val snapshot = game.copy()
        worker.execute {
            val start = System.currentTimeMillis()
            val move = Ai.choose(snapshot, level)
            val spent = System.currentTimeMillis() - start
            main.post {
                if (gen == generation) later(maxOf(remaining() + 250, 500 - spent)) {
                    // l'avversario solleva la carta prima di lanciarla
                    if (motion.on) { raised = move.card; raisedAt = SystemClock.uptimeMillis(); invalidate() }
                    later(motion.time(200)) { show(move) }
                }
            }
        }
    }

    /** La carta vola sul tavolo, resta un momento (con la presa evidenziata), poi la mossa si applica. */
    private fun show(move: Move) {
        pending = move
        selected = -1
        raised = -1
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
            turnStart = SystemClock.uptimeMillis()
            if (((current as? Scopa)?.scope?.sum() ?: 0) > before) {
                banner = "Scopa!"
                message = who
                bannerStart = SystemClock.uptimeMillis()
                animationEnd = maxOf(animationEnd, bannerStart + BANNER)
                burst()
            }
            arrange()
            next()
        }
    }

    fun name(player: Int) = when {
        player == 0 -> "Tu"
        mode.players == 2 -> "Computer"
        player == 2 -> "Compagno"
        player == 1 -> "Destra"
        else -> "Sinistra"
    }

    private fun finishHand() {
        val g = game
        val four = mode.players == 4
        val team = if (four) "Voi" else "Tu"
        val other = if (four) "Loro" else "Computer"
        val info: EndInfo
        if (g is Briscola) {
            val result = g.points[0].compareTo(g.points[1]).coerceIn(-1, 1)
            info = EndInfo(
                if (result > 0) "Hai vinto!" else if (result < 0) "Hai perso" else "Pareggio",
                result, true,
                if (four) "Il vostro punteggio" else "Il tuo punteggio", "${g.points[0]}",
                listOf(other to "${g.points[1]}")
            )
        } else {
            val s = (g as Scopa).score()
            for (t in 0..1) matchScore[t] += s.total(t)
            val matchOver = matchScore.max() >= 11 && matchScore[0] != matchScore[1]
            val result = matchScore[0].compareTo(matchScore[1]).coerceIn(-1, 1)
            fun who(a: IntArray) = if (a[0] > a[1]) team else if (a[1] > a[0]) other else "nessuno"
            info = EndInfo(
                if (!matchOver) "Fine mano" else if (result > 0) "Hai vinto!" else "Hai perso",
                result, matchOver,
                "Totale $team - $other", "${matchScore[0]} - ${matchScore[1]}",
                listOf(
                    "Carte" to "${who(s.carte)} (${s.carte[0]}-${s.carte[1]})",
                    "Denari" to "${who(s.denari)} (${s.denari[0]}-${s.denari[1]})",
                    "Settebello" to if (s.settebello == 0) team else other,
                    "Primiera" to "${who(s.primiera)} (${s.primiera[0]}-${s.primiera[1]})",
                    "Scope" to "${s.scope[0]}-${s.scope[1]}",
                    "Questa mano" to "${s.total(0)}-${s.total(1)}"
                )
            )
        }
        if (info.matchOver) onResult(info.result)
        onEnd(info)
    }

    /* ---------- tocco ---------- */

    private val canPlay get() = !paused && !choosing && pending == null && !game.over && game.turn == 0 && remaining() == 0L

    /** La carta della mano sotto il punto, tenendo conto dell'inclinazione. */
    private fun hit(x: Float, y: Float): Int {
        var found = -1
        var top = -1
        for (c in game.hands[0]) {
            val g = sprites[c].goal
            val a = -g.angle * PI / 180
            val dx = x - g.x
            val dy = y - g.y
            val lx = dx * cos(a) - dy * sin(a)
            val ly = dx * sin(a) + dy * cos(a)
            if (abs(lx) <= g.w / 2 && abs(ly) <= g.w * 0.825f && sprites[c].layer > top) {
                found = c; top = sprites[c].layer
            }
        }
        return found
    }

    private fun select(card: Int) {
        if (card == selected) return
        selected = card
        selectedAt = SystemClock.uptimeMillis()
        invalidate()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (width == 0) return true
        val x = e.x - left0
        val menu = x < playW * 0.16f && e.y < playW * 0.16f
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> if (!menu) select(if (canPlay) hit(x, e.y) else -1)
            MotionEvent.ACTION_CANCEL -> select(-1)
            MotionEvent.ACTION_UP -> {
                if (menu) { select(-1); onMenu(); return true }
                val card = if (canPlay) hit(x, e.y) else -1
                if (card < 0) { select(-1); return true }
                val moves = game.legal().filter { it.card == card }
                if (moves.size == 1) show(moves[0])
                else if (moves.size > 1) {
                    select(card)
                    choosing = true
                    onChoose(moves)
                }
                performClick()
            }
        }
        return true
    }

    /** Risposta a "Cosa prendi?"; null se si cambia idea. */
    fun choose(move: Move?) {
        choosing = false
        if (move != null && game.turn == 0 && pending == null) show(move) else select(-1)
    }

    override fun performClick(): Boolean = super.performClick()

    /* ---------- misure ---------- */

    /** Il gioco resta sempre in verticale, anche su schermi larghi. */
    private val playW get() = minOf(width.toFloat(), height * 0.62f)
    private val left0 get() = (width - playW) / 2
    private val cardW get() = playW * 0.205f
    private val smallW get() = cardW * 0.55f
    private val handW get() = playW * 0.155f
    private val handTop: Float
        get() = height - (if (mode == Mode.SCOPONE) handW * 1.65f * 2.03f else cardW * 1.65f * 1.08f) - height * 0.012f
    private val myBadgeY get() = handTop - playW * 0.08f

    private fun seat(player: Int) = if (mode.players == 2) player * 2 else player

    private fun badgeX(seat: Int) = when (seat) { 0 -> playW * 0.19f; 1 -> playW * 0.895f; 2 -> playW * 0.5f; else -> playW * 0.105f }
    private fun badgeY(seat: Int) = when (seat) { 0 -> myBadgeY; 2 -> height * 0.11f; else -> height * 0.565f }

    private fun deckPlace(): Place {
        val w = playW
        val h = height.toFloat()
        return when (mode) {
            Mode.BRISCOLA2 -> Place(w * 0.19f, h * 0.43f, cardW * 0.9f)
            Mode.BRISCOLA4 -> Place(w * 0.22f, h * 0.28f, cardW * 0.62f)
            Mode.SCOPA -> Place(w * 0.14f, h * 0.25f, smallW)
            Mode.SCOPONE -> Place(w / 2, h * 0.42f, smallW)
        }
    }

    /* ---------- posizioni e animazioni ---------- */

    /** Mette tutte le carte coperte nel mazzo, pronte per la distribuzione. */
    private fun gather() {
        if (width == 0) return
        val d = deckPlace()
        sprites.forEach { it.set(d, false); it.zone = Zone.DECK }
        animationEnd = 0
    }

    /** Calcola dove deve stare ogni carta e avvia gli spostamenti. */
    private fun arrange(instant: Boolean = false) {
        if (width == 0) return
        val w = playW
        val h = height.toFloat()
        val g = game
        val move = pending
        val ch = cardW * 1.65f
        val now = SystemClock.uptimeMillis()
        val length = if (instant) 0L else motion.time(380)

        fun send(card: Int, to: Place, face: Boolean, zone: Zone, layer: Int, delay: Long = 0, curveX: Float = 0f, curveY: Float = 0f) {
            val sp = sprites[card]
            sp.layer = layer
            sp.zone = zone
            if (sp.goal == to && sp.faceGoal == face && !instant) return
            sp.moveTo(to, face, now + delay, length, now, curveX, curveY)
            if (length > 0) animationEnd = maxOf(animationEnd, now + delay + length)
        }

        val hands = g.hands.mapIndexed { p, hand -> hand.filter { !(move != null && g.turn == p && it == move.card) } }

        // prima di tutto: le carte prese volano da chi le ha vinte
        val used = (hands.flatten() + g.table + g.deck + listOfNotNull(move?.card)).toHashSet()
        val going = (0 until 40).filter { it !in used && sprites[it].zone != Zone.GONE }
        var collectTime = 0L
        if (going.isNotEmpty()) {
            val s = seat(collector.coerceAtLeast(0))
            val to = if (s == 0) Place(w * 0.87f, myBadgeY, smallW * 0.6f) else Place(badgeX(s), badgeY(s), smallW * 0.5f)
            takenCount[collector.coerceAtLeast(0) % 2] += going.size
            // passano tutte dal centro del gruppo, come raccolte con la mano
            var mx = 0f
            var my = 0f
            for (c in going) { mx += sprites[c].goal.x; my += sprites[c].goal.y }
            mx /= going.size; my /= going.size
            going.forEachIndexed { i, c ->
                val from = sprites[c].goal
                send(c, to, false, Zone.GONE, 90 + i, i * motion.time(35), mx - (from.x + to.x) / 2, my - (from.y + to.y) / 2)
            }
            collectTime = length * 3 / 4
        }

        // le mani, distribuite una carta a testa (nella briscola pesca per primo chi ha preso)
        var order = 0
        val step = motion.time(if (mode == Mode.SCOPONE) 40 else 110)
        val start = if (g is Briscola && going.isNotEmpty()) collector.coerceAtLeast(0) else 0
        for (i in 0 until 10) for (k in 0 until mode.players) {
            val p = (start + k) % mode.players
            val hand = hands[p]
            if (i >= hand.size) continue
            val c = hand[i]
            val dealt = sprites[c].zone == Zone.DECK
            val delay = if (dealt) collectTime + order++ * step else 0L
            if (p == 0) {
                val perRow = 5
                val hw = if (hand.size > 3) handW else cardW
                val hh = hw * 1.65f
                val rows = (hand.size + perRow - 1) / perRow
                val row = i / perRow
                val inRow = minOf(perRow, hand.size - row * perRow)
                val total = inRow * hw * 1.08f - hw * 0.08f
                val x = (w - total) / 2 + (i % perRow) * hw * 1.08f + hw / 2
                val off = i % perRow - (inRow - 1) / 2f // ventaglio
                val y = h - h * 0.012f - hh * 0.55f - (rows - row - 1) * hh * 1.0f + off * off * hh * 0.012f - hh * 0.04f
                send(c, Place(x, y, hw, off * if (rows > 1) 1.8f else 4f), true, Zone.HAND, 20 + i, delay, curveX = if (dealt) w * 0.06f else 0f)
            } else {
                val s = seat(p)
                val off = i - (hand.size - 1) / 2f
                // a mazzo finito le carte del compagno si scoprono, più grandi per leggerle
                val open = g.sees(0, p)
                val to = if (s == 2 && open) {
                    val ow = w * 0.14f
                    Place(w / 2 + off * ow * 1.08f, h * 0.145f + ow * 0.825f, ow)
                } else if (s == 2) {
                    Place(w / 2 + off * smallW * 0.4f, h * 0.145f + smallW * 0.825f - off * off * smallW * 0.012f, smallW, -off * 4f)
                } else {
                    val x = if (s == 1) w - smallW * 0.5f else smallW * 0.5f
                    Place(x, h * 0.30f + i * smallW * 0.27f + smallW * 0.825f, smallW, if (s == 1) -90f + off * 3f else 90f - off * 3f)
                }
                send(c, to, open, Zone.HAND, 20 + i, delay)
            }
        }

        // il tavolo
        if (g is Briscola) {
            val played = g.table + listOfNotNull(move?.card)
            val leader = (g.turn - g.table.size + mode.players) % mode.players
            played.forEachIndexed { i, c ->
                val cx = if (mode.players == 2) w * 0.63f else w * 0.53f
                val cy = h * 0.43f
                val s = seat((leader + i) % mode.players)
                val (dx, dy) = when (s) {
                    0 -> 0f to ch * .40f
                    1 -> cardW * .85f to 0f
                    2 -> 0f to -ch * .40f
                    else -> -cardW * .85f to 0f
                }
                val tilt = ((c * 7) % 9 - 4).toFloat()
                send(c, Place(cx + dx, cy + dy, cardW, tilt), true, Zone.TABLE, 40 + i, curveX = if (s % 2 == 0) w * 0.08f else 0f)
            }
        } else {
            val cards = g.table
            val tw = w * if (cards.size > 8) 0.13f else 0.155f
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
            if (move != null) send(move.card, Place(w / 2, h * 0.64f - th * 0.65f, tw * 1.08f), true, Zone.TABLE, 80, curveX = w * 0.08f)
        }

        // il mazzo, con la briscola scoperta sotto
        val d = deckPlace()
        g.deck.forEachIndexed { i, c ->
            if (g is Briscola && i == g.deck.lastIndex)
                send(c, Place(d.x + d.w * 0.55f, d.y + d.w * 0.1f, d.w, 90f), true, Zone.DECK, 1)
            else send(c, d, false, Zone.DECK, 2)
        }
        invalidate()
    }

    /* ---------- disegno ---------- */

    private var table: Bitmap? = null
    private var faces: FaceCache? = null

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (w == 0 || h == 0) return
        table = paintTable(w, h)
        val cache = FaceCache(context.applicationContext, art.deck, art.back, (cardW * 1.1f).toInt().coerceAtLeast(8))
        faces = cache
        if (!worker.isShutdown) worker.execute { cache.prepare() }
        if (oldw == 0) { gather(); arrange() } // primo disegno: le carte partono dal mazzo
        else arrange(true) // cambio di dimensioni: le carte vanno subito al loro posto
    }

    /** Ridisegna il tavolo dopo un cambio di tema. */
    fun repaint() {
        if (width > 0 && height > 0) table = paintTable(width, height)
        invalidate()
    }

    /** Il tavolo di legno e panno si disegna una volta sola. */
    private fun paintTable(vw: Int, vh: Int): Bitmap {
        val pal = Ui.pal
        val bmp = Bitmap.createBitmap(vw, vh, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val q = Paint(Paint.ANTI_ALIAS_FLAG)
        q.shader = LinearGradient(0f, 0f, 0f, vh.toFloat(),
            if (pal.dark) 0xFF2A1A10.toInt() else 0xFFE9DDC0.toInt(), if (pal.dark) 0xFF0D0805.toInt() else 0xFFCBB78C.toInt(), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, vw.toFloat(), vh.toFloat(), q)
        val w = playW
        val x = left0
        val outer = RectF(x + w * 0.008f, vh * 0.055f, x + w * 0.992f, vh * 0.975f)
        val rad = w * 0.36f
        q.shader = null
        q.color = 0x66000000
        cv.drawRoundRect(outer.left, outer.top + w * 0.02f, outer.right, outer.bottom + w * 0.02f, rad, rad, q)
        q.shader = LinearGradient(outer.left, outer.top, outer.right, outer.bottom,
            intArrayOf(0xFF8A5530.toInt(), 0xFF4A2812.toInt(), 0xFF7C4A27.toInt(), 0xFF3A1E0D.toInt()), null, Shader.TileMode.CLAMP)
        cv.drawRoundRect(outer, rad, rad, q)
        val rim = w * 0.042f
        val inner = RectF(outer.left + rim, outer.top + rim, outer.right - rim, outer.bottom - rim)
        q.shader = RadialGradient(x + w / 2, vh * 0.45f, vh * 0.5f, pal.feltIn, pal.feltOut, Shader.TileMode.CLAMP)
        cv.drawRoundRect(inner, rad - rim, rad - rim, q)
        cv.drawRoundRect(inner, rad - rim, rad - rim, grainPaint())
        q.shader = null
        q.style = Paint.Style.STROKE
        q.strokeWidth = w * 0.006f
        q.color = Palette.GOLD_DEEP
        cv.drawRoundRect(inner, rad - rim, rad - rim, q)
        q.strokeWidth = w * 0.002f
        q.color = 0x44F3CF7A
        val g = w * 0.035f
        cv.drawRoundRect(inner.left + g, inner.top + g, inner.right - g, inner.bottom - g, rad - rim - g, rad - rim - g, q)
        return bmp
    }

    private val order = IntArray(40)
    private val keys = IntArray(40)
    private val r = RectF()
    private val camera = Camera()
    private val matrix3d = Matrix()

    private fun drawCards(cv: Canvas, now: Long) {
        val g = game
        val cache = faces ?: return
        val topDeck = if (g.deck.isEmpty()) -1 else g.deck[0]
        val trumpUnder = if (g is Briscola && g.deck.isNotEmpty()) g.deck[g.deck.size - 1] else -1
        val move = pending
        // ordine di disegno: prima le carte ferme, poi quelle in volo
        var n = 0
        for (c in 0 until 40) {
            val sp = sprites[c]
            sp.update(now)
            val moving = !sp.arrived(now)
            val show = moving || when (sp.zone) {
                Zone.GONE -> false
                Zone.DECK -> c == topDeck || c == trumpUnder
                else -> true
            }
            if (!show) continue
            val key = sp.layer + if (moving && sp.t > 0f) 1000 else 0
            var i = n++
            while (i > 0 && keys[i - 1] > key) { keys[i] = keys[i - 1]; order[i] = order[i - 1]; i-- }
            keys[i] = key
            order[i] = c
        }
        val selectedMoves = if (selected >= 0 && g is Scopa && g.turn == 0) takes else null
        for (k in 0 until n) {
            val c = order[k]
            val sp = sprites[c]
            val t = sp.t
            val moving = !sp.arrived(now) && t > 0f
            val air = if (moving) sin(PI * t).toFloat() else 0f
            var x = sp.x
            var y = sp.y
            var lift = 1f + (if (motion.rich) 0.2f else 0.12f) * air
            val mine = c == selected
            val theirs = c == raised
            var rise = 0f
            if (mine || theirs) {
                rise = if (motion.on) ((now - (if (mine) selectedAt else raisedAt)) / 130f).coerceIn(0f, 1f) else 1f
                lift += 0.1f * rise
                if (mine) y -= sp.w * 0.35f * rise
                else when (seat(g.turn)) { 1 -> x -= sp.w * 0.35f * rise; 3 -> x += sp.w * 0.35f * rise; else -> y += sp.w * 0.35f * rise }
            }
            // chi deve giocare muove un po' le carte
            if (motion.rich && !moving && sp.zone == Zone.HAND && g.turn != 0 && pending == null && !g.over && c in g.hands[g.turn])
                y += sin(now / 260.0 + c).toFloat() * sp.w * 0.035f

            val flip = sp.faceFrom != sp.faceGoal
            val face = if (flip && t < 0.5f) sp.faceFrom else sp.faceGoal
            val cw = sp.w * lift
            r.set(x - cw / 2, y - cw * 0.825f, x + cw / 2, y + cw * 0.825f)
            cv.save()
            cv.rotate(sp.angle, x, y)
            if (air > 0.05f || mine) { // l'ombra si allontana quando la carta è in aria
                val d = cw * 0.16f * maxOf(air, rise)
                p.style = Paint.Style.FILL; p.color = 0x44000000
                cv.drawRoundRect(r.left + d, r.top + d * 1.4f, r.right + d, r.bottom + d * 1.4f, cw * 0.09f, cw * 0.09f, p)
            }
            if (flip && moving) {
                if (motion.rich) { // rotazione in tre dimensioni
                    camera.save()
                    camera.rotateY(if (t < 0.5f) t * 180f else (t - 1f) * 180f)
                    camera.getMatrix(matrix3d)
                    camera.restore()
                    matrix3d.preTranslate(-x, -y)
                    matrix3d.postTranslate(x, y)
                    cv.concat(matrix3d)
                } else cv.scale(abs(cos(PI * t)).toFloat().coerceAtLeast(0.04f), 1f, x, y)
            }
            cache.draw(cv, if (face) c else 40, r)
            if (mine) glow(cv, r, rise)
            else if (selectedMoves != null && c in selectedMoves) glow(cv, r, 0.7f)
            else if (move != null && !moving && g is Scopa && (c == move.card || c in move.take))
                glow(cv, r, if (motion.on) 0.75f + 0.25f * sin(now / 110.0).toFloat() else 1f)
            cv.restore()
        }
    }

    /** Le carte che la carta toccata potrebbe prendere. */
    private val takes = HashSet<Int>()
    private var takesFor = -1

    private fun refreshTakes() {
        if (takesFor == selected) return
        takesFor = selected
        takes.clear()
        if (selected >= 0 && game.turn == 0 && !game.over)
            for (m in game.legal()) if (m.card == selected) takes.addAll(m.take)
    }

    private fun glow(cv: Canvas, r: RectF, strength: Float) {
        p.style = Paint.Style.STROKE; p.color = Palette.GOLD
        val rad = r.width() * 0.09f
        p.strokeWidth = r.width() * 0.16f; p.alpha = (70 * strength).toInt()
        cv.drawRoundRect(r, rad, rad, p)
        p.strokeWidth = r.width() * 0.05f; p.alpha = (255 * strength).toInt()
        cv.drawRoundRect(r, rad, rad, p)
        p.alpha = 255
    }

    private fun text(cv: Canvas, s: String, x: Float, y: Float, size: Float, color: Int = Palette.CREAM, align: Paint.Align = Paint.Align.CENTER, room: Float = 0f) {
        p.style = Paint.Style.FILL; p.color = color; p.textSize = size; p.textAlign = align; p.typeface = MEDIUM_BOLD
        if (room > 0f) { val wide = p.measureText(s); if (wide > room) p.textSize = size * room / wide }
        cv.drawText(s, x, y, p)
    }

    private val box = RectF()
    private fun plate(cv: Canvas, left: Float, top: Float, right: Float, bottom: Float, rad: Float, on: Boolean) {
        box.set(left, top, right, bottom)
        p.style = Paint.Style.FILL; p.color = 0xE6082616.toInt()
        cv.drawRoundRect(box, rad, rad, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = playW * 0.004f; p.color = if (on) Palette.GOLD else 0x66F3CF7A
        cv.drawRoundRect(box, rad, rad, p)
    }

    private fun avatar(cv: Canvas, player: Int, x: Float, y: Float, radius: Float) {
        p.style = Paint.Style.FILL; p.color = if (player == 0) 0xFF1D4E89.toInt() else if (mode.players == 4 && player == 2) 0xFF1F7A55.toInt() else 0xFF2C3E57.toInt()
        cv.drawCircle(x, y, radius, p)
        p.color = 0xFFE9EEF5.toInt()
        if (player == 0 || (mode.players == 4 && player == 2)) { // persona
            cv.drawCircle(x, y - radius * 0.22f, radius * 0.32f, p)
            box.set(x - radius * 0.55f, y + radius * 0.18f, x + radius * 0.55f, y + radius * 1.0f)
            cv.drawArc(box, 180f, 180f, true, p)
        } else { // robot
            cv.drawRoundRect(x - radius * 0.55f, y - radius * 0.3f, x + radius * 0.55f, y + radius * 0.48f, radius * 0.25f, radius * 0.25f, p)
            cv.drawCircle(x, y - radius * 0.55f, radius * 0.1f, p)
            p.strokeWidth = radius * 0.09f
            cv.drawLine(x, y - radius * 0.5f, x, y - radius * 0.3f, p)
            p.color = 0xFF0E2233.toInt()
            cv.drawRoundRect(x - radius * 0.42f, y - radius * 0.17f, x + radius * 0.42f, y + radius * 0.26f, radius * 0.18f, radius * 0.18f, p)
            p.color = 0xFF5CE1F0.toInt()
            cv.drawCircle(x - radius * 0.18f, y + radius * 0.04f, radius * 0.09f, p)
            cv.drawCircle(x + radius * 0.18f, y + radius * 0.04f, radius * 0.09f, p)
        }
    }

    /** Numeri già scritti, per non creare testi a ogni fotogramma. */
    private val numbers = Array(121) { it.toString() }
    private fun score(player: Int): String {
        val g = game
        val v = if (g is Briscola) g.points[player % 2] else matchScore[player % 2]
        return numbers[v.coerceIn(0, 120)]
    }

    private fun badge(cv: Canvas, player: Int, now: Long) {
        val w = playW
        val s = seat(player)
        val x = badgeX(s)
        val y = badgeY(s)
        val rad = w * 0.06f
        val on = game.turn == player && !game.over
        val vertical = s % 2 == 1
        if (vertical) {
            plate(cv, x - w * 0.09f, y + rad * 0.7f, x + w * 0.09f, y + rad + w * 0.085f, w * 0.025f, on)
            text(cv, name(player), x, y + rad + w * 0.035f, w * 0.029f, room = w * 0.16f)
            text(cv, score(player), x, y + rad + w * 0.073f, w * 0.036f, Palette.GOLD)
        } else {
            plate(cv, x, y - w * 0.047f, x + w * 0.26f, y + w * 0.047f, w * 0.047f, on)
            text(cv, name(player), x + rad + w * 0.022f, y - w * 0.006f, w * 0.031f, align = Paint.Align.LEFT, room = w * 0.155f)
            text(cv, score(player), x + rad + w * 0.022f, y + w * 0.036f, w * 0.038f, Palette.GOLD, Paint.Align.LEFT)
        }
        if (on) { // anello che pulsa attorno a chi deve giocare
            val beat = if (motion.on) ((now - turnStart) % 1100) / 1100f else 0f
            p.style = Paint.Style.STROKE; p.color = 0xFF4BE06A.toInt()
            p.strokeWidth = w * 0.009f
            cv.drawCircle(x, y, rad + w * 0.009f, p)
            if (motion.on) {
                p.alpha = (180 * (1f - beat)).toInt()
                cv.drawCircle(x, y, rad + w * 0.012f + beat * w * 0.035f, p)
                p.alpha = 255
            }
        } else {
            p.style = Paint.Style.STROKE; p.color = Palette.GOLD_DEEP; p.strokeWidth = w * 0.006f
            cv.drawCircle(x, y, rad, p)
        }
        avatar(cv, player, x, y, rad * 0.93f)
        // puntini mentre il computer pensa
        if (on && player != 0 && pending == null) {
            p.style = Paint.Style.FILL; p.color = Palette.CREAM
            val dy = if (s == 2) y - rad - w * 0.006f else y - rad - w * 0.03f
            val dx = if (s == 2) x + w * 0.305f else x
            for (i in -1..1) {
                val jump = if (motion.on) maxOf(0.0, sin(now / 160.0 - i * 1.1)).toFloat() else 0f
                cv.drawCircle(dx + i * w * 0.028f, (if (s == 2) y else dy) - jump * w * 0.016f, w * 0.009f, p)
            }
        }
    }

    private fun turnText() = if (game.over) "Fine mano" else when (game.turn) {
        0 -> "Tocca a te"
        else -> TURN[if (mode.players == 2) 0 else game.turn]
    }

    private fun hud(cv: Canvas, now: Long) {
        val w = playW
        // menu
        plate(cv, w * 0.035f, w * 0.03f, w * 0.135f, w * 0.13f, w * 0.05f, false)
        icons.draw(cv, Icon.MENU, w * 0.085f, w * 0.08f, w * 0.055f, Palette.CREAM)
        // turno
        val slide = if (motion.on) (1f - ((now - turnStart) / 250f).coerceIn(0f, 1f)) * w * 0.12f else 0f
        plate(cv, w * 0.56f + slide, w * 0.04f, w * 0.965f + slide, w * 0.12f, w * 0.04f, game.turn == 0)
        p.style = Paint.Style.FILL; p.color = if (game.turn == 0) 0xFF4BE06A.toInt() else Palette.GOLD
        cv.drawCircle(w * 0.605f + slide, w * 0.08f, w * 0.014f, p)
        text(cv, turnText(), w * 0.78f + slide, w * 0.093f, w * 0.034f, room = w * 0.3f)
        for (pl in 0 until mode.players) badge(cv, pl, now)
        // le carte che hai preso
        val px = w * 0.87f
        plate(cv, px - w * 0.075f, myBadgeY - w * 0.05f, px + w * 0.075f, myBadgeY + w * 0.05f, w * 0.025f, false)
        icons.draw(cv, Icon.CARDS, px - w * 0.025f, myBadgeY, w * 0.06f, Palette.GOLD)
        text(cv, numbers[takenCount[0].coerceIn(0, 120)], px + w * 0.038f, myBadgeY + w * 0.013f, w * 0.036f)
    }

    private var scopeText = ""
    private var scopeKey = -1

    override fun onDraw(cv: Canvas) {
        val w = playW
        val h = height.toFloat()
        val now = SystemClock.uptimeMillis()
        table?.let { cv.drawBitmap(it, 0f, 0f, null) }
        cv.save()
        cv.translate(left0, 0f)
        val g = game
        val d = deckPlace()
        text(cv, mode.title, w / 2, h * 0.595f, w * 0.03f, if (Ui.pal.dark) 0x77FFF3D6 else 0x9917402A.toInt())
        if (g is Briscola) {
            if (g.deck.isNotEmpty()) {
                text(cv, numbers[g.deck.size], d.x, d.y + d.w * 1.08f, w * 0.034f, Ui.pal.onFelt)
                // spessore del mazzo
                for (i in minOf(3, g.deck.size / 5) downTo 1) {
                    r.set(d.x - d.w / 2 - i * 3, d.y - d.w * 0.825f - i * 3, d.x + d.w / 2 - i * 3, d.y + d.w * 0.825f - i * 3)
                    faces?.draw(cv, 40, r)
                }
            }
            text(cv, TRUMPS[g.trump], w * 0.5f, h * 0.622f, w * 0.033f, if (Ui.pal.dark) Palette.GOLD else 0xFF7A561A.toInt())
        } else {
            val s = g as Scopa
            if (s.deck.isNotEmpty()) text(cv, numbers[s.deck.size], d.x, d.y + d.w * 1.15f, w * 0.034f, Ui.pal.onFelt)
            val key = s.scope[0] * 100 + s.scope[1]
            if (key != scopeKey) { scopeKey = key; scopeText = "Scope ${s.scope[0]} - ${s.scope[1]}" }
            text(cv, scopeText, w * 0.5f, h * 0.622f, w * 0.033f, if (Ui.pal.dark) Palette.GOLD else 0xFF7A561A.toInt())
        }

        hud(cv, now)
        refreshTakes()
        drawCards(cv, now)

        if (message.isNotEmpty()) {
            plate(cv, w * 0.14f, h * 0.648f - w * 0.052f, w * 0.86f, h * 0.648f + w * 0.022f, w * 0.037f, true)
            text(cv, message, w / 2, h * 0.648f, w * 0.037f, room = w * 0.66f)
        }

        val since = now - bannerStart
        if (banner.isNotEmpty() && since < BANNER) {
            val grow = if (motion.on) minOf(1f, since / 280f) else 1f
            val size = w * 0.19f * (grow + 0.3f * sin(PI * grow).toFloat())
            drawSparks(cv, since)
            p.typeface = SERIF_TITLE; p.textAlign = Paint.Align.CENTER; p.textSize = size
            p.style = Paint.Style.STROKE; p.strokeWidth = size * 0.11f; p.color = 0xFF10281A.toInt()
            cv.drawText(banner, w / 2, h * 0.45f, p)
            p.style = Paint.Style.FILL; p.color = Palette.GOLD
            cv.drawText(banner, w / 2, h * 0.45f, p)
        }
        cv.restore()

        if (paused) return
        if (now < animationEnd || (motion.on && (selected >= 0 || raised >= 0 || pending != null))) postInvalidateOnAnimation()
        // l'indicatore del turno non ha bisogno di tutti i fotogrammi
        else if (motion.on && !g.over) postInvalidateDelayed(if (motion.rich) 16L else 33L)
    }

    /* ---------- scintille della scopa ---------- */

    private val sparkX = FloatArray(36)
    private val sparkY = FloatArray(36)

    private fun burst() {
        for (i in sparkX.indices) {
            val a = random.nextFloat() * 2 * PI
            val v = 0.25f + random.nextFloat() * 0.3f
            sparkX[i] = (cos(a) * v).toFloat()
            sparkY[i] = (sin(a) * v).toFloat()
        }
    }

    private fun drawSparks(cv: Canvas, since: Long) {
        if (!motion.rich) return
        val t = since / BANNER.toFloat()
        val w = playW
        p.style = Paint.Style.FILL; p.color = Palette.GOLD; p.alpha = (255 * (1f - t)).toInt()
        val reach = 1f - (1f - t) * (1f - t)
        for (i in sparkX.indices) cv.drawCircle(
            w / 2 + sparkX[i] * w * 1.3f * reach, height * 0.43f + sparkY[i] * w * 1.3f * reach + t * t * w * 0.2f,
            w * 0.012f * (1f - t * 0.6f), p)
        p.alpha = 255
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        selected = -1
    }

    companion object {
        private const val BANNER = 1300L
        private val TURN = listOf("Turno: Computer", "Turno: Destra", "Turno: Compagno", "Turno: Sinistra")
        private val TRUMPS = SUITS.map { "Briscola: $it" }
    }
}
