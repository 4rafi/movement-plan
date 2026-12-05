package com.rafi.movementplan.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rafi.movementplan.domain.walk.WalkRamp
import com.rafi.movementplan.ui.theme.Amber
import com.rafi.movementplan.ui.theme.Cream
import com.rafi.movementplan.ui.theme.Dashed
import com.rafi.movementplan.ui.theme.FigtreeFamily
import com.rafi.movementplan.ui.theme.FrauncesFamily
import com.rafi.movementplan.ui.theme.Inactive
import com.rafi.movementplan.ui.theme.Ink
import com.rafi.movementplan.ui.theme.MannequinBody
import com.rafi.movementplan.ui.theme.Pill
import com.rafi.movementplan.ui.theme.RingTrack
import com.rafi.movementplan.ui.theme.Secondary
import com.rafi.movementplan.ui.theme.TextOnCream
import com.rafi.movementplan.ui.theme.SegmentTrack
import com.rafi.movementplan.ui.theme.Teal
import com.rafi.movementplan.ui.theme.TealTint
import com.rafi.movementplan.ui.theme.Tertiary
import com.rafi.movementplan.ui.theme.TextOnCard
import android.graphics.Paint as AndroidPaint

private val CardShape = RoundedCornerShape(22.dp)

@Composable
fun DayCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier
            .shadow(2.dp, CardShape, ambientColor = Color(0x0D1C1917), spotColor = Color(0x0D1C1917))
            .clip(CardShape)
            .background(Color.White)
            .padding(16.dp),
    ) { content() }
}

@Composable
fun GearButton(onClick: () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color.White)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Settings" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(20.dp)) {
            val paint = stroke(Ink, 1.6f)
            drawCircle(color = Ink, radius = 3.2.dp.toPx(), style = Stroke(1.6.dp.toPx()))
            drawCircle(color = Ink, radius = size.minDimension / 2.2f, style = Stroke(1.6.dp.toPx()))
            for (i in 0 until 8) {
                val angle = Math.toRadians(i * 45.0)
                val inner = size.minDimension / 2.15f
                val outer = size.minDimension / 2f
                drawLine(
                    Ink,
                    Offset(center.x + kotlin.math.cos(angle).toFloat() * inner, center.y + kotlin.math.sin(angle).toFloat() * inner),
                    Offset(center.x + kotlin.math.cos(angle).toFloat() * outer, center.y + kotlin.math.sin(angle).toFloat() * outer),
                    strokeWidth = 1.8.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            paint
        }
    }
}

@Composable
fun ScreenTitle(title: String, eyebrow: String? = null, onGear: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            if (eyebrow != null) {
                Text(eyebrow, color = TextOnCream, fontFamily = FigtreeFamily, fontSize = 13.sp)
            }
            Text(title, fontFamily = FrauncesFamily, fontWeight = FontWeight.Bold, fontSize = 30.sp, color = Ink)
        }
        GearButton(onGear)
    }
}

