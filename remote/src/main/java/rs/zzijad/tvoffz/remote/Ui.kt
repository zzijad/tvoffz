package rs.zzijad.tvoffz.remote

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Boje iste kao na TVOffZ-u na boxu. */
object C {
    val Bg = Color(0xFF0E1116)
    val Surface = Color(0xFF171C23)
    val Surface2 = Color(0xFF202731)
    val Accent = Color(0xFF47BDFF)
    val OnAccent = Color(0xFF0B1620)
    val Text = Color(0xFFEEF1F5)
    val Muted = Color(0xFF9AA4B2)
    val Danger = Color(0xFFFF7A7A)
    val Ok = Color(0xFF4ADE80)
    val Outline = Color(0xFF3A4350)
}

@Composable
fun Card(title: String? = null, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(C.Surface)
            .padding(20.dp),
    ) {
        if (title != null) {
            Text(
                title,
                color = C.Muted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(14.dp))
        }
        content()
    }
}

/** Zaobljeno dugme; [primary] = puna plava, inače tamno sa okvirom. */
@Composable
fun Pill(
    text: String,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    danger: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val bg = when {
        primary -> C.Accent
        else -> C.Surface2
    }
    val fg = when {
        primary -> C.OnAccent
        danger -> C.Danger
        else -> C.Text
    }
    Box(
        modifier
            .height(54.dp)
            .clip(RoundedCornerShape(27.dp))
            .background(bg)
            .then(if (!primary) Modifier.border(1.dp, C.Outline, RoundedCornerShape(27.dp)) else Modifier)
            .clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.4f)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = fg, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}

/** Veliko okruglo dugme za gašenje. */
@Composable
fun PowerButton(size: Dp = 108.dp, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(C.Surface2)
            .border(3.dp, if (enabled) C.Accent else C.Outline, CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.4f),
        contentAlignment = Alignment.Center,
    ) {
        PowerIcon(Modifier.size(size * 0.42f), C.Accent)
    }
}

@Composable
fun PowerIcon(modifier: Modifier, color: Color) {
    Canvas(modifier) {
        val w = size.width
        val stroke = w * 0.1f
        drawArc(
            color = color,
            startAngle = -50f,
            sweepAngle = 280f,
            useCenter = false,
            topLeft = Offset(w * 0.1f, w * 0.15f),
            size = androidx.compose.ui.geometry.Size(w * 0.8f, w * 0.8f),
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
        drawLine(color, Offset(w / 2, w * 0.05f), Offset(w / 2, w * 0.5f), stroke, StrokeCap.Round)
    }
}

@Composable
fun ToggleRow(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(enabled = enabled) { onChange(!checked) }
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = C.Text, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = C.OnAccent,
                checkedTrackColor = C.Accent,
                uncheckedThumbColor = C.Muted,
                uncheckedTrackColor = C.Surface2,
                uncheckedBorderColor = C.Outline,
            ),
        )
    }
}

/** Red sa vrednošću i okruglim ‹ › dugmićima. */
@Composable
fun StepperRow(label: String, value: String, enabled: Boolean = true, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = C.Text, fontSize = 16.sp, modifier = Modifier.weight(1f))
        RoundStep("‹", enabled, onMinus)
        Text(
            value,
            color = C.Text,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(88.dp),
        )
        RoundStep("›", enabled, onPlus)
    }
}

@Composable
fun RoundStep(sign: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(C.Surface2)
            .clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.4f),
        contentAlignment = Alignment.Center,
    ) {
        Text(sign, color = C.Text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
    }
}

/** Dva jednaka izbora jedan pored drugog (simetrično). */
@Composable
fun Segmented(left: String, right: String, leftSelected: Boolean, enabled: Boolean = true, onSelect: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(C.Surface2)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SegmentItem(left, leftSelected, enabled) { onSelect(true) }
        SegmentItem(right, !leftSelected, enabled) { onSelect(false) }
    }
}

@Composable
private fun RowScope.SegmentItem(text: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .weight(1f)
            .height(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(if (selected) C.Accent else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (selected) C.OnAccent else C.Muted,
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        )
    }
}

/** Sedam okruglih dugmića za dane (bit 0 = ponedeljak). */
@Composable
fun DayChips(days: Int, enabled: Boolean = true, onToggle: (Int) -> Unit) {
    val names = listOf("P", "U", "S", "Č", "P", "S", "N")
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        names.forEachIndexed { i, n ->
            val on = (days shr i) and 1 == 1
            Box(
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (on) C.Accent else C.Surface2)
                    .clickable(enabled = enabled) { onToggle(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(n, color = if (on) C.OnAccent else C.Muted, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun Dot(color: Color) {
    Box(
        Modifier
            .size(9.dp)
            .clip(CircleShape)
            .background(color),
    )
}
