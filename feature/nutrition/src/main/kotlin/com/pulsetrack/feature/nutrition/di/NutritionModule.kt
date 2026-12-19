package com.pulsetrack.feature.nutrition.di

import com.pulsetrack.feature.nutrition.BuildConfig
import com.pulsetrack.feature.nutrition.data.DefaultNutritionRepository
import com.pulsetrack.feature.nutrition.data.FatSecretApiClient
import com.pulsetrack.feature.nutrition.data.FatSecretBuildConfigCredentials
import com.pulsetrack.feature.nutrition.data.FatSecretHttpTransport
import com.pulsetrack.feature.nutrition.data.HttpUrlConnectionTransport
import com.pulsetrack.feature.nutrition.data.NutritionRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class NutritionBindModule {

    @Binds
    @Singleton
    abstract fun bindFatSecretHttpTransport(
        impl: HttpUrlConnectionTransport,
    ): FatSecretHttpTransport

    @Binds
    @Singleton
    abstract fun bindNutritionRepository(
        impl: DefaultNutritionRepository,
    ): NutritionRepository
}

@Module
@InstallIn(SingletonComponent::class)
object NutritionProvideModule {

    @Provides
    @Singleton
    fun provideFatSecretApiClient(
        transport: FatSecretHttpTransport,
    ): FatSecretApiClient = FatSecretApiClient(transport = transport)

    @Provides
    @Singleton
    fun provideFatSecretBuildConfigCredentials(): FatSecretBuildConfigCredentials =
        FatSecretBuildConfigCredentials(
            clientId = BuildConfig.FATSECRET_CLIENT_ID,
            clientSecret = BuildConfig.FATSECRET_CLIENT_SECRET,
        )
}