@Composable
fun RingFace(model: RingModel, modifier: Modifier = Modifier) {
    val color = if (model.accent == Accent.Amber) Amber else Teal
    Canvas(modifier.size(64.dp)) {
        val stroke = 5.dp.toPx()
        if (model.done) {
            drawCircle(color)
        } else {
            drawCircle(
                color = Dashed,
                style = Stroke(
                    width = stroke,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())),
                ),
            )
            if (model.progress > 0f) {
                drawArc(
                    color = color,
                    startAngle = -90f,
                    sweepAngle = 360f * model.progress,
                    useCenter = false,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
        drawGlyph(model.key, if (model.done) Color.White else color)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGlyph(key: RingKey, color: Color) {
    val w = 2.2.dp.toPx()
    val c = center
    when (key) {
        RingKey.Log -> {
            drawCircle(color, radius = 9.dp.toPx(), style = Stroke(w))
            drawLine(color, c, Offset(c.x + 5.dp.toPx(), c.y - 5.dp.toPx()), w, StrokeCap.Round)
            drawCircle(color, radius = 1.6.dp.toPx())
        }
        RingKey.Fast -> {
            drawCircle(color, radius = 9.dp.toPx(), style = Stroke(w))
            drawLine(color, Offset(c.x, c.y - 4.dp.toPx()), Offset(c.x, c.y + 1.dp.toPx()), w, StrokeCap.Round)
            drawLine(color, Offset(c.x, c.y + 1.dp.toPx()), Offset(c.x + 4.dp.toPx(), c.y + 4.dp.toPx()), w, StrokeCap.Round)
            drawLine(color, Offset(c.x - 4.dp.toPx(), c.y - 12.dp.toPx()), Offset(c.x + 4.dp.toPx(), c.y - 12.dp.toPx()), w, StrokeCap.Round)
        }
        RingKey.Train -> {
            drawLine(color, Offset(c.x - 11.dp.toPx(), c.y), Offset(c.x + 11.dp.toPx(), c.y), w + 0.4.dp.toPx(), StrokeCap.Round)
            drawLine(color, Offset(c.x - 7.dp.toPx(), c.y - 7.dp.toPx()), Offset(c.x - 7.dp.toPx(), c.y + 7.dp.toPx()), w + 0.6.dp.toPx(), StrokeCap.Round)
            drawLine(color, Offset(c.x + 7.dp.toPx(), c.y - 7.dp.toPx()), Offset(c.x + 7.dp.toPx(), c.y + 7.dp.toPx()), w + 0.6.dp.toPx(), StrokeCap.Round)
        }
        RingKey.Walk -> {
            drawCircle(color, radius = 2.4.dp.toPx(), center = Offset(c.x, c.y - 9.dp.toPx()))
            drawLine(color, Offset(c.x, c.y - 6.dp.toPx()), Offset(c.x, c.y + 3.dp.toPx()), w, StrokeCap.Round)
            drawLine(color, Offset(c.x, c.y - 2.dp.toPx()), Offset(c.x - 6.dp.toPx(), c.y + 2.dp.toPx()), w, StrokeCap.Round)
            drawLine(color, Offset(c.x, c.y - 1.dp.toPx()), Offset(c.x + 6.dp.toPx(), c.y + 1.dp.toPx()), w, StrokeCap.Round)
            drawLine(color, Offset(c.x, c.y + 3.dp.toPx()), Offset(c.x - 5.dp.toPx(), c.y + 11.dp.toPx()), w, StrokeCap.Round)
            drawLine(color, Offset(c.x, c.y + 3.dp.toPx()), Offset(c.x + 5.dp.toPx(), c.y + 11.dp.toPx()), w, StrokeCap.Round)
        }
    }
}

@Composable
fun Flame(count: Int, accent: Accent) {
    val color = when {
        count <= 0 -> Tertiary
        accent == Accent.Amber -> Amber
        else -> Teal
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(14.dp)) {
            val path = Path().apply {
                moveTo(size.width / 2f, size.height)
                cubicTo(size.width * 0.05f, size.height * 0.65f, size.width * 0.15f, size.height * 0.35f, size.width / 2f, 0f)
                cubicTo(size.width * 0.85f, size.height * 0.35f, size.width * 0.95f, size.height * 0.65f, size.width / 2f, size.height)
            }
            drawPath(path, color)
        }
        Text(
            count.toString(),
            color = color,
            fontFamily = FigtreeFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            modifier = Modifier.padding(start = 2.dp),
        )
    }
}

@Composable
fun BottomBar(selected: Tab, onSelect: (Tab) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Cream)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BarItem(Tab.Today, "Today", selected, onSelect)
        BarItem(Tab.Train, "Train", selected, onSelect)
        BarItem(Tab.Track, "Track", selected, onSelect)
        BarItem(Tab.Plan, "Plan", selected, onSelect)
    }
}

