package com.ghoragraphics.khattlab

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.IdentityHashMap

/**
 * Saves designs as projects, so they can be opened and edited again later.
 * Each project is a folder: project.json (all layers and settings), the pictures it uses, and a small preview.
 */
class ProjectStore(ctx: Context) {

    class Info(val id: String, val name: String, val time: Long, val dir: File)

    /** A project read back from disk. */
    class Loaded(val doc: DocBackground, val layers: List<Layer>, val name: String)

    /** Everything needed to write a project, taken on the main thread. */
    class Snapshot(
        val json: JSONObject,
        val bitmaps: Map<String, Bitmap>,
        val thumb: Bitmap?
    )

    private val root = File(ctx.filesDir, "projects").apply { mkdirs() }

    /** Pictures already written for a project, so a big photo is not written again on every save. */
    private val written = HashMap<String, IdentityHashMap<Bitmap, String>>()

    fun newId(): String = "p" + System.currentTimeMillis()

    fun exists(id: String) = File(File(root, id), "project.json").exists()

    fun list(): List<Info> {
        val dirs = root.listFiles()?.filter { it.isDirectory && !it.name.endsWith(".part") } ?: return emptyList()
        val out = mutableListOf<Info>()
        for (d in dirs) {
            val f = File(d, "project.json")
            if (!f.exists()) continue
            try {
                val j = JSONObject(f.readText())
                out.add(Info(d.name, j.optString("name", ""), j.optLong("time", f.lastModified()), d))
            } catch (e: Exception) {
                // damaged project: skip it
            }
        }
        return out.sortedByDescending { it.time }
    }

    fun thumbnail(info: Info): Bitmap? {
        val f = File(info.dir, "thumb.jpg")
        return if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
    }

    /** Collects the editor's content. Must run on the main thread; [write] can then run in the background. */
    fun snapshot(id: String, name: String, doc: DocBackground, layers: List<Layer>, preview: Bitmap?): Snapshot {
        val names = IdentityHashMap<Bitmap, String>()
        val bitmaps = LinkedHashMap<String, Bitmap>()
        val known = synchronized(this) { written[id]?.let { IdentityHashMap(it) } }
        var n = 0
        fun fileFor(b: Bitmap, jpg: Boolean): String {
            names[b]?.let { return it }
            val prev = known?.get(b)
            val fname = prev ?: ("pic_" + System.nanoTime() + "_" + (n++) + if (jpg) ".jpg" else ".png")
            names[b] = fname
            bitmaps[fname] = b
            return fname
        }

        val j = JSONObject()
        j.put("version", 1)
        j.put("name", name)
        j.put("time", System.currentTimeMillis())
        j.put("width", doc.width)
        j.put("height", doc.height)
        j.put("color", doc.color)
        if (doc.color2 != doc.color) { j.put("color2", doc.color2); j.put("gradAngle", doc.gradAngle) }
        val bg = doc.bitmap
        if (bg != null && !bg.isRecycled) j.put("photo", fileFor(bg, !bg.hasAlpha()))

        val arr = JSONArray()
        for (l in layers) {
            when (l) {
                is TextLayer -> {
                    val o = l.toJson()
                    val tex = l.texture
                    if (l.fillMode == 2 && tex != null && !tex.isRecycled) o.put("textureFile", fileFor(tex, false))
                    arr.put(o)
                }
                is ImageLayer -> if (!l.bitmap.isRecycled) arr.put(l.toJson(fileFor(l.bitmap, false)))
                is ShapeLayer -> {
                    val o = l.toJson()
                    val im = l.image
                    if (im != null && !im.isRecycled) o.put("imageFile", fileFor(im, !im.hasAlpha()))
                    arr.put(o)
                }
                is PathLayer -> arr.put(l.toJson())
            }
        }
        j.put("layers", arr)
        return Snapshot(j, bitmaps, preview)
    }

