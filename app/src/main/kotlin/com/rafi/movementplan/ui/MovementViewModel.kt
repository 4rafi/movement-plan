package com.rafi.movementplan.ui

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.rafi.movementplan.data.backup.BackupCodec
import com.rafi.movementplan.data.backup.BackupDocument
import com.rafi.movementplan.motion.ActiveViewport
import androidx.lifecycle.viewModelScope
import com.rafi.movementplan.data.db.SettingsEntity
import com.rafi.movementplan.data.repo.MovementRepository
import com.rafi.movementplan.data.repo.StoreState
import com.rafi.movementplan.domain.date.Dates
import com.rafi.movementplan.domain.units.Units
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class Tab { Today, Train, Track, Plan }

sealed interface Sheet {
    data object Weight : Sheet
    data object Walk : Sheet
}

class MovementViewModel(
    private val repository: MovementRepository,
    private val zone: ZoneId = ZoneId.systemDefault(),
) : ViewModel() {
    private val clock = MutableStateFlow(Dates.today(zone))

    val store: StateFlow<StoreState> = repository.observe().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        StoreState(
            ready = false,
            settings = SettingsEntity(),
            dailies = emptyList(),
            weights = emptyList(),
            walks = emptyList(),
            weekTargets = emptyList(),
            plan = emptyList(),
            sessions = emptyMap(),
        ),
    )
    val today: StateFlow<LocalDate> = clock.asStateFlow()

    var tab by mutableStateOf(Tab.Today)
    var showSettings by mutableStateOf(false)
    var showSession by mutableStateOf(false)
    var sheet by mutableStateOf<Sheet?>(null)
    var segment by mutableStateOf("seated_core")
    var chartRange by mutableStateOf(ChartRange.ThreeMonths)
    var selectedDay by mutableStateOf(Dates.today(zone))
    var expandedId by mutableStateOf<String?>(null)
    var formError by mutableStateOf<String?>(null)
    var notice by mutableStateOf<String?>(null)
    var restorePrompt by mutableStateOf<BackupDocument?>(null)

    init {
        onClockChanged()
    }

    fun onClockChanged() {
        viewModelScope.launch {
            clock.value = Dates.today(zone)
            selectedDay = clock.value
            segment = Schedule.segmentFor(clock.value)
            repository.prepare(clock.value)
        }
    }

    fun selectTab(next: Tab) {
        tab = next
        showSettings = false
        showSession = false
    }

    fun openSettings() {
        showSettings = true
    }

    fun closeSettings() {
        showSettings = false
    }

    fun toggleExercise(id: String) {
        expandedId = ActiveViewport.toggle(expandedId, id)
    }

    fun openSession() {
        showSession = true
        showSettings = false
    }

    fun closeSession() {
        showSession = false
    }

    fun openSheet(next: Sheet) {
        formError = null
        sheet = next
    }

    fun dismissSheet() {
        sheet = null
        formError = null
    }

    fun openSection(section: String?) {
        showSettings = false
        showSession = false
        when (section) {
            "log" -> {
                tab = Tab.Track
                openSheet(Sheet.Weight)
            }
            "fast" -> tab = Tab.Today
            "train" -> tab = Tab.Train
            "walk" -> tab = Tab.Plan
        }
    }

    fun toggleFast() {
        viewModelScope.launch { repository.toggleFast(clock.value) }
    }

    fun logWeight(date: LocalDate, text: String) {
        val units = store.value.settings.units
        val kg = Units.weightToKg(text, units)
        if (kg == null || kg < 20.0 || kg > 400.0) {
            formError = "Enter a weight between 20 and 400 kg."
            return
        }
        viewModelScope.launch {
            repository.logWeight(Dates.iso(date), kg)
            sheet = null
            formError = null
        }
    }

    fun addWalk(minutes: Int) {
        viewModelScope.launch {
            repository.addWalk(minutes, clock.value)
            sheet = null
        }
    }

    fun markTrainDone() {
        viewModelScope.launch {
            repository.markTrainDone(clock.value)
            showSession = false
        }
    }

    fun setUnits(units: String) {
        viewModelScope.launch { repository.setUnits(units) }
    }

    fun setHeight(cm: Double?) {
        if (cm != null && (cm < 100.0 || cm > 250.0)) {
            formError = "Height should be between 100 and 250 cm."
            return
        }
        viewModelScope.launch {
            repository.setHeight(cm)
            formError = null
        }
    }

    fun setGoal(kg: Double?) {
        if (kg != null && (kg < 20.0 || kg > 400.0)) {
            formError = "Goal weight should be between 20 and 400 kg."
            return
        }
        viewModelScope.launch {
            repository.setGoal(kg)
            formError = null
        }
    }

    fun setWalkTarget(minutes: Int) {
        viewModelScope.launch { repository.setWalkTarget(minutes.coerceIn(1, 600), clock.value) }
    }

    fun setAutoStepUp(enabled: Boolean) {
        viewModelScope.launch { repository.setAutoStepUp(enabled) }
    }

    fun backupLabel(settings: SettingsEntity): String {
        val millis = settings.lastBackupEpochMs ?: return "Never backed up"
        return "Last backup: " + Dates.backupStamp(Instant.ofEpochMilli(millis), zone)
    }

    fun exportTo(uri: Uri) {
        viewModelScope.launch {
            runCatching { repository.exportTo(uri) }
                .onSuccess { notice = "Backup saved" }
                .onFailure { notice = "Couldn't save the backup." }
        }
    }

    fun stageRestore(uri: Uri) {
        viewModelScope.launch {
            runCatching { repository.readBackup(uri) }
                .onSuccess { restorePrompt = it }
                .onFailure { notice = BackupCodec.readNotice(it) }
        }
    }

    fun dismissRestore() {
        restorePrompt = null
    }

    fun confirmRestore() {
        val document = restorePrompt ?: return
        val count = document.entryCount
        viewModelScope.launch {
            runCatching { repository.restore(document) }
                .onSuccess {
                    restorePrompt = null
                    notice = "Restored $count entries"
                }
                .onFailure {
                    restorePrompt = null
                    notice = BackupCodec.restoreNotice(it)
                }
        }
    }

    fun clearNotice() {
        notice = null
    }

    fun restoreWhenLabel(document: BackupDocument): String {
        return runCatching {
            OffsetDateTime.parse(document.exportedAt).format(
                DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.US),
            )
        }.getOrDefault(document.exportedAt)
    }

    fun completeSetup(heightCm: Double, weightKg: Double?, walkTarget: Int, units: String) {
        viewModelScope.launch {
            repository.completeSetup(heightCm, weightKg, walkTarget, units, clock.value)
            segment = Schedule.segmentFor(clock.value)
            selectedDay = clock.value
        }
    }
}
