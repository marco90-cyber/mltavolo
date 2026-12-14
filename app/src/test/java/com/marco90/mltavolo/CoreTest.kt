package com.marco90.mltavolo

import kotlin.random.Random
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

class CoreTest {
    private fun newGame(m: Mode, r: Random, first: Int = 0): Game =
        if (m.briscola) Briscola(m).also { it.deal(first, r) } else Scopa(m).also { it.deal(first, r) }

    private fun allCards(g: Game) = g.hands.flatten() + g.deck + g.table +
        (if (g is Scopa) g.taken.flatten() else emptyList())

    @Test fun fullHands() {
        for (m in Mode.values()) for (seed in 0 until 500) {
            val r = Random(seed)
            val g = newGame(m, r, seed % m.players)
            while (!g.over) {
                g.play(Ai.choose(g, seed % 2, r))
                if (g is Scopa) assertEquals(40, allCards(g).toSet().size)
            }
            if (g is Briscola) assertEquals(120, g.points.sum())
            if (g is Scopa) assertEquals(40, g.taken.sumOf { it.size })
        }
    }

    @Test fun captureRules() {
        // 7 di coppe su tavolo con 7 di spade, 3 e 4: deve prendere il 7
        assertEquals(listOf(listOf(26)), captures(16, listOf(26, 2, 3)))
        assertEquals(listOf(listOf(2, 3)), captures(16, listOf(2, 3)))
        assertTrue(captures(0, listOf(2, 3)).isEmpty())
    }

    @Test fun trickRules() {
        val g = Briscola(Mode.BRISCOLA2).also { it.trumpCard = 11 } // coppe
        assertEquals(1, g.best(listOf(2, 0)))   // asso batte tre
        assertEquals(1, g.best(listOf(0, 11)))  // briscola batte asso
        assertEquals(0, g.best(listOf(3, 20)))  // altro seme non prende
    }

    @Test fun determinizeKeepsKnown() {
        for (m in Mode.values()) {
            val g = newGame(m, Random(1))
            val d = g.determinize(0, Random(2))
            assertEquals(g.hands[0], d.hands[0])
            assertEquals(g.table, d.table)
            assertEquals(allCards(g).sorted(), allCards(d).sorted())
            if (g is Briscola) assertEquals(g.deck.last(), d.deck.last())
        }
    }


    /** A 4, solo all'ultima carta si vede quella del compagno (e il computer non sbircia le altre). */
    @Test
    fun compagnoVisibileAllUltimaCarta() {
        val r = kotlin.random.Random(1)
        val g = Briscola(Mode.BRISCOLA4).also { it.deal(0, r) }
        org.junit.Assert.assertFalse(g.sees(0, 2))
        while (g.deck.isNotEmpty()) g.play(g.legal().first())
        org.junit.Assert.assertFalse("con tre carte ancora no", g.sees(0, 2))
        while (g.hands.any { it.size > 1 } || g.table.isNotEmpty()) g.play(g.legal().first())
        org.junit.Assert.assertTrue(g.sees(0, 2))
        org.junit.Assert.assertFalse(g.sees(0, 1))
        val d = g.determinize(g.turn, r)
        org.junit.Assert.assertEquals(g.hands[(g.turn + 2) % 4], d.hands[(g.turn + 2) % 4])
        org.junit.Assert.assertFalse(Briscola(Mode.BRISCOLA2).also { it.deal(0, r) }.sees(0, 1))
    }
}
