package br.com.tvlauncher

import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.animation.LinearInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.max
import kotlin.math.min

private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
private const val REQ_IMG = 1
private const val REQ_ROLE = 2
private const val REQ_BG = 3
private val INK = 0xFF0B0B14.toInt()

class MainActivity : Activity() {
    private var u = 10f                        // 1% da largura da tela: tudo escala junto
    private val all = ArrayList<AppEntry>()    // todos os apps (inclusive ocultos)
    private val apps = ArrayList<AppEntry>()   // só os que aparecem na tela
    private var favSet: Set<String> = emptySet()
    private var sel = 0
    private var zone = 0                       // 0 = lista de apps, 1 = botões do destaque, 2 = menu do topo
    private var sub = 0
    private val ui = Handler(Looper.getMainLooper())

    private lateinit var backdrop: Backdrop
    private lateinit var rail: RecyclerView
    private lateinit var lm: RowLM
    private lateinit var tileAdapter: TileAdapter
    private lateinit var bannerImg: ImageView
    private lateinit var media: MediaLayer
    private lateinit var heroLabel: TextView
    private lateinit var heroName: TextView
    private lateinit var heroDesc: TextView
    private lateinit var titleApps: TextView
    private lateinit var btnOpen: LinearLayout
    private lateinit var btnFav: LinearLayout
    private lateinit var favIcon: ImageView
    private lateinit var favText: TextView
    private lateinit var wifi: ImageView
    private lateinit var panel: FrameLayout
    private lateinit var panelBox: LinearLayout
    private val navItems = ArrayList<LinearLayout>()
    private val panelRows = ArrayList<TextView>()
    private val panelActs = ArrayList<() -> Unit>()
    private var panelOpen = false
    private var panelSel = 0
    private var panelView = "menu"

    private val bannerZoom = ValueAnimator.ofFloat(1f, 1.07f).apply {
        duration = 14000
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.REVERSE
        interpolator = LinearInterpolator()
        addUpdateListener { val z = it.animatedValue as Float; bannerImg.scaleX = z; bannerImg.scaleY = z }
    }

    // ---------- montagem da tela ----------
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        u = resources.displayMetrics.widthPixels / 100f
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        favSet = Repo.favs(this)

        val root = FrameLayout(this)
        root.clipChildren = false
        backdrop = Backdrop(this)
        backdrop.animated = Repo.prefs(this).getBoolean("ambient", true)
        root.addView(backdrop, MATCH, MATCH)

