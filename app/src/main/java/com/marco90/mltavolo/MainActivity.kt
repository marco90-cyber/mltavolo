package com.marco90.mltavolo

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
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

    private val gold = 0xFFFFD978.toInt()
    private val soft = 0xFFAFD0BD.toInt()
    /** Un disegnatore per ogni mazzo, per le miniature. */
    private val thumbs by lazy { List(DECKS.size) { i -> CardArt(this).also { it.deck = i } } }
    private var scroll: ScrollView? = null

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun label(s: String, size: Float, color: Int = Color.WHITE, bold: Boolean = false) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color); gravity = Gravity.CENTER
        if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    }

    /** Sfondo arrotondato e leggero, con l'effetto al tocco. */
    private fun panel(fill: Int, border: Int = 0x22FFFFFF, radius: Int = 20): Drawable {
        val shape = GradientDrawable().apply { setColor(fill); cornerRadius = dp(radius).toFloat(); setStroke(dp(1), border) }
        return RippleDrawable(ColorStateList.valueOf(0x44FFFFFF), shape, null)
    }

    private fun column(build: LinearLayout.() -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        build()
    }

    private fun row(build: LinearLayout.() -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        build()
    }

    private fun LinearLayout.cell(view: View, height: Int = -2, gap: Int = 5) =
        addView(view, LinearLayout.LayoutParams(0, height, 1f).apply { leftMargin = dp(gap); rightMargin = dp(gap) })

    private fun LinearLayout.line(view: View, top: Int = 0, height: Int = -2) =
        addView(view, LinearLayout.LayoutParams(-1, height).apply { topMargin = dp(top) })

    private fun LinearLayout.section(title: String) = line(label(title, 12f, soft, true).apply {
        gravity = Gravity.START; letterSpacing = 0.14f; setPadding(dp(5), 0, 0, dp(8))
    }, 22)

    private fun screen(keepScroll: Boolean = false, build: LinearLayout.() -> Unit) {
        val y = if (keepScroll) scroll?.scrollY ?: 0 else 0
        val content = column {
            setPadding(dp(15), dp(12), dp(15), dp(24))
            build()
        }
        val view = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFF17603A.toInt(), 0xFF0B3D22.toInt(), 0xFF062414.toInt()))
            addView(content)
        }
        scroll = view
        setContentView(view)
        if (y > 0) view.post { view.scrollTo(0, y) }
    }

    private fun tile(mode: Mode, detail: String, suits: List<Int>) = column {
        background = panel(0x26FFFFFF, 0x55FFD978)
        setPadding(dp(14), dp(14), dp(12), dp(14))
        isClickable = true; isFocusable = true
        setOnClickListener { play(mode) }
        addView(SuitIcon(this@MainActivity, art, suits), LinearLayout.LayoutParams(dp(72), dp(36)))
        line(label(mode.title.replace("Scopone scientifico", "Scopone"), 18f, Color.WHITE, true).apply { gravity = Gravity.START }, 10)
        line(label(detail, 12f, soft).apply { gravity = Gravity.START })
    }

    private fun chip(text: String, on: Boolean, action: () -> Unit) = label(text, 15f, if (on) 0xFF12301F.toInt() else Color.WHITE, true).apply {
        background = panel(if (on) gold else 0x1AFFFFFF, if (on) gold else 0x33FFFFFF, 24)
        isClickable = true; isFocusable = true
        setOnClickListener { action() }
    }

    private fun thumb(drawer: CardArt, card: Int?, name: String, on: Boolean, action: () -> Unit) = column {
        isClickable = true; isFocusable = true
        contentDescription = name
        setOnClickListener { action() }
        addView(CardThumb(this@MainActivity, drawer, card, on), LinearLayout.LayoutParams(-1, dp(104)))
        line(label(name, 11f, if (on) gold else soft, on), 2)
    }

    private fun menu(keepScroll: Boolean = false) {
        table?.stop(); table = null
        inMenu = true
        screen(keepScroll) {
            line(FanView(this@MainActivity, art), 0, dp(132))
            line(label("MLTavolo", 34f, gold, true))
            line(label("Briscola e Scopa", 14f, soft))

            section("GIOCA")
            line(row {
                cell(tile(Mode.BRISCOLA2, "Tu contro il computer", listOf(0, 1)), -1)
                cell(tile(Mode.BRISCOLA4, "A coppie, col compagno", listOf(2, 3)), -1)
            })
            line(row {
                cell(tile(Mode.SCOPA, "Sfida agli 11 punti", listOf(0)), -1)
                cell(tile(Mode.SCOPONE, "Scientifico, a coppie", listOf(0, 0)), -1)
            }, 10)

            section("DIFFICOLTÀ")
            line(row {
                Ai.NAMES.forEachIndexed { i, n ->
                    cell(chip(n, i == level()) { prefs.edit().putInt("level", i).apply(); menu(true) }, dp(46), 4)
                }
            })

            section("MAZZO")
            line(row {
                DECKS.forEachIndexed { i, n ->
                    cell(thumb(thumbs[i], SETTEBELLO, n, i == art.deck) {
                        art.deck = i; prefs.edit().putInt("deck", i).apply(); menu(true)
                    }, gap = 1)
                }
            })

            section("DORSO")
            line(row {
                BACKS.forEachIndexed { i, n ->
                    val drawer = CardArt(this@MainActivity).also { it.back = i }
                    cell(thumb(drawer, null, n, i == art.back) {
                        art.back = i; prefs.edit().putInt("back", i).apply(); menu(true)
                    }, gap = 1)
                }
            })

            line(row {
                cell(chip("Statistiche", false) { stats() }, dp(48))
                cell(chip("Crediti", false) { credits() }, dp(48))
            }, 26)
        }
    }

    private fun credits() {
        AlertDialog.Builder(this).setTitle("Crediti")
            .setMessage("Carte napoletane e piacentine: scansioni di Florixc, Wikimedia Commons (pubblico dominio).\n\n" +
                "Carte siciliane: scansioni di Matsoftware, Wikimedia Commons, CC BY-SA 3.0, ritagliate e ridimensionate.\n" +
                "creativecommons.org/licenses/by-sa/3.0\n\nCarte trevigiane: disegno di MLTavolo.")
            .setPositiveButton("Chiudi", null).show()
    }

    private fun level() = prefs.getInt("level", Ai.MEDIUM)

    private fun play(mode: Mode) {
        inMenu = false
        val level = level()
        table = TableView(this, mode, level, art, { r ->
            val key = "${mode.name}_${level}_${if (r > 0) "v" else if (r < 0) "p" else "n"}"
            prefs.edit().putInt(key, prefs.getInt(key, 0) + 1).apply()
        }, { menu() }).also { setContentView(it) }
    }

    private fun stats() {
        inMenu = false
        screen {
            line(label("Statistiche", 28f, gold, true), 12)
            for (m in Mode.values()) {
                line(column {
                    background = panel(0x1FFFFFFF)
                    setPadding(dp(16), dp(12), dp(16), dp(12))
                    line(label(m.title, 17f, gold, true).apply { gravity = Gravity.START })
                    for (l in Ai.NAMES.indices) {
                        fun n(k: String) = prefs.getInt("${m.name}_${l}_$k", 0)
                        line(row {
                            cell(label(Ai.NAMES[l], 14f, soft).apply { gravity = Gravity.START }, gap = 0)
                            addView(label("${n("v")} vinte · ${n("p")} perse · ${n("n")} pari", 14f))
                        }, 4)
                    }
                }, 12)
            }
            line(row {
                cell(chip("Indietro", true) { menu() }, dp(48))
                cell(chip("Azzera", false) {
                    AlertDialog.Builder(this@MainActivity).setMessage("Azzerare le statistiche?")
                        .setPositiveButton("Azzera") { _, _ ->
                            val e = prefs.edit()
                            for (m in Mode.values()) for (l in 0..2) for (k in listOf("v", "p", "n")) e.remove("${m.name}_${l}_$k")
                            e.apply(); stats()
                        }
                        .setNegativeButton("Annulla", null).show()
                }, dp(48))
            }, 22)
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
