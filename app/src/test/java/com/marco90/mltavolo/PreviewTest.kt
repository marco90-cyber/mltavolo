package com.marco90.mltavolo

import android.graphics.Bitmap
import android.os.Looper
import android.view.MotionEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.robolectric.Shadows.shadowOf
import java.time.Duration
import android.graphics.Canvas
import android.graphics.RectF
import android.view.View
import android.view.ViewGroup
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Disegna carte e tavoli in immagini, per controllarli senza telefono. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PreviewTest {
    private fun save(b: Bitmap, name: String) {
        File("build").mkdirs()
        File("build/$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun mazzi() {
        val art = CardArt(RuntimeEnvironment.getApplication())
        val cards = listOf(0, 6, 12, 23, 34, 7, 18, 29, 39)
        val sheet = Bitmap.createBitmap(cards.size * 150 + 10, DECKS.size * 250 + 10, Bitmap.Config.ARGB_8888)
        val cv = Canvas(sheet)
        cv.drawColor(0xFF0F4A2A.toInt())
        DECKS.indices.forEach { d ->
            art.deck = d
            cards.forEachIndexed { i, c ->
                art.draw(cv, c, RectF(10f + i * 150, 10f + d * 250, 10f + i * 150 + 140, 10f + d * 250 + 231))
            }
        }
        save(sheet, "mazzi")
    }

    private val main get() = shadowOf(Looper.getMainLooper())
    private fun pass(ms: Long) = main.idleFor(Duration.ofMillis(ms))

    private fun prefs() = RuntimeEnvironment.getApplication().getSharedPreferences("mltavolo", 0)

    private fun app(theme: Int = 0, motion: Motion = Motion.OFF): MainActivity {
        prefs().edit().putInt("theme", theme).putInt("motion", motion.ordinal).commit()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        pass(100)
        return activity
    }

    private fun all(v: View): List<View> =
        listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList()

    private fun MainActivity.content() = findViewById<ViewGroup>(android.R.id.content)

    private fun MainActivity.tap(description: String) {
        val v = all(content()).last { it.contentDescription?.toString() == description }
        v.performClick()
        pass(600)
    }

    private fun shot(v: View): Bitmap {
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        return b
    }

    private fun sheet(shots: List<Bitmap>, name: String) {
        val b = Bitmap.createBitmap(shots.sumOf { it.width / 2 }, shots.maxOf { it.height / 2 }, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        var x = 0
        for (s in shots) {
            cv.drawBitmap(s, null, RectF(x.toFloat(), 0f, (x + s.width / 2).toFloat(), (s.height / 2).toFloat()), null)
            x += s.width / 2
        }
        save(b, name)
    }

    /** Tutte le schermate dei menu, nei due temi. */
    @Test
    fun schermate() {
        for ((theme, suffix) in listOf(0 to "scuro", 1 to "chiaro")) {
            val a = app(theme)
            val shots = mutableListOf(shot(a.content()))
            a.tap("Briscola")
            shots += shot(a.content())
            a.onBackPressed(); pass(300)
            a.tap("Mazzi"); shots += shot(a.content())
            a.onBackPressed(); pass(300)
            a.tap("Dorsi"); shots += shot(a.content())
            a.onBackPressed(); pass(300)
            a.tap("Statistiche"); shots += shot(a.content())
            a.onBackPressed(); pass(300)
            a.tap("Impostazioni"); shots += shot(a.content())
            a.onBackPressed(); pass(300)
            a.tap("Info"); shots += shot(a.content())
            sheet(shots, "menu_$suffix")
        }
    }

    @Test
    fun tavoli() {
        for ((theme, suffix) in listOf(0 to "scuro", 1 to "chiaro")) {
            val shots = Mode.values().mapIndexed { i, mode ->
                prefs().edit().putInt("deck", i).putInt("back", i).commit()
                val a = app(theme)
                a.play(mode)
                pass(4000)
                shot(a.content()).also { a.game!!.stop() }
            }
            sheet(shots, "tavoli_$suffix")
        }
    }

    /** Tocca le carte della mano finché la mano finisce; restituisce i fotogrammi presi per strada. */
    private fun playHand(a: MainActivity, keep: List<Int>): List<Bitmap> {
        val game = a.game!!
        val t = game.table
        val frames = mutableListOf<Bitmap>()
        val frame = Bitmap.createBitmap(t.width, t.height, Bitmap.Config.ARGB_8888)
        var steps = 0
        while (game.overlay != Overlay.END) {
            pass(120)
            Thread.sleep(3)
            if (game.overlay == Overlay.CHOOSE) {
                all(game).first { it is android.widget.LinearLayout && it.isClickable && it.contentDescription != null }.performClick()
            } else for (y in listOf(0.96f, 0.92f, 0.88f, 0.84f, 0.80f, 0.76f)) for (x in 60 until t.width step 90) {
                val e = MotionEvent.obtain(0, 0, MotionEvent.ACTION_UP, x.toFloat(), t.height * y, 0)
                t.dispatchTouchEvent(e)
                e.recycle()
            }
            if (steps % 7 == 0) t.draw(Canvas(frame))
            if (steps in keep) frames += shot(a.content())
            assertTrue("bloccata", ++steps < 4000)
        }
        return frames
    }

    /** Gioca da solo: ogni modalità, con e senza animazioni, deve arrivare a fine mano. */
    @Test
    fun partite() {
        for (motion in listOf(Motion.SMOOTH, Motion.NORMAL, Motion.OFF)) for (mode in Mode.values()) {
            val a = app(0, motion)
            a.play(mode)
            pass(700)
            val frames = playHand(a, if (motion == Motion.SMOOTH) listOf(2, 14, 40) else emptyList())
            pass(900)
            val game = a.game!!
            if (motion == Motion.SMOOTH) sheet(frames + shot(a.content()), "volo_${mode.name}")
            // la mano successiva deve partire
            val next = all(game).filterIsInstance<PillButton>().first { it.contentDescription != "Menu" }
            next.performClick()
            pass(5000)
            assertEquals(Overlay.NONE, game.overlay)
            assertTrue("$mode senza carte dopo la nuova mano", game.table.game.hands[0].isNotEmpty())
            game.stop()
        }
    }

    @Test
    fun compagno() {
        val a = app(0, Motion.OFF)
        a.play(Mode.BRISCOLA4)
        pass(700)
        val t = a.game!!.table
        var steps = 0
        while (true) {
            pass(120)
            Thread.sleep(3)
            // si ferma prima di toccare: il compagno deve avere ancora la sua ultima carta
            if (t.game.sees(0, 2) && t.game.hands[2].size == 1) break
            for (x in 60 until t.width step 90) {
                val e = MotionEvent.obtain(0, 0, MotionEvent.ACTION_UP, x.toFloat(), t.height * 0.94f, 0)
                t.dispatchTouchEvent(e)
                e.recycle()
            }
            assertTrue("bloccata", ++steps < 4000)
        }
        pass(900)
        sheet(listOf(shot(a.content())), "compagno")
        a.game!!.stop()
    }

    /** In pausa la partita si ferma, poi riprende; un cambio di dimensioni non la rompe. */
    @Test
    fun interruzioni() {
        val a = app(0, Motion.NORMAL)
        a.play(Mode.SCOPONE)
        pass(100) // distribuzione in corso
        val game = a.game!!
        game.hostPause()
        val before = game.table.game.hands.sumOf { it.size }
        repeat(30) { pass(200); Thread.sleep(2) }
        assertEquals("in pausa non si gioca", before, game.table.game.hands.sumOf { it.size })
        game.back() // non è in pausa dal menu: il tasto indietro apre la pausa
        assertEquals(Overlay.PAUSE, game.overlay)
        sheet(listOf(shot(a.content())), "pausa")
        game.back()
        game.hostResume()
        game.table.layout(0, 0, game.table.width, game.table.height - 300) // lo spazio cambia a metà
        playHand(a, emptyList())
        a.onBackPressed()
        pass(600)
        assertEquals(MainActivity.Screen.MENU, a.screen)
    }
}
