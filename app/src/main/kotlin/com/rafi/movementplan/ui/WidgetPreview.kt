package com.rafi.movementplan.ui

import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.rafi.movementplan.data.repo.StoreState
import com.rafi.movementplan.ui.theme.Cream
import com.rafi.movementplan.ui.theme.FigtreeFamily
import com.rafi.movementplan.ui.theme.Ink
import com.rafi.movementplan.ui.theme.Secondary
import com.rafi.movementplan.widget.TodaySnapshot
import com.rafi.movementplan.widget.TodayWidgetRenderer
import com.rafi.movementplan.widget.widgetPaletteContext
import java.time.LocalDate
import java.time.ZoneId

/** Debug-only host so the 4×1 card can be screenshotted in both phone modes. */
@Composable
fun WidgetPreview(store: StoreState, today: LocalDate) {
    val zone = ZoneId.systemDefault()
    val model = Present.today(store, today, zone)
    val log = model.rings.first { it.key == RingKey.Log }
    val fast = model.rings.first { it.key == RingKey.Fast }
    val train = model.rings.first { it.key == RingKey.Train }
    val walk = model.rings.first { it.key == RingKey.Walk }
    val week = com.rafi.movementplan.domain.date.Dates.iso(
        com.rafi.movementplan.domain.date.Dates.weekStart(today),
    )
    val target = store.weekTargets.firstOrNull { it.weekStart == week }?.targetMin
        ?: store.settings.weeklyWalkTargetMin
    val minutes = walk.status.substringBefore(" /").toIntOrNull() ?: 0
    val snapshot = TodaySnapshot(
        date = com.rafi.movementplan.domain.date.Dates.iso(today),
        weekStart = week,
        logDone = log.done,
        fastDone = fast.done,
        trainDone = train.done,
        walkMin = minutes,
        walkTargetMin = target.coerceAtLeast(1),
    )
    Column(Modifier.fillMaxSize().background(Cream).padding(18.dp)) {
        Spacer(Modifier.height(24.dp))
        Text("Widget · light", color = Secondary, fontFamily = FigtreeFamily, fontSize = 13.sp)
        WidgetCard(snapshot, night = false)
        Spacer(Modifier.height(18.dp))
        Text("Widget · dark", color = Ink, fontFamily = FigtreeFamily, fontSize = 13.sp)
        WidgetCard(snapshot, night = true)
    }
}

@Composable
private fun WidgetCard(snapshot: TodaySnapshot, night: Boolean) {
    AndroidView(
        modifier = Modifier.fillMaxWidth().height(120.dp),
        factory = { context ->
            val themed = widgetPaletteContext(context, night)
            val host = FrameLayout(themed)
            val views = TodayWidgetRenderer.views(context, snapshot, null)
            val applied = views.apply(themed, host)
            host.addView(
                applied,
                FrameLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.MATCH_PARENT,
                ),
            )
            host
        },
    )
}
