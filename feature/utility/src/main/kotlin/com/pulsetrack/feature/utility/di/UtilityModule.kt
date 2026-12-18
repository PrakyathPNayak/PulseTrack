package com.pulsetrack.feature.utility.di

import com.pulsetrack.feature.utility.data.AndroidTimerServiceGateway
import com.pulsetrack.feature.utility.data.TimerServiceGateway
import com.pulsetrack.feature.utility.worker.DailyCounterResetScheduler
import com.pulsetrack.feature.utility.worker.WorkManagerDailyCounterResetScheduler
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class UtilityModule {

    @Binds
    @Singleton
    abstract fun bindTimerServiceGateway(
        impl: AndroidTimerServiceGateway,
    ): TimerServiceGateway

    @Binds
    @Singleton
    abstract fun bindDailyCounterResetScheduler(
        impl: WorkManagerDailyCounterResetScheduler,
    ): DailyCounterResetScheduler
}
