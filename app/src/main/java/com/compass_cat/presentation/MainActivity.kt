package com.compass_cat.presentation

import android.Manifest
import android.content.pm.PackageManager
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.core.view.WindowCompat
import androidx.wear.ambient.AmbientLifecycleObserver
import com.compass_cat.BuildConfig
import com.compass_cat.R
import com.compass_cat.util.AltitudeFilter
import com.compass_cat.util.SpeedFilter
import com.compass_cat.util.acceptHorizontal
import com.compass_cat.util.altitudeFromPressureHpa
import com.compass_cat.util.blend
import com.compass_cat.util.filterAltitude
import com.compass_cat.util.filterSpeed
import com.compass_cat.util.formatCoordinate
import com.compass_cat.util.seaLevelPressureHpa
import com.compass_cat.util.waypointCue
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

class MainActivity : ComponentActivity(), SensorEventListener {

    private val alpha = 0.25f

    private lateinit var compassView: CompassView

    private lateinit var sensorManager: SensorManager
    private var rotationVectorSensor: Sensor? = null
    private var pressureSensor: Sensor? = null
    private val rotationMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)

    private var filteredAzimuthDeg = 0f
    private var isAmbient = false
    private var isResumedState = false

    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var locationCallback: LocationCallback
    private var declinationDeg: Float? = null
    private var speedFilter = SpeedFilter(shownKmh = null, pendingKmh = null)
    private var altitudeFilter = AltitudeFilter(shownM = null, pendingM = null)
    private var pressureHpa: Float? = null
    private var seaLevelHpa: Float? = null
    private var lastPushedAltitude: Float? = null
    private var lastKnownLocation: Location? = null
    private var waypointLocation: Location? = null
    private var latStr = "---"
    private var lonStr = "---"
    private var locationFaultAnnounced = false
    private val localTimeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val clockHandler = Handler(Looper.getMainLooper())
    private val clockTick = object : Runnable {
        override fun run() {
            pushLocalTime()
            val delay = 60_000L - (System.currentTimeMillis() % 60_000L)
            clockHandler.postDelayed(this, delay.coerceIn(1_000L, 60_000L))
        }
    }

    private val ambientCallback = object : AmbientLifecycleObserver.AmbientLifecycleCallback {
        override fun onEnterAmbient(ambientDetails: AmbientLifecycleObserver.AmbientDetails) {
            isAmbient = true
            clockHandler.removeCallbacks(clockTick)
            updateBatteryOptimizationState()
            compassView.setAmbientMode(
                enabled = true,
                lowBit = ambientDetails.deviceHasLowBitAmbient,
                burnInProtection = ambientDetails.burnInProtectionRequired,
            )
            pushLocalTime()
            pushGps()
            compassView.stepAmbientBurnIn()
        }

        override fun onExitAmbient() {
            isAmbient = false
            updateBatteryOptimizationState()
            compassView.setAmbientMode(enabled = false)
            compassView.requestFocus()
            clockHandler.removeCallbacks(clockTick)
            clockHandler.post(clockTick)
        }

        override fun onUpdateAmbient() {
            pushLocalTime()
            compassView.stepAmbientBurnIn()
        }
    }

    private val ambientObserver = AmbientLifecycleObserver(this, ambientCallback)

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        if (hasLocationPermission(grants)) {
            startLocationUpdates()
        } else {
            announceLocationFault("Location permission denied. GPS features disabled.")
            pushGps()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        }
        lifecycle.addObserver(ambientObserver)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)

        val container = findViewById<FrameLayout>(R.id.compassContainer)
        compassView = CompassView(this)
        compassView.setVersionInfo("v${BuildConfig.VERSION_NAME}")
        compassView.isFocusable = true
        compassView.isFocusableInTouchMode = true
        container.addView(
            compassView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )
        restoreFace()

        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        rotationVectorSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        pressureSensor = sensorManager.getDefaultSensor(Sensor.TYPE_PRESSURE)

        if (rotationVectorSensor == null) {
            Toast.makeText(this, "Core sensors not found!", Toast.LENGTH_LONG).show()
        } else {
            compassView.setSensorAccuracy(SensorManager.SENSOR_STATUS_UNRELIABLE)
        }

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        createLocationCallback()
        startLocationUpdates()

        compassView.setOnWaypointSetListener {
            val fix = lastKnownLocation
            if (fix == null) {
                Toast.makeText(this, "No GPS fix yet!", Toast.LENGTH_SHORT).show()
            } else {
                waypointLocation = Location("waypoint").apply {
                    latitude = fix.latitude
                    longitude = fix.longitude
                }
                Toast.makeText(this, "Waypoint set!", Toast.LENGTH_SHORT).show()
                updateWaypoint()
                persistFace()
            }
        }
        compassView.setOnWaypointClearListener {
            if (waypointLocation == null) return@setOnWaypointClearListener
            waypointLocation = null
            compassView.setWaypoint(bearing = null, arrived = false)
            Toast.makeText(this, "Waypoint cleared", Toast.LENGTH_SHORT).show()
            persistFace()
        }
        compassView.setOnFaceChangedListener { persistFace() }

        compassView.post { compassView.requestFocus() }
        pushLocalTime()
        pushGps()
        updateWaypoint()
    }

    override fun onResume() {
        super.onResume()
        isResumedState = true
        compassView.onHostResume()
        updateBatteryOptimizationState()
        clockHandler.removeCallbacks(clockTick)
        if (!isAmbient) clockHandler.post(clockTick)
        compassView.invalidate()
        compassView.requestFocus()
    }

    override fun onPause() {
        isResumedState = false
        compassView.onHostPause()
        persistFace()
        super.onPause()
        sensorManager.unregisterListener(this)
        fusedLocationClient.removeLocationUpdates(locationCallback)
        clockHandler.removeCallbacks(clockTick)
    }

    private fun updateBatteryOptimizationState() {
        if (!isResumedState) return
        sensorManager.unregisterListener(this)
        if (isAmbient) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            rotationVectorSensor?.also { sensor ->
                sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
            }
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        pressureSensor?.also { sensor ->
            sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        }
        requestLocationUpdatesInternal()
    }

    private fun checkLocationPermission(): Boolean {
        val fine = ActivityCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ActivityCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    private fun hasLocationPermission(grants: Map<String, Boolean>): Boolean {
        return grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    }

    private fun requestLocationPermission() {
        locationPermissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            ),
        )
    }

    private fun startLocationUpdates() {
        if (!checkLocationPermission()) {
            requestLocationPermission()
        } else {
            requestLocationUpdatesInternal()
        }
    }

    private fun requestLocationUpdatesInternal() {
        if (!checkLocationPermission()) return
        try {
            val interval = if (isAmbient) 60_000L else 15_000L
            val priority = if (isAmbient) {
                Priority.PRIORITY_BALANCED_POWER_ACCURACY
            } else {
                Priority.PRIORITY_HIGH_ACCURACY
            }
            val locationRequest = LocationRequest.Builder(priority, interval)
                .setMinUpdateIntervalMillis(interval / 2)
                .setWaitForAccurateLocation(false)
                .setMaxUpdateDelayMillis(if (isAmbient) interval else 0L)
                .build()
            fusedLocationClient.removeLocationUpdates(locationCallback)
            fusedLocationClient.requestLocationUpdates(locationRequest, locationCallback, Looper.getMainLooper())
        } catch (_: SecurityException) {
            announceLocationFault("Location permission error.")
        } catch (_: Exception) {
            announceLocationFault("Location services unavailable.")
        }
    }

    private fun announceLocationFault(message: String) {
        if (locationFaultAnnounced) return
        locationFaultAnnounced = true
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun createLocationCallback() {
        locationCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val location = result.lastLocation ?: return
                val accuracy = if (location.hasAccuracy()) location.accuracy else null
                if (!acceptHorizontal(accuracy)) return
                locationFaultAnnounced = false
                lastKnownLocation = location
                acceptSpeed(location)
                acceptAltitude(location)
                val fieldAltitude = if (location.hasAltitude()) location.altitude.toFloat() else 0f
                declinationDeg = GeomagneticField(
                    location.latitude.toFloat(),
                    location.longitude.toFloat(),
                    fieldAltitude,
                    System.currentTimeMillis(),
                ).declination
                latStr = formatCoordinate(location.latitude)
                lonStr = formatCoordinate(location.longitude)
                pushGps()
                updateWaypoint()
            }
        }
    }

    private fun acceptSpeed(location: Location) {
        val sample = if (location.hasSpeed()) location.speed * 3.6f else null
        val accuracy = if (location.hasSpeedAccuracy()) location.speedAccuracyMetersPerSecond else null
        speedFilter = filterSpeed(speedFilter, sample, accuracy)
    }

    private fun acceptAltitude(location: Location) {
        val sample = if (location.hasAltitude()) location.altitude.toFloat() else null
        val vertical = if (location.hasVerticalAccuracy()) location.verticalAccuracyMeters else null
        val previous = altitudeFilter.shownM
        altitudeFilter = filterAltitude(altitudeFilter, sample, vertical)
        val shown = altitudeFilter.shownM
        val pressure = pressureHpa
        if (shown != null && pressure != null && shown != previous) {
            seaLevelHpa = blend(seaLevelHpa, seaLevelPressureHpa(pressure, shown), 0.2f)
        }
    }

    private fun displayedAltitude(): Float? {
        val pressure = pressureHpa
        val sea = seaLevelHpa
        if (pressure != null && sea != null) {
            val fromBarometer = altitudeFromPressureHpa(pressure, sea)
            if (!fromBarometer.isNaN()) return fromBarometer
        }
        return altitudeFilter.shownM
    }

    private fun pushGps() {
        val altitude = displayedAltitude()
        lastPushedAltitude = altitude
        compassView.setGpsData(speedFilter.shownKmh, altitude, declinationDeg, latStr, lonStr)
    }

    private fun pushLocalTime() {
        if (!::compassView.isInitialized) return
        val now = Calendar.getInstance()
        localTimeFormat.timeZone = now.timeZone
        compassView.setLocalTime(localTimeFormat.format(now.time))
    }

    private fun updateWaypoint() {
        val here = lastKnownLocation
        val mark = waypointLocation
        if (here == null || mark == null) {
            compassView.setWaypoint(bearing = null, arrived = false)
            return
        }
        val bearing = (here.bearingTo(mark) + 360f) % 360f
        val cue = waypointCue(here.distanceTo(mark), bearing)
        compassView.setWaypoint(cue.bearingDeg, cue.arrived)
    }

    private fun handlePressure(event: SensorEvent) {
        if (event.values.isEmpty()) return
        val sample = event.values[0]
        if (sample <= 0f || sample.isNaN()) return
        val previous = pressureHpa
        pressureHpa = if (previous == null) sample else previous + 0.25f * (sample - previous)
        if (seaLevelHpa == null) {
            val shown = altitudeFilter.shownM ?: return
            seaLevelHpa = seaLevelPressureHpa(pressureHpa!!, shown)
        }
        val altitude = displayedAltitude() ?: return
        val pushed = lastPushedAltitude
        if (pushed != null && abs(altitude - pushed) < 0.5f) return
        pushGps()
    }

    override fun onSensorChanged(event: SensorEvent?) {
        when (event?.sensor?.type) {
            Sensor.TYPE_ROTATION_VECTOR -> handleRotation(event)
            Sensor.TYPE_PRESSURE -> handlePressure(event)
        }
    }

    private fun handleRotation(event: SensorEvent) {
        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
        SensorManager.getOrientation(rotationMatrix, orientationAngles)

        val azimuthDeg = Math.toDegrees(orientationAngles[0].toDouble()).toFloat()
        var delta = azimuthDeg - filteredAzimuthDeg
        while (delta <= -180f) delta += 360f
        while (delta > 180f) delta -= 360f
        filteredAzimuthDeg += alpha * delta
        filteredAzimuthDeg = ((filteredAzimuthDeg % 360f) + 360f) % 360f

        val pitchDeg = Math.toDegrees(orientationAngles[1].toDouble()).toFloat()
        val rollDeg = Math.toDegrees(orientationAngles[2].toDouble()).toFloat()
        compassView.setSensorData(filteredAzimuthDeg, pitchDeg, rollDeg)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        if (sensor?.type == Sensor.TYPE_ROTATION_VECTOR) {
            compassView.setSensorAccuracy(accuracy)
        }
    }

    override fun onGenericMotionEvent(event: MotionEvent?): Boolean {
        if (event != null && ::compassView.isInitialized && compassView.onRotaryScroll(event)) {
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    private fun persistFace() {
        if (!::compassView.isInitialized) return
        val face = compassView.captureFaceState()
        val editor = getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putFloat(KEY_BEZEL, face.bezelDeg)
            .putBoolean(KEY_TRUE, face.trueNorth)
            .putInt(KEY_THEME, face.themeIndex)
            .putBoolean(KEY_LOCK, face.locked)
            .putBoolean(KEY_WP, waypointLocation != null)
        val mark = waypointLocation
        if (mark != null) {
            editor.putLong(KEY_LAT, mark.latitude.toRawBits())
            editor.putLong(KEY_LON, mark.longitude.toRawBits())
        }
        editor.apply()
    }

    private fun restoreFace() {
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        if (!prefs.contains(KEY_BEZEL)) return
        compassView.restoreFaceState(
            FaceState(
                bezelDeg = prefs.getFloat(KEY_BEZEL, 0f),
                trueNorth = prefs.getBoolean(KEY_TRUE, false),
                themeIndex = prefs.getInt(KEY_THEME, 0),
                locked = prefs.getBoolean(KEY_LOCK, false),
            ),
        )
        if (!prefs.getBoolean(KEY_WP, false)) return
        val lat = Double.fromBits(prefs.getLong(KEY_LAT, 0L))
        val lon = Double.fromBits(prefs.getLong(KEY_LON, 0L))
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return
        waypointLocation = Location("waypoint").apply {
            latitude = lat
            longitude = lon
        }
    }

    companion object {
        private const val PREFS = "compass_cat"
        private const val KEY_BEZEL = "bezel_deg"
        private const val KEY_TRUE = "true_north"
        private const val KEY_THEME = "theme"
        private const val KEY_LOCK = "bezel_locked"
        private const val KEY_WP = "waypoint_set"
        private const val KEY_LAT = "waypoint_lat_bits"
        private const val KEY_LON = "waypoint_lon_bits"
    }
}
