package com.compass_cat.presentation

import android.Manifest
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.GeomagneticField
import android.location.Location
import android.os.Build
import android.os.Bundle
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
import com.google.android.gms.location.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

class MainActivity : ComponentActivity(), SensorEventListener {

    // --- Constants ---
    private val alpha = 0.25f

    // --- UI ---
    private lateinit var compassView: CompassView

    // --- Sensors ---
    private lateinit var sensorManager: SensorManager
    private var rotationVectorSensor: Sensor? = null
    private val rotationMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)

    // --- State ---
    private var filteredAzimuthDeg = 0f
    private var currentPitchDeg = 0f
    private var currentRollDeg = 0f
    private var currentSensorAccuracy: Int = SensorManager.SENSOR_STATUS_UNRELIABLE
    private var isAmbient = false
    private var isResumedState = false

    // --- Location ---
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var locationCallback: LocationCallback
    private var declinationDeg = 0f
    private var currentSpeedKmh = 0f
    private var currentAltitudeM = 0f
    private var lastKnownLocation: Location? = null
    private var waypointLocation: Location? = null
    private val localTimeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val utcTimeFormat = SimpleDateFormat("HH:mm", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }

    // --- Ambient Mode ---
    private val ambientCallback = object : AmbientLifecycleObserver.AmbientLifecycleCallback {
        override fun onEnterAmbient(ambientDetails: AmbientLifecycleObserver.AmbientDetails) {
            isAmbient = true
            updateBatteryOptimizationState()
            compassView.setAmbientMode(
                enabled = true,
                lowBit = ambientDetails.deviceHasLowBitAmbient,
                burnInProtection = ambientDetails.burnInProtectionRequired,
            )
        }

        override fun onExitAmbient() {
            isAmbient = false
            updateBatteryOptimizationState()
            compassView.setAmbientMode(enabled = false)
            compassView.requestFocus()
        }

        override fun onUpdateAmbient() {
            // Update UI once per minute in ambient mode
            updateCompassViewGpsData()
            compassView.invalidate()
        }
    }
    
    private val ambientObserver = AmbientLifecycleObserver(this, ambientCallback)

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        if (hasLocationPermission(grants)) {
            startLocationUpdates()
        } else {
            Toast.makeText(
                this,
                "Location permission denied. GPS features disabled.",
                Toast.LENGTH_LONG,
            ).show()
            updateCompassViewGpsData()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Wear OS 6+ draws edge to edge. Keep the compass on the full round display.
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

        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        rotationVectorSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

        if (rotationVectorSensor == null) {
            Toast.makeText(this, "Core sensors not found!", Toast.LENGTH_LONG).show()
        } else {
            compassView.setSensorAccuracy(currentSensorAccuracy)
        }

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        createLocationCallback()
        startLocationUpdates()

        compassView.setOnWaypointSetListener {
            lastKnownLocation?.let { loc ->
                waypointLocation = Location("waypoint").apply {
                    latitude = loc.latitude
                    longitude = loc.longitude
                }
                Toast.makeText(this, "Waypoint set!", Toast.LENGTH_SHORT).show()
                updateCompassViewGpsData()
            } ?: run {
                Toast.makeText(this, "No GPS fix yet!", Toast.LENGTH_SHORT).show()
            }
        }

        compassView.post { compassView.requestFocus() }
        updateCompassViewGpsData()
    }

    override fun onResume() {
        super.onResume()
        isResumedState = true
        updateBatteryOptimizationState()

        // FORCE a redraw when returning from a paused state (like dismissing a permission dialog)
        compassView.invalidate()
        compassView.requestFocus()
    }

    override fun onPause() {
        super.onPause()
        isResumedState = false
        sensorManager.unregisterListener(this)
        fusedLocationClient.removeLocationUpdates(locationCallback)
    }

    private fun updateBatteryOptimizationState() {
        // Ambient callbacks can arrive while paused; never re-register sensors/GPS then.
        if (!isResumedState) return
        if (isAmbient) {
            sensorManager.unregisterListener(this)
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            requestLocationUpdatesInternal() // Switch to slower updates
        } else {
            rotationVectorSensor?.also { sensor ->
                sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
            }
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            requestLocationUpdatesInternal() // Restore faster updates
        }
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
            val interval = if (isAmbient) 60000L else 15000L
            val priority = if (isAmbient) Priority.PRIORITY_BALANCED_POWER_ACCURACY else Priority.PRIORITY_HIGH_ACCURACY
            
            val locationRequest = LocationRequest.Builder(priority, interval)
                .setMinUpdateIntervalMillis(interval / 2)
                .setWaitForAccurateLocation(false)
                .setMaxUpdateDelayMillis(if (isAmbient) interval else 0L)
                .build()
            
            // Remove existing updates before requesting new ones to ensure frequency change
            fusedLocationClient.removeLocationUpdates(locationCallback)
            fusedLocationClient.requestLocationUpdates(locationRequest, locationCallback, Looper.getMainLooper())
        } catch (_: SecurityException) {
            Toast.makeText(this, "Location permission error.", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            // Added broader catch block in case OS has globally disabled location services
            Toast.makeText(this, "Location services unavailable.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun createLocationCallback() {
        locationCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { location ->
                    lastKnownLocation = location
                    updateCompassViewGpsData()
                }
            }
        }
    }

    private fun updateCompassViewGpsData() {
        var latStr = "---"
        var lonStr = "---"

        lastKnownLocation?.let { location ->
            currentSpeedKmh = if (location.hasSpeed()) (location.speed * 3.6f) else 0f
            currentAltitudeM = if (location.hasAltitude()) location.altitude.toFloat() else 0f
            val geoField = GeomagneticField(
                location.latitude.toFloat(), location.longitude.toFloat(),
                location.altitude.toFloat(), System.currentTimeMillis(),
            )
            declinationDeg = geoField.declination

            latStr = "%.4f".format(location.latitude)
            lonStr = "%.4f".format(location.longitude)
        }

        val now = Calendar.getInstance()
        localTimeFormat.timeZone = now.timeZone
        val localStr = localTimeFormat.format(now.time)
        val utcStr = utcTimeFormat.format(now.time)

        compassView.setGpsData(currentSpeedKmh, currentAltitudeM, declinationDeg, localStr, utcStr, latStr, lonStr)

        // Update Waypoint Bearing
        if ((lastKnownLocation != null) && (waypointLocation != null)) {
            val bearing = lastKnownLocation!!.bearingTo(waypointLocation!!)
            compassView.setWaypointBearing((bearing + 360f) % 360f)
        } else {
            compassView.setWaypointBearing(null)
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type == Sensor.TYPE_ROTATION_VECTOR) {
            SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
            SensorManager.getOrientation(rotationMatrix, orientationAngles)

            val azimuthRad = orientationAngles[0]
            val pitchRad = orientationAngles[1]
            val rollRad = orientationAngles[2]

            val azimuthDeg = Math.toDegrees(azimuthRad.toDouble()).toFloat()
            var delta = azimuthDeg - filteredAzimuthDeg
            while (delta <= -180f) delta += 360f
            while (delta > 180f) delta -= 360f
            filteredAzimuthDeg += alpha * delta
            filteredAzimuthDeg = ((filteredAzimuthDeg % 360f) + 360f) % 360f

            currentPitchDeg = Math.toDegrees(pitchRad.toDouble()).toFloat()
            currentRollDeg = Math.toDegrees(rollRad.toDouble()).toFloat()

            compassView.setSensorData(filteredAzimuthDeg, currentPitchDeg, currentRollDeg)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        if ((sensor?.type == Sensor.TYPE_ROTATION_VECTOR) && (accuracy != currentSensorAccuracy)) {
            currentSensorAccuracy = accuracy
            compassView.setSensorAccuracy(accuracy)
        }
    }

    override fun onGenericMotionEvent(event: MotionEvent?): Boolean {
        // Fallback when the crown event is not delivered to the focused compass view.
        if (event != null && ::compassView.isInitialized && compassView.onRotaryScroll(event)) {
            return true
        }
        return super.onGenericMotionEvent(event)
    }
}