package com.kashif.jarvis

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*

/** Sab sub-pages ka common dhancha */
abstract class Page : Activity() {
    protected lateinit var col: LinearLayout
    protected val prefs by lazy { getSharedPreferences("jarvis", MODE_PRIVATE) }

    abstract val heading: String
    abstract fun build()

    /** true = smaller text and spacing (used by the Settings screen only). Other screens keep their normal size. */
    protected open val compact: Boolean get() = false
    private fun dpx(v: Int): Int = Ui.dp(this, if (compact) (v * 0.7f).toInt() else v)
    private fun spx(v: Float): Float = if (compact) v * 0.75f else v

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Memory.init(this)
        col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpx(16), dpx(20), dpx(16), dpx(32))
        }
        // back button
        col.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dpx(6))
            setOnClickListener { finish() }
            addView(TextView(this@Page).apply {
                text = "‹"; textSize = spx(20f); typeface = Ui.MONO
                setTextColor(Ui.CYAN); setPadding(0, 0, dpx(6), dpx(2))
            })
            addView(TextView(this@Page).apply {
                text = "BACK"; textSize = spx(11f); typeface = Ui.MONO
                setTextColor(Ui.DIM); letterSpacing = 0.25f
            })
        })
        // heading with glow underline
        col.addView(TextView(this).apply {
            text = heading.uppercase(); textSize = spx(22f); typeface = Ui.MONO
            setTextColor(Ui.CYAN); letterSpacing = 0.12f; setPadding(0, dpx(4), 0, 0)
        })
        col.addView(View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Ui.tint(Ui.CYAN, 200), Ui.tint(Ui.CYAN, 60), Color.TRANSPARENT)
            )
        }, LinearLayout.LayoutParams(-1, dpx(2)).apply { topMargin = dpx(6); bottomMargin = dpx(14) })
        build()
        window.statusBarColor = Ui.BG
        window.navigationBarColor = Ui.BG
        setContentView(ScrollView(this).apply {
            background = BgDrawable()
            addView(col, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        })
    }

    protected fun title(t: String) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dpx(18), 0, dpx(6))
        // cyan accent line
        addView(View(this@Page).apply { setBackgroundColor(Ui.CYAN) },
            LinearLayout.LayoutParams(dpx(3), dpx(14)).apply { rightMargin = dpx(8) })
        addView(TextView(this@Page).apply {
            text = t.uppercase(); textSize = spx(11.5f); typeface = Ui.MONO
            setTextColor(Ui.CYAN); letterSpacing = 0.22f
        })
    }.also { col.addView(it) }

    protected fun note(t: String) = TextView(this).apply {
        text = t; textSize = spx(12.5f); setTextColor(Ui.DIM); setLineSpacing(0f, 1.1f)
        setPadding(dpx(2), dpx(2), 0, 0)
    }.also { col.addView(it) }

    protected fun btn(t: String, f: () -> Unit) = Button(this).apply {
        text = t; isAllCaps = false; textSize = spx(13.5f); setTextColor(Ui.TEXT)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        setOnClickListener { f() }
        background = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(Color.rgb(8, 30, 48), Color.rgb(12, 42, 62))
        ).apply {
            cornerRadius = dpx(10).toFloat()
            setStroke(dpx(1) + 1, Ui.tint(Ui.CYAN, 160))
        }
        setPadding(dpx(18), dpx(13), dpx(18), dpx(13))
    }.also { col.addView(it, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dpx(7) }) }

    protected fun show(t: String, body: String) =
        AlertDialog.Builder(this).setTitle(t).setMessage(body).setPositiveButton("OK", null).show()

    protected fun check(t: String, key: String, def: Boolean) = CheckBox(this).apply {
        text = t
        isChecked = prefs.getBoolean(key, def)
        if (compact) textSize = 11f
        setOnCheckedChangeListener { _, v -> prefs.edit().putBoolean(key, v).apply(); Memory.syncSettings(this@Page) }
    }.also { col.addView(it) }
}