    /** Writes the project to disk. Safe to call from a background thread. */
    @Synchronized
    fun write(id: String, s: Snapshot): Boolean {
        val dir = File(root, id)
        dir.mkdirs()
        return try {
            val map = written.getOrPut(id) { IdentityHashMap() }
            for ((fname, b) in s.bitmaps) {
                val f = File(dir, fname)
                if (map[b] == fname && f.exists()) continue
                val tmp = File(dir, "$fname.tmp")
                tmp.outputStream().use { out ->
                    if (fname.endsWith(".jpg")) b.compress(Bitmap.CompressFormat.JPEG, 95, out)
                    else b.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                tmp.renameTo(f)
                map[b] = fname
            }
            s.thumb?.let { t ->
                File(dir, "thumb.jpg").outputStream().use { t.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            }
            val tmp = File(dir, "project.json.tmp")
            tmp.writeText(s.json.toString())
            tmp.renameTo(File(dir, "project.json"))

            // remove pictures this project no longer uses
            val keep = s.bitmaps.keys + setOf("project.json", "thumb.jpg")
            dir.listFiles()?.forEach { if (it.name !in keep) it.delete() }
            map.entries.removeAll { it.value !in s.bitmaps.keys }
            true
        } catch (e: Exception) {
            false
        } catch (e: OutOfMemoryError) {
            false
        }
    }

    /** Reads a project. Run in the background: pictures are decoded here. */
    fun load(id: String): Loaded? {
        val dir = File(root, id)
        return try {
            val j = JSONObject(File(dir, "project.json").readText())
            val cache = HashMap<String, Bitmap?>()
            val map = IdentityHashMap<Bitmap, String>()
            fun pic(name: String?): Bitmap? {
                if (name.isNullOrEmpty()) return null
                return cache.getOrPut(name) {
                    val opts = BitmapFactory.Options().apply { inMutable = false }
                    BitmapFactory.decodeFile(File(dir, name).absolutePath, opts)?.also { map[it] = name }
                }
            }

            val loaded = parse(j) { pic(it) }
            synchronized(this) { written[id] = map }
            loaded
        } catch (e: Exception) {
            null
        } catch (e: OutOfMemoryError) {
            null
        }
    }

    fun delete(id: String) {
        synchronized(this) { written.remove(id) }
        File(root, id).deleteRecursively()
    }

    fun rename(id: String, name: String) {
        val f = File(File(root, id), "project.json")
        try {
            val j = JSONObject(f.readText())
            j.put("name", name)
            f.writeText(j.toString())
        } catch (e: Exception) {
            // ignore
        }
    }

    fun duplicate(id: String): Boolean {
        val src = File(root, id)
        val dst = File(root, newId())
        return try {
            src.copyRecursively(dst)
            val f = File(dst, "project.json")
            val j = JSONObject(f.readText())
            j.put("time", System.currentTimeMillis())
            f.writeText(j.toString())
            true
        } catch (e: Exception) {
            dst.deleteRecursively()
            false
        }
    }

    // ---------- .plp files: a project packed into one file (a zip), to keep or send ----------

    /** Name of a project, for its .plp file name. */
    fun nameOf(id: String): String = try {
        JSONObject(File(File(root, id), "project.json").readText()).optString("name", "")
    } catch (e: Exception) { "" }

    /** Packs project [id] into [out] as a .plp file. Run in the background. */
    fun exportPlp(id: String, out: java.io.OutputStream): Boolean {
        val dir = File(root, id)
        val files = dir.listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") } ?: return false
        if (files.none { it.name == "project.json" }) return false
        return try {
            java.util.zip.ZipOutputStream(java.io.BufferedOutputStream(out)).use { z ->
                // a small marker so the app knows this file is one of its projects
                z.putNextEntry(java.util.zip.ZipEntry("nawakhtgar.txt"))
                z.write("NawakhtGar project 1".toByteArray())
                z.closeEntry()
                for (f in files) {
                    z.putNextEntry(java.util.zip.ZipEntry(f.name))
                    f.inputStream().use { it.copyTo(z) }
                    z.closeEntry()
                }
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Unpacks a .plp file as a new project. Returns its id, or null if the file is not a NawakhtGar project.
     * Run in the background.
     */
    fun importPlp(input: java.io.InputStream): String? {
        val id = newId()
        val dir = File(root, "$id.part")
        dir.deleteRecursively()
        dir.mkdirs()
        val safe = Regex("^[A-Za-z0-9._-]{1,80}$")
        var total = 0L
        val maxTotal = 300L * 1024 * 1024
        return try {
            java.util.zip.ZipInputStream(java.io.BufferedInputStream(input)).use { z ->
                var e = z.nextEntry
                var count = 0
                while (e != null) {
                    // only plain file names: nothing can be written outside the project folder
                    val name = e.name.substringAfterLast('/')
                    if (!e.isDirectory && safe.matches(name) && name != "nawakhtgar.txt" && !name.endsWith(".tmp")) {
                        if (++count > 500) throw IllegalStateException("too many files")
                        File(dir, name).outputStream().use { o ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val n = z.read(buf)
                                if (n < 0) break
                                total += n
                                if (total > maxTotal) throw IllegalStateException("too big")
                                o.write(buf, 0, n)
                            }
                        }
                    }
                    z.closeEntry()
                    e = z.nextEntry
                }
            }
            val pj = File(dir, "project.json")
            if (!pj.exists()) throw IllegalStateException("not a project")
            val j = JSONObject(pj.readText())
            if (!j.has("layers") && !j.has("width")) throw IllegalStateException("not a project")
            j.put("time", System.currentTimeMillis())
            pj.writeText(j.toString())
            val dst = File(root, id)
            if (!dir.renameTo(dst)) throw IllegalStateException("move failed")
            id
        } catch (e: Exception) {
            dir.deleteRecursively()
            null
        } catch (e: OutOfMemoryError) {
            dir.deleteRecursively()
            null
        }
    }

    companion object {
        /** Turns project JSON into a page and its layers. [pic] gives the picture for a file name (or null). */
        /** Replace brand/name placeholders in template text with the user's own details. */
        private fun fillBrand(text: String, userName: String?, brandName: String?): String {
            var t = text
            if (!brandName.isNullOrBlank()) {
                for (p in arrayOf("{brand}", "YOUR BRAND", "Official Channel Name", "BRAND NAME"))
                    t = t.replace(p, brandName, ignoreCase = true)
                // bare "BRAND" only when it stands alone, to avoid hitting other words
                if (t.trim().equals("BRAND", true)) t = brandName
            }
            if (!userName.isNullOrBlank()) {
                for (p in arrayOf("{name}", "YOUR NAME"))
                    t = t.replace(p, userName, ignoreCase = true)
            }
            return t
        }

        fun parse(
            j: JSONObject,
            lang: String? = null,
            userName: String? = null,
            brandName: String? = null,
            pic: (String?) -> Bitmap?
        ): Loaded {
            val w = j.optInt("width", 1080)
            val h = j.optInt("height", 1080)
            val baseColor = j.optInt("color", Color.WHITE)
            val doc = DocBackground(pic(j.optString("photo", "")), baseColor, w, h,
                j.optInt("color2", baseColor), j.optInt("gradAngle", 0))
            val layers = mutableListOf<Layer>()
            val arr = j.optJSONArray("layers") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                if (o.optString("type") == "text") {
                    // templates can carry text in several languages; pick the app's language
                    if (o.has("i18n")) {
                        val m = o.optJSONObject("i18n")
                        if (m != null) {
                            val v = (lang?.let { m.optString(it, "") } ?: "")
                                .ifEmpty { m.optString("en", "") }
                                .ifEmpty { o.optString("text", "") }
                            if (v.isNotEmpty()) o.put("text", v)
                        }
                    }
                    // auto-fill the user's name / brand into placeholder text
                    val filled = fillBrand(o.optString("text", ""), userName, brandName)
                    if (filled != o.optString("text", "")) o.put("text", filled)

                    // a "LOGO" placeholder becomes the user's real logo image, if they added one
                    val up = filled.trim().uppercase()
                    if (up == "LOGO" || up == "YOUR LOGO" || up == "{LOGO}") {
                        val logo = pic("{logo}")
                        if (logo != null && logo.height > 0) {
                            val x = o.optDouble("x", 0.0).toFloat()
                            val y = o.optDouble("y", 0.0).toFloat()
                            val ts = o.optDouble("textSize", 90.0).toFloat()
                            val sc = o.optDouble("scale", 1.0).toFloat()
                            val il = ImageLayer(logo, x, y)
                            il.rotation = o.optDouble("rotation", 0.0).toFloat()
                            il.opacity = o.optInt("opacity", 255)
                            il.scale = (ts * sc * 2.6f) / logo.height
                            layers.add(il)
                            continue
                        }
                    }
                }
                when (o.optString("type")) {
                    "text" -> layers.add(TextLayer.fromJson(o, pic(o.optString("textureFile", ""))))
                    "image" -> pic(o.optString("file"))?.let { layers.add(ImageLayer.fromJson(o, it)) }
                    "shape" -> layers.add(ShapeLayer.fromJson(o, pic(o.optString("imageFile", ""))))
                    "path" -> layers.add(Stroke.fromJsonLayer(o))
                }
            }
            return Loaded(doc, layers, j.optString("name", ""))
        }
    }
}
