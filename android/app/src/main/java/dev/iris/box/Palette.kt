package dev.iris.box

import androidx.compose.material3.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

internal enum class Ink(val title: String, val day: Color, val night: Color, val accent: Color) {
    Indigo("南京蓝", Color(0xFF3656AD), Color(0xFFB2C6FF), Color(0xFF159F95)),
    Pine("梧桐绿", Color(0xFF216A49), Color(0xFF96DFB2), Color(0xFFE0A626)),
    Camellia("山茶红", Color(0xFFAA3552), Color(0xFFFFB2C2), Color(0xFFAE79CB)),
    Iris("鸢尾紫", Color(0xFF7050A4), Color(0xFFD6BBFF), Color(0xFFE58466)),
}

internal fun tones(index: Int, dark: Boolean): ColorScheme {
    val ink = Ink.entries.getOrNull(index) ?: Ink.Indigo
    val main = if (dark) ink.night else ink.day
    val base = if (dark) Color(0xff0D1016) else Color.White
    fun tint(light: Float, night: Float) = lerp(base, main, if (dark) night else light)
    val text =
        if (dark) tint(.0f, .10f).let { lerp(it, Color.White, .91f) }
        else lerp(Color(0xff11141b), main, .19f)
    val muted = lerp(text, base, if (dark) .23f else .30f)
    val inverse = if (dark) tint(0f, .20f) else Color.White
    val accent =
        if (dark) lerp(ink.accent, Color.White, .44f) else lerp(ink.accent, Color.Black, .25f)
    return (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = main,
        onPrimary = inverse,
        primaryContainer = tint(.17f, .25f),
        onPrimaryContainer = if (dark) main else lerp(main, Color.Black, .43f),
        secondary = main,
        onSecondary = inverse,
        secondaryContainer = tint(.12f, .20f),
        onSecondaryContainer = text,
        tertiary = accent,
        tertiaryContainer = lerp(base, ink.accent, .18f),
        onTertiaryContainer = text,
        background = tint(.048f, .015f),
        onBackground = text,
        surface = tint(.008f, .06f),
        onSurface = text,
        onSurfaceVariant = muted,
        surfaceVariant = tint(.096f, .13f),
        surfaceContainerLowest = tint(0f, .073f),
        surfaceContainerLow = tint(.03f, .084f),
        surfaceContainer = tint(.076f, .12f),
        surfaceContainerHigh = tint(.098f, .17f),
        surfaceContainerHighest = tint(.14f, .21f),
        outline = lerp(text, base, .44f),
        outlineVariant = tint(.15f, .24f),
        surfaceTint = main,
        inverseSurface = text,
        inverseOnSurface = base,
    )
}
