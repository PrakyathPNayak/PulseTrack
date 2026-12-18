package com.pulsetrack.core.sensors

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import androidx.compose.runtime.Immutable
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Immutable
data class SensorCapabilities(
    val hasBarometer: Boolean = false,
    val hasStepCounter: Boolean = false,
    val hasGps: Boolean = false,
)

interface SensorCapabilitiesProvider {
    fun getCapabilities(): SensorCapabilities
}

@Singleton
class AndroidSensorCapabilitiesProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) : SensorCapabilitiesProvider {

    override fun getCapabilities(): SensorCapabilities {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val hasBarometer = sensorManager?.getDefaultSensor(Sensor.TYPE_PRESSURE) != null
        val hasStepCounter = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null
        val hasGps = context.packageManager?.hasSystemFeature(PackageManager.FEATURE_LOCATION_GPS) == true
        return SensorCapabilities(
            hasBarometer = hasBarometer,
            hasStepCounter = hasStepCounter,
            hasGps = hasGps,
        )
    }
}
