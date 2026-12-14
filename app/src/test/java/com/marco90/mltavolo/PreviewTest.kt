package com.marco90.mltavolo

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Bitmap
import android.os.Looper
import android.view.MotionEvent
import org.junit.Assert.assertTrue
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDialog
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

    @Test
    fun tavoli() {
        val context = RuntimeEnvironment.getApplication()
        val w = 1080
        val h = 2200
        val sheet = Bitmap.createBitmap(w * 4, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(sheet)
        Mode.values().forEachIndexed { i, mode ->
            val art = CardArt(context)
            art.deck = i
            val t = TableView(context, mode, Ai.EASY, art, {}, {})
            t.animations = false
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

    /** Gioca da solo con le animazioni accese: ogni modalità deve arrivare a fine mano. */
    @Test
    fun partite() {
        val context = RuntimeEnvironment.getApplication()
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        for (mode in Mode.values()) {
            ShadowDialog.reset()
            val t = TableView(context, mode, Ai.EASY, CardArt(context), {}, {})
            activity.setContentView(t) // senza finestra i postDelayed non partono
            shadowOf(Looper.getMainLooper()).idle()
            val w = t.width
            val h = t.height
            assertTrue("vista senza dimensioni", w > 0 && h > 0)
            val frame = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            var steps = 0
            while (ShadowDialog.getLatestDialog()?.let { it is AlertDialog && it.isShowing && title(it) != "Cosa prendi?" } != true) {
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(120))
                Thread.sleep(3)
                val open = ShadowDialog.getLatestDialog() as? AlertDialog
                if (open != null && open.isShowing && title(open) == "Cosa prendi?") {
                    shadowOf(open).clickOnItem(0)
                } else for (y in listOf(h * 0.93f, h * 0.78f)) for (x in 40 until w step 90) {
                    val e = MotionEvent.obtain(0, 0, MotionEvent.ACTION_UP, x.toFloat(), y, 0)
                    t.dispatchTouchEvent(e)
                    e.recycle()
                }
                if (steps % 7 == 0) t.draw(Canvas(frame))
                if (steps == 4) save(frame, "volo_${mode.name}")
                assertTrue("$mode bloccata", ++steps < 4000)
            }
            t.stop()
        }
    }

    private fun title(d: AlertDialog) = shadowOf(d).title?.toString()

    @Test
    fun menu() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        val page = (activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup).getChildAt(0)
        page.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        page.layout(0, 0, page.measuredWidth, page.measuredHeight)
        val b = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        cv.drawColor(0xFF0B3D22.toInt())
        page.draw(cv)
        save(b, "menu")
    }
}
