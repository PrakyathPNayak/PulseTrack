package com.pulsetrack.feature.widgets.action

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.updateAll
import com.pulsetrack.feature.widgets.QuickWaterWidget
import com.pulsetrack.feature.widgets.di.resolveWidgetEntryPointOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Glance [ActionCallback] that logs a one-tap quick water entry (`+250 mL` or `+500 mL`)
 * directly into Room via Hilt [com.pulsetrack.feature.widgets.di.WidgetEntryPoint] and
 * refreshes all [QuickWaterWidget] instances immediately.
 */
class LogWaterActionCallback : ActionCallback {

    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val amountMl = (parameters[KEY_AMOUNT_ML] ?: DEFAULT_AMOUNT_ML).coerceAtLeast(1)
        val entryPoint = context.resolveWidgetEntryPointOrNull() ?: return

        withContext(Dispatchers.IO) {
            entryPoint.widgetSnapshotLoader().logQuickWater(amountMl = amountMl)
        }

        val widget = QuickWaterWidget()
        widget.update(context, glanceId)
        widget.updateAll(context)
    }

    companion object {
        val KEY_AMOUNT_ML = ActionParameters.Key<Int>("water_amount_ml")
        const val AMOUNT_250_ML = 250
        const val AMOUNT_500_ML = 500
        private const val DEFAULT_AMOUNT_ML = AMOUNT_250_ML
    }
}
