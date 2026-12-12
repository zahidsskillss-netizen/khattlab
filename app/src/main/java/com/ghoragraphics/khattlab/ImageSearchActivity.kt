package com.ghoragraphics.khattlab

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

/**
 * Searches the internet for images (Openverse, free / Creative Commons, no API key),
 * shows a thumbnail grid, and returns the chosen picture as a cached file path.
 *
 * Launched for result from MainActivity with EXTRA_REQ carrying the original image
 * request code (add image / shape image / background / replace). On success the result
 * intent carries EXTRA_PATH (an absolute file path) and EXTRA_REQ (unchanged).
 */
class ImageSearchActivity : Activity() {

    companion object {
        const val EXTRA_REQ = "req"
        const val EXTRA_PATH = "path"
        // Optional extra source: paste a free Pixabay API key (pixabay.com/api/docs) to
        // add Pixabay's large library on top of Wikimedia + Openverse. Empty = off.
        const val PIXABAY_KEY = "48637268-9d90f720cc915be5d0fdee0d4"
    }

    private data class Hit(val thumb: String, val full: String)

    private val io = Executors.newFixedThreadPool(6)
    private val hits = ArrayList<Hit>()
    private val cache = HashMap<String, Bitmap>()
    private lateinit var grid: GridView
    private lateinit var adapter: Adapter
    private lateinit var status: TextView
    private lateinit var spinner: ProgressBar
    private var reqCode = 0
    private var gold = 0xFFE8B547.toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        reqCode = intent.getIntExtra(EXTRA_REQ, 0)
        val thm = ThemeManager.current(this)
        gold = thm.gold
        val bg = thm.bg1
        val panel = thm.panel
        val text = thm.text
        val dim = thm.dim

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        }

        // ---- header ----
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(thm.bar)
            setPadding(dp(14), dp(10), dp(8), dp(10))
        }
        head.addView(TextView(this).apply {
            setText(R.string.img_search_title)
            textSize = 18f
            setTextColor(gold)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(TextView(this).apply {
            setText("✕" as CharSequence)
            textSize = 20f
            setTextColor(gold)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            setOnClickListener { finish() }
        })
        root.addView(head)

        // ---- search row ----
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(6))
        }
        val input = EditText(this).apply {
            setHint(R.string.img_search_hint)
            setText(intent.getStringExtra("q") ?: "")
            setTextColor(text)
            setHintTextColor(dim)
            textSize = 15f
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            background = GradientDrawable().apply {
                setColor(panel); cornerRadius = dpf(12f); setStroke(dp(1), goldAlpha(0.4f))
            }
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        row.addView(input, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val go = TextView(this).apply {
            setText(R.string.t_search_image)
            setTextColor(0xFF3C2600.toInt())
            textSize = 14f
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                colors = intArrayOf(thm.gold2, thm.gold, thm.goldDk)
                orientation = GradientDrawable.Orientation.TOP_BOTTOM
                cornerRadius = dpf(12f)
            }
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        val margin = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        margin.marginStart = dp(8)
        row.addView(go, margin)
        root.addView(row)

        root.addView(TextView(this).apply {
            setText(R.string.img_source)
            setTextColor(dim)
            textSize = 11f
            setPadding(dp(14), 0, dp(14), dp(6))
        })

        // ---- grid + status ----
        val host = FrameLayout(this)
        grid = GridView(this).apply {
            numColumns = 3
            horizontalSpacing = dp(6)
            verticalSpacing = dp(6)
            setPadding(dp(8), dp(4), dp(8), dp(16))
            clipToPadding = false
            setSelector(android.R.color.transparent)
        }
        adapter = Adapter()
        grid.adapter = adapter
        grid.setOnItemClickListener { _, _, pos, _ -> choose(hits[pos]) }
        host.addView(grid, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        status = TextView(this).apply {
            setTextColor(dim); textSize = 14f; gravity = Gravity.CENTER
            setPadding(dp(24), dp(40), dp(24), dp(24))
        }
        host.addView(status, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))

        spinner = ProgressBar(this).apply {
            indeterminateTintList = ColorStateList.valueOf(gold)
            visibility = View.GONE
        }
        host.addView(spinner, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.CENTER))
        root.addView(host, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        setContentView(root)

        go.setOnClickListener { search(input.text.toString().trim()) }
        input.setOnEditorActionListener { _, _, _ -> search(input.text.toString().trim()); true }

        val q = intent.getStringExtra("q")?.trim()
        if (!q.isNullOrEmpty()) search(q)
    }

    private fun search(q: String) {
        if (q.isEmpty()) return
        hits.clear(); cache.clear(); adapter.notifyDataSetChanged()
        status.text = ""
        spinner.visibility = View.VISIBLE
        io.execute {
            val found = ArrayList<Hit>()
            val seen = HashSet<String>()
            var anyOk = false
            fun add(thumb: String, full: String) {
                if (thumb.isEmpty()) return
                if (!seen.add(thumb)) return
                found.add(Hit(thumb, full))
            }

            // Source 1: Wikimedia Commons (free, no key, reliable worldwide).
            try {
                val url = URL(
                    "https://commons.wikimedia.org/w/api.php?action=query&format=json" +
                        "&generator=search&gsrnamespace=6&gsrlimit=60&gsrsearch=" +
                        URLEncoder.encode(q, "UTF-8") +
                        "&prop=imageinfo&iiprop=url|mime&iiurlwidth=320"
                )
                val c = url.openConnection() as HttpURLConnection
                c.connectTimeout = 15000; c.readTimeout = 20000
                c.instanceFollowRedirects = true
                c.setRequestProperty("User-Agent", "NawakhtGar/1.0 (Android image picker)")
                c.setRequestProperty("Accept", "application/json")
                if (c.responseCode in 200..299) {
                    anyOk = true
                    val body = c.inputStream.bufferedReader().use { it.readText() }
                    val pages = JSONObject(body).optJSONObject("query")?.optJSONObject("pages")
                    if (pages != null) {
                        val keys = pages.keys()
                        while (keys.hasNext()) {
                            val o = pages.getJSONObject(keys.next())
                            val ii = o.optJSONArray("imageinfo") ?: continue
                            if (ii.length() == 0) continue
                            val info = ii.getJSONObject(0)
                            if (!info.optString("mime").startsWith("image/")) continue
                            val thumb = info.optString("thumburl").ifEmpty { info.optString("url") }
                            if (thumb.isEmpty()) continue
                            val full = if (thumb.contains("/320px-")) thumb.replace("/320px-", "/1200px-")
                                       else info.optString("url").ifEmpty { thumb }
                            add(thumb, full)
                        }
                    }
                }
                c.disconnect()
            } catch (e: Exception) { /* try the next source */ }

            // Source 2: Openverse (free, no key) — merged in, deduped, for more results.
            try {
                val url = URL(
                    "https://api.openverse.org/v1/images/?q=" +
                        URLEncoder.encode(q, "UTF-8") + "&page_size=50&mature=false"
                )
                val c = url.openConnection() as HttpURLConnection
                c.connectTimeout = 15000; c.readTimeout = 20000
                c.instanceFollowRedirects = true
                c.setRequestProperty("User-Agent", "NawakhtGar/1.0")
                c.setRequestProperty("Accept", "application/json")
                if (c.responseCode in 200..299) {
                    anyOk = true
                    val body = c.inputStream.bufferedReader().use { it.readText() }
                    val arr = JSONObject(body).optJSONArray("results")
                    if (arr != null) for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val thumb = o.optString("thumbnail").ifEmpty { o.optString("url") }
                        val full = o.optString("url").ifEmpty { thumb }
                        add(thumb, full)
                    }
                }
                c.disconnect()
            } catch (e: Exception) { /* keep what we have */ }

            // Source 3 (optional): Pixabay — huge free library. Add a free API key below
            // (https://pixabay.com/api/docs/) to switch it on; empty key skips it.
            if (PIXABAY_KEY.isNotEmpty()) {
                try {
                    val url = URL(
                        "https://pixabay.com/api/?key=" + PIXABAY_KEY + "&safesearch=true&per_page=50&q=" +
                            URLEncoder.encode(q, "UTF-8")
                    )
                    val c = url.openConnection() as HttpURLConnection
                    c.connectTimeout = 15000; c.readTimeout = 20000
                    c.instanceFollowRedirects = true
                    c.setRequestProperty("User-Agent", "NawakhtGar/1.0")
                    if (c.responseCode in 200..299) {
                        anyOk = true
                        val body = c.inputStream.bufferedReader().use { it.readText() }
                        val arr = JSONObject(body).optJSONArray("hits")
                        if (arr != null) for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            val thumb = o.optString("webformatURL").ifEmpty { o.optString("previewURL") }
                            val full = o.optString("largeImageURL").ifEmpty { thumb }
                            add(thumb, full)
                        }
                    }
                    c.disconnect()
                } catch (e: Exception) { /* keep what we have */ }
            }

            runOnUiThread {
                spinner.visibility = View.GONE
                hits.addAll(found)
                adapter.notifyDataSetChanged()
                status.text = when {
                    found.isNotEmpty() -> ""
                    anyOk -> getString(R.string.img_search_empty)
                    else -> getString(R.string.img_search_err)
                }
            }
            for (h in found) loadThumb(h.thumb)
        }
    }

    private fun loadThumb(u: String) {
        if (cache.containsKey(u)) return
        io.execute {
            val b = fetchBitmap(u, 320)
            if (b != null) runOnUiThread {
                cache[u] = b
                adapter.notifyDataSetChanged()
            }
        }
    }

    private fun fetchBitmap(u: String, maxPx: Int): Bitmap? {
        return try {
            val c = URL(u).openConnection() as HttpURLConnection
            c.connectTimeout = 15000; c.readTimeout = 25000
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", "NawakhtGar/1.0")
            if (c.responseCode !in 200..299) { c.disconnect(); return null }
            val bytes = c.inputStream.use { it.readBytes() }
            c.disconnect()
            // decode with a sensible downsample
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
            var s = 1
            val big = maxOf(o.outWidth, o.outHeight)
            while (big / s > maxPx) s *= 2
            val o2 = BitmapFactory.Options().apply { inSampleSize = s }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o2)
        } catch (e: Exception) { null }
    }

    private fun choose(h: Hit) {
        spinner.visibility = View.VISIBLE
        io.execute {
            // prefer the full image; fall back to the thumbnail if it fails
            val b = fetchBitmap(h.full, 1200) ?: fetchBitmap(h.thumb, 1000)
            if (b == null) {
                runOnUiThread {
                    spinner.visibility = View.GONE
                    Toast.makeText(this, R.string.img_search_err, Toast.LENGTH_SHORT).show()
                }
                return@execute
            }
            val f = File(cacheDir, "websearch_${System.currentTimeMillis()}.png")
            try {
                f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            } catch (e: Exception) {
                runOnUiThread { spinner.visibility = View.GONE }
                return@execute
            }
            runOnUiThread {
                val out = Intent().putExtra(EXTRA_PATH, f.absolutePath).putExtra(EXTRA_REQ, reqCode)
                setResult(RESULT_OK, out)
                finish()
            }
        }
    }

    private inner class Adapter : BaseAdapter() {
        override fun getCount() = hits.size
        override fun getItem(p: Int) = hits[p]
        override fun getItemId(p: Int) = p.toLong()
        override fun getView(p: Int, convertView: View?, parent: ViewGroup?): View {
            val iv = (convertView as? ImageView) ?: ImageView(this@ImageSearchActivity).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                val w = (resources.displayMetrics.widthPixels - dp(8) * 2 - dp(6) * 2) / 3
                layoutParams = ViewGroup.LayoutParams(w, w)
                setBackgroundColor(0x22FFFFFF)
            }
            val b = cache[hits[p].thumb]
            if (b != null) iv.setImageBitmap(b) else iv.setImageDrawable(null)
            return iv
        }
    }

    private fun goldAlpha(a: Float) = (gold and 0x00FFFFFF) or ((a * 255).toInt() shl 24)
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun dpf(v: Float) = v * resources.displayMetrics.density
}
