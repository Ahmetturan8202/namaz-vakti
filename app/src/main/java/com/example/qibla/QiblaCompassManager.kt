package com.example.qibla

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.os.Looper
import android.util.Log
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class QiblaCompassState(
    val rawAzimuth: Float = 0f,
    val smoothedMagneticAzimuth: Float = 0f,
    val trueNorthAzimuth: Float = 0f,
    val magneticDeclination: Float = 0f,
    val qiblaBearing: Float = 0f,
    val relativeAngle: Float = 0f,
    val isAligned: Boolean = false,
    val distanceKm: Double = 0.0,
    val pitch: Float = 0f,
    val roll: Float = 0f,
    val accuracy: Int = SensorManager.SENSOR_STATUS_ACCURACY_HIGH,
    val isLowAccuracy: Boolean = false,
    val userLatitude: Double = 41.0082,
    val userLongitude: Double = 28.9784,
    val locationName: String = "İstanbul",
    val isSensorAvailable: Boolean = true,
    val hasLocationFix: Boolean = false
)

/**
 * High precision sensor fusion compass manager using Sensor.TYPE_ROTATION_VECTOR,
 * Low-Pass Filter, and GPS True North magnetic declination compensation.
 */
class QiblaCompassManager(private val context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val fusedLocationClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context)

    private val lowPassFilter = AngularLowPassFilter(alpha = 0.15f)

    private val _state = MutableStateFlow(QiblaCompassState())
    val state: StateFlow<QiblaCompassState> = _state.asStateFlow()

    private var rotationVectorSensor: Sensor? = null
    private var isListening = false

    private val rotationMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)

    private var cachedLatitude: Double = 41.0082
    private var cachedLongitude: Double = 28.9784
    private var cachedAltitude: Double = 0.0
    private var cachedLocationName: String = "İstanbul"

    private var locationCallback: LocationCallback? = null

    init {
        // Find best sensor: TYPE_ROTATION_VECTOR (fuses accelerometer, gyroscope & magnetometer)
        rotationVectorSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)

        if (rotationVectorSensor == null) {
            Log.w("QiblaCompassManager", "Rotation vector sensor not found on device")
            _state.update { it.copy(isSensorAvailable = false) }
        }

        // Precompute initial bearing & distance with default coordinates
        updateLocationAndGeomagnetic(cachedLatitude, cachedLongitude, cachedAltitude, cachedLocationName)
    }

    /**
     * Updates coordinates from cached or custom sources (e.g. PrayerDayEntity).
     */
    fun setCustomLocation(latitude: Double, longitude: Double, locationName: String) {
        cachedLatitude = latitude
        cachedLongitude = longitude
        cachedLocationName = locationName
        updateLocationAndGeomagnetic(latitude, longitude, cachedAltitude, locationName)
    }

    /**
     * Starts listening to rotation vector sensors and optionally requesting high accuracy GPS updates.
     */
    @SuppressLint("MissingPermission")
    fun startListening(requestLocationUpdates: Boolean = true) {
        if (isListening) return
        isListening = true
        lowPassFilter.reset()

        val sensor = rotationVectorSensor
        if (sensor != null && sensorManager != null) {
            // SENSOR_DELAY_GAME provides smooth, responsive 50Hz telemetry
            sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
        }

        // Fetch immediate last known location
        try {
            fusedLocationClient.lastLocation.addOnSuccessListener { loc: Location? ->
                if (loc != null) {
                    onLocationUpdated(loc)
                }
            }

            if (requestLocationUpdates) {
                // Also register periodic updates while full compass screen is visible
                val locationRequest = LocationRequest.Builder(
                    Priority.PRIORITY_HIGH_ACCURACY,
                    10000L
                ).setMinUpdateDistanceMeters(10f)
                    .build()

                locationCallback = object : LocationCallback() {
                    override fun onLocationResult(result: LocationResult) {
                        result.lastLocation?.let { onLocationUpdated(it) }
                    }
                }

                locationCallback?.let { cb ->
                    fusedLocationClient.requestLocationUpdates(locationRequest, cb, Looper.getMainLooper())
                }
            }
        } catch (e: SecurityException) {
            Log.d("QiblaCompassManager", "Location permission not granted, using fallback coordinates", e)
        }
    }

    /**
     * Stops listening to conserve battery.
     */
    fun stopListening() {
        if (!isListening) return
        isListening = false
        sensorManager?.unregisterListener(this)

        locationCallback?.let { cb ->
            fusedLocationClient.removeLocationUpdates(cb)
            locationCallback = null
        }
    }

    private fun onLocationUpdated(loc: Location) {
        cachedLatitude = loc.latitude
        cachedLongitude = loc.longitude
        cachedAltitude = loc.altitude
        updateLocationAndGeomagnetic(loc.latitude, loc.longitude, loc.altitude, cachedLocationName)
        _state.update { it.copy(hasLocationFix = true) }
    }

    private fun updateLocationAndGeomagnetic(lat: Double, lon: Double, alt: Double, locName: String) {
        val declination = QiblaMath.calculateMagneticDeclination(lat, lon, alt)
        val qiblaBearing = QiblaMath.calculateQiblaBearing(lat, lon)
        val distanceKm = QiblaMath.calculateDistanceToKaabaKm(lat, lon)

        _state.update { current ->
            val trueNorth = QiblaMath.calculateTrueNorthAzimuth(current.smoothedMagneticAzimuth, declination)
            val relAngle = QiblaMath.calculateRelativeQiblaAngle(trueNorth, qiblaBearing)
            val aligned = QiblaMath.isAlignedWithQibla(relAngle)

            current.copy(
                userLatitude = lat,
                userLongitude = lon,
                locationName = locName,
                magneticDeclination = declination,
                qiblaBearing = qiblaBearing,
                distanceKm = distanceKm,
                trueNorthAzimuth = trueNorth,
                relativeAngle = relAngle,
                isAligned = aligned
            )
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return

        if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR ||
            event.sensor.type == Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR
        ) {
            try {
                // Convert rotation vector quaternion into rotation matrix
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)

                // Get orientation Euler angles (azimuth, pitch, roll)
                SensorManager.getOrientation(rotationMatrix, orientationAngles)

                val rawAzimuthRad = orientationAngles[0]
                var rawAzimuthDeg = Math.toDegrees(rawAzimuthRad.toDouble()).toFloat()
                if (rawAzimuthDeg < 0f) rawAzimuthDeg += 360f

                val pitchDeg = Math.toDegrees(orientationAngles[1].toDouble()).toFloat()
                val rollDeg = Math.toDegrees(orientationAngles[2].toDouble()).toFloat()

                // Apply Angular Low-Pass Filter
                val smoothedAzimuth = lowPassFilter.filter(rawAzimuthDeg)

                _state.update { current ->
                    val trueNorth = QiblaMath.calculateTrueNorthAzimuth(
                        smoothedAzimuth,
                        current.magneticDeclination
                    )
                    val relAngle = QiblaMath.calculateRelativeQiblaAngle(trueNorth, current.qiblaBearing)
                    val aligned = QiblaMath.isAlignedWithQibla(relAngle)

                    current.copy(
                        rawAzimuth = rawAzimuthDeg,
                        smoothedMagneticAzimuth = smoothedAzimuth,
                        trueNorthAzimuth = trueNorth,
                        relativeAngle = relAngle,
                        isAligned = aligned,
                        pitch = pitchDeg,
                        roll = rollDeg
                    )
                }
            } catch (e: Exception) {
                Log.e("QiblaCompassManager", "Error processing rotation vector", e)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        val isLow = (accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE ||
                accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW)

        _state.update {
            it.copy(
                accuracy = accuracy,
                isLowAccuracy = isLow
            )
        }
    }

    /**
     * User can dismiss or acknowledge calibration warning.
     */
    fun dismissCalibrationWarning() {
        _state.update { it.copy(isLowAccuracy = false) }
    }
}
