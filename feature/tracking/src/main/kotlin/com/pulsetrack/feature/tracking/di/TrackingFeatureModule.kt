package com.pulsetrack.feature.tracking.di

import com.pulsetrack.feature.tracking.service.AndroidTrackingServiceController
import com.pulsetrack.feature.tracking.service.TrackingServiceController
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class TrackingFeatureModule {

    @Binds
    @Singleton
    abstract fun bindTrackingServiceController(
        impl: AndroidTrackingServiceController,
    ): TrackingServiceController
}
