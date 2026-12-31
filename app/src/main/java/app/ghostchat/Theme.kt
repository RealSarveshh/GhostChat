@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package app.ghostchat

import androidx.compose.material3.Typography
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.sp

private fun family(res: Int) = FontFamily(
    listOf(FontWeight.Light, FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold).map {
        Font(res, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
    }
)
val Serif = family(R.font.fraunces)
private val Jakarta = family(R.font.jakarta)
private val Sora = family(R.font.sora)
private val Space = family(R.font.space)
private val Nunito = family(R.font.nunito)
private val Mono = family(R.font.mono)

enum class MessageStyle { BUBBLE, BLOCK, TERMINAL }

data class GhostTheme(
    val name: String,
    val bg: Color, val panel: Color, val elevated: Color, val accent: Color, val text: Color,
    val font: FontFamily,
    val corner: Int,
    val headerCorner: Int,
    val messages: MessageStyle,
    val stackedHome: Boolean,   // true = Join + Create on one screen, no tabs
    val centeredHeader: Boolean,
    val light: Boolean = false,
    val sage: Color = accent,
    val line: Color = text,
    val error: Color = accent
)

private fun c(hex: Long) = Color(0xFF000000 or hex)

val themes = listOf(
    GhostTheme("Brown", c(0xFAF7F2), c(0xF4EFE6), c(0xFFFDF9), c(0x8C4227), c(0x1F1B16), Jakarta, 18, 50, MessageStyle.BUBBLE, false, false, light = true, sage = c(0x355E4B), line = c(0xE5DDD0), error = c(0xB42318)),
    GhostTheme("Espresso", c(0x141210), c(0x211E1A), c(0x1B1815), c(0xDF8B6B), c(0xEDE6DC), Jakarta, 18, 50, MessageStyle.BUBBLE, false, false, sage = c(0x8AB89F), line = c(0x363029), error = c(0xF0948B))
)

var theme by mutableStateOf(themes.first())

fun typography(f: FontFamily): Typography {
    val t = Typography()
    fun TextStyle.f() = copy(fontFamily = f)
    fun style(family: FontFamily, size: Int, line: Int, weight: FontWeight) =
        TextStyle(fontFamily = family, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)
    return Typography(
        t.displayLarge.f(), t.displayMedium.f(), t.displaySmall.f(),
        t.headlineLarge.f(), t.headlineMedium.f(), style(Serif, 18, 24, FontWeight.SemiBold),
        style(Serif, 18, 24, FontWeight.SemiBold), style(f, 15, 21, FontWeight.Medium), t.titleSmall.f(),
        style(f, 15, 22, FontWeight.Normal), style(f, 14, 20, FontWeight.Normal), style(f, 12, 16, FontWeight.Normal),
        style(f, 14, 20, FontWeight.SemiBold), style(f, 12, 16, FontWeight.Medium), t.labelSmall.f()
    )
}