@Composable
private fun BarItem(tab: Tab, label: String, selected: Tab, onSelect: (Tab) -> Unit) {
    val on = tab == selected
    val color = if (on) Teal else Inactive
    Column(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable { onSelect(tab) }
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .semantics { contentDescription = label; role = Role.Tab },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(width = 58.dp, height = 30.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(if (on) Pill else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(22.dp)) { drawTabIcon(tab, color) }
        }
        Text(label, color = color, fontFamily = FigtreeFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTabIcon(tab: Tab, color: Color) {
    val w = 1.8.dp.toPx()
    when (tab) {
        Tab.Today -> {
            val path = Path().apply {
                moveTo(2.dp.toPx(), 10.dp.toPx())
                lineTo(size.width / 2f, 3.dp.toPx())
                lineTo(size.width - 2.dp.toPx(), 10.dp.toPx())
                lineTo(size.width - 3.dp.toPx(), size.height - 2.dp.toPx())
                lineTo(size.width * 0.62f, size.height - 2.dp.toPx())
                lineTo(size.width * 0.62f, size.height * 0.58f)
                lineTo(size.width * 0.38f, size.height * 0.58f)
                lineTo(size.width * 0.38f, size.height - 2.dp.toPx())
                lineTo(3.dp.toPx(), size.height - 2.dp.toPx())
                close()
            }
            drawPath(path, color, style = Stroke(w, cap = StrokeCap.Round))
        }
        Tab.Train -> {
            drawLine(color, Offset(5.dp.toPx(), 4.dp.toPx()), Offset(5.dp.toPx(), size.height - 4.dp.toPx()), w, StrokeCap.Round)
            drawLine(color, Offset(size.width - 5.dp.toPx(), 4.dp.toPx()), Offset(size.width - 5.dp.toPx(), size.height - 4.dp.toPx()), w, StrokeCap.Round)
            drawLine(color, Offset(5.dp.toPx(), size.height / 2), Offset(size.width - 5.dp.toPx(), size.height / 2), w, StrokeCap.Round)
        }
        Tab.Track -> {
            drawLine(color, Offset(3.dp.toPx(), size.height - 3.dp.toPx()), Offset(size.width - 2.dp.toPx(), size.height - 3.dp.toPx()), w, StrokeCap.Round)
            drawLine(color, Offset(3.dp.toPx(), 3.dp.toPx()), Offset(3.dp.toPx(), size.height - 3.dp.toPx()), w, StrokeCap.Round)
            val path = Path().apply {
                moveTo(5.dp.toPx(), 14.dp.toPx())
                lineTo(9.dp.toPx(), 9.dp.toPx())
                lineTo(13.dp.toPx(), 12.dp.toPx())
                lineTo(size.width - 2.dp.toPx(), 4.dp.toPx())
            }
            drawPath(path, color, style = Stroke(w, cap = StrokeCap.Round))
        }
        Tab.Plan -> {
            drawRoundRect(color, topLeft = Offset(3.dp.toPx(), 4.dp.toPx()), size = Size(size.width - 6.dp.toPx(), size.height - 6.dp.toPx()), cornerRadius = CornerRadius(3.dp.toPx()), style = Stroke(w))
            drawLine(color, Offset(3.dp.toPx(), 9.dp.toPx()), Offset(size.width - 3.dp.toPx(), 9.dp.toPx()), w)
        }
    }
}

@Composable
fun Segmented(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SegmentTrack)
            .padding(3.dp),
    ) {
        options.forEach { (id, label) ->
            val on = id == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (on) Color.White else Color.Transparent)
                    .clickable { onSelect(id) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    color = if (on) Ink else Secondary,
                    fontFamily = FigtreeFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun Mannequin(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val shadow = Path().apply {
            addOval(androidx.compose.ui.geometry.Rect(size.width * 0.22f, size.height * 0.86f, size.width * 0.78f, size.height * 0.94f))
        }
        drawPath(shadow, Color(0x140F766E))
        drawCircle(MannequinBody, radius = size.minDimension * 0.12f, center = Offset(size.width * 0.48f, size.height * 0.22f))
        drawRoundRect(
            Teal,
            topLeft = Offset(size.width * 0.34f, size.height * 0.34f),
            size = Size(size.width * 0.32f, size.height * 0.28f),
            cornerRadius = CornerRadius(18.dp.toPx()),
        )
        drawLine(Teal, Offset(size.width * 0.38f, size.height * 0.42f), Offset(size.width * 0.22f, size.height * 0.58f), 8.dp.toPx(), StrokeCap.Round)
        drawLine(MannequinBody, Offset(size.width * 0.62f, size.height * 0.42f), Offset(size.width * 0.78f, size.height * 0.3f), 8.dp.toPx(), StrokeCap.Round)
        drawLine(Teal, Offset(size.width * 0.42f, size.height * 0.6f), Offset(size.width * 0.34f, size.height * 0.82f), 8.dp.toPx(), StrokeCap.Round)
        drawLine(Teal, Offset(size.width * 0.58f, size.height * 0.6f), Offset(size.width * 0.7f, size.height * 0.78f), 8.dp.toPx(), StrokeCap.Round)
        drawRoundRect(
            Dashed,
            topLeft = Offset(size.width * 0.18f, size.height * 0.72f),
            size = Size(size.width * 0.5f, size.height * 0.08f),
            cornerRadius = CornerRadius(8.dp.toPx()),
        )
    }
}

@Composable
fun WeightChart(points: List<Pair<Long, Double>>, goal: Double?, goalLabel: String?) {
    if (points.isEmpty()) {
        Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
            Text("No weights logged yet", color = TextOnCard, fontFamily = FigtreeFamily)
        }
        return
    }
    Canvas(Modifier.fillMaxWidth().height(190.dp)) {
        val ys = points.map { it.second } + listOfNotNull(goal)
        var min = ys.min()
        var max = ys.max()
        if (max - min < 1.0) {
            min -= 1.0
            max += 1.0
        }
        val pad = (max - min) * 0.18
        min -= pad
        max += pad
        val left = 8.dp.toPx()
        val right = size.width - 8.dp.toPx()
        val top = 16.dp.toPx()
        val bottom = size.height - 12.dp.toPx()
        fun x(t: Long): Float {
            val first = points.first().first
            val last = points.last().first
            if (last == first) return (left + right) / 2f
            return left + (t - first).toFloat() / (last - first).toFloat() * (right - left)
        }
        fun y(v: Double): Float = (top + ((max - v) / (max - min)) * (bottom - top)).toFloat()
        val line = Path()
        points.forEachIndexed { index, point ->
            val px = x(point.first)
            val py = y(point.second)
            if (index == 0) line.moveTo(px, py) else line.lineTo(px, py)
        }
        val area = Path().apply {
            addPath(line)
            lineTo(x(points.last().first), bottom)
            lineTo(x(points.first().first), bottom)
            close()
        }
        drawPath(area, Teal.copy(alpha = 0.12f))
        drawPath(line, Teal, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        points.forEach { point ->
            drawCircle(Color.White, radius = 4.5.dp.toPx(), center = Offset(x(point.first), y(point.second)))
            drawCircle(Teal, radius = 3.dp.toPx(), center = Offset(x(point.first), y(point.second)))
        }
        if (goal != null) {
            val gy = y(goal)
            drawLine(
                Teal.copy(alpha = 0.7f),
                Offset(left, gy),
                Offset(right, gy),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())),
            )
            drawRect(Teal.copy(alpha = 0.06f), topLeft = Offset(left, gy), size = Size(right - left, bottom - gy))
            if (goalLabel != null) {
                val paint = AndroidPaint().apply {
                    color = Teal.toArgb()
                    textSize = 11.sp.toPx()
                    isAntiAlias = true
                    textAlign = AndroidPaint.Align.RIGHT
                }
                drawContext.canvas.nativeCanvas.drawText(goalLabel, right, (gy - 6.dp.toPx()).coerceAtLeast(12.dp.toPx()), paint)
            }
        }
    }
}

@Composable
fun StepBar(target: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        WalkRamp.STEPS.forEach { step ->
            val on = target >= step
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .size(if (target in step until step + WalkRamp.STEP_MIN || (step == 150 && target >= 150)) 14.dp else 10.dp)
                        .clip(CircleShape)
                        .background(if (on) Teal else RingTrack),
                )
                Text(step.toString(), color = if (on) Teal else TextOnCard, fontFamily = FigtreeFamily, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Teal)
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color.White, fontFamily = FigtreeFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}

private fun stroke(color: Color, widthDp: Float) = color
