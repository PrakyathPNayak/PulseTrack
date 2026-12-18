package com.pulsetrack.feature.widgets.di

import android.content.Context
import com.pulsetrack.core.database.dao.HydrationDao
import com.pulsetrack.core.database.dao.TrackingDao
import com.pulsetrack.core.database.dao.UserProfileDao
import com.pulsetrack.core.database.dao.UtilityDao
import com.pulsetrack.core.database.preferences.UserPreferencesDataStore
import com.pulsetrack.feature.widgets.data.WidgetSnapshotLoader
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/**
 * Hilt [EntryPoint] bridging Glance [androidx.glance.appwidget.GlanceAppWidget] and
 * [androidx.glance.appwidget.action.ActionCallback] instances into the singleton DI graph.
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun widgetSnapshotLoader(): WidgetSnapshotLoader
    fun hydrationDao(): HydrationDao
    fun trackingDao(): TrackingDao
    fun userProfileDao(): UserProfileDao
    fun utilityDao(): UtilityDao
    fun userPreferencesDataStore(): UserPreferencesDataStore
}

internal fun Context.resolveWidgetEntryPointOrNull(): WidgetEntryPoint? =
    runCatching {
        EntryPointAccessors.fromApplication(
            applicationContext,
            WidgetEntryPoint::class.java,
        )
    }.getOrNull()
