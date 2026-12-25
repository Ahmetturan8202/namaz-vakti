package com.example.qibla

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.location.Location
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Display
import android.view.Surface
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
import java.time.LocalDate
import kotlin.math.abs

enum class CompassSensorMode {
    ROTATION_VECTOR,
    GEOMAGNETIC_ROTATION_VECTOR,
    ACCEL_MAG,
    UNAVAILABLE
}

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
    val isUprightMode: Boolean = false,
    val accuracy: Int = SensorManager.SENSOR_STATUS_ACCURACY_HIGH,
    val isLowAccuracy: Boolean = false,
    val showCalibrationWarning: Boolean = false,
    val userLatitude: Double = 41.0082,
    val userLongitude: Double = 28.9784,
    val locationName: String = "İstanbul",
    val locationDisplayText: String = "Konum: İstanbul (ilçe merkezi)",
    val isGpsLocation: Boolean = false,
    val isSensorAvailable: Boolean = true,
    val sensorMode: CompassSensorMode = CompassSensorMode.ROTATION_VECTOR,
    val hasLocationFix: Boolean = false,
    val qiblaTime: QiblaSolarTime? = null
)

/**
 * High precision sensor fusion compass manager with:
 * - Screen rotation coordinate remapping (ROTATION_0/90/180/270)
 * - Upright/tilted mode (rear camera axis with 40°–60° pitch hysteresis)
 * - Fallback sensor chain: TYPE_ROTATION_VECTOR -> TYPE_GEOMAGNETIC_ROTATION_VECTOR -> ACCEL + MAG
 * - Non-permanent calibration warning & low-accuracy alignment guard
 * - GPS + district fallback coordinates with magnetic declination & daily Qibla solar time
 */
