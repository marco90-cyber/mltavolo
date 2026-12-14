package com.marco90.mltavolo

import kotlin.random.Random

/* Carta = 0..39. Seme: 0 denari, 1 coppe, 2 spade, 3 bastoni. Valore: 1..10 (8 fante, 9 cavallo, 10 re). */
fun suitOf(c: Int) = c / 10
fun valueOf(c: Int) = c % 10 + 1
val SUITS = listOf("denari", "coppe", "spade", "bastoni")
fun cardName(c: Int): String {
    val v = when (valueOf(c)) { 1 -> "Asso"; 8 -> "Fante"; 9 -> "Cavallo"; 10 -> "Re"; else -> valueOf(c).toString() }
    return "$v di ${SUITS[suitOf(c)]}"
}

enum class Mode(val title: String, val players: Int, val briscola: Boolean) {
    BRISCOLA2("Briscola a 2", 2, true),
    BRISCOLA4("Briscola a 4", 4, true),
    SCOPA("Scopa", 2, false),
    SCOPONE("Scopone scientifico", 4, false)
}

data class Move(val card: Int, val take: List<Int> = emptyList())

/** Una mano. Le squadre sono posto % 2: il giocatore umano è il posto 0 (squadra 0). */
abstract class Game(val mode: Mode) {
    val hands = List(mode.players) { mutableListOf<Int>() }
    var deck = mutableListOf<Int>()
    val table = mutableListOf<Int>()
    var turn = 0
    /** Carte già uscite, visibili a tutti. */
    val seen = mutableSetOf<Int>()

    abstract val over: Boolean
    abstract fun legal(): List<Move>
    abstract fun play(m: Move)
    abstract fun copy(): Game
    /** Vantaggio della squadra 0 a fine mano (o stima a mano in corso). */
    abstract fun margin(): Double
    abstract fun greedy(r: Random): Move
    /** Carta che tutti conoscono anche se non è ancora uscita (la briscola scoperta). */
    open val openCard: Int get() = -1
    /** Il giocatore [viewer] può vedere la mano di [player]? */
    open fun sees(viewer: Int, player: Int) = viewer == player

    protected fun copyInto(g: Game) {
        hands.forEachIndexed { i, h -> g.hands[i].clear(); g.hands[i].addAll(h) }
        g.deck = deck.toMutableList()
        g.table.clear(); g.table.addAll(table)
        g.turn = turn
        g.seen.clear(); g.seen.addAll(seen)
    }

    /** Ridistribuisce a caso le carte che [viewer] non può vedere: il computer non sbircia. */
    fun determinize(viewer: Int, r: Random): Game {
        val g = copy()
        val fixed = openCard
        val hidden = mutableListOf<Int>()
        for (p in 0 until mode.players) if (!sees(viewer, p)) hidden += g.hands[p].filter { it != fixed }
        hidden += g.deck.filter { it != fixed }
        hidden.shuffle(r)
        var i = 0
        for (p in 0 until mode.players) if (!sees(viewer, p)) {
            val h = g.hands[p]
            for (k in h.indices) if (h[k] != fixed) h[k] = hidden[i++]
        }
        for (k in g.deck.indices) if (g.deck[k] != fixed) g.deck[k] = hidden[i++]
        return g
    }
}

/* ---------------- BRISCOLA ---------------- */

fun briscolaPoints(c: Int) = when (valueOf(c)) { 1 -> 11; 3 -> 10; 10 -> 4; 9 -> 3; 8 -> 2; else -> 0 }
fun briscolaRank(c: Int) = when (valueOf(c)) { 1 -> 9; 3 -> 8; 10 -> 7; 9 -> 6; 8 -> 5; 7 -> 4; 6 -> 3; 5 -> 2; 4 -> 1; else -> 0 }

class Briscola(mode: Mode) : Game(mode) {
    var trumpCard = 0
    val trump get() = suitOf(trumpCard)
    val points = IntArray(2)
    var lastWinner = -1
    override val openCard get() = trumpCard
    /** A 4, all'ultima carta, i compagni se le mostrano. */
    override fun sees(viewer: Int, player: Int) =
        viewer == player ||
            (mode.players == 4 && deck.isEmpty() && hands.all { it.size <= 1 } && viewer % 2 == player % 2)

    fun deal(first: Int, r: Random) {
        deck = (0 until 40).shuffled(r).toMutableList()
        repeat(3) { for (p in 0 until mode.players) hands[p].add(deck.removeAt(0)) }
        trumpCard = deck.removeAt(0)
        deck.add(trumpCard) // ultima da pescare
        turn = first
    }

    override val over get() = hands.all { it.isEmpty() } && table.isEmpty()
    override fun legal() = hands[turn].map { Move(it) }

