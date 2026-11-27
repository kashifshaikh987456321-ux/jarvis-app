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
        // back button
        col.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, d(6))
            setOnClickListener { finish() }
            addView(TextView(this@Page).apply {
                text = "‹"; textSize = 20f; typeface = Ui.MONO
                setTextColor(Ui.CYAN); setPadding(0, 0, d(6), d(2))
            })
            addView(TextView(this@Page).apply {
                text = "BACK"; textSize = 11f; typeface = Ui.MONO
                setTextColor(Ui.DIM); letterSpacing = 0.25f
            })
        })
        // heading with glow underline
        col.addView(TextView(this).apply {
            text = heading.uppercase(); textSize = 22f; typeface = Ui.MONO
            setTextColor(Ui.CYAN); letterSpacing = 0.12f; setPadding(0, d(4), 0, 0)
        })
        col.addView(android.view.View(this).apply {
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Ui.tint(Ui.CYAN, 200), Ui.tint(Ui.CYAN, 60), Color.TRANSPARENT)
            )
        }, LinearLayout.LayoutParams(-1, d(2)).apply { topMargin = d(6); bottomMargin = d(14) })
        build()
        window.statusBarColor = Ui.BG; window.navigationBarColor = Ui.BG
        setContentView(ScrollView(this).apply {
            background = BgDrawable()
            addView(col, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        })
    }

    protected fun title(t: String) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        android.view.Gravity.CENTER_VERTICAL.also { gravity = it }
        setPadding(0, Ui.dp(this@Page, 18), 0, Ui.dp(this@Page, 6))
        // cyan accent line
        addView(android.view.View(this@Page).apply {
            setBackgroundColor(Ui.CYAN)
        }, LinearLayout.LayoutParams(Ui.dp(this@Page, 3), Ui.dp(this@Page, 14)).apply { rightMargin = Ui.dp(this@Page, 8) })
        addView(TextView(this@Page).apply {
            text = t.uppercase(); textSize = 11.5f; typeface = Ui.MONO
            setTextColor(Ui.CYAN); letterSpacing = 0.22f
        })
    }.also { col.addView(it) }
    protected fun note(t: String) = TextView(this).apply {
        text = t; textSize = 12.5f; setTextColor(Ui.DIM); setLineSpacing(0f, 1.1f)
        setPadding(Ui.dp(this@Page, 2), Ui.dp(this@Page, 2), 0, 0)
    }.also { col.addView(it) }
    protected fun btn(t: String, f: () -> Unit) = Button(this).apply {
        text = t; isAllCaps = false; textSize = 13.5f; setTextColor(Ui.TEXT)
        typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.NORMAL)
        setOnClickListener { f() }
        background = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(Color.rgb(8, 30, 48), Color.rgb(12, 42, 62))
        ).apply {
            cornerRadius = Ui.dp(this@Page, 10).toFloat()
            setStroke(Ui.dp(this@Page, 1) + 1, Ui.tint(Ui.CYAN, 160))
        }
        setPadding(Ui.dp(this@Page, 18), Ui.dp(this@Page, 13), Ui.dp(this@Page, 18), Ui.dp(this@Page, 13))
    }.also { col.addView(it, LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(this@Page, 7) }) }
    protected fun show(t: String, body: String) = AlertDialog.Builder(this).setTitle(t).setMessage(body).setPositiveButton("OK", null).show()
    protected fun check(t: String, key: String, def: Boolean) = CheckBox(this).apply {
        text = t; isChecked = prefs.getBoolean(key, def)
        setOnCheckedChangeListener { _, v -> prefs.edit().putBoolean(key, v).apply() }
    }.also { col.addView(it) }
}
