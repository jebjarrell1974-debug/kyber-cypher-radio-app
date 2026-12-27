package com.kybercypher.radio.ui

import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.kybercypher.radio.R

/** The console colours and type from kybercypher.com. */
object Kc {
    val void = Color(0xFF07060D)
    val plate = Color(0xFF151024)
    val violet = Color(0xFFA855F7)
    val violetLight = Color(0xFFC58FFF)
    val violetDim = Color(0xFF3C295D)
    val glow = Color(0xFF361666)
    val green = Color(0xFF3DDC84)
    val bone = Color(0xFFECE9F5)
    val text = Color(0xFFB9B2D1)
    val ash = Color(0xFF968FB5)

    val display = FontFamily(
        Font(R.font.chakra_petch_bold, FontWeight.Bold),
        Font(R.font.chakra_petch_semibold, FontWeight.SemiBold),
    )
    val body = FontFamily(
        Font(R.font.barlow_regular, FontWeight.Normal),
        Font(R.font.barlow_medium, FontWeight.Medium),
    )

    fun title(size: TextUnit, color: Color = bone) = TextStyle(
        color = color, fontFamily = display, fontWeight = FontWeight.Bold, fontSize = size, lineHeight = 1.06.em, letterSpacing = (-0.012).em,
    )
    fun head(size: TextUnit = 17.sp, color: Color = ash) = TextStyle(
        color = color, fontFamily = display, fontWeight = FontWeight.SemiBold, fontSize = size,
    )
    fun copy(size: TextUnit = 17.sp, color: Color = text, medium: Boolean = false) = TextStyle(
        color = color, fontFamily = body, fontSize = size, fontWeight = if (medium) FontWeight.Medium else FontWeight.Normal,
        fontFeatureSettings = "tnum",
    )
}

@Composable
fun Words(text: String, style: TextStyle, modifier: Modifier = Modifier, lines: Int = Int.MAX_VALUE, align: TextAlign? = null) {
    BasicText(
        text, modifier, if (align != null) style.copy(textAlign = align) else style,
        maxLines = lines, overflow = TextOverflow.Ellipsis,
    )
}

/** A big title that steps down in size when the song name is long. */
@Composable
fun BigTitle(text: String, modifier: Modifier = Modifier, max: TextUnit = 48.sp, lines: Int = 3) {
    BasicText(
        text, modifier, Kc.title(max), maxLines = lines, overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(minFontSize = 26.sp, maxFontSize = max, stepSize = 2.sp),
    )
}