    /** Indice, nella presa, della carta che sta vincendo. */
    fun best(cards: List<Int>): Int {
        var b = 0
        for (i in 1 until cards.size) {
            val c = cards[i]
            val w = cards[b]
            if (suitOf(c) == suitOf(w)) { if (briscolaRank(c) > briscolaRank(w)) b = i }
            else if (suitOf(c) == trump) b = i
        }
        return b
    }

    override fun play(m: Move) {
        hands[turn].remove(m.card)
        table.add(m.card)
        seen.add(m.card)
        if (table.size < mode.players) { turn = (turn + 1) % mode.players; return }
        val leader = (turn + 1) % mode.players
        val win = (leader + best(table)) % mode.players
        points[win % 2] += table.sumOf { briscolaPoints(it) }
        table.clear()
        lastWinner = win
        if (deck.isNotEmpty()) for (k in 0 until mode.players) hands[(win + k) % mode.players].add(deck.removeAt(0))
        turn = win
    }

    override fun copy(): Game = Briscola(mode).also {
        copyInto(it); it.trumpCard = trumpCard
        points.copyInto(it.points); it.lastWinner = lastWinner
    }

    override fun margin() = (points[0] - points[1]).toDouble()

    override fun greedy(r: Random): Move {
        val h = hands[turn]
        fun cost(c: Int) = briscolaPoints(c) * 2 + briscolaRank(c) + if (suitOf(c) == trump) 12 else 0
        val low = h.minByOrNull { cost(it) }!!
        if (table.isEmpty()) return Move(low)
        val bestIdx = best(table)
        val partnerWins = mode.players == 4 && (table.size - bestIdx) == 2
        val value = table.sumOf { briscolaPoints(it) }
        if (partnerWins) {
            // carica il compagno senza sprecare briscole
            val load = h.filter { suitOf(it) != trump }.maxByOrNull { briscolaPoints(it) }
            return Move(if (load != null && briscolaPoints(load) > 0) load else low)
        }
        val winners = h.filter { best(table + it) == table.size }
        val cheap = winners.minByOrNull { if (suitOf(it) == trump) 100 + cost(it) else -briscolaPoints(it) }
        if (cheap != null) {
            val spendsTrump = suitOf(cheap) == trump
            if (!spendsTrump || value >= 10 || briscolaPoints(low) >= 4) return Move(cheap)
        }
        return Move(low)
    }
}

/* ---------------- SCOPA / SCOPONE ---------------- */

fun primieraValue(c: Int) = when (valueOf(c)) { 7 -> 21; 6 -> 18; 1 -> 16; 5 -> 15; 4 -> 14; 3 -> 13; 2 -> 12; else -> 10 }
const val SETTEBELLO = 6

/** Prese possibili: una carta di pari valore ha la precedenza sulle somme. */
fun captures(card: Int, table: List<Int>): List<List<Int>> {
    val v = valueOf(card)
    val singles = table.filter { valueOf(it) == v }
    if (singles.isNotEmpty()) return singles.map { listOf(it) }
    val out = mutableListOf<List<Int>>()
    fun rec(start: Int, sum: Int, acc: List<Int>) {
        for (i in start until table.size) {
            val s = sum + valueOf(table[i])
            if (s == v) out.add(acc + table[i])
            else if (s < v) rec(i + 1, s, acc + table[i])
        }
    }
    rec(0, 0, emptyList())
    return out
}

data class Score(val carte: IntArray, val denari: IntArray, val settebello: Int, val primiera: IntArray, val scope: IntArray) {
    fun total(team: Int): Int {
        val o = 1 - team
        var t = scope[team]
        if (carte[team] > carte[o]) t++
        if (denari[team] > denari[o]) t++
        if (settebello == team) t++
        if (primiera[team] > primiera[o]) t++
        return t
    }
}

class Scopa(mode: Mode) : Game(mode) {
    val taken = List(2) { mutableListOf<Int>() }
    val scope = IntArray(2)
    var lastTaker = -1

    fun deal(first: Int, r: Random) {
        do {
            deck = (0 until 40).shuffled(r).toMutableList()
            table.clear()
            if (mode == Mode.SCOPA) repeat(4) { table.add(deck.removeAt(0)) }
        } while (table.count { valueOf(it) == 10 } >= 3)
        seen.addAll(table)
        hands.forEach { it.clear() }
        refill(first)
        turn = first
    }

    private fun refill(first: Int) {
        val n = if (mode == Mode.SCOPONE) 10 else 3
        for (k in 0 until mode.players) {
            val h = hands[(first + k) % mode.players]
            repeat(n) { if (deck.isNotEmpty()) h.add(deck.removeAt(0)) }
        }
    }