class QiblaCompassManager(private val context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val displayManager = context.getSystemService(DisplayManager::class.java)
    private val fusedLocationClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context)

    private val lowPassFilter = AngularLowPassFilter(alpha = 0.15f)

    private val _state = MutableStateFlow(QiblaCompassState())
    val state: StateFlow<QiblaCompassState> = _state.asStateFlow()

    private var primaryRotationSensor: Sensor? = null
    private var accelerometerSensor: Sensor? = null
    private var magneticSensor: Sensor? = null
    private var sensorMode: CompassSensorMode = CompassSensorMode.UNAVAILABLE

    private var isListening = false
    private var explicitDisplayRotation: Int? = null
    private var lastProcessedRotation: Int = Int.MIN_VALUE
    private var lastProcessedUpright: Boolean? = null
    private var isUprightMode: Boolean = false

    private var primaryAccuracy: Int? = null
    private var magneticAccuracy: Int? = null
    private var calibrationDismissedForCurrentLowDrop: Boolean = false

    private val rotationMatrix = FloatArray(9)
    private val flatRemappedMatrix = FloatArray(9)
    private val uprightRemappedMatrix = FloatArray(9)
    private val flatOrientationAngles = FloatArray(3)
    private val finalOrientationAngles = FloatArray(3)

    // Accel + Mag fallback low-pass buffers
    private val smoothedAccel = FloatArray(3)
    private val smoothedMag = FloatArray(3)
    private var hasAccelSample = false
    private var hasMagSample = false

    private var cachedLatitude: Double = 41.0082
    private var cachedLongitude: Double = 28.9784
    private var cachedAltitude: Double = 0.0
    private var baseLocationName: String = "İstanbul"
    private var hasGpsLocationFix: Boolean = false

    private var locationCallback: LocationCallback? = null
    private var displayListener: DisplayManager.DisplayListener? = null

    init {
        val rotVec = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val geomagRotVec = sensorManager?.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)
        val accel = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val mag = sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

        magneticSensor = mag
        accelerometerSensor = accel

        when {
            rotVec != null -> {
                primaryRotationSensor = rotVec
                sensorMode = CompassSensorMode.ROTATION_VECTOR
            }
            geomagRotVec != null -> {
                primaryRotationSensor = geomagRotVec
                sensorMode = CompassSensorMode.GEOMAGNETIC_ROTATION_VECTOR
            }
            accel != null && mag != null -> {
                sensorMode = CompassSensorMode.ACCEL_MAG
            }
            else -> {
                sensorMode = CompassSensorMode.UNAVAILABLE
                Log.w(TAG, "No suitable orientation or magnetometer/accelerometer sensors found")
            }
        }

        _state.update {
            it.copy(
                isSensorAvailable = sensorMode != CompassSensorMode.UNAVAILABLE,
                sensorMode = sensorMode
            )
        }

        updateLocationAndGeomagnetic(
            lat = cachedLatitude,
            lon = cachedLongitude,
            alt = cachedAltitude,
            baseLocName = baseLocationName,
            isGps = false
        )
    }

    /**
     * Updates active screen rotation (e.g. from LocalView.current.display?.rotation in Compose)
     * and resets the low-pass filter on rotation changes.
     */
    fun updateDisplayRotation(rotation: Int) {
        val previous = explicitDisplayRotation
        explicitDisplayRotation = rotation
        if (previous != null && previous != rotation) {
            lowPassFilter.reset()
        }
    }

    fun resolveDisplayRotation(): Int {
        return explicitDisplayRotation
            ?: displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation
            ?: Surface.ROTATION_0
    }

    /**
     * Updates district/city fallback coordinates from cached or Room sources.
     * If a live GPS fix is already active, keeps GPS coordinates and declination intact
     * while refreshing the readable city/district name.
     */
    fun setCustomLocation(latitude: Double, longitude: Double, locationName: String) {
        baseLocationName = locationName.trim().ifBlank { "İstanbul" }
        if (hasGpsLocationFix) {
            updateLocationAndGeomagnetic(
                lat = cachedLatitude,
                lon = cachedLongitude,
                alt = cachedAltitude,
                baseLocName = baseLocationName,
                isGps = true
            )
        } else {
            cachedLatitude = latitude
            cachedLongitude = longitude
            updateLocationAndGeomagnetic(
                lat = latitude,
                lon = longitude,
                alt = cachedAltitude,
                baseLocName = baseLocationName,
                isGps = false
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun startListening(requestLocationUpdates: Boolean = true, displayRotation: Int? = null) {
        if (displayRotation != null) {
            updateDisplayRotation(displayRotation)
        }
        if (isListening) return
        isListening = true
        resetFilterAndModeState()

        val sm = sensorManager
        if (sm != null) {
            when (sensorMode) {
                CompassSensorMode.ROTATION_VECTOR,
                CompassSensorMode.GEOMAGNETIC_ROTATION_VECTOR -> {
                    primaryRotationSensor?.let { sensor ->
                        sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
                    }
                    // Also observe magnetometer accuracy changes when available
                    magneticSensor?.let { mag ->
                        sm.registerListener(this, mag, SensorManager.SENSOR_DELAY_UI)
                    }
                }
                CompassSensorMode.ACCEL_MAG -> {
                    accelerometerSensor?.let { accel ->
                        sm.registerListener(this, accel, SensorManager.SENSOR_DELAY_GAME)
                    }
                    magneticSensor?.let { mag ->
                        sm.registerListener(this, mag, SensorManager.SENSOR_DELAY_GAME)
                    }
                }
                CompassSensorMode.UNAVAILABLE -> Unit
            }
        }

        registerDisplayRotationObserver()

        try {
            fusedLocationClient.lastLocation.addOnSuccessListener { loc: Location? ->
                if (loc != null) {
                    onLocationUpdated(loc)
                }
            }

            if (requestLocationUpdates) {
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
                    fusedLocationClient.requestLocationUpdates(
                        locationRequest,
                        cb,
                        Looper.getMainLooper()
                    )
                }
            }
        } catch (e: SecurityException) {
            Log.d(TAG, "Location permission not granted, using district coordinates", e)
        }
    }

    fun stopListening() {
        if (!isListening) return
        isListening = false
        sensorManager?.unregisterListener(this)
        unregisterDisplayRotationObserver()
        resetFilterAndModeState()

        locationCallback?.let { cb ->
            fusedLocationClient.removeLocationUpdates(cb)
            locationCallback = null
        }
    }

    private fun resetFilterAndModeState() {
        lowPassFilter.reset()
        hasAccelSample = false
        hasMagSample = false
        smoothedAccel.fill(0f)
        smoothedMag.fill(0f)
        lastProcessedRotation = Int.MIN_VALUE
        lastProcessedUpright = null
    }

    private fun registerDisplayRotationObserver() {
        if (displayListener != null) return
        val dm = displayManager ?: return
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                if (displayId == Display.DEFAULT_DISPLAY) {
                    val rot = dm.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: return
                    updateDisplayRotation(rot)
                }
            }
        }
        displayListener = listener
        dm.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
    }

    private fun unregisterDisplayRotationObserver() {
        val listener = displayListener ?: return
        displayManager?.unregisterDisplayListener(listener)
        displayListener = null
    }

    internal fun onLocationUpdated(loc: Location) {
        hasGpsLocationFix = true
        cachedLatitude = loc.latitude
        cachedLongitude = loc.longitude
        cachedAltitude = loc.altitude
        updateLocationAndGeomagnetic(
            lat = loc.latitude,
            lon = loc.longitude,
            alt = loc.altitude,
            baseLocName = baseLocationName,
            isGps = true
        )
    }

    private fun updateLocationAndGeomagnetic(
        lat: Double,
        lon: Double,
        alt: Double,
        baseLocName: String,
        isGps: Boolean
    ) {
        val declination = QiblaMath.calculateMagneticDeclination(lat, lon, alt)
        val qiblaBearing = QiblaMath.calculateQiblaBearing(lat, lon)
        val distanceKm = QiblaMath.calculateDistanceToKaabaKm(lat, lon)
        val qiblaTime = runCatching {
            QiblaMath.calculateQiblaTime(lat, lon, LocalDate.now())
        }.getOrNull()
        val displayLoc = formatLocationDisplay(baseLocName, isGps)

        _state.update { current ->
            val trueNorth = QiblaMath.calculateTrueNorthAzimuth(current.smoothedMagneticAzimuth, declination)
            val relAngle = QiblaMath.calculateRelativeQiblaAngle(trueNorth, qiblaBearing)
            val aligned = !current.isLowAccuracy && QiblaMath.isAlignedWithQibla(relAngle)

            current.copy(
                userLatitude = lat,
                userLongitude = lon,
                locationName = baseLocName,
                locationDisplayText = displayLoc,
                isGpsLocation = isGps,
                hasLocationFix = isGps,
                magneticDeclination = declination,
                qiblaBearing = qiblaBearing,
                distanceKm = distanceKm,
                trueNorthAzimuth = trueNorth,
                relativeAngle = relAngle,
                isAligned = aligned,
                qiblaTime = qiblaTime
            )
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return

        when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR,
            Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR -> {
                if (sensorMode != CompassSensorMode.ROTATION_VECTOR &&
                    sensorMode != CompassSensorMode.GEOMAGNETIC_ROTATION_VECTOR
                ) {
                    return
                }
                try {
                    SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                    processRotationMatrix(rotationMatrix, resolveDisplayRotation())
                } catch (e: Exception) {
                    Log.e(TAG, "Error processing rotation vector", e)
                }
            }

            Sensor.TYPE_ACCELEROMETER -> {
                if (sensorMode != CompassSensorMode.ACCEL_MAG) return
                applyVectorLowPass(event.values, smoothedAccel, hasAccelSample)
                hasAccelSample = true
                computeRotationFromAccelMagIfReady()
            }

            Sensor.TYPE_MAGNETIC_FIELD -> {
                if (sensorMode != CompassSensorMode.ACCEL_MAG) return
                applyVectorLowPass(event.values, smoothedMag, hasMagSample)
                hasMagSample = true
                computeRotationFromAccelMagIfReady()
            }
        }
    }

    private fun computeRotationFromAccelMagIfReady() {
        if (!hasAccelSample || !hasMagSample) return
        val ok = SensorManager.getRotationMatrix(rotationMatrix, null, smoothedAccel, smoothedMag)
        if (ok) {
            processRotationMatrix(rotationMatrix, resolveDisplayRotation())
        }
    }

    internal fun processRotationMatrix(matrix: FloatArray, displayRotation: Int) {
        val flatAxes = resolveFlatRemapAxes(displayRotation)
        SensorManager.remapCoordinateSystem(
            matrix,
            flatAxes.first,
            flatAxes.second,
            flatRemappedMatrix
        )
        SensorManager.getOrientation(flatRemappedMatrix, flatOrientationAngles)

        val pitchDeg = Math.toDegrees(flatOrientationAngles[1].toDouble()).toFloat()
        val rollDeg = Math.toDegrees(flatOrientationAngles[2].toDouble()).toFloat()
        val nextUpright = nextUprightMode(isUprightMode, abs(pitchDeg))

        if (lastProcessedRotation != displayRotation || lastProcessedUpright != nextUpright) {
            lowPassFilter.reset()
        }
        isUprightMode = nextUpright
        lastProcessedRotation = displayRotation
        lastProcessedUpright = nextUpright

        if (nextUpright) {
            val uprightAxes = resolveUprightRemapAxes(displayRotation)
            SensorManager.remapCoordinateSystem(
                matrix,
                uprightAxes.first,
                uprightAxes.second,
                uprightRemappedMatrix
            )
            SensorManager.getOrientation(uprightRemappedMatrix, finalOrientationAngles)
        } else {
            System.arraycopy(flatOrientationAngles, 0, finalOrientationAngles, 0, 3)
        }

        val rawAzimuthDeg = QiblaMath.normalize360(
            Math.toDegrees(finalOrientationAngles[0].toDouble()).toFloat()
        )
        val smoothedAzimuth = lowPassFilter.filter(rawAzimuthDeg)

        _state.update { current ->
            val trueNorth = QiblaMath.calculateTrueNorthAzimuth(
                smoothedAzimuth,
                current.magneticDeclination
            )
            val relAngle = QiblaMath.calculateRelativeQiblaAngle(trueNorth, current.qiblaBearing)
            val aligned = !current.isLowAccuracy && QiblaMath.isAlignedWithQibla(relAngle)

            current.copy(
                rawAzimuth = rawAzimuthDeg,
                smoothedMagneticAzimuth = smoothedAzimuth,
                trueNorthAzimuth = trueNorth,
                relativeAngle = relAngle,
                isAligned = aligned,
                pitch = pitchDeg,
                roll = rollDeg,
                isUprightMode = nextUpright
            )
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        when {
            sensor == null -> {
                primaryAccuracy = accuracy
                magneticAccuracy = accuracy
            }
            sensor.type == Sensor.TYPE_MAGNETIC_FIELD -> {
                magneticAccuracy = accuracy
            }
            sensor == primaryRotationSensor || sensor == accelerometerSensor -> {
                primaryAccuracy = accuracy
            }
            else -> return
        }

        val effectiveAccuracy = listOfNotNull(magneticAccuracy, primaryAccuracy).minOrNull() ?: accuracy
        val isLow = (effectiveAccuracy == SensorManager.SENSOR_STATUS_UNRELIABLE ||
            effectiveAccuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW)

        if (isLow) {
            val shouldShowDialog = !calibrationDismissedForCurrentLowDrop
            _state.update { current ->
                current.copy(
                    accuracy = effectiveAccuracy,
                    isLowAccuracy = true,
                    showCalibrationWarning = shouldShowDialog,
                    isAligned = false
                )
            }
        } else {
            calibrationDismissedForCurrentLowDrop = false
            _state.update { current ->
                current.copy(
                    accuracy = effectiveAccuracy,
                    isLowAccuracy = false,
                    showCalibrationWarning = false,
                    isAligned = QiblaMath.isAlignedWithQibla(current.relativeAngle)
                )
            }
        }
    }

    /**
     * Hides the calibration prompt for the current low-accuracy spell without clearing
     * the accuracy status or alignment guard. If accuracy recovers and drops to low again,
     * the prompt will reappear automatically.
     */
    fun dismissCalibrationWarning() {
        calibrationDismissedForCurrentLowDrop = true
        _state.update { it.copy(showCalibrationWarning = false) }
    }

    companion object {
        private const val TAG = "QiblaCompassManager"
        private const val SENSOR_LOW_PASS_ALPHA = 0.2f
        const val UPRIGHT_ENTER_PITCH_DEG = 60f
        const val UPRIGHT_EXIT_PITCH_DEG = 40f

        fun resolveFlatRemapAxes(displayRotation: Int): Pair<Int, Int> = when (displayRotation) {
            Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
            Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
            Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
            else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
        }

        /**
         * Remaps the rotation matrix for upright viewing so the rear camera (-Z_dev)
         * becomes +Y (azimuth heading) and the screen top becomes +Z (sky/up),
         * across all 4 screen rotations.
         */
        fun resolveUprightRemapAxes(displayRotation: Int): Pair<Int, Int> = when (displayRotation) {
            Surface.ROTATION_90 -> SensorManager.AXIS_Z to SensorManager.AXIS_MINUS_X
            Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Z
            Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Z to SensorManager.AXIS_X
            else -> SensorManager.AXIS_X to SensorManager.AXIS_Z
        }

        /**
         * Hysteresis between flat and upright orientation modes (40°–60° deadband).
         */
        fun nextUprightMode(currentlyUpright: Boolean, absPitchDeg: Float): Boolean {
            return if (currentlyUpright) {
                absPitchDeg > UPRIGHT_EXIT_PITCH_DEG
            } else {
                absPitchDeg >= UPRIGHT_ENTER_PITCH_DEG
            }
        }

        fun formatLocationDisplay(baseName: String, isGps: Boolean): String {
            val clean = baseName.trim()
            return when {
                clean.isBlank() && isGps -> "Konum: GPS"
                clean.isBlank() -> "Konum: İstanbul (ilçe merkezi)"
                isGps -> "Konum: $clean (GPS)"
                else -> "Konum: $clean (ilçe merkezi)"
            }
        }

        private fun applyVectorLowPass(input: FloatArray, output: FloatArray, initialized: Boolean) {
            if (!initialized) {
                output[0] = input[0]
                output[1] = input[1]
                output[2] = input[2]
                return
            }
            for (i in 0..2) {
                output[i] = output[i] + SENSOR_LOW_PASS_ALPHA * (input[i] - output[i])
            }
        }
    }
}
