package com.rafi.movementplan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.activity.compose.BackHandler
import com.rafi.movementplan.ui.theme.Cream
import java.time.ZoneId

@Composable
fun MovementApp(vm: MovementViewModel) {
    val store by vm.store.collectAsState()
    val today by vm.today.collectAsState()
    val zone = ZoneId.systemDefault()
    if (!store.ready) {
        Box(Modifier.fillMaxSize().background(Cream))
        return
    }
    if (vm.showWidgetPreview) {
        WidgetPreview(store, today)
        return
    }
    if (!store.settings.setupComplete) {
        SetupScreen { height, weight, target, units ->
            vm.completeSetup(height, weight, target, units)
        }
        return
    }
    BackHandler(enabled = vm.sheet != null || vm.showSettings || vm.showSession) {
        when {
            vm.sheet != null -> vm.dismissSheet()
            vm.showSession -> vm.closeSession()
            vm.showSettings -> vm.closeSettings()
        }
    }
    Box(Modifier.fillMaxSize().background(Cream).windowInsetsPadding(WindowInsets.statusBars)) {
        when {
            vm.showSettings -> SettingsScreen(
                settings = store.settings,
                error = vm.formError,
                onBack = vm::closeSettings,
                onUnits = vm::setUnits,
                onHeight = vm::setHeight,
                onGoal = vm::setGoal,
                onTarget = vm::setWalkTarget,
                onAuto = vm::setAutoStepUp,
            )
            vm.showSession -> SessionScreen(
                model = Present.train(store, today, vm.segment),
                onBack = vm::closeSession,
                onFinish = vm::markTrainDone,
            )
            else -> Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f)) {
                    when (vm.tab) {
                        Tab.Today -> TodayScreen(
                            model = Present.today(store, today, zone),
                            onGear = vm::openSettings,
                            onRing = { key ->
                                when (key) {
                                    RingKey.Log -> vm.openSheet(Sheet.Weight)
                                    RingKey.Fast -> vm.toggleFast()
                                    RingKey.Train -> vm.openSession()
                                    RingKey.Walk -> vm.openSheet(Sheet.Walk)
                                }
                            },
                            onPlay = vm::openSession,
                        )
                        Tab.Train -> TrainScreen(
                            model = Present.train(store, today, vm.segment),
                            segment = vm.segment,
                            expandedId = vm.expandedId,
                            onSegment = { vm.segment = it },
                            onExpand = { id -> vm.expandedId = if (vm.expandedId == id) null else id },
                            onGear = vm::openSettings,
                            onStart = vm::openSession,
                        )
                        Tab.Track -> TrackScreen(
                            model = Present.track(store, today, zone, vm.chartRange),
                            range = vm.chartRange,
                            onRange = { vm.chartRange = it },
                            onGear = vm::openSettings,
                            onLog = { vm.openSheet(Sheet.Weight) },
                        )
                        Tab.Plan -> PlanScreen(
                            model = Present.plan(store, today, vm.selectedDay),
                            onSelect = { vm.selectedDay = it },
                            onGear = vm::openSettings,
                        )
                    }
                }
                BottomBar(vm.tab, vm::selectTab)
                Spacer(Modifier.windowInsetsPadding(WindowInsets.navigationBars))
            }
        }
        val sheet = vm.sheet
        if (sheet != null) {
            EntrySheet(
                sheet = sheet,
                units = store.settings.units,
                defaultWalk = store.settings.walkSessionDefaultMin,
                error = vm.formError,
                today = today,
                onDismiss = vm::dismissSheet,
                onLog = vm::logWeight,
                onWalk = vm::addWalk,
            )
        }
    }
}
