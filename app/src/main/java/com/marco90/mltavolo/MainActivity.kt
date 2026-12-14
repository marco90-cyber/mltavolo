package com.marco90.mltavolo

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.*

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("mltavolo", Context.MODE_PRIVATE) }
    private lateinit var art: CardArt
    private lateinit var root: FrameLayout

    enum class Screen { MENU, DECKS, STATS, SETTINGS, INFO, GAME }

    var screen = Screen.MENU
        private set
    var game: GameScreen? = null
        private set
    /** Riquadro di avvio partita aperto sopra il menu. */
    private var sheet: View? = null
    private var decksTab = 0
    private var statsTab = 0
    private var logoShown = false

    private val themeIndex get() = prefs.getInt("theme", 0)
    private val level get() = prefs.getInt("level", Ai.MEDIUM)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Ui.motion = Motion.values()[prefs.getInt("motion", Motion.NORMAL.ordinal).coerceIn(0, 2)]
        art = CardArt(this)
        art.deck = prefs.getInt("deck", 0)
        art.back = prefs.getInt("back", 0)
        root = FrameLayout(this)
        setContentView(root)
        applyLook()
        open(Screen.MENU, 0)
    }

    private fun dp(v: Int) = dp(v.toFloat()).toInt()

    /** Colori del tema, barre di sistema e frequenza dello schermo. */
    private fun applyLook() {
        Ui.pal = Palette.of(this, themeIndex)
        val pal = Ui.pal
        window.statusBarColor = if (pal.dark) pal.bgTop else pal.bgTop
        window.navigationBarColor = pal.bgBottom
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility =
            if (pal.dark) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        root.setBackgroundColor(pal.bgBottom)
        applyRefreshRate()
    }

    /** Con le animazioni fluide si chiede allo schermo la frequenza più alta. */
    private fun applyRefreshRate() {
        @Suppress("DEPRECATION")
        val display = if (Build.VERSION.SDK_INT >= 30) display else windowManager.defaultDisplay
        display ?: return
        val now = display.mode
        val best = display.supportedModes
            .filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight }
            .maxByOrNull { it.refreshRate }
        window.attributes = window.attributes.apply {
            preferredDisplayModeId = if (Ui.motion.rich && best != null) best.modeId else 0
        }
    }

    private fun setMotion(m: Motion) {
        Ui.motion = m
        prefs.edit().putInt("motion", m.ordinal).apply()
        applyRefreshRate()
    }

    /* ---------- passaggio fra le schermate ---------- */

    /** [direction]: 1 si entra, -1 si torna indietro, 0 senza transizione. */
    private fun swap(view: View, direction: Int) {
        val old = if (root.childCount > 0) root.getChildAt(root.childCount - 1) else null
        // togli subito eventuali schermate rimaste da una transizione interrotta
        while (root.childCount > 1) root.removeViewAt(0)
        root.addView(view, FrameLayout.LayoutParams(-1, -1))
        if (old == null) return
        if (direction == 0 || !Ui.motion.on) { root.removeView(old); return }
        val shift = dp(60).toFloat() * direction
        val time = Ui.motion.time(260)
        view.alpha = 0f
        view.translationX = shift
        view.animate().alpha(1f).translationX(0f).setDuration(time).setInterpolator(DecelerateInterpolator()).start()
        old.animate().alpha(0f).translationX(-shift).setDuration(time).withEndAction { root.removeView(old) }.start()
    }

    private fun open(target: Screen, direction: Int) {
        game?.stop(); game = null
        sheet = null
        screen = target
        when (target) {
            Screen.MENU -> swap(menu(), direction)
            Screen.DECKS -> swap(decks(), direction)
            Screen.STATS -> swap(stats(), direction)
            Screen.SETTINGS -> swap(settings(), direction)
            Screen.INFO -> swap(info(), direction)
            Screen.GAME -> {}
        }
    }

    /** Ricostruisce la schermata corrente dopo un cambio di tema. */
    private fun refresh() {
        applyLook()
        if (screen != Screen.GAME) open(screen, 0)
    }

    /* ---------- pezzi comuni ---------- */

    private fun column(build: LinearLayout.() -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        build()
    }

    private fun row(build: LinearLayout.() -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        build()
    }

    private fun LinearLayout.line(view: View, height: Int = -2, top: Int = 0, side: Int = 0) =
        addView(view, LinearLayout.LayoutParams(-1, height).apply { topMargin = top; leftMargin = side; rightMargin = side })

    private fun LinearLayout.cell(view: View, height: Int = -2, gap: Int = dp(5)) =
        addView(view, LinearLayout.LayoutParams(0, height, 1f).apply { leftMargin = gap; rightMargin = gap })

    /** Larghezza della colonna: anche sui tablet resta una pagina verticale. */
    private fun columnWidth(): Int {
        val m = resources.displayMetrics
        return minOf(m.widthPixels, (m.heightPixels * 0.62f).toInt())
    }

    private fun page(content: View): View = ScrollView(this).apply {
        isFillViewport = true
        isVerticalScrollBarEnabled = false
        background = FeltBackground(Ui.pal)
        val holder = FrameLayout(this@MainActivity)
        holder.addView(content, FrameLayout.LayoutParams(columnWidth(), -2, Gravity.CENTER_HORIZONTAL))
        addView(holder)
    }

    private fun LinearLayout.topBar(title: String) = line(row {
        gravity = Gravity.CENTER_VERTICAL
        addView(RoundButton(context, Icon.BACK, "Indietro").apply { setOnClickListener { open(Screen.MENU, -1) } },
            LinearLayout.LayoutParams(dp(46), dp(46)))
        addView(label(title, 23f).apply { typeface = SERIF_TITLE }, LinearLayout.LayoutParams(0, -2, 1f))
        addView(View(context), LinearLayout.LayoutParams(dp(46), dp(1)))
    })

    private fun card(build: LinearLayout.() -> Unit) = column {
        background = GradientDrawable().apply {
            setColor(Ui.pal.panel); cornerRadius = dp(18).toFloat(); setStroke(dp(1), 0x66B98A2E)
        }
        setPadding(dp(14), dp(14), dp(14), dp(14))
        build()
    }

    /* ---------- menu ---------- */

    private fun menu(): View {
        val m = resources.displayMetrics
        // unità di disegno: il menu intero sta in una schermata
        val u = minOf(columnWidth() / 360f, m.heightPixels / 760f)
        fun s(v: Int) = (v * u).toInt()
        val content = column {
            setPadding(s(24), s(10), s(24), s(34))
            line(LogoView(context, art, !logoShown).also { logoShown = true }, s(252), s(10))
            line(PillButton(context, Icon.SPADE, "Briscola").apply { setOnClickListener { startSheet("Briscola") } }, s(60), s(10))
            line(PillButton(context, Icon.CLUB, "Scopa").apply { setOnClickListener { startSheet("Scopa") } }, s(60), s(6))
            line(PillButton(context, Icon.DIAMOND, "Scopone").apply { setOnClickListener { startSheet("Scopone") } }, s(60), s(6))
            line(Heading(context, "Mazzi e Dorsi"), s(30), s(10))
            line(row {
                cell(BoxButton(context, art, false, "Mazzi").apply { setOnClickListener { decksTab = 0; open(Screen.DECKS, 1) } }, s(108), s(7))
                cell(BoxButton(context, art, true, "Dorsi").apply { setOnClickListener { decksTab = 1; open(Screen.DECKS, 1) } }, s(108), s(7))
            }, -2, s(6))
            line(PillButton(context, Icon.STATS, "Statistiche").apply { setOnClickListener { open(Screen.STATS, 1) } }, s(46), s(12), s(-6))
            line(PillButton(context, Icon.GEAR, "Impostazioni").apply { setOnClickListener { open(Screen.SETTINGS, 1) } }, s(46), s(2), s(-6))
            line(PillButton(context, Icon.INFO, "Info").apply { setOnClickListener { open(Screen.INFO, 1) } }, s(46), s(2), s(-6))
        }
        val frame = FrameLayout(this)
        frame.addView(page(content), FrameLayout.LayoutParams(-1, -1))
        frame.addView(RoundButton(this, Icon.GEAR, "Impostazioni rapide").apply { setOnClickListener { open(Screen.SETTINGS, 1) } },
            FrameLayout.LayoutParams(dp(46), dp(46), Gravity.END or Gravity.TOP).apply { topMargin = dp(10); rightMargin = dp(12) })
        return frame
    }

    /** Riquadro che sale dal basso: giocatori e difficoltà prima di giocare. */
    private fun startSheet(kind: String) {
        if (sheet != null) return
        val host = root.getChildAt(root.childCount - 1) as FrameLayout
        var four = prefs.getBoolean("briscola4", false)
        val panel = column {
            background = GradientDrawable().apply {
                setColor(0xFF0B3420.toInt()); cornerRadii = floatArrayOf(dp(26f), dp(26f), dp(26f), dp(26f), 0f, 0f, 0f, 0f)
                setStroke(dp(2), Palette.GOLD_DEEP)
            }
            setPadding(dp(22), dp(18), dp(22), dp(26))
            isClickable = true
            line(label(kind, 26f, Palette.GOLD).apply { typeface = SERIF_TITLE })
            val detail = when (kind) {
                "Scopa" -> "Tu contro il computer, agli 11 punti"
                "Scopone" -> "Scientifico, a coppie col compagno"
                else -> "Scegli in quanti giocare"
            }
            line(label(detail, 13f, 0xFFB9D6C2.toInt()), -2, dp(2))
            if (kind == "Briscola") line(Segmented(context, listOf("A 2 giocatori", "A 4 a coppie"), if (four) 1 else 0) {
                four = it == 1
                prefs.edit().putBoolean("briscola4", four).apply()
            }, dp(46), dp(16))
            line(label("Difficoltà", 13f, Palette.CREAM), -2, dp(16))
            line(Segmented(context, Ai.NAMES.toList(), level) { prefs.edit().putInt("level", it).apply() }, dp(46), dp(6))
            line(PillButton(context, null, "Gioca", false, true).apply {
                setOnClickListener {
                    play(when (kind) {
                        "Scopa" -> Mode.SCOPA
                        "Scopone" -> Mode.SCOPONE
                        else -> if (four) Mode.BRISCOLA4 else Mode.BRISCOLA2
                    })
                }
            }, dp(58), dp(20))
        }
        val dim = FrameLayout(this).apply {
            setBackgroundColor(0x99000000.toInt())
            setOnClickListener { closeSheet() }
            addView(panel, FrameLayout.LayoutParams(columnWidth(), -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        }
        sheet = dim
        host.addView(dim, FrameLayout.LayoutParams(-1, -1))
        if (Ui.motion.on) {
            dim.alpha = 0f
            dim.animate().alpha(1f).setDuration(Ui.motion.time(200)).start()
            panel.translationY = dp(320f)
            panel.animate().translationY(0f).setDuration(Ui.motion.time(300)).setInterpolator(DecelerateInterpolator()).start()
        }
    }

    private fun closeSheet() {
        val view = sheet ?: return
        sheet = null
        val parent = view.parent as? FrameLayout ?: return
        if (Ui.motion.on) view.animate().alpha(0f).setDuration(Ui.motion.time(160)).withEndAction { parent.removeView(view) }.start()
        else parent.removeView(view)
    }

    fun play(mode: Mode) {
        game?.stop()
        sheet = null
        screen = Screen.GAME
        val level = level
        val next = GameScreen(this, mode, level, art, { r -> record(mode, level, r) }, { open(Screen.MENU, -1) }, ::setMotion)
        swap(next, 1)
        game = next
    }

    private fun group(mode: Mode) = if (mode.briscola) "Briscola" else if (mode == Mode.SCOPA) "Scopa" else "Scopone"

    private fun record(mode: Mode, level: Int, r: Int) {
        val key = "${mode.name}_${level}_${if (r > 0) "v" else if (r < 0) "p" else "n"}"
        val e = prefs.edit().putInt(key, prefs.getInt(key, 0) + 1)
        // serie di vittorie di fila, in generale e per gioco
        for (g in listOf("ALL", group(mode))) {
            val streak = if (r > 0) prefs.getInt("streak_$g", 0) + 1 else 0
            e.putInt("streak_$g", streak)
            if (streak > prefs.getInt("record_$g", 0)) e.putInt("record_$g", streak)
        }
        e.apply()
    }

    /* ---------- mazzi e dorsi ---------- */

    private fun decks(): View {
        val body = FrameLayout(this)
        fun fill(tab: Int) {
            decksTab = tab
            body.removeAllViews()
            val view = when (tab) {
                0 -> deckGrid()
                1 -> backGrid()
                else -> column {
                    line(FlipPreview(context, art), dp(440))
                    line(label("${DECKS[art.deck]} · dorso ${BACKS[art.back]}\nTocca le carte per girarle", 14f, Ui.pal.soft), -2, dp(8))
                }
            }
            body.addView(view)
            if (Ui.motion.on) {
                view.alpha = 0f
                view.translationY = dp(24f)
                view.animate().alpha(1f).translationY(0f).setDuration(Ui.motion.time(240)).start()
            }
        }
        val content = column {
            setPadding(dp(16), dp(10), dp(16), dp(60))
            topBar("Mazzi e Dorsi")
            line(Segmented(context, listOf("Mazzi", "Dorsi", "Anteprima"), decksTab) { fill(it) }, dp(46), dp(16))
            line(body, -2, dp(18))
        }
        fill(decksTab)
        return page(content)
    }

    private fun deckGrid(): View = column {
        val thumbs = DECKS.indices.map { i ->
            val drawer = CardArt(context).also { it.deck = i }
            CardThumb(context, drawer, SETTEBELLO, DECKS[i]).also { it.chosen = i == art.deck }
        }
        thumbs.forEachIndexed { i, t ->
            t.setOnClickListener {
                art.deck = i; prefs.edit().putInt("deck", i).apply()
                thumbs.forEachIndexed { k, other -> other.chosen = k == i }
            }
        }
        for (pair in thumbs.chunked(2)) line(row { pair.forEach { cell(it, dp(200)) } }, -2, dp(8))
    }

    private fun backGrid(): View = column {
        val thumbs = BACKS.indices.map { i ->
            val drawer = CardArt(context).also { it.back = i }
            CardThumb(context, drawer, null, BACKS[i]).also { it.chosen = i == art.back }
        }
        thumbs.forEachIndexed { i, t ->
            t.setOnClickListener {
                art.back = i; prefs.edit().putInt("back", i).apply()
                thumbs.forEachIndexed { k, other -> other.chosen = k == i }
            }
        }
        line(row { thumbs.take(3).forEach { cell(it, dp(170)) } })
        line(row {
            addView(View(context), LinearLayout.LayoutParams(0, 1, 0.5f))
            thumbs.drop(3).forEach { cell(it, dp(170)) }
            addView(View(context), LinearLayout.LayoutParams(0, 1, 0.5f))
        }, -2, dp(10))
        line(label("Scegli il dorso delle carte", 14f, Ui.pal.soft), -2, dp(14))
    }

    /* ---------- statistiche ---------- */

    private fun stats(): View {
        val tabs = listOf("Generali", "Briscola", "Scopa", "Scopone")
        val body = FrameLayout(this)
        fun fill(tab: Int) {
            statsTab = tab
            val modes = Mode.values().filter { tab == 0 || group(it) == tabs[tab] }
            fun total(k: String, levels: IntRange = 0..2) = modes.sumOf { m -> levels.sumOf { l -> prefs.getInt("${m.name}_${l}_$k", 0) } }
            val won = total("v")
            val lost = total("p")
            val even = total("n")
            val all = won + lost + even
            val record = prefs.getInt("record_${if (tab == 0) "ALL" else tabs[tab]}", 0)
            val view = column {
                line(card {
                    line(Ring(context, if (all == 0) 0 else won * 100 / all), dp(168))
                    line(StatLine(context, Icon.TROPHY, Palette.GOLD, "Partite vinte", won), dp(40), dp(8))
                    line(StatLine(context, Icon.DOWN, 0xFFE0655D.toInt(), "Partite perse", lost), dp(40))
                    line(StatLine(context, Icon.EQUAL, 0xFF9DB8A8.toInt(), "Pareggi", even), dp(40))
                    line(StatLine(context, Icon.CARDS, Palette.GOLD, "Totale partite", all), dp(40))
                    line(StatLine(context, Icon.FLAME, 0xFFF29A3A.toInt(), "Record di vittorie di fila", record), dp(40))
                })
                line(card {
                    for (l in Ai.NAMES.indices) line(row {
                        cell(label(Ai.NAMES[l], 14f).apply { gravity = Gravity.START }, gap = 0)
                        addView(label("${total("v", l..l)} vinte · ${total("p", l..l)} perse · ${total("n", l..l)} pari", 14f, Ui.pal.soft))
                    }, -2, dp(4))
                }, -2, dp(12))
            }
            body.removeAllViews()
            body.addView(view)
            if (Ui.motion.on) {
                view.alpha = 0f
                view.animate().alpha(1f).setDuration(Ui.motion.time(240)).start()
            }
        }
        val content = column {
            setPadding(dp(16), dp(10), dp(16), dp(60))
            topBar("Statistiche")
            line(Segmented(context, tabs, statsTab) { fill(it) }, dp(46), dp(16))
            line(body, -2, dp(14))
            line(PillButton(context, null, "Azzera statistiche", false).apply {
                setOnClickListener {
                    AlertDialog.Builder(this@MainActivity).setMessage("Azzerare le statistiche?")
                        .setPositiveButton("Azzera") { _, _ ->
                            val e = prefs.edit()
                            for (m in Mode.values()) for (l in 0..2) for (k in listOf("v", "p", "n")) e.remove("${m.name}_${l}_$k")
                            for (g in listOf("ALL", "Briscola", "Scopa", "Scopone")) { e.remove("streak_$g"); e.remove("record_$g") }
                            e.apply()
                            open(Screen.STATS, 0)
                        }
                        .setNegativeButton("Annulla", null).show()
                }
            }, dp(50), dp(16))
        }
        fill(statsTab)
        return page(content)
    }

    /* ---------- impostazioni e info ---------- */

    private fun settings(): View = page(column {
        setPadding(dp(16), dp(10), dp(16), dp(60))
        topBar("Impostazioni")
        line(card {
            line(label("Tema", 15f, bold = true).apply { gravity = Gravity.START })
            line(Segmented(context, THEMES, themeIndex) {
                prefs.edit().putInt("theme", it).apply()
                post { refresh() }
            }, dp(46), dp(8))
            line(label("Auto segue il tema del telefono.", 12f, Ui.pal.soft).apply { gravity = Gravity.START }, -2, dp(6))
        }, -2, dp(18))
        line(card {
            line(label("Animazioni", 15f, bold = true).apply { gravity = Gravity.START })
            line(Segmented(context, Motion.values().map { it.title }, Ui.motion.ordinal) { setMotion(Motion.values()[it]) }, dp(46), dp(8))
            line(label("Fluide: carte in 3D, scintille e la frequenza più alta dello schermo (consuma più batteria).", 12f, Ui.pal.soft)
                .apply { gravity = Gravity.START }, -2, dp(6))
        }, -2, dp(12))
        line(card {
            line(label("Difficoltà del computer", 15f, bold = true).apply { gravity = Gravity.START })
            line(Segmented(context, Ai.NAMES.toList(), level) { prefs.edit().putInt("level", it).apply() }, dp(46), dp(8))
        }, -2, dp(12))
        line(PillButton(context, Icon.CARDS, "Dorso: ${BACKS[art.back]}").apply {
            setOnClickListener { decksTab = 1; open(Screen.DECKS, 1) }
        }, dp(52), dp(14))
    })

    private fun info(): View = page(column {
        setPadding(dp(16), dp(10), dp(16), dp(60))
        topBar("Info")
        val version = packageManager.getPackageInfo(packageName, 0).versionName
        line(card {
            line(label("MLTavolo", 26f, bold = true).apply { typeface = SERIF_TITLE })
            line(label("Briscola, Scopa e Scopone · versione $version", 13f, Ui.pal.soft), -2, dp(4))
        }, -2, dp(18))
        line(card {
            line(label("Crediti", 16f, bold = true).apply { gravity = Gravity.START })
            line(label("Carte napoletane e piacentine: scansioni di Florixc, Wikimedia Commons (pubblico dominio).\n\n" +
                "Carte siciliane: scansioni di Matsoftware, Wikimedia Commons, CC BY-SA 3.0, ritagliate e ridimensionate.\n" +
                "creativecommons.org/licenses/by-sa/3.0\n\nCarte trevigiane e dorsi: disegno di MLTavolo.", 14f)
                .apply { gravity = Gravity.START }, -2, dp(8))
        }, -2, dp(12))
    })

    /* ---------- ciclo di vita ---------- */

    override fun onPause() {
        game?.hostPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        game?.hostResume()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val before = Ui.pal
        if (Palette.of(this, themeIndex) !== before) {
            refresh()
            game?.table?.repaint()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            sheet != null -> closeSheet()
            screen == Screen.GAME -> game?.back()
            screen != Screen.MENU -> open(Screen.MENU, -1)
            else -> @Suppress("DEPRECATION") super.onBackPressed()
        }
    }

    override fun onDestroy() {
        game?.stop()
        super.onDestroy()
    }
}
