package com.pulsetrack.feature.widgets.action

import android.content.Context
import android.os.SystemClock
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.updateAll
import com.pulsetrack.feature.widgets.ActiveUtilityWidget
import com.pulsetrack.feature.widgets.di.resolveWidgetEntryPointOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Glance [ActionCallback] that toggles Play/Pause on the pinned or active timer/stopwatch,
 * persists monotonic `SystemClock.elapsedRealtime()` state in Room, and refreshes
 * all [ActiveUtilityWidget] instances immediately.
 */
class ToggleUtilityActionCallback : ActionCallback {

    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val itemId = parameters[KEY_ITEM_ID] ?: 0L
        val entryPoint = context.resolveWidgetEntryPointOrNull() ?: return
        val nowElapsedRealtimeMs = SystemClock.elapsedRealtime()

        withContext(Dispatchers.IO) {
            entryPoint.widgetSnapshotLoader().toggleUtilityPlayPause(
                itemId = itemId,
                nowElapsedRealtimeMs = nowElapsedRealtimeMs,
            )
        }

        val widget = ActiveUtilityWidget()
        widget.update(context, glanceId)
        widget.updateAll(context)
    }

    companion object {
        val KEY_ITEM_ID = ActionParameters.Key<Long>("utility_item_id")
    }
}
