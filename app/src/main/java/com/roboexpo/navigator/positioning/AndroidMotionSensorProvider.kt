package com.roboexpo.navigator.positioning

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.roboexpo.navigator.domain.positioning.MotionSensorEvent
import com.roboexpo.navigator.domain.positioning.MotionSensorProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject

/** Bridges Android step, accelerometer, and rotation sensors into cancellable flow events. */
class AndroidMotionSensorProvider @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : MotionSensorProvider {
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observe(): Flow<MotionSensorEvent> = callbackFlow {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        if (sensorManager == null) {
            trySend(
                MotionSensorEvent.Availability(
                    stepSensorAvailable = false,
                    accelerometerFallbackAvailable = false,
                    headingSensorAvailable = false,
                ),
            )
            close()
            return@callbackFlow
        }

        val stepSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
        val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val rotationVector = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val rotationMatrix = FloatArray(ROTATION_MATRIX_SIZE)
        val orientation = FloatArray(ORIENTATION_SIZE)
        var useAccelerometer = false
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_STEP_DETECTOR -> trySend(MotionSensorEvent.StepDetected)
                    Sensor.TYPE_ACCELEROMETER -> if (useAccelerometer) {
                        trySend(
                            MotionSensorEvent.AccelerationSample(
                                xMetresPerSecondSquared = event.values[0],
                                yMetresPerSecondSquared = event.values[1],
                                zMetresPerSecondSquared = event.values[2],
                                timestampNanos = event.timestamp,
                            ),
                        )
                    }
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                        val azimuth = SensorManager.getOrientation(rotationMatrix, orientation)[AZIMUTH_INDEX]
                        val heading = ((Math.toDegrees(azimuth.toDouble()) % FULL_CIRCLE_DEGREES) +
                            FULL_CIRCLE_DEGREES) % FULL_CIRCLE_DEGREES
                        trySend(MotionSensorEvent.HeadingChanged(heading))
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        val stepRegistered = stepSensor?.let {
            sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME)
        } ?: false
        val accelerometerRegistered = if (!stepRegistered) {
            accelerometer?.let {
                sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME)
            } ?: false
        } else {
            false
        }
        useAccelerometer = accelerometerRegistered
        val headingRegistered = rotationVector?.let {
            sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME)
        } ?: false
        trySend(
            MotionSensorEvent.Availability(
                stepSensorAvailable = stepRegistered,
                accelerometerFallbackAvailable = accelerometerRegistered,
                headingSensorAvailable = headingRegistered,
            ),
        )
        if (!stepRegistered && !accelerometerRegistered && !headingRegistered) {
            close()
            return@callbackFlow
        }

        awaitClose { sensorManager.unregisterListener(listener) }
    }

    private companion object {
        const val ROTATION_MATRIX_SIZE = 9
        const val ORIENTATION_SIZE = 3
        const val AZIMUTH_INDEX = 0
        const val FULL_CIRCLE_DEGREES = 360.0
    }
}
