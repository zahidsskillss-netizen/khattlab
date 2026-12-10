package com.ghoragraphics.khattlab

import android.content.Context

/**
 * A full colour palette for the app's look. The user picks one in Settings and
 * the whole interface is re-tinted to it (royal jewel style: gold + a jewel colour).
 */
data class Theme(
    val key: String,
    val nameRes: Int,
    val light: Boolean,
    val bg1: Int, val bg2: Int,      // screen background gradient
    val bar: Int,                    // top bar / tool bar base
    val panel: Int,                  // panel surface
    val jewel1: Int, val jewel2: Int,// active "jewel" button (radial)
    val gold: Int, val gold2: Int, val goldDk: Int,
    val text: Int, val dim: Int,
    val chip: Int, val track: Int
)

object ThemeManager {
    private const val PREFS = "settings"
    private const val KEY = "theme"

    val THEMES: List<Theme> = listOf(
        Theme("emerald", R.string.th_emerald, false,
            0xFF0F3326.toInt(), 0xFF06160F.toInt(), 0xFF0B241A.toInt(), 0xFF0E241C.toInt(),
            0xFF2BB15A.toInt(), 0xFF0C5A2C.toInt(),
            0xFFE8B547.toInt(), 0xFFF6DD8E.toInt(), 0xFF9A6E1C.toInt(),
            0xFFF6ECCB.toInt(), 0xB3CBE0CF.toInt(), 0x1AFFFFFF, 0x33FFFFFF),
        Theme("sapphire", R.string.th_sapphire, false,
            0xFF0C2250.toInt(), 0xFF050C1C.toInt(), 0xFF0A1A38.toInt(), 0xFF0D203F.toInt(),
            0xFF2F6AD0.toInt(), 0xFF0D2F6A.toInt(),
            0xFFE8B547.toInt(), 0xFFF6DD8E.toInt(), 0xFF9A6E1C.toInt(),
            0xFFECF2FB.toInt(), 0xB3AEC3E0.toInt(), 0x1AFFFFFF, 0x33FFFFFF),
        Theme("maroon", R.string.th_maroon, false,
            0xFF3A0F17.toInt(), 0xFF160608.toInt(), 0xFF240C12.toInt(), 0xFF2A0D13.toInt(),
            0xFFC43A4E.toInt(), 0xFF6A0F1C.toInt(),
            0xFFE8B547.toInt(), 0xFFF6DD8E.toInt(), 0xFF9A6E1C.toInt(),
            0xFFF8E7DC.toInt(), 0xB3D9B3AA.toInt(), 0x1AFFFFFF, 0x33FFFFFF),
        Theme("amethyst", R.string.th_amethyst, false,
            0xFF241247.toInt(), 0xFF0D0618.toInt(), 0xFF1A1030.toInt(), 0xFF1D1133.toInt(),
            0xFF8A4AD0.toInt(), 0xFF43206A.toInt(),
            0xFFE8B547.toInt(), 0xFFF6DD8E.toInt(), 0xFF9A6E1C.toInt(),
            0xFFF1E6F9.toInt(), 0xB3C6B2DC.toInt(), 0x1AFFFFFF, 0x33FFFFFF),
        Theme("obsidian", R.string.th_obsidian, false,
            0xFF1C1C22.toInt(), 0xFF09090C.toInt(), 0xFF141419.toInt(), 0xFF17171D.toInt(),
            0xFF5A5A66.toInt(), 0xFF26262F.toInt(),
            0xFFE8B547.toInt(), 0xFFF6DD8E.toInt(), 0xFF9A6E1C.toInt(),
            0xFFF2EEDD.toInt(), 0xB3B0AE9F.toInt(), 0x1AFFFFFF, 0x33FFFFFF),
        Theme("ivory", R.string.th_ivory, true,
            0xFFEFE7D6.toInt(), 0xFFDDD2BA.toInt(), 0xFFF3EAD8.toInt(), 0xFFFAF5E8.toInt(),
            0xFF34A85A.toInt(), 0xFF126A30.toInt(),
            0xFFB8862B.toInt(), 0xFFE6C878.toInt(), 0xFF946A1E.toInt(),
            0xFF3B2F17.toInt(), 0xB3726449.toInt(), 0x14000000, 0x22000000)
    )

    fun current(c: Context): Theme {
        val k = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "emerald")
        return THEMES.firstOrNull { it.key == k } ?: THEMES[0]
    }

    fun set(c: Context, key: String) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, key).apply()
    }
}
