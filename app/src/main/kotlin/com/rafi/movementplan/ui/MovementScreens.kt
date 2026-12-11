package com.rafi.movementplan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rafi.movementplan.data.db.SettingsEntity
import com.rafi.movementplan.domain.date.Dates
import com.rafi.movementplan.motion.ActiveViewport
import com.rafi.movementplan.domain.units.Units
import com.rafi.movementplan.domain.walk.WalkRamp
import com.rafi.movementplan.ui.theme.Amber
import com.rafi.movementplan.ui.theme.AmberText
import com.rafi.movementplan.ui.theme.AmberTint
import com.rafi.movementplan.ui.theme.Cream
import com.rafi.movementplan.ui.theme.Divider
import com.rafi.movementplan.ui.theme.FigtreeFamily
import com.rafi.movementplan.ui.theme.FrauncesFamily
import com.rafi.movementplan.ui.theme.Ink
import com.rafi.movementplan.ui.theme.Secondary
import com.rafi.movementplan.ui.theme.Teal
import com.rafi.movementplan.ui.theme.TealTint
import com.rafi.movementplan.ui.theme.TextOnCard
import com.rafi.movementplan.ui.theme.TextOnCream
import com.rafi.movementplan.ui.theme.Tertiary
import com.rafi.movementplan.ui.theme.UpNeutral
import com.rafi.movementplan.ui.theme.WarningBg
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun SetupScreen(onContinue: (heightCm: Double, weightKg: Double?, walkTarget: Int, units: String) -> Unit) {
    var units by remember { mutableStateOf(Units.METRIC) }
    var height by remember { mutableStateOf("172") }
    var feet by remember { mutableStateOf("5") }
    var inches by remember { mutableStateOf("8") }
    var weight by remember { mutableStateOf("") }
    var walk by remember { mutableStateOf("90") }
    var error by remember { mutableStateOf<String?>(null) }
    fun heightCm(): Double? = if (units == Units.METRIC) {
        Units.heightToCm(height)
    } else {
        val ft = Units.parseDouble(feet) ?: return null
        val inch = Units.parseDouble(inches) ?: return null
        Units.feetInchesToCm(ft.toInt(), inch)
    }
    fun submit(skipWeight: Boolean) {
        val cm = heightCm()
        if (cm == null || cm < 100.0 || cm > 250.0) {
            error = "Enter a height between 100 and 250 cm."
            return
        }
        val kg = if (skipWeight || weight.isBlank()) {
            null
        } else {
            Units.weightToKg(weight, units)
        }
        if (!skipWeight && weight.isNotBlank() && (kg == null || kg < 20.0 || kg > 400.0)) {
            error = "Weight looks off. Skip it, or enter a real number."
            return
        }
        val target = walk.toIntOrNull() ?: WalkRamp.START_MIN
        onContinue(cm, kg, target.coerceIn(1, 600), units)
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(Cream)
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
    ) {
        Spacer(Modifier.height(28.dp))
        Text("Let's set you up", fontFamily = FrauncesFamily, fontWeight = FontWeight.Bold, fontSize = 30.sp, color = Ink)
        Text(
            "Three quick things. You can change them any time in Settings.",
            color = TextOnCream,
            fontFamily = FigtreeFamily,
            fontSize = 15.sp,
            modifier = Modifier.padding(top = 6.dp, bottom = 16.dp),
        )
        DayCard {
            Segmented(
                listOf(Units.METRIC to "Metric", Units.IMPERIAL to "Imperial"),
                units,
            ) { next ->
                val cm = heightCm()
                val kg = Units.weightToKg(weight, units)
                units = next
                if (cm != null) {
                    if (next == Units.METRIC) {
                        height = Units.round1(cm).toString()
                    } else {
                        val parts = Units.cmToFeetInches(cm)
                        feet = parts.feet.toString()
                        inches = String.format(java.util.Locale.US, "%.1f", Units.round1(parts.inches))
                    }
                }
                if (kg != null) weight = Units.formatWeightValue(kg, next)
            }
            Spacer(Modifier.height(14.dp))
            Text("Height", fontFamily = FigtreeFamily, fontWeight = FontWeight.SemiBold, color = Ink)
            if (units == Units.METRIC) {
                OutlinedTextField(height, { height = it }, modifier = Modifier.fillMaxWidth(), suffix = { Text("cm") }, singleLine = true)
            } else {
                Row {
                    OutlinedTextField(feet, { feet = it }, modifier = Modifier.weight(1f), suffix = { Text("ft") }, singleLine = true)
                    Spacer(Modifier.width(8.dp))
                    OutlinedTextField(inches, { inches = it }, modifier = Modifier.weight(1f), suffix = { Text("in") }, singleLine = true)
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("Current weight", fontFamily = FigtreeFamily, fontWeight = FontWeight.SemiBold, color = Ink)
            OutlinedTextField(
                weight,
                { weight = it },
                modifier = Modifier.fillMaxWidth(),
                suffix = { Text(Units.weightSuffix(units)) },
                placeholder = { Text("Optional") },
                singleLine = true,
            )
            Text("Optional · skip if you don't have a scale handy", color = TextOnCard, fontFamily = FigtreeFamily, fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))
            Text("Weekly walk target", fontFamily = FigtreeFamily, fontWeight = FontWeight.SemiBold, color = Ink)
            OutlinedTextField(walk, { walk = it.filter { ch -> ch.isDigit() } }, modifier = Modifier.fillMaxWidth(), suffix = { Text("min") }, singleLine = true)
            Text(
                "Steps up by 15 min after two weeks on target, up to 150.",
                color = TextOnCard,
                fontFamily = FigtreeFamily,
                fontSize = 12.sp,
            )
        }
        if (error != null) {
            Text(error!!, color = AmberText, modifier = Modifier.padding(top = 8.dp), fontFamily = FigtreeFamily)
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Skip weight",
                color = Teal,
                fontFamily = FigtreeFamily,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { submit(skipWeight = true) }.padding(8.dp),
            )
            PrimaryButton("Continue") { submit(skipWeight = false) }
        }
    }
}

