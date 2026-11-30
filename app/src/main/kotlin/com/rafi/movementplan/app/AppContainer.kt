package com.rafi.movementplan.app

import android.content.Context
import com.rafi.movementplan.data.db.AppDatabase
import com.rafi.movementplan.data.repo.MovementRepository
import com.rafi.movementplan.widget.GlanceWidgetRefresh
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class AppContainer(context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val database = AppDatabase.build(context)
    val repository = MovementRepository(
        context = context,
        db = database,
        widgetRefresh = GlanceWidgetRefresh(context),
    )
}
