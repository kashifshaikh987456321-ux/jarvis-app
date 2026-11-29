package com.kashif.jarvis

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.*

class MainActivity : Activity() {
    private val h = Handler(Looper.getMainLooper())
    override fun onResume() { super.onResume(); Overlay.appVisible = true }
    override fun onPause() { Overlay.appVisible = false; super.onPause() }
    private lateinit var statusView: TextView
    private lateinit var startBtn: Button
    private lateinit var orb: OrbView
    private lateinit var chat: LinearLayout
    private lateinit var chatScroll: ScrollView
    private lateinit var tabVoice: TextView
    private lateinit var tabLog: TextView
    private lateinit var worldBox: LinearLayout
    private lateinit var dateView: TextView
    private lateinit var termBtn: TextView
    private var showLog = false
    private var lastLog = ""
    private var tickN = 0
    private var worldLoading = false

    @Suppress("DEPRECATION")
    private fun isRunning(): Boolean = try {
        (getSystemService(ACTIVITY_SERVICE) as android.app.ActivityManager).getRunningServices(100)
            .any { it.service.className == JarvisService::class.java.name }
    } catch (e: Exception) { false }

    private fun d(v: Int) = Ui.dp(this, v)
    private fun lp(w: Int, hh: Int, wt: Float = 0f) = LinearLayout.LayoutParams(w, hh, wt)
    private fun label(t: String) = TextView(this).apply { text = t; textSize = 10.5f; typeface = Ui.MONO; setTextColor(Ui.CYAN); letterSpacing = 0.25f }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        CrashLog.install(this)
        try { Memory.init(this) } catch (e: Exception) {}
        val prefs = getSharedPreferences("jarvis", MODE_PRIVATE)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(12), d(10), d(12), d(20)) }

        // ---- top bar
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(LogoView(this), lp(d(26), d(26)))
        head.addView(TextView(this).apply { text = "JARVIS"; textSize = 14f; typeface = Ui.MONO; setTextColor(Ui.TEXT); letterSpacing = 0.22f; setPadding(d(8), 0, 0, 0) })
        head.addView(TextView(this).apply { text = "v89"; textSize = 9f; typeface = Ui.MONO; setTextColor(Ui.DIM); setPadding(d(8), d(3), 0, 0) })
        head.addView(View(this), lp(0, 1, 1f))
        statusView = TextView(this).apply { textSize = 9.5f; typeface = Ui.MONO; letterSpacing = 0.1f; setPadding(d(10), d(3), d(10), d(3)) }
        head.addView(statusView)
        col.addView(head)

        // ---- hub: nodes -> glowing lines -> Jarvis panel
        val names = listOf("MEMORY", "SKILLS", "CHARACTER", "SETTING")
        val colors = intArrayOf(Ui.CYAN, Ui.GREEN, Ui.RED, Ui.GRAY)
        val targets = listOf(MemoryActivity::class.java, SkillsActivity::class.java, CharacterActivity::class.java, SettingsActivity::class.java)
        val hub = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val nodes = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        for (i in names.indices) {
            nodes.addView(NodeView(this, names[i], colors[i], i).apply {
                setOnClickListener { startActivity(Intent(this@MainActivity, targets[i])) }
            }, lp(-1, 0, 1f).apply { setMargins(0, d(8), 0, d(8)) })
        }
        val hubH = d(165)
        hub.addView(nodes, lp(0, hubH, 0.3f))
        hub.addView(LinesView(this, colors), lp(0, hubH, 0.2f))
        orb = OrbView(this)
        termBtn = TextView(this).apply {
            text = "TERMINATE"; textSize = 7.5f; typeface = Ui.MONO; letterSpacing = 0.15f
            gravity = Gravity.CENTER; setTextColor(Ui.TEXT); setPadding(d(9), 0, d(9), 0)
            background = TagBg(Color.rgb(60, 18, 26), Ui.RED, 4, d(7).toFloat())
            setOnClickListener { stopService(Intent(this@MainActivity, JarvisService::class.java)) }
        }
        // TERMINATE + mic sit inside the orb panel at the bottom, like the reference; shown only while Jarvis is on
        val ctrl = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            // empty spacer as wide as the mic + gap, so TERMINATE sits in the middle of the panel and the mic is on its right
            addView(View(this@MainActivity), lp(d(32), 1))
            addView(termBtn, lp(-2, d(20)))
            addView(MicGlyph(this@MainActivity), lp(d(24), d(24)).apply { marginStart = d(8) })
        }
        // status pill at the bottom of the orb panel, like the reference ("Opening the voice channel...")
        val statusPill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(d(10), d(4), d(4), d(4))
            background = Ui.box(this@MainActivity, Color.argb(235, 10, 18, 26), Ui.tint(Ui.CYAN, 80), 14)
            visibility = View.GONE
            addView(TextView(this@MainActivity).apply {
                text = "⋯ Opening the voice channel..."; textSize = 8.5f; typeface = Ui.MONO; setTextColor(Ui.TEXT)
                maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
            }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(TextView(this@MainActivity).apply {
                text = "✕"; textSize = 10f; setTextColor(Ui.DIM); gravity = Gravity.CENTER
                setPadding(d(6), 0, d(6), 0)
                setOnClickListener { (parent as View).visibility = View.GONE }
            })
        }
        val orbFrame = FrameLayout(this).apply {
            addView(orb, FrameLayout.LayoutParams(-1, -1))
            // small dot where the connector lines end, like the reference
            // glowing dot where the lines end, same style as the dots on the tabs (small core + soft glow)
            addView(View(this@MainActivity).apply {
                background = android.graphics.drawable.GradientDrawable().apply {
                    setShape(android.graphics.drawable.GradientDrawable.OVAL)
                    setGradientType(android.graphics.drawable.GradientDrawable.RADIAL_GRADIENT)
                    setGradientRadius(d(4).toFloat())
                    setColors(intArrayOf(Color.argb(170, 0, 220, 230), Color.argb(0, 0, 220, 230)))
                }
            }, FrameLayout.LayoutParams(d(9), d(9), Gravity.START or Gravity.CENTER_VERTICAL).apply { marginStart = d(6) })
            addView(View(this@MainActivity).apply {
                background = android.graphics.drawable.GradientDrawable().apply {
                    setShape(android.graphics.drawable.GradientDrawable.OVAL)
                    setColor(Ui.CYAN)
                }
            }, FrameLayout.LayoutParams(d(3), d(3), Gravity.START or Gravity.CENTER_VERTICAL).apply { marginStart = d(9) })
            addView(statusPill, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { setMargins(d(10), 0, d(10), d(12)) })
            addView(ctrl, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = d(10) })
        }
        hub.addView(orbFrame, lp(0, hubH, 0.5f))
        // top row over the orb panel: "new | classic" toggle and gear, like the reference
        val seg = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(d(2), d(1), d(2), d(1))
            background = Ui.box(this@MainActivity, Color.argb(230, 10, 18, 26), Ui.tint(Ui.CYAN, 70), 8)
            addView(TextView(this@MainActivity).apply {
                text = "● new"; textSize = 8f; typeface = Ui.MONO; setTextColor(Ui.TEXT)
                setPadding(d(8), d(1), d(8), d(1))
                background = Ui.box(this@MainActivity, Color.rgb(36, 46, 54), Color.TRANSPARENT, 9)
            })
            addView(TextView(this@MainActivity).apply {
                text = "● classic"; textSize = 8f; typeface = Ui.MONO; setTextColor(Ui.DIM)
                setPadding(d(8), d(1), d(8), d(1))
            })
        }
        val gear = TextView(this).apply {
            text = "⚙"; textSize = 11f; gravity = Gravity.CENTER; setTextColor(Ui.CYAN)
            background = Ui.box(this@MainActivity, Color.argb(230, 10, 18, 26), Ui.CYAN, 9)
        }
        val modeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        modeRow.addView(seg, lp(-2, -2))
        modeRow.addView(gear, lp(d(22), d(22)).apply { marginStart = d(5) })
        val modeLine = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        modeLine.addView(View(this), lp(0, 1, 0.5f))
        modeLine.addView(modeRow, lp(0, -2, 0.5f))
        col.addView(modeLine, lp(-1, -2).apply { topMargin = d(8) })
        col.addView(hub, lp(-1, -2).apply { topMargin = d(4) })

        // ---- power button
        startBtn = Button(this).apply {
            textSize = 10.5f; typeface = Ui.MONO; setTextColor(Ui.TEXT); isAllCaps = true; letterSpacing = 0.2f
            gravity = Gravity.CENTER; setPadding(0, 0, 0, 0); includeFontPadding = false; minHeight = 0
            setOnClickListener {
                if (!isRunning()) {
                    statusPill.visibility = View.VISIBLE
                    if ((prefs.getString("key", "") ?: "").isBlank()) Toast.makeText(this@MainActivity, "Add your Gemini key in Settings first", Toast.LENGTH_LONG).show()
                    try { startForegroundService(Intent(this@MainActivity, JarvisService::class.java).putExtra("manual", true).putExtra("t", System.currentTimeMillis())) } catch (e: Exception) { Logx.add("Start fail: ${e.javaClass.simpleName}") }
                } else {
                    stopService(Intent(this@MainActivity, JarvisService::class.java))
                }
            }
        }
        col.addView(startBtn, lp(-1, d(30)).apply { topMargin = d(10) })

        // ---- your world
        val world = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(d(12), d(10), d(12), d(12))
            background = PanelBg(Ui.PANEL, Ui.CYAN, d(18).toFloat())
        }
        val wHead = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        wHead.addView(label("YOUR WORLD"), lp(0, -2, 1f))
        wHead.addView(TextView(this).apply { text = "↻"; textSize = 20f; setTextColor(Ui.CYAN); setPadding(d(10), 0, d(4), 0); setOnClickListener { loadWorld(true) } })
        world.addView(wHead)
        world.addView(GlobeView(this), lp(-1, d(190)).apply { topMargin = d(2) })
        dateView = TextView(this).apply { textSize = 10.5f; setTextColor(Ui.DIM); setPadding(0, d(4), 0, 0) }
        world.addView(dateView)
        world.addView(TextView(this).apply { text = "Three things for you today"; textSize = 14f; setTextColor(Ui.TEXT); typeface = android.graphics.Typeface.DEFAULT_BOLD; setPadding(0, d(2), 0, d(2)) })
        world.addView(TextView(this).apply { text = "Picked from your memories, found on the web today."; textSize = 10f; setTextColor(Ui.DIM) })
        worldBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        world.addView(worldBox, lp(-1, -2).apply { topMargin = d(10) })

        // ---- voice / log panel
        val voice = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(d(12), d(8), d(12), d(10))
            background = PanelBg(Ui.PANEL, Ui.CYAN, d(14).toFloat())
        }
        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        tabVoice = TextView(this).apply { text = "VOICE"; textSize = 10.5f; typeface = Ui.MONO; letterSpacing = 0.2f; setPadding(0, d(2), d(16), d(2)); setOnClickListener { showLog = false; lastLog = ""; styleTabs(); renderChat() } }
        tabLog = TextView(this).apply { text = "LOG"; textSize = 10.5f; typeface = Ui.MONO; letterSpacing = 0.2f; setPadding(0, d(2), d(16), d(2)); setOnClickListener { showLog = true; lastLog = ""; styleTabs(); renderChat() } }
        tabs.addView(tabVoice); tabs.addView(tabLog)
        voice.addView(tabs)
        chat = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, d(8), 0, d(8)) }
        chatScroll = ScrollView(this).apply {
            addView(chat, ViewGroup.LayoutParams(-1, -2))
            isVerticalScrollBarEnabled = true
            isFillViewport = false
            overScrollMode = android.view.View.OVER_SCROLL_ALWAYS
        }
        voice.addView(chatScroll, lp(-1, d(260)))
        // typing bar
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = Ui.box(this@MainActivity, Color.argb(255, 14, 32, 46), Ui.tint(Ui.CYAN, 90), 22)
            setPadding(d(14), 0, d(6), 0)
        }
        val input = EditText(this).apply {
            hint = "Type to Jarvis..."; textSize = 12.5f; setTextColor(Ui.TEXT); setHintTextColor(Ui.DIM)
            background = null; maxLines = 3; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = EditorInfo.IME_ACTION_SEND
        }
        val send = TextView(this).apply {
            text = "➤"; textSize = 14f; gravity = Gravity.CENTER; setTextColor(Color.rgb(4, 10, 17))
            background = Ui.box(this@MainActivity, Ui.CYAN, Ui.CYAN, 18)
        }
        val doSend = {
            val t = input.text.toString().trim()
            if (t.isNotEmpty()) {
                val s = JarvisService.inst
                if (s == null || !isRunning()) Toast.makeText(this, "Start Jarvis first", Toast.LENGTH_SHORT).show()
                else { s.typed(t); input.setText("") }
            }
        }
        send.setOnClickListener { doSend() }
        input.setOnEditorActionListener { _, a, _ -> if (a == EditorInfo.IME_ACTION_SEND) { doSend(); true } else false }
        bar.addView(input, lp(0, -2, 1f)); bar.addView(send, lp(d(28), d(28)).apply { setMargins(d(4), d(4), d(2), d(4)) })
        voice.addView(bar, lp(-1, -2).apply { topMargin = d(6) })
        col.addView(voice, lp(-1, -2).apply { topMargin = d(12) })

        // ---- "what do you want to see" reference panel: header, isometric layers, numbered options
        val suggestions = listOf("Check today's weather", "Check my messages", "Show today's schedule", "Play a song")
        col.addView(HubView(this, suggestions) { suggestion ->
            val js = JarvisService.inst
            if (js == null || !isRunning()) Toast.makeText(this, "Start Jarvis first", Toast.LENGTH_SHORT).show()
            else js.typed(suggestion)
        }, lp(-1, d(262)).apply { topMargin = d(12) })
        col.addView(world, lp(-1, -2).apply { topMargin = d(12) })

        setContentView(ScrollView(this).apply {
            background = android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.rgb(3, 8, 14), Color.rgb(7, 18, 30)))
            isFillViewport = true
            addView(col, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        })
        try { window.decorView.isForceDarkAllowed = false } catch (e: Throwable) {}
        window.statusBarColor = Ui.BG
        window.navigationBarColor = Ui.BG
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        styleTabs()
        dateView.text = java.text.SimpleDateFormat("EEEE, d MMMM", java.util.Locale.ENGLISH).format(java.util.Date())
        loadWorld(false)

        val tick = object : Runnable {
            override fun run() {
                val on = isRunning()
                orb.setOn(on)
                ctrl.visibility = if (on) View.VISIBLE else View.GONE
                if (on) statusPill.visibility = View.GONE
                statusView.text = if (on) "● ONLINE" else "○ OFFLINE"
                statusView.setTextColor(if (on) Ui.GREEN else Ui.DIM)
                statusView.background = Ui.box(this@MainActivity, Ui.tint(if (on) Ui.GREEN else Ui.DIM, 25), if (on) Ui.GREEN else Ui.DIM, 16)
                startBtn.text = if (on) "STOP JARVIS" else "START JARVIS"
                startBtn.background = TagBg(if (on) Color.rgb(48, 18, 24) else Color.rgb(10, 44, 50), if (on) Ui.RED else Ui.CYAN, 4, d(10).toFloat())
                renderChat()
                h.postDelayed(this, 1000)
            }
        }
        h.post(tick)
    }

    private fun styleTabs() {
        tabVoice.setTextColor(if (!showLog) Ui.CYAN else Ui.DIM)
        tabLog.setTextColor(if (showLog) Ui.CYAN else Ui.DIM)
    }

    private fun bubble(text: String, mine: Boolean): TextView = TextView(this).apply {
        this.text = text; textSize = 12.5f; setTextColor(Ui.TEXT); maxWidth = d(250); setLineSpacing(0f, 1.05f)
        setPadding(d(10), d(6), d(10), d(6))
        background = if (mine) Ui.box(this@MainActivity, Ui.tint(Ui.CYAN, 38), Ui.tint(Ui.CYAN, 160), 14)
                     else Ui.box(this@MainActivity, Color.argb(255, 16, 36, 52), Ui.tint(Ui.LINE, 255), 14)
    }

    private fun renderChat() {
        val items = Logx.entries()
        val key = (if (showLog) "L" else "V") + items.joinToString("\u0001")
        if (key == lastLog) return
        lastLog = key
        chat.removeAllViews()
        if (!showLog) {
            var any = false
            for (e in items) {
                when {
                    e.startsWith("You:") -> { any = true; chat.addView(bubble(e.removePrefix("You:").trim(), true), lp(-2, -2).apply { gravity = Gravity.END; topMargin = d(6) }) }
                    e.startsWith("Jarvis:") -> { any = true; chat.addView(bubble(e.removePrefix("Jarvis:").trim(), false), lp(-2, -2).apply { gravity = Gravity.START; topMargin = d(6) }) }
                    e.startsWith("Error") || Regex("fail|exception|crash|HTTP \\d", RegexOption.IGNORE_CASE).containsMatchIn(e) ->
                        chat.addView(TextView(this).apply { text = "⚠ $e"; textSize = 11f; setTextColor(Ui.RED); setPadding(0, d(6), 0, 0) })
                }
            }
            if (!any) chat.addView(TextView(this).apply {
                text = "SYSTEM READY\nYour personal AI assistant. Say \"Hey Jarvis\" or type below."
                textSize = 12.5f; setTextColor(Ui.DIM); gravity = Gravity.CENTER; setPadding(0, d(70), 0, 0)
            }, lp(-1, -2))
        } else {
            for (e in items) chat.addView(TextView(this).apply {
                text = e; textSize = 11.5f; typeface = android.graphics.Typeface.MONOSPACE
                setTextColor(when { e.startsWith("You:") -> Ui.CYAN; e.startsWith("Jarvis:") -> Ui.TEXT; e.startsWith("Error") -> Ui.RED; else -> Ui.DIM })
                setPadding(0, d(3), 0, d(3))
            })
        }
        chatScroll.post {
            chatScroll.fullScroll(View.FOCUS_DOWN)
            chatScroll.postDelayed({ chatScroll.fullScroll(View.FOCUS_DOWN) }, 120)
        }
    }

    // ---- "Three things for you today": Gemini + Google Search, cached for the day
    private fun loadWorld(force: Boolean) {
        val p = getSharedPreferences("jarvis", MODE_PRIVATE)
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        val cached = p.getString("world", "") ?: ""
        if (!force && cached.isNotBlank() && p.getString("world_day", "") == today) { renderWorld(cached); return }
        if (cached.isNotBlank()) renderWorld(cached) else renderWorld("")
        val key = p.getString("key", "") ?: ""
        if (key.isBlank() || worldLoading) return
        worldLoading = true
        Thread {
            var out = ""
            try {
                val prompt = "Kashif ke baare mein jo yaad hai: ${Memory.facts().takeLast(12).joinToString("; ")}.\\n" +
                    "Google Search se AAJ ki 3 taaza, kaam ki ya dilchasp khabrein/cheezein dhundo jo Kashif ki pasand aur zindagi se milti hon (movies, technology, AI, jahan wo rehte hain wahan ki baat, etc.). " +
                    "Jawab sirf 3 lines mein, har line is format mein: Chhota title | 1-2 vakya Hinglish (Roman) mein saar. Koi numbering, markdown, ya extra text nahi. [IGNORE] kabhi nahi."
                out = Gemini.simple(key, prompt, true)
            } catch (e: Exception) { Logx.add("Error: world update failed (${e.javaClass.simpleName})") }
            val lines = out.replace("*", "").replace("#", "").lines().map { it.trim().trimStart('-', '•', ' ', '1', '2', '3', '.', ')') }.filter { it.contains("|") && it.length > 12 }.take(3)
            if (lines.isNotEmpty()) {
                val txt = lines.joinToString("\n")
                p.edit().putString("world", txt).putString("world_day", today).apply()
                h.post { renderWorld(txt) }
            }
            worldLoading = false
        }.start()
    }

    private fun renderWorld(txt: String) {
        worldBox.removeAllViews()
        val rows = txt.lines().filter { it.contains("|") }.map { it.substringBefore("|").trim() to it.substringAfter("|").trim() }
        val items = if (rows.isNotEmpty()) rows else {
            val f = try { Memory.facts().takeLast(3).reversed() } catch (e: Exception) { emptyList() }
            if (f.isEmpty()) listOf("Getting started" to "Add your Gemini key in Settings, then tell Jarvis about yourself. Your daily picks will show up here.")
            else f.map { "From your memory" to it }
        }
        for ((t, b) in items) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                background = Ui.box(this@MainActivity, Color.argb(255, 12, 28, 42), Ui.tint(Ui.LINE, 200), 10)
            }
            card.addView(View(this).apply { setBackgroundColor(Ui.CYAN) }, lp(d(3), -1))
            val tv = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(10), d(7), d(10), d(7)) }
            tv.addView(TextView(this).apply { text = t; textSize = 12f; setTextColor(Ui.TEXT); typeface = android.graphics.Typeface.DEFAULT_BOLD })
            tv.addView(TextView(this).apply { text = b; textSize = 11f; setTextColor(Ui.DIM); setLineSpacing(0f, 1.05f); setPadding(0, d(2), 0, 0) })
            card.addView(tv, lp(0, -2, 1f))
            worldBox.addView(card, lp(-1, -2).apply { topMargin = d(6) })
        }
    }
}
