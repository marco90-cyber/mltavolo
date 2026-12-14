package com.marco90.mltavolo

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("mltavolo", Context.MODE_PRIVATE) }
    private lateinit var art: CardArt
    private var table: TableView? = null
    private var inMenu = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        art = CardArt(this)
        art.deck = prefs.getInt("deck", 0)
        art.back = prefs.getInt("back", 0)
        menu()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun label(s: String, size: Float, color: Int = Color.WHITE) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color); gravity = Gravity.CENTER
        setPadding(0, dp(10), 0, dp(6))
    }

    private fun button(s: String, action: () -> Unit) = Button(this).apply {
        text = s; textSize = 17f; isAllCaps = false; setTextColor(Color.WHITE)
        background = GradientDrawable().apply { setColor(0xFF14522F.toInt()); cornerRadius = dp(16).toFloat(); setStroke(dp(1), 0xFFE8B93C.toInt()) }
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(-1, dp(56)).apply { topMargin = dp(10) }
    }

    private fun screen(build: LinearLayout.() -> Unit) {
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(28), dp(36), dp(28), dp(28))
            build()
        }
        setContentView(ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(0xFF0F4A2A.toInt())
            addView(column)
        })
    }

    private fun menu() {
        table?.stop(); table = null
        inMenu = true
        screen {
            addView(label("MLTavolo", 36f, 0xFFFFE9A8.toInt()))
            addView(label("Briscola e Scopa", 16f))
            for (m in Mode.values()) addView(button(m.title) { play(m) })
            addView(label("", 6f))
            addView(button("Difficoltà: ${Ai.NAMES[level()]}") {
                choose("Difficoltà", Ai.NAMES, level()) { prefs.edit().putInt("level", it).apply(); menu() }
            })
            addView(button("Mazzo: ${DECKS[art.deck]}") {
                choose("Mazzo", DECKS, art.deck) { art.deck = it; prefs.edit().putInt("deck", it).apply(); menu() }
            })
            addView(button("Dorso: ${BACKS[art.back]}") {
                choose("Dorso", BACKS, art.back) { art.back = it; prefs.edit().putInt("back", it).apply(); menu() }
            })
            addView(CardPreview(this@MainActivity, art), LinearLayout.LayoutParams(-1, dp(130)).apply { topMargin = dp(14) })
            addView(button("Statistiche") { stats() })
            addView(label("Carte napoletane e piacentine: scansioni di Florixc,\nWikimedia Commons (pubblico dominio).\nSiciliane: scansioni di Matsoftware, Wikimedia Commons,\nCC BY-SA 3.0, ritagliate e ridimensionate.", 11f, 0xFFB8D4C4.toInt()))
        }
    }

    private fun level() = prefs.getInt("level", Ai.MEDIUM)

    private fun choose(title: String, items: List<String>, current: Int, done: (Int) -> Unit) {
        AlertDialog.Builder(this).setTitle(title)
            .setSingleChoiceItems(items.toTypedArray(), current) { d, i -> d.dismiss(); done(i) }
            .show()
    }

    private fun play(mode: Mode) {
        inMenu = false
        val level = level()
        table = TableView(this, mode, level, art, { r ->
            val key = "${mode.name}_${level}_${if (r > 0) "v" else if (r < 0) "p" else "n"}"
            prefs.edit().putInt(key, prefs.getInt(key, 0) + 1).apply()
        }, { menu() }).also {
            setContentView(it)
        }
    }

    private fun stats() {
        inMenu = false
        screen {
            addView(label("Statistiche", 28f, 0xFFFFE9A8.toInt()))
            for (m in Mode.values()) {
                addView(label(m.title, 19f, 0xFFFFE9A8.toInt()))
                for (l in Ai.NAMES.indices) {
                    fun n(k: String) = prefs.getInt("${m.name}_${l}_$k", 0)
                    addView(label("${Ai.NAMES[l]}: ${n("v")} vinte · ${n("p")} perse · ${n("n")} pari", 15f))
                }
            }
            addView(button("Azzera") {
                AlertDialog.Builder(this@MainActivity).setMessage("Azzerare le statistiche?")
                    .setPositiveButton("Azzera") { _, _ ->
                        val e = prefs.edit()
                        for (m in Mode.values()) for (l in 0..2) for (k in listOf("v", "p", "n")) e.remove("${m.name}_${l}_$k")
                        e.apply(); stats()
                    }
                    .setNegativeButton("Annulla", null).show()
            })
            addView(button("Indietro") { menu() })
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (inMenu) { @Suppress("DEPRECATION") super.onBackPressed(); return }
        if (table == null) { menu(); return }
        AlertDialog.Builder(this).setMessage("Abbandonare la partita?")
            .setPositiveButton("Sì") { _, _ -> menu() }
            .setNegativeButton("No", null).show()
    }

    override fun onDestroy() {
        table?.stop()
        super.onDestroy()
    }
}

/** Quattro carte e il dorso, per vedere il mazzo scelto. */
class CardPreview(context: Context, private val art: CardArt) : View(context) {
    override fun onDraw(cv: Canvas) {
        val h = height * 0.94f
        val w = h / 1.65f
        val cards = listOf(SETTEBELLO, 10, 28, 39)
        val step = minOf(w * 1.1f, (width - w) / 4f)
        val x0 = (width - (step * 4 + w)) / 2
        cards.forEachIndexed { i, c -> art.draw(cv, c, RectF(x0 + i * step, 0f, x0 + i * step + w, h)) }
        art.drawBack(cv, RectF(x0 + 4 * step, 0f, x0 + 4 * step + w, h))
    }
}
