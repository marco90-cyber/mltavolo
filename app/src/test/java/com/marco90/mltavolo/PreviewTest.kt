package com.marco90.mltavolo

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.view.View
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Disegna carte e tavoli in immagini, per controllarli senza telefono. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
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

    @Test
    fun tavoli() {
        val context = RuntimeEnvironment.getApplication()
        val w = 1080
        val h = 2200
        val sheet = Bitmap.createBitmap(w * 4, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(sheet)
        Mode.values().forEachIndexed { i, mode ->
            val t = TableView(context, mode, Ai.EASY, CardArt(context), {}, {})
            t.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            t.layout(0, 0, w, h)
            cv.save()
            cv.translate((i * w).toFloat(), 0f)
            t.draw(cv)
            cv.restore()
            t.stop()
        }
        save(sheet, "tavoli")
    }
}