@Composable
fun TodayScreen(model: TodayModel, onGear: () -> Unit, onRing: (RingKey) -> Unit, onPlay: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        ScreenTitle("Today", model.eyebrow, onGear)
        Text(
            "${model.doneCount} of 4 done today",
            color = TextOnCream,
            fontFamily = FigtreeFamily,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
        )
        if (model.bodyLine != null) {
            Text(model.bodyLine, color = TextOnCream, fontFamily = FigtreeFamily, fontSize = 12.sp)
        }
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            model.rings.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { ring ->
                        RingCard(ring, Modifier.weight(1f)) { onRing(ring.key) }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        DayCard(Modifier.clickable(onClick = onPlay)) {
            Text("Up next", color = Secondary, fontFamily = FigtreeFamily, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Mannequin(Modifier.size(48.dp))
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text(model.upNextTitle, fontFamily = FrauncesFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(model.upNextDetail, color = Secondary, fontFamily = FigtreeFamily, fontSize = 13.sp)
                }
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Teal),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("▶", color = Color.White, fontSize = 16.sp)
                }
            }
        }
        Spacer(Modifier.height(18.dp))
    }
}

@Composable
private fun RingCard(model: RingModel, modifier: Modifier, onClick: () -> Unit) {
    val nameColor = when {
        !model.done -> Ink
        model.accent == Accent.Amber -> AmberText
        else -> Teal
    }
    DayCard(modifier.height(178.dp).clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            RingFace(model)
            Flame(model.streak, model.accent)
        }
        Spacer(Modifier.height(10.dp))
        Text(model.title, color = nameColor, fontFamily = FrauncesFamily, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        Text(model.status, color = Secondary, fontFamily = FigtreeFamily, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
        if (model.action != null) {
            Text(model.action, color = Teal, fontFamily = FigtreeFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
fun TrainScreen(
    model: TrainModel,
    segment: String,
    expandedId: String?,
    onSegment: (String) -> Unit,
    onExpand: (String) -> Unit,
    onGear: () -> Unit,
    onStart: () -> Unit,
) {
    val handle = rememberSeatedPlayer(
        active = model.seatedCore && expandedId != null,
        openId = expandedId,
        rows = model.exercises + model.library,
    )
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        ScreenTitle("Train", onGear = onGear)
        Spacer(Modifier.height(10.dp))
        Segmented(
            listOf(
                "seated_core" to "Seated core",
                "resistance" to "Resistance",
                "digestion" to "Digestion",
                "walk" to "Walk",
            ),
            segment,
            onSegment,
        )
        Spacer(Modifier.height(12.dp))
        DayCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Mannequin(Modifier.size(92.dp))
                Column(Modifier.padding(start = 8.dp)) {
                    Text(model.kicker, color = Secondary, fontFamily = FigtreeFamily, fontSize = 13.sp)
                    Text(model.heroTitle, fontFamily = FrauncesFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                    Text(model.heroDetail, color = Secondary, fontFamily = FigtreeFamily)
                }
            }
            Spacer(Modifier.height(12.dp))
            PrimaryButton("Start session", Modifier.fillMaxWidth(), onStart)
        }
        Text("In this session", fontFamily = FrauncesFamily, fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
        model.exercises.forEach { row ->
            ExerciseBlock(row, model.seatedCore, expandedId == row.id, handle.player, handle.showHint) { onExpand(row.id) }
            Spacer(Modifier.height(8.dp))
        }
        if (model.library.isNotEmpty()) {
            Text("All exercises", fontFamily = FrauncesFamily, fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.padding(top = 8.dp, bottom = 8.dp))
            model.library.forEach { row ->
                ExerciseBlock(row, model.seatedCore, expandedId == row.id, handle.player, handle.showHint) { onExpand(row.id) }
                Spacer(Modifier.height(8.dp))
            }
        }
        model.notes.forEach { note ->
            DayCard(Modifier.padding(top = 8.dp)) {
                Text(note.title, fontFamily = FigtreeFamily, fontWeight = FontWeight.Bold)
                Text(note.body, color = Secondary, fontFamily = FigtreeFamily, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
        Spacer(Modifier.height(18.dp))
    }
}

@Composable
internal fun ExerciseLine(row: ExerciseRow, open: Boolean, onClick: () -> Unit) {
    DayCard(Modifier.clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Mannequin(Modifier.size(48.dp))
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(row.title, fontFamily = FigtreeFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(row.dose, color = Secondary, fontFamily = FigtreeFamily, fontSize = 13.sp)
                if (open) {
                    Text(row.body, color = Ink, fontFamily = FigtreeFamily, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                    Text(
                        "Breathe steadily. A hold means stay there while you keep breathing.",
                        color = Teal,
                        fontFamily = FigtreeFamily,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            Text("›", color = Tertiary, fontSize = 22.sp)
        }
    }
}

@Composable
fun TrackScreen(model: TrackModel, range: ChartRange, onRange: (ChartRange) -> Unit, onGear: () -> Unit, onLog: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(8.dp))
        ScreenTitle("Track", onGear = onGear)
        Spacer(Modifier.height(8.dp))
        DayCard {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    model.weightValue ?: "—",
                    fontFamily = FrauncesFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 30.sp,
                )
                Text(
                    " ${model.weightUnit}",
                    fontFamily = FigtreeFamily,
                    color = Secondary,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                Spacer(Modifier.weight(1f))
                if (model.bmi != null) {
                    Text(
                        model.bmi,
                        color = Teal,
                        fontFamily = FigtreeFamily,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(TealTint)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            if (model.since != null || model.toGoal != null) {
                Text(
                    listOfNotNull(model.since, model.toGoal).joinToString(" · "),
                    color = Secondary,
                    fontFamily = FigtreeFamily,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            Segmented(
                listOf(ChartRange.Month.name to "1M", ChartRange.ThreeMonths.name to "3M", ChartRange.All.name to "All"),
                range.name,
            ) { onRange(ChartRange.valueOf(it)) }
            WeightChart(model.points, model.goal, model.goalLabel)
            PrimaryButton(if (model.empty) "Log weight" else "Log another", Modifier.fillMaxWidth().padding(top = 8.dp), onLog)
        }
        Text("Recent entries", fontFamily = FrauncesFamily, fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
        if (model.entries.isEmpty()) {
            Text("Nothing logged yet. The graph starts with your first weigh-in.", color = TextOnCream, fontFamily = FigtreeFamily)
        }
        model.entries.forEach { entry ->
            DayCard(Modifier.padding(bottom = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(entry.weight, fontFamily = FigtreeFamily, fontWeight = FontWeight.Bold)
                        Text(entry.whenLabel, color = Secondary, fontFamily = FigtreeFamily, fontSize = 13.sp)
                    }
                    Text(entry.change, color = if (entry.down) Teal else UpNeutral, fontFamily = FigtreeFamily, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(18.dp))
    }
}

@Composable
fun PlanScreen(model: PlanModel, onSelect: (LocalDate) -> Unit, onGear: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(8.dp))
        ScreenTitle("Plan", "Week ${model.programWeek} of 12", onGear)
        Spacer(Modifier.height(12.dp))
        DayCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                model.days.forEach { day ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (day.today) TealTint else Color.Transparent)
                            .clickable { onSelect(day.date) }
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                    ) {
                        Text(day.letter, color = Secondary, fontFamily = FigtreeFamily, fontSize = 12.sp)
                        Text(day.number, fontFamily = FigtreeFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Box(
                            Modifier.padding(top = 4.dp).size(30.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            when (day.kind) {
                                DayKind.Done -> Box(Modifier.size(30.dp).clip(CircleShape).background(Teal))
                                DayKind.Planned -> Box(
                                    Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .border(1.5.dp, Teal, CircleShape),
                                )
                                DayKind.Rest -> Text("rest", color = TextOnCard, fontSize = 9.sp, fontFamily = FigtreeFamily)
                            }
                        }
                    }
                }
            }
            Text(model.selected.title, fontFamily = FigtreeFamily, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            Text(model.selected.detail, color = Secondary, fontFamily = FigtreeFamily, fontSize = 13.sp)
        }
        Spacer(Modifier.height(12.dp))
        DayCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Walk target", color = Secondary, fontFamily = FigtreeFamily, fontSize = 13.sp)
                    Text("${model.target}", fontFamily = FrauncesFamily, fontWeight = FontWeight.Bold, fontSize = 30.sp)
                    Text("min / week", color = Secondary, fontFamily = FigtreeFamily)
                }
                Text(
                    "Week ${model.stepIndex} of 2",
                    color = Teal,
                    fontFamily = FigtreeFamily,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(TealTint).padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            StepBar(model.target)
            Text(model.stepText, color = Secondary, fontFamily = FigtreeFamily, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        }
        Spacer(Modifier.height(12.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(WarningBg)
                .padding(16.dp),
        ) {
            Text("Stop and rest if you feel", color = AmberText, fontFamily = FigtreeFamily, fontWeight = FontWeight.Bold)
            Text(
                "Chest pain, dizziness, or breathlessness out of proportion to effort. Keep effort moderate and breathe steadily, never hold your breath.",
                color = Ink,
                fontFamily = FigtreeFamily,
                fontSize = 14.sp,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        model.extras.forEach { note ->
            DayCard(Modifier.padding(top = 12.dp)) {
                Text(note.title, fontFamily = FigtreeFamily, fontWeight = FontWeight.Bold)
                Text(note.body, color = Secondary, fontFamily = FigtreeFamily, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
        Spacer(Modifier.height(18.dp))
    }
}

@Composable
fun SettingsScreen(
    settings: SettingsEntity,
    error: String?,
    backupLabel: String,
    onBack: () -> Unit,
    onUnits: (String) -> Unit,
    onHeight: (Double) -> Unit,
    onGoal: (Double?) -> Unit,
    onTarget: (Int) -> Unit,
    onAuto: (Boolean) -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
) {
    var editor by remember { mutableStateOf<String?>(null) }
    Column(
        Modifier
            .fillMaxSize()
            .background(Cream)
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
    ) {
        Text(
            "‹ ${"Today"}",
            color = Teal,
            fontFamily = FigtreeFamily,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.clickable(onClick = onBack).padding(vertical = 8.dp),
        )
        Text("Settings", fontFamily = FrauncesFamily, fontWeight = FontWeight.Bold, fontSize = 30.sp)
        Kicker("Body")
        DayCard {
            Text("Units", fontFamily = FigtreeFamily, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Segmented(listOf(Units.METRIC to "Metric", Units.IMPERIAL to "Imperial"), settings.units, onUnits)
            SettingsRow("Height", settings.heightCm?.let { Units.formatHeight(it, settings.units) } ?: "Add") { editor = "height" }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Divider))
            SettingsRow("Goal weight", settings.goalWeightKg?.let { Units.formatWeight(it, settings.units) } ?: "Optional") { editor = "goal" }
        }
        Kicker("Goals")
        DayCard {
            SettingsRow("Walk target", "${settings.weeklyWalkTargetMin} min") { editor = "walk" }
            Text("Steps up toward 150", color = Secondary, fontFamily = FigtreeFamily, fontSize = 13.sp)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Auto step-up", fontFamily = FigtreeFamily, fontWeight = FontWeight.Bold)
                }
                Switch(
                    checked = settings.autoStepUp,
                    onCheckedChange = onAuto,
                    colors = SwitchDefaults.colors(checkedTrackColor = Teal, checkedThumbColor = Color.White),
                )
            }
        }
        Kicker("Look")
        DayCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Theme", fontFamily = FigtreeFamily, fontWeight = FontWeight.Bold)
                    Text("Dark mode comes in a later version", color = Secondary, fontFamily = FigtreeFamily, fontSize = 13.sp)
                }
                Text("Light", color = TextOnCard, fontFamily = FigtreeFamily)
                Text(" ›", color = Tertiary, fontFamily = FigtreeFamily)
            }
        }
        Kicker("Data")
        DayCard {
            Column(Modifier.fillMaxWidth().clickable(onClick = onBackup).padding(vertical = 10.dp)) {
                Text("Back up to file", fontFamily = FigtreeFamily, fontWeight = FontWeight.Bold)
                Text(backupLabel, color = TextOnCard, fontFamily = FigtreeFamily, fontSize = 13.sp)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Divider))
            Column(Modifier.fillMaxWidth().clickable(onClick = onRestore).padding(vertical = 10.dp)) {
                Text("Restore from file", fontFamily = FigtreeFamily, fontWeight = FontWeight.Bold)
                Text("Replaces everything in the app", color = TextOnCard, fontFamily = FigtreeFamily, fontSize = 13.sp)
            }
        }
        if (error != null) Text(error, color = AmberText, modifier = Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(24.dp))
    }
    when (editor) {
        "height" -> NumberDialog(
            title = "Height",
            initial = settings.heightCm?.let { if (settings.units == Units.IMPERIAL) Units.formatWeightValue(it, Units.METRIC) else Units.round1(it).toString() } ?: "",
            suffix = "cm",
            onDismiss = { editor = null },
            onSave = { text ->
                val cm = Units.heightToCm(text)
                if (cm != null) onHeight(cm)
                editor = null
            },
        )
        "goal" -> NumberDialog(
            title = "Goal weight",
            initial = settings.goalWeightKg?.let { Units.formatWeightValue(it, settings.units) } ?: "",
            suffix = Units.weightSuffix(settings.units),
            allowEmpty = true,
            onDismiss = { editor = null },
            onSave = { text ->
                if (text.isBlank()) onGoal(null) else Units.weightToKg(text, settings.units)?.let(onGoal)
                editor = null
            },
        )
        "walk" -> NumberDialog(
            title = "Weekly walk target",
            initial = settings.weeklyWalkTargetMin.toString(),
            suffix = "min",
            onDismiss = { editor = null },
            onSave = { text ->
                text.toIntOrNull()?.let(onTarget)
                editor = null
            },
        )
    }
}

@Composable
private fun Kicker(text: String) {
    Text(text, color = TextOnCream, fontFamily = FigtreeFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
}

@Composable
private fun SettingsRow(title: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), fontFamily = FigtreeFamily, fontWeight = FontWeight.Bold)
        Text(value, color = Secondary, fontFamily = FigtreeFamily)
        Text(" ›", color = Tertiary)
    }
}

@Composable
private fun NumberDialog(title: String, initial: String, suffix: String, allowEmpty: Boolean = false, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontFamily = FrauncesFamily) },
        text = { OutlinedTextField(text, { text = it }, suffix = { Text(suffix) }, singleLine = true) },
        confirmButton = {
            TextButton(onClick = { if (allowEmpty || text.isNotBlank()) onSave(text) }) { Text("Save", color = Teal) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun SessionScreen(model: TrainModel, onBack: () -> Unit, onFinish: () -> Unit) {
    val exerciseKey = model.exercises.joinToString { it.id }
    var openId by remember(model.seatedCore, exerciseKey) { mutableStateOf(sessionOpenId(model)) }
    val handle = rememberSeatedPlayer(model.seatedCore && openId != null, openId, model.exercises)
    Column(
        Modifier.fillMaxSize().background(Cream).verticalScroll(rememberScrollState()).padding(18.dp),
    ) {
        Text("‹ Train", color = Teal, fontFamily = FigtreeFamily, fontWeight = FontWeight.Bold, modifier = Modifier.clickable(onClick = onBack).padding(vertical = 8.dp))
        Text(model.heroTitle, fontFamily = FrauncesFamily, fontWeight = FontWeight.Bold, fontSize = 30.sp)
        Text(model.heroDetail, color = TextOnCream, fontFamily = FigtreeFamily)
        Text(
            if (model.seatedCore) {
                "Breathe steadily the whole way. Never hold your breath."
            } else {
                "Breathe steadily the whole way. Never hold your breath. Guided timing arrives in a later version."
            },
            color = Teal,
            fontFamily = FigtreeFamily,
            modifier = Modifier
                .padding(vertical = 12.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(TealTint)
                .padding(12.dp),
        )
        model.exercises.forEach { row ->
            if (model.seatedCore && row.exerciseId != null) {
                SeatedExerciseCard(
                    row = row,
                    open = openId == row.id,
                    player = if (openId == row.id) handle.player else null,
                    showHint = handle.showHint,
                    onToggle = { openId = ActiveViewport.toggle(openId, row.id) },
                )
            } else {
                DayCard(Modifier.padding(bottom = 0.dp)) {
                    Text(row.title, fontFamily = FigtreeFamily, fontWeight = FontWeight.Bold)
                    Text(row.dose, color = Teal, fontFamily = FigtreeFamily, fontWeight = FontWeight.SemiBold)
                    Text(row.body, color = Secondary, fontFamily = FigtreeFamily, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        PrimaryButton("Finish session", Modifier.fillMaxWidth().padding(top = 8.dp), onFinish)
        Spacer(Modifier.height(24.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntrySheet(sheet: Sheet, units: String, defaultWalk: Int, error: String?, today: LocalDate, onDismiss: () -> Unit, onLog: (LocalDate, String) -> Unit, onWalk: (Int) -> Unit) {
    var date by remember { mutableStateOf(today) }
    var weight by remember { mutableStateOf("") }
    var minutes by remember { mutableIntStateOf(defaultWalk) }
    var picking by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Color(0x66000000)).clickable(onClick = onDismiss)) {
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .background(Cream)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(18.dp),
        ) {
            when (sheet) {
                Sheet.Weight -> {
                    Text("Log weight", fontFamily = FrauncesFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp)
                    Text(
                        Dates.eyebrow(date),
                        color = Teal,
                        fontFamily = FigtreeFamily,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { picking = true }.padding(vertical = 8.dp),
                    )
                    OutlinedTextField(
                        weight,
                        { weight = it },
                        modifier = Modifier.fillMaxWidth(),
                        suffix = { Text(Units.weightSuffix(units)) },
                        singleLine = true,
                        label = { Text("Weight") },
                    )
                    if (error != null) Text(error, color = AmberText, modifier = Modifier.padding(top = 6.dp))
                    PrimaryButton("Save", Modifier.fillMaxWidth().padding(top = 12.dp)) { onLog(date, weight) }
                }
                Sheet.Walk -> {
                    Text("Add a walk", fontFamily = FrauncesFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp)
                    Text("Today", color = Secondary, fontFamily = FigtreeFamily)
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 12.dp)) {
                        StepperButton("−") { minutes = (minutes - 5).coerceAtLeast(5) }
                        Text("$minutes min", fontFamily = FrauncesFamily, fontWeight = FontWeight.Bold, fontSize = 28.sp, modifier = Modifier.padding(horizontal = 16.dp))
                        StepperButton("+") { minutes = (minutes + 5).coerceAtMost(180) }
                    }
                    PrimaryButton("Add $minutes min", Modifier.fillMaxWidth(), { onWalk(minutes) })
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
    if (picking) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { millis ->
                        date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    picking = false
                }) { Text("OK") }
            },
        ) { DatePicker(state) }
    }
}

@Composable
private fun StepperButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(TealTint).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = Teal, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
}
