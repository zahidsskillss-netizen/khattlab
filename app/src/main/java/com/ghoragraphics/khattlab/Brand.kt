package com.ghoragraphics.khattlab

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File

/**
 * The user's own identity captured during first-launch onboarding:
 * their name, brand name, and brand logo. Templates auto-fill these.
 */
object Brand {
    private const val PREFS = "app"
    const val KEY_NAME = "user_name"
    const val KEY_BRAND = "brand_name"
    const val LOGO_FILE = "brand_logo.png"

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun name(c: Context): String = prefs(c).getString(KEY_NAME, "")?.trim() ?: ""
    fun brand(c: Context): String = prefs(c).getString(KEY_BRAND, "")?.trim() ?: ""

    fun setName(c: Context, v: String) = prefs(c).edit().putString(KEY_NAME, v.trim()).apply()
    fun setBrand(c: Context, v: String) = prefs(c).edit().putString(KEY_BRAND, v.trim()).apply()

    fun logoFile(c: Context): File = File(c.filesDir, LOGO_FILE)
    fun hasLogo(c: Context): Boolean = logoFile(c).exists()

    /** The saved logo, decoded (capped to a sensible size), or null if none set. */
    fun logo(c: Context): Bitmap? {
        val f = logoFile(c)
        if (!f.exists()) return null
        return try {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.absolutePath, o)
            var s = 1
            while (maxOf(o.outWidth, o.outHeight) / s > 900) s *= 2
            BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = s })
        } catch (e: Exception) { null }
    }

    /** Save a picked logo bitmap to internal storage as PNG (keeps transparency). */
    fun saveLogo(c: Context, bmp: Bitmap): Boolean = try {
        logoFile(c).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        true
    } catch (e: Exception) { false }
}
