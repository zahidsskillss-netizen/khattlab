package com.ghoragraphics.khattlab

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.roundToInt

/** A short, scrollable "how to use" guide shown on first launch and from Settings. */
class TutorialActivity : Activity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleManager.wrap(newBase))
    }

    private val bg = 0xFF141416.toInt()
    private val card = 0xFF1F1F27.toInt()
    private val gold = 0xFFE8B547.toInt()
    private lateinit var bold: Typeface

    private fun dp(v: Int) = (v * resources.displayMetrics.density).roundToInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        bold = try { Typeface.createFromAsset(assets, "ui/bahij_bold.ttf") } catch (e: Exception) { Typeface.DEFAULT_BOLD }
        window.statusBarColor = bg
        window.navigationBarColor = bg

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        }
        val scroll = ScrollView(this)
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(26), dp(20), dp(12))
        }
        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        body.addView(TextView(this).apply {
            setText(R.string.tut_title); typeface = bold; textSize = 23f; gravity = Gravity.CENTER
            setTextColor(gold); setPadding(0, 0, 0, dp(4))
        })
        body.addView(TextView(this).apply {
            setText(R.string.tut_sub); textSize = 13f; gravity = Gravity.CENTER; setTextColor(0xB3FFFFFF.toInt())
            setPadding(0, 0, 0, dp(8))
        })

        val steps = listOf(
            Triple("①", R.string.tut1_t, R.string.tut1_d),
            Triple("②", R.string.tut2_t, R.string.tut2_d),
            Triple("③", R.string.tut3_t, R.string.tut3_d),
            Triple("④", R.string.tut4_t, R.string.tut4_d),
            Triple("⑤", R.string.tut5_t, R.string.tut5_d),
            Triple("⑥", R.string.tut6_t, R.string.tut6_d),
            Triple("⑦", R.string.tut7_t, R.string.tut7_d),
            Triple("⑧", R.string.tut8_t, R.string.tut8_d)
        )
        for (s in steps) body.addView(stepCard(s.first, s.second, s.third))

        val done = TextView(this).apply {
            setText(R.string.tut_done); typeface = bold; textSize = 18f; gravity = Gravity.CENTER
            setTextColor(bg)
            background = GradientDrawable().apply { setColor(gold); cornerRadius = dp(26).toFloat() }
            setPadding(dp(16), dp(16), dp(16), dp(16))
            setOnClickListener { finish() }
        }
        root.addView(done, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins(dp(20), dp(8), dp(20), dp(18))
        })
        setContentView(root)
    }

    private fun stepCard(num: String, titleRes: Int, descRes: Int): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = GradientDrawable().apply { setColor(card); cornerRadius = dp(14).toFloat() }
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(10)
        row.layoutParams = lp
        row.addView(TextView(this).apply {
            text = num; textSize = 22f; gravity = Gravity.CENTER; typeface = bold
            setTextColor(gold)
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0x22E8B547) }
        }, LinearLayout.LayoutParams(dp(46), dp(46)).apply { marginEnd = dp(14); gravity = Gravity.CENTER_VERTICAL })
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(TextView(this).apply { setText(titleRes); typeface = bold; textSize = 16f; setTextColor(Color.WHITE) })
        col.addView(TextView(this).apply { setText(descRes); textSize = 13f; setTextColor(0xB8FFFFFF.toInt()); setPadding(0, dp(3), 0, 0); setLineSpacing(dp(2).toFloat(), 1f) })
        row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        return row
    }
}
