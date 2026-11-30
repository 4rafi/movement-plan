package com.rafi.movementplan

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rafi.movementplan.ui.MovementApp
import com.rafi.movementplan.ui.MovementViewModel
import com.rafi.movementplan.ui.theme.DaylightTheme
import com.rafi.movementplan.widget.MidnightAlarm

class MainActivity : ComponentActivity() {
    private var viewModel: MovementViewModel? = null
    private val handler = Handler(Looper.getMainLooper())
    private val midnightTick = Runnable {
        viewModel?.onClockChanged()
        scheduleMidnightTick()
    }
    private val timeChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            MidnightAlarm.schedule(this@MainActivity)
            scheduleMidnightTick()
            viewModel?.onClockChanged()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val scrim = 0xFFF4F1EB.toInt()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(scrim, scrim),
            navigationBarStyle = SystemBarStyle.light(scrim, scrim),
        )
        val repository = (application as MovementPlanApp).container.repository
        setContent {
            DaylightTheme {
                val vm: MovementViewModel = viewModel(factory = factory(repository))
                viewModel = vm
                MovementApp(vm)
            }
        }
        openSection(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openSection(intent)
    }

    override fun onStart() {
        super.onStart()
        ContextCompat.registerReceiver(
            this,
            timeChangeReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
                addAction(Intent.ACTION_DATE_CHANGED)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        scheduleMidnightTick()
        viewModel?.onClockChanged()
    }

    override fun onStop() {
        handler.removeCallbacks(midnightTick)
        unregisterReceiver(timeChangeReceiver)
        super.onStop()
    }

    private fun scheduleMidnightTick() {
        handler.removeCallbacks(midnightTick)
        val delay = MidnightAlarm.nextTriggerMillis() - System.currentTimeMillis()
        handler.postDelayed(midnightTick, delay.coerceAtLeast(1_000L))
    }

    private fun openSection(intent: Intent?) {
        val section = intent?.getStringExtra(EXTRA_SECTION) ?: return
        intent.removeExtra(EXTRA_SECTION)
        if (section == SECTION_LOG || section == SECTION_FAST || section == SECTION_TRAIN || section == SECTION_WALK) {
            handler.post { viewModel?.openSection(section) }
        }
    }

    companion object {
        const val EXTRA_SECTION = "com.rafi.movementplan.extra.SECTION"
        const val SECTION_LOG = "log"
        const val SECTION_FAST = "fast"
        const val SECTION_TRAIN = "train"
        const val SECTION_WALK = "walk"

        private fun factory(repository: com.rafi.movementplan.data.repo.MovementRepository) =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    MovementViewModel(repository) as T
            }
    }
}
