package com.rafi.movementplan.ui

import android.util.Log
import android.view.TextureView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.rafi.movementplan.motion.ActiveViewport
import com.rafi.movementplan.motion.FilamentMotionPlayer
import com.rafi.movementplan.motion.MotionLibrary
import com.rafi.movementplan.ui.theme.Cream
import com.rafi.movementplan.ui.theme.FigtreeFamily
import com.rafi.movementplan.ui.theme.Ink
import com.rafi.movementplan.ui.theme.RingTrack
import com.rafi.movementplan.ui.theme.Teal
import com.rafi.movementplan.ui.theme.TealTint
import com.rafi.movementplan.ui.theme.Tertiary

class SeatedPlayerHandle(
    val player: FilamentMotionPlayer?,
    val showHint: Boolean,
)

/**
 * One Filament surface for the whole screen. Created only while a Seated Core
 * card is open, and reused when the open card changes.
 */
@Composable
fun rememberSeatedPlayer(
    active: Boolean,
    openId: String?,
    rows: List<ExerciseRow>,
): SeatedPlayerHandle {
    val context = LocalContext.current
    var showHint by remember { mutableStateOf(true) }
    val player = remember(active) {
        if (!active) {
            null
        } else {
            runCatching { FilamentMotionPlayer(context) }
                .onFailure { Log.e(TAG, "3D player unavailable", it) }
                .getOrNull()
        }
    }
    DisposableEffect(player) {
        onDispose { player?.release() }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(player, lifecycle) {
        val current = player ?: return@DisposableEffect onDispose { }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> current.onHostPause()
                Lifecycle.Event.ON_RESUME -> current.onHostResume()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) current.onHostResume()
        onDispose { lifecycle.removeObserver(observer) }
    }
    DisposableEffect(player) {
        player?.onUserOrbit = { showHint = false }
        onDispose { player?.onUserOrbit = null }
    }
    LaunchedEffect(player, openId) {
        val current = player ?: return@LaunchedEffect
        val exerciseId = rows.find { it.id == openId }?.exerciseId ?: return@LaunchedEffect
        runCatching { current.load(exerciseId, MotionLibrary(context).motionFile(exerciseId)) }
            .onFailure { Log.e(TAG, "Could not load $exerciseId", it) }
    }
    return SeatedPlayerHandle(player, showHint)
}

@Composable
fun SeatedExerciseCard(
    row: ExerciseRow,
    open: Boolean,
    player: FilamentMotionPlayer?,
    showHint: Boolean,
    onToggle: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .shadow(2.dp, shape, ambientColor = Color(0x0D1C1917), spotColor = Color(0x0D1C1917))
            .border(if (open) 1.5.dp else 0.dp, if (open) Teal else Color.Transparent, shape)
            .clip(shape)
            .background(Color.White)
            .padding(16.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClick = onToggle)
                .semantics { contentDescription = if (open) "Collapse ${row.title}" else "Expand ${row.title}" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    row.title,
                    color = if (open) Teal else Ink,
                    fontFamily = FigtreeFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                )
                if (row.dose.isNotBlank()) {
                    Text(
                        row.dose,
                        color = Teal,
                        fontFamily = FigtreeFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                    )
                }
            }
            Text(
                "›",
                color = Tertiary,
                fontSize = 22.sp,
                modifier = Modifier.graphicsLayer { rotationZ = if (open) 90f else 0f },
            )
        }
        if (!open) return@Column
        if (row.body.isNotBlank()) {
            Text(
                row.body,
                color = Ink,
                fontFamily = FigtreeFamily,
                fontSize = 14.sp,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        if (player == null) {
            Mannequin(Modifier.fillMaxWidth().height(200.dp).padding(top = 8.dp))
            return@Column
        }
        val playback by player.state.collectAsState()
        Box(
            Modifier
                .padding(top = 10.dp)
                .fillMaxWidth()
                .height(200.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Cream),
        ) {
            AndroidView(
                factory = { viewContext ->
                    TextureView(viewContext).also { player.attach(it) }
                },
                modifier = Modifier.fillMaxSize(),
                onRelease = { player.detach(it) },
            )
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(RingTrack),
            ) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(playback.progress.coerceIn(0f, 1f))
                        .background(Teal),
                )
            }
            val hintAlpha by animateFloatAsState(if (showHint) 1f else 0f, tween(400), label = "orbitHint")
            if (hintAlpha > 0.01f) {
                Text(
                    "Drag to orbit",
                    color = Ink,
                    fontFamily = FigtreeFamily,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .alpha(hintAlpha)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.White.copy(alpha = 0.94f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .clickable(role = Role.Button, onClick = player::resetCamera)
                    .semantics { contentDescription = "Reset view" },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(18.dp)) {
                    drawArc(
                        color = Teal,
                        startAngle = 40f,
                        sweepAngle = 280f,
                        useCenter = false,
                        style = Stroke(2.dp.toPx(), cap = StrokeCap.Round),
                    )
                    val path = Path().apply {
                        moveTo(size.width * 0.72f, size.height * 0.08f)
                        lineTo(size.width * 0.98f, size.height * 0.28f)
                        lineTo(size.width * 0.62f, size.height * 0.32f)
                        close()
                    }
                    drawPath(path, Teal)
                }
            }
        }
        Row(
            Modifier.padding(top = 8.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val playing = playback.isPlaying
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Teal)
                    .clickable(role = Role.Button) { if (playing) player.pause() else player.play() }
                    .semantics {
                        role = Role.Button
                        contentDescription = if (playing) "Pause" else "Play"
                    },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(16.dp)) {
                    if (playing) {
                        drawRoundRect(
                            Color.White,
                            topLeft = androidx.compose.ui.geometry.Offset(0f, 0f),
                            size = androidx.compose.ui.geometry.Size(size.width * 0.32f, size.height),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()),
                        )
                        drawRoundRect(
                            Color.White,
                            topLeft = androidx.compose.ui.geometry.Offset(size.width * 0.68f, 0f),
                            size = androidx.compose.ui.geometry.Size(size.width * 0.32f, size.height),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()),
                        )
                    } else {
                        val path = Path().apply {
                            moveTo(size.width * 0.15f, 0f)
                            lineTo(size.width, size.height / 2f)
                            lineTo(size.width * 0.15f, size.height)
                            close()
                        }
                        drawPath(path, Color.White)
                    }
                }
            }
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(TealTint)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    playback.phaseCue.ifBlank { "Breathe steadily" },
                    color = Teal,
                    fontFamily = FigtreeFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val half = playback.speed < 0.75f
            Box(
                Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Cream)
                    .clickable(role = Role.Button) { player.setSpeed(if (half) 1f else 0.5f) }
                    .semantics { contentDescription = "Playback speed" }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (half) "0.5×" else "1×",
                    color = Ink,
                    fontFamily = FigtreeFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                )
            }
        }
    }
}

/** Seated Core cards use the accordion. Everything else keeps the v2.1 row. */
@Composable
fun ExerciseBlock(
    row: ExerciseRow,
    seated: Boolean,
    open: Boolean,
    player: FilamentMotionPlayer?,
    showHint: Boolean,
    onToggle: () -> Unit,
) {
    if (seated && row.exerciseId != null) {
        SeatedExerciseCard(row, open, if (open) player else null, showHint, onToggle)
    } else {
        ExerciseLine(row, open && !seated, onToggle)
    }
}

fun sessionOpenId(model: TrainModel): String? = ActiveViewport.initialOpen(
    model.seatedCore,
    model.exercises.mapNotNull { row -> row.id.takeIf { row.exerciseId != null } },
)

private const val TAG = "FilamentMotion"
