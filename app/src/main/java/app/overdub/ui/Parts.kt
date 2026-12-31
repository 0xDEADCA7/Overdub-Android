package app.overdub.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.overdub.R

/** Цвета и шрифт те же, что в версии для Windows. */
object Look {
    val background = Color(0xFF0A0A0A)
    val surface = Color(0xFF161616)
    val raised = Color(0xFF262626)
    val ink = Color(0xFFF4F4F4)
    val muted = Color(0xFF9A9A9A)
    val error = Color(0xFFFF8A75)

    private val geist = FontFamily(
        listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold).map {
            Font(R.font.geist, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
        },
    )

    fun text(size: Int, weight: FontWeight = FontWeight.Medium, color: Color = ink) =
        TextStyle(color = color, fontSize = size.sp, lineHeight = (size * 1.35).sp, fontWeight = weight, fontFamily = geist)
}

@Composable
fun Label(text: String, style: TextStyle, modifier: Modifier = Modifier, lines: Int = Int.MAX_VALUE) =
    BasicText(text, modifier, style, overflow = TextOverflow.Ellipsis, maxLines = lines)

@Composable
fun Button(text: String, modifier: Modifier = Modifier, main: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val fill = if (main && enabled) Look.ink else Look.raised
    val ink = if (!enabled) Look.muted else if (main) Look.background else Look.ink
    Box(
        modifier.height(52.dp).clip(RoundedCornerShape(18.dp)).background(fill)
            .clickable(enabled, role = Role.Button, onClick = onClick).padding(horizontal = 20.dp),
        Alignment.Center,
    ) {
        BasicText(
            text,
            style = Look.text(16, FontWeight.SemiBold, ink),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 16.sp),
        )
    }
}

/** Ползунок от 0 до 1. [onRelease] зовут, когда его отпустили. */
@Composable
fun Slider(name: String, value: Float, modifier: Modifier = Modifier, onRelease: () -> Unit = {}, onChange: (Float) -> Unit) {
    val change by rememberUpdatedState(onChange)
    val release by rememberUpdatedState(onRelease)
    Box(
        modifier.fillMaxWidth().height(40.dp)
            .semantics {
                contentDescription = name
                progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
                setProgress { change(it.coerceIn(0f, 1f)); release(); true }
            }
            .pointerInput(Unit) {
                val edge = KNOB.toPx()
                fun part(x: Float) = ((x - edge) / (size.width - 2 * edge)).coerceIn(0f, 1f)
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    change(part(down.position.x))
                    horizontalDrag(down.id) { change(part(it.position.x)); it.consume() }
                    release()
                }
            }
            .drawBehind {
                val edge = KNOB.toPx()
                val left = Offset(edge, center.y)
                val right = Offset(size.width - edge, center.y)
                val knob = Offset(left.x + (right.x - left.x) * value.coerceIn(0f, 1f), center.y)
                drawLine(Look.raised, left, right, 4.dp.toPx(), StrokeCap.Round)
                drawLine(Look.ink, left, knob, 4.dp.toPx(), StrokeCap.Round)
                drawCircle(Look.ink, edge, knob)
            },
    )
}

private val KNOB = 9.dp