        // marca (canto superior esquerdo)
        val brand = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.BOTTOM }
        brand.addView(tv("GS", 3.0f, true, INK))
        brand.addView(tv("LAUNCHER", 1.45f, false, 0xFF55556A.toInt()).apply { setPadding((0.5f * u).toInt(), 0, 0, (0.35f * u).toInt()) })
        root.put(brand, 2.8f, 1.7f)

        // menu do topo: Início, Configurações, Personalizar
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = pill(0xCCFFFFFF.toInt(), 0x80FFFFFF.toInt(), 0.1f, 3f)
            setPadding((0.5f * u).toInt(), (0.4f * u).toInt(), (0.5f * u).toInt(), (0.4f * u).toInt())
        }
        listOf(R.drawable.ic_home to "Início", R.drawable.ic_settings to "Configurações", R.drawable.ic_brush to "Personalizar")
            .forEach { (ic, label) -> navItem(ic, label).also { navItems.add(it); nav.addView(it) } }
        root.addView(nav, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = (1.5f * u).toInt() })

        // wifi + data + hora (canto superior direito)
        val st = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = pill(0xCCFFFFFF.toInt(), 0x80FFFFFF.toInt(), 0.1f, 3f)
            setPadding((1.6f * u).toInt(), (0.9f * u).toInt(), (1.8f * u).toInt(), (0.9f * u).toInt())
        }
        wifi = ImageView(this).apply { setImageResource(R.drawable.ic_wifi); setColorFilter(INK) }
        st.addView(wifi, LinearLayout.LayoutParams((2.1f * u).toInt(), (2.1f * u).toInt()).apply { rightMargin = (1f * u).toInt() })
        st.addView(clock("EEE d MMM  HH:mm", 1.6f))
        root.addView(st, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.END).apply {
            topMargin = (1.5f * u).toInt(); rightMargin = (1.8f * u).toInt()
        })

        // banner grande (direita): foto, ou vídeo por cima
        bannerImg = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        media = MediaLayer(this)
        val box = FrameLayout(this).apply {
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) { o.setRoundRect(0, 0, v.width, v.height, 2.4f * u) }
            }
            clipToOutline = true
            setBackgroundColor(0x22000000)
            elevation = 0.8f * u
        }
        box.addView(bannerImg, MATCH, MATCH)
        box.addView(media, MATCH, MATCH)
        root.put(box, 42.6f, 6.7f, (54.5f * u).toInt(), (32.6f * u).toInt())

        // texto do destaque (esquerda)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        heroLabel = tv("", 1.35f, true, 0xFF5B32A8.toInt()).apply { letterSpacing = 0.16f }
        heroName = tv("", 6.8f, true, INK).apply { maxLines = 1; setPadding(0, (0.6f * u).toInt(), 0, 0) }
        heroDesc = tv("", 1.85f, false, 0xFF1C1C2B.toInt()).apply {
            maxLines = 3
            setLineSpacing(0f, 1.18f)
            setPadding(0, (1.6f * u).toInt(), 0, 0)
        }
        col.addView(heroLabel)
        col.addView(heroName)
        col.addView(heroDesc)

        btnOpen = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding((2.6f * u).toInt(), (1.2f * u).toInt(), (3f * u).toInt(), (1.2f * u).toInt())
        }
        btnOpen.addView(ImageView(this).apply { setImageResource(R.drawable.ic_play); setColorFilter(Color.WHITE) },
            LinearLayout.LayoutParams((1.6f * u).toInt(), (1.6f * u).toInt()).apply { rightMargin = (1f * u).toInt() })
        btnOpen.addView(tv("Abrir", 1.7f, true, Color.WHITE))
        btnFav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding((2.6f * u).toInt(), (1.2f * u).toInt(), (3f * u).toInt(), (1.2f * u).toInt())
        }
        favIcon = ImageView(this).apply { setImageResource(R.drawable.ic_star); setColorFilter(INK) }
        favText = tv("Adicionar aos favoritos", 1.7f, true, INK)
        btnFav.addView(favIcon, LinearLayout.LayoutParams((1.7f * u).toInt(), (1.7f * u).toInt()).apply { rightMargin = (1f * u).toInt() })
        btnFav.addView(favText)
        val btns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, (2.4f * u).toInt(), 0, 0) }
        btns.addView(btnOpen)
        btns.addView(btnFav, LinearLayout.LayoutParams(WRAP, WRAP).apply { leftMargin = (1.2f * u).toInt() })
        col.addView(btns)
        root.put(col, 3.1f, 9.6f, (37f * u).toInt(), WRAP)

        // lista de apps (embaixo)
        titleApps = tv("", 2.0f, true, INK)
        root.put(titleApps, 3.1f, 34.2f)
        lm = RowLM(this)
        tileAdapter = TileAdapter(apps, u, { favSet }) { it == sel && zone == 0 }
        rail = RecyclerView(this).apply {
            layoutManager = lm
            adapter = tileAdapter
            itemAnimator = null
            clipToPadding = false
            clipChildren = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isFocusable = false
            setHasFixedSize(true)
            setPadding((3.1f * u).toInt(), 0, (3.1f * u).toInt(), 0)
            elevation = 1.6f * u
        }
        root.put(rail, 0f, 37.4f, MATCH, (16f * u).toInt())

        // painel "Personalizar"
        panelBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pd = (2.2f * u).toInt()
            setPadding(pd, pd, pd, pd)
            background = GradientDrawable().apply {
                cornerRadius = 1.6f * u
                setColor(0xF2121A17.toInt())
                setStroke(max(1, (0.1f * u).toInt()), 0x33FFFFFF)
            }
        }
        panel = FrameLayout(this).apply { setBackgroundColor(0xB0000000.toInt()); visibility = View.GONE; elevation = 6f * u }
        panel.addView(panelBox, FrameLayout.LayoutParams((46f * u).toInt(), WRAP, Gravity.CENTER))
        root.addView(panel, MATCH, MATCH)

        setContentView(root)
        refreshFocus()
        updateHero()
        bannerZoom.start()
        load()
    }

    private fun FrameLayout.put(v: View, x: Float, y: Float, w: Int = WRAP, h: Int = WRAP) {
        addView(v, FrameLayout.LayoutParams(w, h).apply { leftMargin = (x * u).toInt(); topMargin = (y * u).toInt() })
    }

    private fun pill(color: Int, stroke: Int, sw: Float, r: Float) = GradientDrawable().apply {
        cornerRadius = r * u
        setColor(color)
        if (stroke != 0) setStroke(max(1, (sw * u).toInt()), stroke)
    }

    private fun tv(t: String, size: Float, bold: Boolean, color: Int = Color.WHITE) = TextView(this).apply {
        text = t
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, size * u)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        includeFontPadding = false
    }

    private fun clock(fmt: String, size: Float) = TextClock(this).apply {
        format12Hour = fmt
        format24Hour = fmt
        setTextColor(INK)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, size * u)
        typeface = Typeface.DEFAULT_BOLD
        includeFontPadding = false
    }

    private fun navItem(icon: Int, label: String): LinearLayout {
        val b = LinearLayout(this)
        b.orientation = LinearLayout.HORIZONTAL
        b.gravity = Gravity.CENTER
        b.setPadding((1.7f * u).toInt(), (0.85f * u).toInt(), (1.9f * u).toInt(), (0.85f * u).toInt())
        b.layoutParams = LinearLayout.LayoutParams(WRAP, WRAP).apply { leftMargin = (0.15f * u).toInt(); rightMargin = (0.15f * u).toInt() }
        val iv = ImageView(this)
        iv.setImageResource(icon)
        iv.setColorFilter(INK)
        b.addView(iv, LinearLayout.LayoutParams((1.9f * u).toInt(), (1.9f * u).toInt()).apply { rightMargin = (0.8f * u).toInt() })
        b.addView(tv(label, 1.55f, true, INK))
        return b
    }

    // ---------- apps ----------
    private fun load() {
        Thread {
            val list = Repo.load(this)
            runOnUiThread { if (!isDestroyed) setApps(list) }
        }.start()
    }

    private fun setApps(list: List<AppEntry>) {
        val keep = apps.getOrNull(sel)?.pkg ?: Repo.prefs(this).getString("last", null)
        all.clear()
        all.addAll(list)
        rebuildVisible(keep)
    }

    /** Lista da tela = todos os apps menos os ocultos, com os favoritos na frente. */
    private fun rebuildVisible(keep: String?) {
        val hid = Repo.hidden(this)
        favSet = Repo.favs(this)
        apps.clear()
        apps.addAll(all.filter { it.pkg !in hid }.sortedBy { if (it.pkg in favSet) 0 else 1 })
        tileAdapter.notifyDataSetChanged()
        sel = max(0, apps.indexOfFirst { it.pkg == keep })
        rail.post { lm.scrollToPositionWithOffset(max(0, sel - 3), 0); refreshRail() }
        updateHero()
    }

    private fun isMusic(p: String) = listOf("spotify", "music", "deezer", "tidal", "soundcloud", "radio").any { p.contains(it, true) }

    private fun updateHero() {
        val e = apps.getOrNull(sel)
        bannerImg.setImageBitmap(e?.banner)
        bannerImg.alpha = 0.35f
        bannerImg.animate().alpha(1f).setDuration(220).start()

        val name = e?.label ?: (if (all.isEmpty()) "Procurando apps…" else "Nenhum app na tela")
        heroName.text = name
        heroName.setTextSize(TypedValue.COMPLEX_UNIT_PX, (if (name.length > 16) 4.4f else if (name.length > 10) 5.6f else 6.8f) * u)
        if (e != null) {
            val lbl = Repo.label(this, e.pkg)
            heroLabel.text = (if (lbl.isNotEmpty()) lbl else if (isMusic(e.pkg)) "Música e podcasts" else if (e.tv) "Aplicativo de TV" else "Aplicativo").uppercase()
            val d = Repo.desc(this, e.pkg)
            heroDesc.text = if (d.isNotEmpty()) d else "Aperte OK para abrir ${e.label}. Em Personalizar você troca o ícone, o banner e esta descrição."
            val fav = e.pkg in favSet
            favText.text = if (fav) "Nos favoritos" else "Adicionar aos favoritos"
            favIcon.setColorFilter(if (fav) 0xFFE59A00.toInt() else INK)
            backdrop.setAccent(e.accent)
            Repo.prefs(this).edit().putString("last", e.pkg).apply()
        } else {
            heroLabel.text = ""
            heroDesc.text = "Abra Personalizar > Apps ocultos para mostrar seus apps de novo."
        }
        val n = apps.size
        val sb = SpannableStringBuilder("Apps  $n " + (if (n == 1) "instalado" else "instalados"))
        sb.setSpan(AbsoluteSizeSpan((1.5f * u).toInt()), 4, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.setSpan(ForegroundColorSpan(0xFF55556A.toInt()), 4, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        titleApps.text = sb
        scheduleMedia()
    }

    private val mediaRun = Runnable { applyMedia() }

    private fun scheduleMedia() {
        ui.removeCallbacks(mediaRun)
        ui.postDelayed(mediaRun, 280)
    }

    private fun applyMedia() {
        val e = apps.getOrNull(sel)
        media.show(if (e != null) Repo.bg(this, e.pkg) else null)
    }

    private fun refreshRail() {
        for (i in 0 until rail.childCount) {
            val v = rail.getChildAt(i) as? TileView ?: continue
            v.sel = rail.getChildAdapterPosition(v) == sel && zone == 0
        }
    }

    private fun select(i: Int) {
        if (apps.isEmpty()) return
        val n = i.coerceIn(0, apps.size - 1)
        if (n == sel) return
        val old = sel
        sel = n
        rail.smoothScrollToPosition(if (n > old) min(n + 1, apps.size - 1) else max(n - 1, 0))
        refreshRail()
        updateHero()
    }

    private fun scaleTo(v: View, on: Boolean) {
        val s = if (on) 1.07f else 1f
        v.animate().scaleX(s).scaleY(s).setDuration(140).start()
    }

    private fun refreshFocus() {
        val acc = apps.getOrNull(sel)?.accent ?: INK
        val onOpen = zone == 1 && sub == 0
        val onFav = zone == 1 && sub == 1
        btnOpen.background = pill(INK, if (onOpen) acc else 0, 0.4f, 3f)
        btnFav.background = pill(0xF2FFFFFF.toInt(), if (onFav) acc else 0, 0.4f, 3f)
        scaleTo(btnOpen, onOpen)
        scaleTo(btnFav, onFav)
        navItems.forEachIndexed { i, v ->
            val f = zone == 2 && sub == i
            v.background = when {
                f -> pill(Color.WHITE, acc, 0.3f, 3f)
                i == 0 -> pill(Color.WHITE, 0, 0f, 3f)
                else -> null
            }
            scaleTo(v, f)
        }
        refreshRail()
    }

    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_SHORT).show()

    // ---------- controle remoto ----------
    private fun isOk(c: Int) = c == KeyEvent.KEYCODE_DPAD_CENTER || c == KeyEvent.KEYCODE_ENTER || c == KeyEvent.KEYCODE_NUMPAD_ENTER

    override fun onKeyDown(code: Int, ev: KeyEvent): Boolean {
        if (panelOpen) {
            when {
                code == KeyEvent.KEYCODE_DPAD_UP -> { panelSel = max(0, panelSel - 1); refreshPanel() }
                code == KeyEvent.KEYCODE_DPAD_DOWN -> { panelSel = min(panelActs.size - 1, panelSel + 1); refreshPanel() }
                isOk(code) && ev.repeatCount == 0 -> panelActs.getOrNull(panelSel)?.invoke()
                code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_MENU ->
                    if (code == KeyEvent.KEYCODE_BACK && panelView != "menu") openPanel("menu") else closePanel()
            }
            return true
        }
        when {
            code == KeyEvent.KEYCODE_DPAD_LEFT -> {
                if (zone == 0) select(sel - 1) else sub = max(0, sub - 1)
            }
            code == KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (zone == 0) select(sel + 1) else sub = min(if (zone == 1) 1 else 2, sub + 1)
            }
            code == KeyEvent.KEYCODE_DPAD_UP -> { if (zone < 2) { zone++; sub = 0 } }
            code == KeyEvent.KEYCODE_DPAD_DOWN -> { if (zone > 0) { zone--; sub = 0 } }
            isOk(code) -> { if (ev.repeatCount == 0) ev.startTracking() }
            code == KeyEvent.KEYCODE_MENU -> openPanel()
            code == KeyEvent.KEYCODE_BACK -> { }
            else -> return super.onKeyDown(code, ev)
        }
        refreshFocus()
        return true
    }

    override fun onKeyUp(code: Int, ev: KeyEvent): Boolean {
        if (isOk(code) && !panelOpen && ev.isTracking && !ev.isCanceled) {
            activate()
            return true
        }
        return super.onKeyUp(code, ev)
    }

    override fun onKeyLongPress(code: Int, ev: KeyEvent): Boolean {
        if (isOk(code) && !panelOpen && zone == 0) {
            openPanel()
            return true
        }
        return super.onKeyLongPress(code, ev)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { /* o launcher não fecha com Voltar */ }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)          // botão Home apertado de novo
        if (panelOpen) closePanel()
        zone = 0
        sub = 0
        refreshFocus()
    }

    private fun launchApp(e: AppEntry?) {
        if (e == null) return
        try { startActivity(e.intent) } catch (x: Exception) { toast("Não foi possível abrir ${e.label}") }
    }

    private fun toggleFav() {
        val e = apps.getOrNull(sel) ?: return
        val on = e.pkg !in favSet
        Repo.setFav(this, e.pkg, on)
        rebuildVisible(e.pkg)
        toast(if (on) "${e.label} adicionado aos favoritos" else "${e.label} removido dos favoritos")
    }

    private fun activate() {
        when (zone) {
            0 -> launchApp(apps.getOrNull(sel))
            1 -> if (sub == 0) launchApp(apps.getOrNull(sel)) else toggleFav()
            else -> when (sub) {
                0 -> { zone = 0; sub = 0; select(0); refreshFocus() }
                1 -> try {
                    startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (x: Exception) { toast("Configurações indisponíveis") }
                else -> openPanel()
            }
        }
    }

    // ---------- painel Personalizar ----------
    private fun openPanel(view: String = "menu", keep: Int = 0) {
        panelView = view
        val e = apps.getOrNull(sel)
        val hid = Repo.hidden(this)
        panelBox.removeAllViews()
        panelRows.clear()
        panelActs.clear()
        val title = when (view) {
            "icon" -> "Imagem do ícone"
            "bg" -> "Banner (foto ou vídeo)"
            "hidden" -> "Apps ocultos"
            else -> "Personalizar"
        }
        panelBox.addView(tv(title, 2.4f, true))
        val sub = when {
            view == "hidden" -> "Escolha um app para ele voltar à tela"
            e != null -> "App selecionado: ${e.label}"
            else -> "Nenhum app na tela"
        }
        panelBox.addView(tv(sub, 1.25f, false, 0xFFA9C4B6.toInt()).apply { setPadding(0, (0.5f * u).toInt(), 0, (0.8f * u).toInt()) })
        if (view == "bg") {
            panelBox.addView(tv("Foto ou vídeo sem limite de tamanho. O vídeo toca sem som, em loop, no banner grande.", 1.1f, false, 0xFFA9C4B6.toInt())
                .apply { setPadding(0, 0, 0, (0.6f * u).toInt()) })
        }

        fun row(t: String, a: () -> Unit) {
            val r = tv(t, 1.5f, false).apply {
                setPadding((1.4f * u).toInt(), (0.8f * u).toInt(), (1.4f * u).toInt(), (0.8f * u).toInt())
            }
            panelBox.addView(r, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = (0.3f * u).toInt() })
            panelRows.add(r)
            panelActs.add(a)
        }

        when (view) {
            "icon" -> {
                row("Escolher arquivo") { pickFile(REQ_IMG) }
                row("Colar link (URL)") { askUrl(REQ_IMG) }
                if (e != null && e.custom) row("Remover imagem do ícone") { removeImg() }
                row("Voltar") { openPanel("menu") }
            }
            "bg" -> {
                row("Escolher foto ou vídeo (arquivo)") { pickFile(REQ_BG) }
                row("Colar link (URL) de foto ou vídeo") { askUrl(REQ_BG) }
                if (e != null && Repo.bg(this, e.pkg) != null) row("Remover banner personalizado") { clearBg() }
                row("Voltar") { openPanel("menu") }
            }
            "hidden" -> {
                val list = all.filter { it.pkg in hid }
                if (list.isEmpty()) row("Nenhum app oculto") { }
                for (a in list) row("Mostrar: ${a.label}") { unhide(a) }
                row("Voltar") { openPanel("menu") }
            }
            else -> {
                if (e != null) {
                    row("Imagem do ícone…") { openPanel("icon") }
                    row("Banner (foto ou vídeo)…") { openPanel("bg") }
                    row("Descrição do app…") { askText("Descrição de ${e.label}", "Ex.: O melhor app de música", Repo.desc(this, e.pkg)) { Repo.setDesc(this, e.pkg, it) } }
                    row("Texto pequeno acima do nome…") { askText("Texto de ${e.label}", "Ex.: MÚSICA E PODCASTS", Repo.label(this, e.pkg)) { Repo.setLabel(this, e.pkg, it) } }
                    row("Ocultar este app da tela") { hideApp() }
                }
                row("Apps ocultos… (${all.count { it.pkg in hid }})") { openPanel("hidden") }
                if (e != null) {
                    row("Mover app para a esquerda") { move(-1) }
                    row("Mover app para a direita") { move(1) }
                }
                row("Fundo animado: " + (if (backdrop.animated) "ligado" else "desligado")) { toggleAnim() }
                row("Definir como launcher padrão") { setDefault() }
                row("Fechar") { closePanel() }
            }
        }

        panelSel = keep.coerceIn(0, panelActs.size - 1)
        panelOpen = true
        panel.visibility = View.VISIBLE
        refreshPanel()
    }

    private fun refreshPanel() {
        panelRows.forEachIndexed { i, r ->
            val on = i == panelSel
            r.setTextColor(if (on) Color.WHITE else 0xFFB8CBC0.toInt())
            r.background = if (on) GradientDrawable().apply {
                cornerRadius = 1f * u
                setColor(0x33FFFFFF)
                setStroke(max(1, (0.2f * u).toInt()), apps.getOrNull(sel)?.accent ?: Color.WHITE)
            } else null
        }
    }

    private fun closePanel() {
        panelOpen = false
        panel.visibility = View.GONE
    }

    private fun toggleAnim() {
        backdrop.animated = !backdrop.animated
        Repo.prefs(this).edit().putBoolean("ambient", backdrop.animated).apply()
        openPanel("menu", panelSel)
    }

    private fun move(d: Int) {
        val j = sel + d
        if (j < 0 || j >= apps.size) return
        java.util.Collections.swap(apps, sel, j)
        val rest = all.filter { it !in apps }
        all.clear()
        all.addAll(apps)
        all.addAll(rest)
        Repo.saveOrder(this, all)
        sel = j
        tileAdapter.notifyDataSetChanged()
        rail.post { lm.scrollToPositionWithOffset(max(0, sel - 3), 0); refreshRail() }
    }

    // ---------- ocultar / mostrar app ----------
    private fun hideApp() {
        closePanel()
        val e = apps.getOrNull(sel) ?: return
        val next = apps.getOrNull(sel + 1)?.pkg ?: apps.getOrNull(sel - 1)?.pkg
        Repo.setHidden(this, e.pkg, true)
        rebuildVisible(next)
        toast("${e.label} ocultado. Para mostrar: Personalizar > Apps ocultos")
    }

    private fun unhide(e: AppEntry) {
        Repo.setHidden(this, e.pkg, false)
        closePanel()
        rebuildVisible(e.pkg)
        toast("${e.label} voltou para a tela")
    }

    // ---------- textos (descrição e texto pequeno) ----------
    private fun askText(title: String, hint: String, current: String, save: (String) -> Unit) {
        closePanel()
        val et = EditText(this)
        et.hint = hint
        et.setText(current)
        et.setSingleLine()
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(title)
            .setView(et)
            .setPositiveButton("Salvar") { _, _ ->
                save(et.text.toString().trim())
                updateHero()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    // ---------- imagem do ícone e banner ----------
    private fun pickFile(req: Int) {
        closePanel()
        try {
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            if (req == REQ_BG) {
                i.type = "*/*"
                i.putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "video/*"))
            } else i.type = "image/*"
            startActivityForResult(i, req)
        } catch (x: Exception) {
            toast("Esta TV não tem seletor de arquivos. Use a opção \"colar link\".")
        }
    }

    private fun askUrl(req: Int) {
        closePanel()
        val et = EditText(this)
        et.hint = "https://..."
        et.setSingleLine()
        et.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(if (req == REQ_BG) "Link da foto ou vídeo do banner" else "Link da imagem do ícone")
            .setView(et)
            .setPositiveButton("Salvar") { _, _ ->
                val src = et.text.toString().trim()
                if (req == REQ_BG) applyBg(src) else applyImage(src)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (res == RESULT_OK && (req == REQ_IMG || req == REQ_BG)) {
            data?.data?.let { if (req == REQ_IMG) applyImage(it.toString()) else applyBg(it.toString()) }
        }
    }

    private fun applyImage(src: String) {
        val e = apps.getOrNull(sel) ?: return
        if (src.isEmpty()) return
        toast("Carregando imagem…")
        Thread {
            val ok = Repo.saveCustom(this, e.pkg, src)
            if (ok) Repo.build(this, e)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                if (ok) {
                    tileAdapter.notifyItemChanged(apps.indexOf(e))
                    updateHero()
                    toast("Imagem aplicada")
                } else toast("Não consegui usar essa imagem")
            }
        }.start()
    }

    private fun removeImg() {
        closePanel()
        val e = apps.getOrNull(sel) ?: return
        Repo.customFile(this, e.pkg).delete()
        Thread {
            Repo.build(this, e)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                tileAdapter.notifyItemChanged(apps.indexOf(e))
                updateHero()
            }
        }.start()
    }

    private fun applyBg(src: String) {
        val e = apps.getOrNull(sel) ?: return
        if (src.isEmpty()) return
        toast("Salvando banner… vídeo grande pode demorar")
        Thread {
            val ok = Repo.saveBg(this, e.pkg, src)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                if (ok) { toast("Banner aplicado"); scheduleMedia() } else toast("Não consegui usar esse arquivo ou link")
            }
        }.start()
    }

    private fun clearBg() {
        closePanel()
        val e = apps.getOrNull(sel) ?: return
        Repo.removeBg(this, e.pkg)
        scheduleMedia()
        toast("Banner removido")
    }

    // ---------- launcher padrão ----------
    private fun setDefault() {
        closePanel()
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                val rm = getSystemService(RoleManager::class.java)
                if (rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
                    if (rm.isRoleHeld(RoleManager.ROLE_HOME)) { toast("Este já é o launcher padrão"); return }
                    startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), REQ_ROLE)
                    return
                }
            } catch (x: Exception) { /* tenta o próximo método */ }
        }
        try {
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
            return
        } catch (x: Exception) { /* tenta o próximo método */ }
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Definir como launcher padrão")
            .setMessage(
                "Esta TV não oferece essa opção nas configurações.\n\n" +
                "Jeito mais seguro (Chromecast com Google TV): instale o app Button Mapper e faça o botão Home " +
                "abrir \"GS Launcher\".\n\n" +
                "Jeito avançado (ADB, por sua conta e risco, em alguns Google TV pode travar o boot):\n" +
                "adb shell pm disable-user --user 0 com.google.android.apps.tv.launcherx\n" +
                "adb shell pm disable-user --user 0 com.google.android.tungsten.setupwraith\n\n" +
                "Para desfazer: troque disable-user por enable nos dois comandos.\n\n" +
                "Em TVs Android TV comuns (Sony, TCL, Shield...), apertar Home costuma perguntar qual launcher usar."
            )
            .setPositiveButton("Entendi", null)
            .show()
    }

    // ---------- wifi e ciclo de vida ----------
    private val netCb = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { runOnUiThread { refreshNet() } }
        override fun onLost(network: Network) { runOnUiThread { refreshNet() } }
        override fun onCapabilitiesChanged(network: Network, c: NetworkCapabilities) { runOnUiThread { refreshNet() } }
    }

    private fun refreshNet() {
        if (isDestroyed) return
        val cm = getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        val ok = caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        wifi.alpha = if (ok) 1f else 0.3f
    }

    private val reloadRun = Runnable { load() }
    private val pkgRx = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            ui.removeCallbacks(reloadRun)
            ui.postDelayed(reloadRun, 1500)
        }
    }

    override fun onStart() {
        super.onStart()
        try {
            getSystemService(ConnectivityManager::class.java).registerNetworkCallback(NetworkRequest.Builder().build(), netCb)
        } catch (x: Exception) { }
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(this, pkgRx, f, ContextCompat.RECEIVER_EXPORTED)
        refreshNet()
    }

    override fun onStop() {
        super.onStop()
        try { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(netCb) } catch (x: Exception) { }
        try { unregisterReceiver(pkgRx) } catch (x: Exception) { }
    }

    override fun onResume() {
        super.onResume()
        backdrop.running = true
        media.resume()
        if (bannerZoom.isPaused) bannerZoom.resume()
    }

    override fun onPause() {
        super.onPause()
        backdrop.running = false
        media.pause()
        if (bannerZoom.isRunning) bannerZoom.pause()
    }
}
