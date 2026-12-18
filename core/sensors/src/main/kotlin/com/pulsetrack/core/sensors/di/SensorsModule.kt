package com.pulsetrack.core.sensors.di

import com.pulsetrack.core.sensors.AndroidHealthConnectGateway
import com.pulsetrack.core.sensors.AndroidSensorCapabilitiesProvider
import com.pulsetrack.core.sensors.Clock
import com.pulsetrack.core.sensors.HealthConnectGateway
import com.pulsetrack.core.sensors.SensorCapabilitiesProvider
import com.pulsetrack.core.sensors.SystemClockImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt DI bindings for `:core:sensors`.
 *
 * Concrete `@Singleton` managers ([com.pulsetrack.core.sensors.TrackingSessionManager],
 * [com.pulsetrack.core.sensors.UtilityTimerController], and
 * [com.pulsetrack.core.sensors.HealthConnectRepository]) use constructor injection
 * backed by these interface bindings.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class SensorsModule {

    @Binds
    @Singleton
    abstract fun bindClock(impl: SystemClockImpl): Clock

    @Binds
    @Singleton
    abstract fun bindSensorCapabilitiesProvider(
        impl: AndroidSensorCapabilitiesProvider,
    ): SensorCapabilitiesProvider

    @Binds
    @Singleton
    abstract fun bindHealthConnectGateway(
        impl: AndroidHealthConnectGateway,
    ): HealthConnectGateway
}
