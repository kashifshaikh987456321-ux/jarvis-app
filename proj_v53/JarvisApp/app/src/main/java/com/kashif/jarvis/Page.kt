package com.kashif.jarvis

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
import android.view.ViewGroup
import android.widget.*

/** Sab sub-pages ka common dhancha */
abstract class Page : Activity() {
    protected lateinit var col: LinearLayout
    protected val prefs by lazy { getSharedPreferences("jarvis", MODE_PRIVATE) }

    abstract val heading: String
    abstract fun build()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Memory.init(this)
        val d = { v: Int -> Ui.dp(this, v) }
        col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(16), d(20), d(16), d(32)) }
        col.addView(TextView(this).apply { text = "‹  BACK"; textSize = 12f; typeface = Ui.MONO; setTextColor(Ui.DIM); letterSpacing = 0.2f; setPadding(0, 0, 0, d(10)); setOnClickListener { finish() } })
        col.addView(TextView(this).apply { text = heading.uppercase(); textSize = 20f; typeface = Ui.MONO; setTextColor(Ui.CYAN); letterSpacing = 0.15f })
        build()
        window.statusBarColor = Ui.BG; window.navigationBarColor = Ui.BG
        setContentView(ScrollView(this).apply {
            background = BgDrawable()
            addView(col, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        })
    }

    protected fun title(t: String) = TextView(this).apply { text = t.uppercase(); textSize = 13f; typeface = Ui.MONO; setTextColor(Ui.CYAN); letterSpacing = 0.15f; setPadding(0, 40, 0, 8) }.also { col.addView(it) }
    protected fun note(t: String) = TextView(this).apply { text = t; setTextColor(Ui.TEXT) }.also { col.addView(it) }
    protected fun btn(t: String, f: () -> Unit) = Button(this).apply {
        text = t; isAllCaps = false; textSize = 14f; setTextColor(Ui.TEXT); setOnClickListener { f() }
        background = PanelBg(Color.rgb(10, 30, 44), Ui.CYAN, Ui.dp(this@Page, 10).toFloat(), false)
        setPadding(Ui.dp(this@Page, 14), Ui.dp(this@Page, 12), Ui.dp(this@Page, 14), Ui.dp(this@Page, 12))
    }.also { col.addView(it, LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(this@Page, 8) }) }
    protected fun show(t: String, body: String) = AlertDialog.Builder(this).setTitle(t).setMessage(body).setPositiveButton("OK", null).show()
    protected fun check(t: String, key: String, def: Boolean) = CheckBox(this).apply {
        text = t; isChecked = prefs.getBoolean(key, def)
        setOnCheckedChangeListener { _, v -> prefs.edit().putBoolean(key, v).apply() }
    }.also { col.addView(it) }
}