    override val over get() = deck.isEmpty() && hands.all { it.isEmpty() }

    override fun legal(): List<Move> = hands[turn].flatMap { c ->
        val caps = captures(c, table)
        if (caps.isEmpty()) listOf(Move(c)) else caps.map { Move(c, it) }
    }

    override fun play(m: Move) {
        val player = turn
        val team = player % 2
        hands[player].remove(m.card)
        seen.add(m.card)
        val last = deck.isEmpty() && hands.all { it.isEmpty() }
        if (m.take.isEmpty()) table.add(m.card) else {
            table.removeAll(m.take)
            taken[team].add(m.card)
            taken[team].addAll(m.take)
            lastTaker = team
            if (table.isEmpty() && !last) scope[team]++
        }
        turn = (player + 1) % mode.players
        if (hands.all { it.isEmpty() }) {
            if (deck.isNotEmpty()) refill(turn)
            else if (lastTaker >= 0) { taken[lastTaker].addAll(table); table.clear() }
        }
    }

    fun score(): Score {
        val prim = IntArray(2) { t ->
            val best = (0..3).map { s -> taken[t].filter { suitOf(it) == s }.maxOfOrNull { primieraValue(it) } ?: 0 }
            if (best.any { it == 0 }) 0 else best.sum()
        }
        return Score(
            IntArray(2) { taken[it].size },
            IntArray(2) { t -> taken[t].count { suitOf(it) == 0 } },
            (0..1).firstOrNull { SETTEBELLO in taken[it] } ?: -1,
            prim, scope.clone()
        )
    }

    override fun copy(): Game = Scopa(mode).also {
        copyInto(it)
        for (t in 0..1) it.taken[t].addAll(taken[t])
        scope.copyInto(it.scope); it.lastTaker = lastTaker
    }

    override fun margin(): Double {
        val s = score()
        var m = (s.total(0) - s.total(1)).toDouble()
        // piccolo premio per carte, denari e sette, utile a distinguere mosse alla pari
        fun w(t: Int) = taken[t].sumOf { c -> 1.0 + (if (suitOf(c) == 0) 1.0 else 0.0) + (if (valueOf(c) == 7) 1.5 else 0.0) }
        m += (w(0) - w(1)) * 0.02
        return m
    }

    private fun worth(c: Int): Double =
        1.0 + (if (suitOf(c) == 0) 2.0 else 0.0) + (if (c == SETTEBELLO) 8.0 else 0.0) + primieraValue(c) / 8.0

    override fun greedy(r: Random): Move = legal().maxByOrNull { m ->
        var v: Double
        val after: List<Int>
        if (m.take.isEmpty()) {
            after = table + m.card
            v = -worth(m.card) * 0.6
        } else {
            after = table - m.take.toSet()
            v = (m.take + m.card).sumOf { worth(it) }
            if (after.isEmpty()) v += 12.0
        }
        // evita di lasciare una somma che permette la scopa
        val sum = after.sumOf { valueOf(it) }
        if (after.isNotEmpty() && sum <= 10) v -= 5.0
        v + r.nextDouble() * 0.01
    }!!
}

/* ---------------- COMPUTER ---------------- */

object Ai {
    const val EASY = 0
    const val MEDIUM = 1
    const val HARD = 2
    val NAMES = listOf("Facile", "Medio", "Difficile")

    fun choose(g: Game, level: Int, r: Random = Random.Default, budgetMs: Long = 600): Move {
        val moves = g.legal()
        if (moves.size == 1) return moves[0]
        return when (level) {
            EASY -> if (r.nextInt(3) == 0) g.greedy(r) else moves[r.nextInt(moves.size)]
            MEDIUM -> g.greedy(r)
            else -> search(g, moves, r, budgetMs)
        }
    }

    /** Monte Carlo: immagina molte distribuzioni delle carte coperte e gioca fino in fondo. */
    private fun search(g: Game, moves: List<Move>, r: Random, budgetMs: Long): Move {
        val me = g.turn
        val sign = if (me % 2 == 0) 1.0 else -1.0
        val total = DoubleArray(moves.size)
        val end = System.nanoTime() + budgetMs * 1_000_000
        var rounds = 0
        while (rounds < 8 || (rounds < 400 && System.nanoTime() < end)) {
            val world = g.determinize(me, r)
            moves.forEachIndexed { i, m ->
                val sim = world.copy()
                sim.play(m)
                while (!sim.over) sim.play(sim.greedy(r))
                total[i] += sign * sim.margin()
            }
            rounds++
        }
        return moves[total.indices.maxByOrNull { total[it] }!!]
    }
}
