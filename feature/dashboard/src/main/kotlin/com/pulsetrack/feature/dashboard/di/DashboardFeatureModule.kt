package com.pulsetrack.feature.dashboard.di

import com.pulsetrack.feature.dashboard.domain.AndroidDataExportSharer
import com.pulsetrack.feature.dashboard.domain.DataExportSharer
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DashboardFeatureModule {

    @Binds
    @Singleton
    abstract fun bindDataExportSharer(
        impl: AndroidDataExportSharer,
    ): DataExportSharer
}
