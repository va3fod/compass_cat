package com.compass_cat.presentation

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.hardware.SensorManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.animation.AccelerateInterpolator
import androidx.core.graphics.toColorInt
import androidx.core.graphics.withRotation
import com.compass_cat.R
import com.compass_cat.util.SmoothAngle
import com.compass_cat.util.altitudeReadout
import com.compass_cat.util.bezelBearing
import com.compass_cat.util.courseReadout
import com.compass_cat.util.declinationReadout
import com.compass_cat.util.displayedHeading
import com.compass_cat.util.referenceSwitchCardTurn
import com.compass_cat.util.roundedBearing
import com.compass_cat.util.shortestDelta
import com.compass_cat.util.speedReadout
import com.compass_cat.util.wrap360
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

data class FaceState(
    val bezelDeg: Float,
    val trueNorth: Boolean,
    val themeIndex: Int,
    val locked: Boolean,
)

class CompassView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyle: Int = 0,
) : View(context, attrs, defStyle) {

    private val doubleTapTimeoutMs = 300L
    private val singleTapConfirmDelayMs = (doubleTapTimeoutMs + 50L)
    private val longPressMs = 2000L
    private val squirrelCatchThresholdDp = 15f
    private val catMoveTimeoutMs = 400L
    private val fireworksDurationMs = 3000L
    private val fireworksParticleCount = 75
    private val fireworksMinSpeedFactor = 0.9f
    private val fireworksMaxSpeedFactor = 1.5f
    private val zoneSymbol = 1
    private val zoneCenter = 2
    private val zoneEdge = 3
    private val zoneOverlay = 4

    private val bezelPaint = Paint().apply {
        color = Color.WHITE
        strokeWidth = 2f
        style = Paint.Style.STROKE
        isAntiAlias = true
    }
    private val readoutPaint = Paint().apply {
        color = Color.WHITE
        textSize = 26f
        textAlign = Paint.Align.CENTER
        isAntiAlias = true
        typeface = Typeface.DEFAULT_BOLD
    }
    private val bezelLabelPaint = Paint(readoutPaint).apply { isLinearText = true }
    private val magneticReadoutPaint = Paint().apply {
        color = Color.RED
        textSize = 26f
        textAlign = Paint.Align.CENTER
        isAntiAlias = true
        typeface = Typeface.DEFAULT_BOLD
    }
    private val trueNorthReadoutPaint = Paint().apply {
        color = Color.BLUE
        textSize = 26f
        textAlign = Paint.Align.CENTER
        isAntiAlias = true
        typeface = Typeface.DEFAULT_BOLD
    }
    private val magneticNeedlePaint = Paint().apply {
        color = Color.RED
        style = Paint.Style.FILL
        isAntiAlias = true
    }
    private val trueNorthNeedlePaint = Paint().apply {
        color = Color.BLUE
        style = Paint.Style.FILL
        isAntiAlias = true
        strokeJoin = Paint.Join.ROUND
    }
    private val bearingMarkerPaint = Paint().apply {
        color = "#ADD8E6".toColorInt()
        style = Paint.Style.FILL
        isAntiAlias = true
    }
    private val catSymbolMagneticPaint = Paint().apply {
        color = Color.RED
        textSize = 45f
        textAlign = Paint.Align.CENTER
        isAntiAlias = true
    }
    private val catSymbolTrueNorthPaint = Paint().apply {
        color = Color.BLUE
        textSize = 45f
        textAlign = Paint.Align.CENTER
        isAntiAlias = true
    }
    private val bubbleLevelOutlinePaint = Paint().apply {
        color = Color.DKGRAY
        style = Paint.Style.STROKE
        strokeWidth = 3f
        isAntiAlias = true
    }
    private val bubbleLevelBubblePaint = Paint().apply {
        color = "#88FFFFFF".toColorInt()
        style = Paint.Style.FILL
        isAntiAlias = true
    }
    private val secretTextPaint = Paint().apply {
        color = Color.RED
        textSize = 100f
        textAlign = Paint.Align.CENTER
        isAntiAlias = true
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private val versionTextPaint = Paint().apply {
        color = Color.WHITE
        textSize = 30f
        textAlign = Paint.Align.CENTER
        isAntiAlias = true
        typeface = Typeface.DEFAULT
    }
    private val donationTextPaint = Paint().apply {
        color = Color.YELLOW
        textSize = 22f
        textAlign = Paint.Align.CENTER
        isAntiAlias = true
        typeface = Typeface.DEFAULT_BOLD
    }
    private val goToNeedlePaint = Paint().apply {
        color = Color.YELLOW
        strokeWidth = 5f
        style = Paint.Style.STROKE
        isAntiAlias = true
        strokeCap = Paint.Cap.ROUND
    }
    private val herePaint = Paint().apply {
        color = Color.YELLOW
        textSize = 22f
        textAlign = Paint.Align.CENTER
        isAntiAlias = true
        typeface = Typeface.DEFAULT_BOLD
    }
    private val holdPaint = Paint().apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 6f
        strokeCap = Paint.Cap.ROUND
        isAntiAlias = true
    }
    private val lockPaint = Paint().apply {
        color = Color.WHITE
        isAntiAlias = true
    }
    private val accuracyPaintHigh = Paint().apply { color = Color.GREEN; style = Paint.Style.FILL }
    private val accuracyPaintMedium = Paint().apply { color = Color.YELLOW; style = Paint.Style.FILL }
    private val accuracyPaintLow = Paint().apply { color = Color.RED; style = Paint.Style.FILL }
    private val accuracyPaintUnreliable = Paint().apply { color = Color.GRAY; style = Paint.Style.FILL }
    private val accuracyPaintThemed = Paint().apply { color = Color.WHITE; style = Paint.Style.FILL }
    private val squirrelPaint = Paint().apply {
        color = "#FFA500".toColorInt()
        textSize = 40f
        textAlign = Paint.Align.CENTER
        isAntiAlias = true
    }
    private val fireworksParticlePaint = Paint().apply {
        strokeWidth = 6f
        style = Paint.Style.FILL
        isAntiAlias = true
        strokeCap = Paint.Cap.ROUND
    }
    private val fireworkColors = listOf(
        Color.YELLOW, Color.RED, Color.WHITE, Color.CYAN, Color.MAGENTA, Color.GREEN,
        "#FF8C00".toColorInt(), "#FF1493".toColorInt(),
    )
    private val warningPaint = Paint().apply {
        textAlign = Paint.Align.CENTER
        isAntiAlias = true
        typeface = Typeface.DEFAULT_BOLD
    }
    private val scratchPath = Path()
    private val holdOval = RectF()
    private val tempTextBounds = Rect()

    private val magneticNorthSymbol = "🐈"
    private val trueNorthSymbol = "🐾"
    private val secretText = "VA3FOD"
    private var versionText = "v2.0"
    private val donationEmail = "aschiuta@gmail.com"
    private val squirrelSymbol = "🐿️"

    private var magneticNeedleDeg = 0f
    private var pitchDeg = 0f
    private var rollDeg = 0f
    private var bezelRotationDeg = 0f
    private var speedKmh: Float? = null
    private var altitudeM: Float? = null
    private var declDeg: Float? = null
    private var localTime = "--:--"
    private var latStr = "---"
    private var lonStr = "---"
    private var showTrueNorth = false
    private var currentThemeIndex = 0
    private var waypointBearing: Float? = null
    private var waypointArrived = false
    private var bezelLocked = false
    private var symbolBounds = RectF()
    private val symbolClickPadding = 20f
    private var sensorAccuracyLevel: Int = SensorManager.SENSOR_STATUS_UNRELIABLE
    private var isAmbientMode = false
    private var isLowBitAmbient = false
    private var burnInProtectionRequired = false
    private var burnInShiftX = 0f
    private var burnInShiftY = 0f
    private var ambientShiftStep = 0
    private val rotarySensitivity = 4.0f
    private var lastRotaryEventTime = Long.MIN_VALUE

    private val bezelAngle = SmoothAngle(
        circular = false,
        baseTauSec = 0.055f,
        fullGlideDeg = 6f,
        settleDeg = 0.03f,
        wakeDeg = 0f,
    )
    private var bezelGliding = false
    private var hasHeading = false
    private var motionPosted = false
    private var lastFrameNanos = 0L
    private val motionRunnable = Runnable { onMotionFrame() }

    private var bezelBitmap: Bitmap? = null
    private var bezelCacheRadius = Float.NaN
    private var bezelCacheTheme = Int.MIN_VALUE
    private val bezelDrawMatrix = Matrix()
    private val bezelBitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        isFilterBitmap = true
        isDither = true
    }
    private val bezelCacheScale = 2f
    private val bezelCachePad = 6f
    private var paintsTheme = Int.MIN_VALUE
    private var paintsAmbient = false
    private var paintsLowBit = false
    private var modeSymbolRadius = -1f
    private var magneticSymbolWidth = 0f
    private var magneticSymbolHeight = 0f
    private var magneticSymbolBottom = 0f
    private var trueSymbolWidth = 0f
    private var trueSymbolHeight = 0f
    private var trueSymbolBottom = 0f
    private val readoutLines = Array(8) { "" }
    private var cachedBearingBits = Float.NaN.toBits()
    private var cachedBrgTrue = false
    private var cachedHeadingKey = Int.MIN_VALUE
    private var cachedSpeedKnown = false
    private var cachedSpeedBits = 0
    private var cachedAltKnown = false
    private var cachedAltBits = 0
    private var cachedDeclKnown = false
    private var cachedDeclBits = 0
    private var cachedLocal = "\u0000"
    private var cachedLat = "\u0000"
    private var cachedLon = "\u0000"

    private var isHoldingSymbol = false
    private var isHoldingCenter = false
    private var isHoldingEdge = false
    private var holdStartedAtMs = 0L
    private var holdProgress = 0f
    private var showSecretText = false
    private var lastTapTimeMs = 0L
    private var lastTapZone = 0
    private val interactionHandler = Handler(Looper.getMainLooper())
    private var longPressRunnable: Runnable? = null
    private var singleTapRunnable: Runnable? = null
    private val holdTick = object : Runnable {
        override fun run() {
            if (!isHoldingSymbol && !isHoldingCenter && !isHoldingEdge) {
                holdProgress = 0f
                return
            }
            val elapsed = SystemClock.elapsedRealtime() - holdStartedAtMs
            holdProgress = (elapsed / longPressMs.toFloat()).coerceIn(0f, 1f)
            invalidate()
            if (holdProgress < 1f) interactionHandler.postDelayed(this, 32L)
        }
    }

    private var isEasterEggModeActive = false
    private var mediaPlayer: MediaPlayer? = null
    private var catPositionX = 0f
    private var catPositionY = 0f
    private var squirrelPositionX = 0f
    private var squirrelPositionY = 0f
    private var isCaught = false
    private var lastCatMoveTimeMs = 0L
    private var catchThresholdPx = 0f
    private var isFireworksActive = false
    private val fireworksParticles = mutableListOf<FireworkParticle>()
    private var fireworksAnimator: ValueAnimator? = null
    private var lastFireworksUpdate = 0L
    private var calibrationPulsePosted = false
    private val calibrationPulse = Runnable {
        calibrationPulsePosted = false
        if (!needsCalibrationPulse()) return@Runnable
        invalidate()
        postCalibrationPulse()
    }

    private var onWaypointSetListener: (() -> Unit)? = null
    private var onWaypointClearListener: (() -> Unit)? = null
    private var onFaceChangedListener: (() -> Unit)? = null

    private val colorAccentNormal = "#ADD8E6".toColorInt()
    private val colorBubbleRed = "#44FF0000".toColorInt()
    private val colorBubbleGreen = "#4400FF00".toColorInt()
    private val colorBubbleNormal = "#88FFFFFF".toColorInt()
    private val ambientShifts = arrayOf(-3f to -2f, 3f to -2f, 2f to 3f, -2f to 2f)

    init {
        isHapticFeedbackEnabled = true
        isFocusable = true
        isFocusableInTouchMode = true
    }

    fun setSensorData(azimuth: Float, pitch: Float, roll: Float) {
        val nextHeading = wrap360(azimuth)
        val headingMoved = !hasHeading || abs(shortestDelta(magneticNeedleDeg, nextHeading)) >= 0.2f
        val levelMoved = !hasHeading || abs(pitch - pitchDeg) >= 0.35f || abs(roll - rollDeg) >= 0.35f
        if (isEasterEggModeActive) {
            pitchDeg = pitch
            rollDeg = roll
        }
        if (!headingMoved && !levelMoved && !isEasterEggModeActive) return
        if (headingMoved) magneticNeedleDeg = nextHeading
        if (levelMoved && !isEasterEggModeActive) {
            pitchDeg = pitch
            rollDeg = roll
        }
        hasHeading = true
        if (isAmbientMode) return
        if (motionPosted) return
        invalidate()
    }

    fun setBezelRotation(angle: Float) {
        if (bezelLocked) return
        val desired = wrap360(angle)
        bezelAngle.add(shortestDelta(wrap360(bezelAngle.target), desired))
        afterBezelTargetChanged()
    }

    fun setGpsData(speed: Float?, altitude: Float?, decl: Float?, lat: String = "---", lon: String = "---") {
        if (speedKmh == speed && altitudeM == altitude && declDeg == decl && latStr == lat && lonStr == lon) return
        speedKmh = speed
        altitudeM = altitude
        declDeg = decl
        latStr = lat
        lonStr = lon
        invalidate()
    }

    fun setLocalTime(local: String) {
        if (localTime == local) return
        localTime = local
        invalidate()
    }

    fun setWaypoint(bearing: Float?, arrived: Boolean) {
        if (waypointBearing == bearing && waypointArrived == arrived) return
        waypointBearing = bearing
        waypointArrived = arrived
        invalidate()
    }

    fun setOnWaypointSetListener(listener: () -> Unit) {
        onWaypointSetListener = listener
    }

    fun setOnWaypointClearListener(listener: () -> Unit) {
        onWaypointClearListener = listener
    }

    fun setOnFaceChangedListener(listener: () -> Unit) {
        onFaceChangedListener = listener
    }

    fun captureFaceState(): FaceState {
        return FaceState(
            bezelDeg = wrap360(bezelAngle.target),
            trueNorth = showTrueNorth,
            themeIndex = currentThemeIndex,
            locked = bezelLocked,
        )
    }

    fun restoreFaceState(state: FaceState) {
        showTrueNorth = state.trueNorth
        currentThemeIndex = state.themeIndex.coerceIn(0, 2)
        bezelLocked = state.locked
        bezelAngle.setTarget(wrap360(state.bezelDeg))
        bezelAngle.snap()
        bezelGliding = false
        publishDrawn()
        paintsTheme = Int.MIN_VALUE
        cachedBearingBits = Float.NaN.toBits()
        cachedHeadingKey = Int.MIN_VALUE
        invalidate()
    }

    fun setSensorAccuracy(accuracy: Int) {
        if (accuracy == sensorAccuracyLevel) {
            postCalibrationPulse()
            return
        }
        sensorAccuracyLevel = accuracy
        invalidate()
        if (needsCalibrationPulse()) postCalibrationPulse() else stopCalibrationPulse()
    }

    fun setAmbientMode(
        enabled: Boolean,
        lowBit: Boolean = false,
        burnInProtection: Boolean = false,
    ) {
        val lowBitNow = enabled && lowBit
        val burnInNow = enabled && burnInProtection
        if (isAmbientMode == enabled && isLowBitAmbient == lowBitNow && burnInProtectionRequired == burnInNow) return
        isAmbientMode = enabled
        isLowBitAmbient = lowBitNow
        burnInProtectionRequired = burnInNow
        if (enabled) {
            stopMotion(snap = true)
            stopCalibrationPulse()
            pauseChaseAudio()
        } else {
            burnInShiftX = 0f
            burnInShiftY = 0f
            postCalibrationPulse()
            if (isEasterEggModeActive) postMotionFrame()
        }
        invalidate()
    }

    /** Move the ambient drawing a few pixels so the same OLED cells are not lit all night. */
    fun stepAmbientBurnIn() {
        ambientShiftStep = (ambientShiftStep + 1) % ambientShifts.size
        val shift = ambientShifts[ambientShiftStep]
        burnInShiftX = shift.first
        burnInShiftY = shift.second
        invalidate()
    }

    fun onHostPause() {
        pauseChaseAudio()
        stopCalibrationPulse()
        stopMotion(snap = true)
    }

    fun onHostResume() {
        if (isEasterEggModeActive) postMotionFrame()
        postCalibrationPulse()
    }

    fun onRotaryScroll(event: MotionEvent): Boolean {
        if (event.action != MotionEvent.ACTION_SCROLL || !event.isFromSource(InputDevice.SOURCE_ROTARY_ENCODER)) {
            return false
        }
        if (event.eventTime == lastRotaryEventTime) return true
        lastRotaryEventTime = event.eventTime
        if (bezelLocked) return true
        val deltaDeg = -event.getAxisValue(MotionEvent.AXIS_SCROLL) * rotarySensitivity
        if (deltaDeg == 0f) return true
        bezelAngle.add(deltaDeg)
        afterBezelTargetChanged()
        return true
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (onRotaryScroll(event)) return true
        return super.onGenericMotionEvent(event)
    }

    fun setVersionInfo(version: String) {
        versionText = version
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent?): Boolean {
        if (event == null) return super.onTouchEvent(event)
        if (isEasterEggModeActive) {
            if (event.action == MotionEvent.ACTION_UP && doubleTap(zoneOverlay, System.currentTimeMillis())) {
                deactivateEasterEggMode()
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            }
            return true
        }

        val touchX = event.x - (width / 2f)
        val touchY = event.y - (height / 2f)
        val distFromCenter = hypot(touchX, touchY)
        val edgeThreshold = (min(width, height) / 2f) * 0.7f

        if (showSecretText) {
            if (event.action == MotionEvent.ACTION_UP && doubleTap(zoneOverlay, System.currentTimeMillis())) {
                showSecretText = false
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                invalidate()
            }
            return true
        }

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                singleTapRunnable?.let { interactionHandler.removeCallbacks(it) }
                singleTapRunnable = null
                val onSymbol = symbolBounds.contains(touchX, touchY)
                val onCenter = !onSymbol && distFromCenter < (edgeThreshold / 2f)
                val onEdge = !onSymbol && distFromCenter > edgeThreshold
                if (onSymbol || onCenter || onEdge) {
                    isHoldingSymbol = onSymbol
                    isHoldingCenter = onCenter
                    isHoldingEdge = onEdge
                    beginHold()
                    longPressRunnable = Runnable {
                        longPressRunnable = null
                        when {
                            isHoldingSymbol -> openSecret()
                            isHoldingCenter -> cycleTheme()
                            isHoldingEdge -> {
                                onWaypointSetListener?.invoke()
                                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                invalidate()
                            }
                        }
                        clearHold()
                    }
                    interactionHandler.postDelayed(longPressRunnable!!, longPressMs)
                    return true
                }
                clearTapGesture()
            }

            MotionEvent.ACTION_MOVE -> {
                if (isHoldingSymbol && !symbolBounds.contains(touchX, touchY)) resetSymbolInteractionState()
                if (isHoldingCenter && distFromCenter >= (edgeThreshold / 2f)) resetSymbolInteractionState()
                if (isHoldingEdge && distFromCenter <= edgeThreshold) resetSymbolInteractionState()
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (isHoldingSymbol || isHoldingCenter || isHoldingEdge) {
                    val now = System.currentTimeMillis()
                    val wasLongPress = longPressRunnable == null
                    val wasSymbol = isHoldingSymbol && symbolBounds.contains(touchX, touchY)
                    val wasCenter = isHoldingCenter && distFromCenter < (edgeThreshold / 2f)
                    val wasEdge = isHoldingEdge && distFromCenter > edgeThreshold
                    val wasAny = true
                    resetSymbolInteractionState(keepSecretIfHolding = true)
                    if (event.action == MotionEvent.ACTION_UP && !wasLongPress) {
                        when {
                            wasSymbol -> onSymbolTap(now)
                            wasCenter -> if (doubleTap(zoneCenter, now)) toggleBezelLock()
                            wasEdge -> if (doubleTap(zoneEdge, now)) onWaypointClearListener?.invoke()
                            else -> clearTapGesture()
                        }
                    } else if (!wasLongPress) {
                        clearTapGesture()
                    }
                    if (wasAny) performClick()
                    return true
                }
                clearTapGesture()
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun onSymbolTap(now: Long) {
        if (doubleTap(zoneSymbol, now)) {
            singleTapRunnable?.let { interactionHandler.removeCallbacks(it) }
            singleTapRunnable = null
            activateEasterEggMode()
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        } else {
            singleTapRunnable = Runnable {
                toggleBearingReference()
                singleTapRunnable = null
            }
            interactionHandler.postDelayed(singleTapRunnable!!, singleTapConfirmDelayMs)
        }
    }

    private fun openSecret() {
        showSecretText = true
        clearTapGesture()
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        invalidate()
    }

    private fun cycleTheme() {
        currentThemeIndex = (currentThemeIndex + 1) % 3
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        notifyFaceChanged()
        invalidate()
    }

    private fun toggleBezelLock() {
        bezelLocked = !bezelLocked
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        notifyFaceChanged()
        invalidate()
    }

    private fun doubleTap(zone: Int, now: Long): Boolean {
        val hit = lastTapZone == zone && (now - lastTapTimeMs) <= doubleTapTimeoutMs
        if (hit) {
            lastTapTimeMs = 0L
            lastTapZone = 0
        } else {
            lastTapTimeMs = now
            lastTapZone = zone
        }
        return hit
    }

    private fun clearTapGesture() {
        lastTapTimeMs = 0L
        lastTapZone = 0
    }

    private fun beginHold() {
        holdStartedAtMs = SystemClock.elapsedRealtime()
        holdProgress = 0.01f
        interactionHandler.removeCallbacks(holdTick)
        interactionHandler.post(holdTick)
    }

    private fun clearHold() {
        interactionHandler.removeCallbacks(holdTick)
        if (holdProgress == 0f) return
        holdProgress = 0f
        invalidate()
    }

    private fun resetSymbolInteractionState(keepSecretIfHolding: Boolean = false) {
        longPressRunnable?.let { interactionHandler.removeCallbacks(it) }
        longPressRunnable = null
        singleTapRunnable?.let { interactionHandler.removeCallbacks(it) }
        singleTapRunnable = null
        clearHold()
        val needsRedraw = (!keepSecretIfHolding && showSecretText) || isHoldingSymbol || isHoldingCenter || isHoldingEdge
        isHoldingSymbol = false
        isHoldingCenter = false
        isHoldingEdge = false
        if (!keepSecretIfHolding) showSecretText = false
        if (needsRedraw) invalidate()
    }

    private fun notifyFaceChanged() {
        onFaceChangedListener?.invoke()
    }

    private fun activateEasterEggMode() {
        if (isEasterEggModeActive) return
        if (width == 0 || height == 0) return

        resetSymbolInteractionState()
        isEasterEggModeActive = true
        isCaught = false
        isFireworksActive = false
        fireworksAnimator?.cancel()
        fireworksParticles.clear()
        stopCalibrationPulse()

        if (catchThresholdPx == 0f) {
            catchThresholdPx = squirrelCatchThresholdDp * resources.displayMetrics.density
        }

        val chaseRadius = chaseRadius()
        val (catX, catY) = catTarget(chaseRadius)
        catPositionX = catX
        catPositionY = catY
        val catAngle = atan2(catPositionY, catPositionX)
        val squirrelAngle = catAngle + PI.toFloat()
        val squirrelDist = chaseRadius * 0.8f
        squirrelPositionX = squirrelDist * cos(squirrelAngle)
        squirrelPositionY = squirrelDist * sin(squirrelAngle)
        lastCatMoveTimeMs = SystemClock.elapsedRealtime()
        startChaseAudio()
        postMotionFrame()
        invalidate()
    }

    private fun deactivateEasterEggMode() {
        isEasterEggModeActive = false
        fireworksAnimator?.cancel()
        isFireworksActive = false
        clearTapGesture()
        pauseChaseAudio()
        mediaPlayer?.let { player ->
            try {
                player.seekTo(0)
            } catch (_: IllegalStateException) {
            }
        }
        postCalibrationPulse()
        invalidate()
    }

    private fun startChaseAudio() {
        if (mediaPlayer == null) {
            try {
                mediaPlayer = MediaPlayer.create(context, R.raw.meow)
            } catch (_: Exception) {
            }
        }
        val player = mediaPlayer ?: return
        try {
            if (!player.isPlaying) {
                player.seekTo(0)
                player.start()
            }
        } catch (_: IllegalStateException) {
        }
    }

    private fun pauseChaseAudio() {
        val player = mediaPlayer ?: return
        try {
            if (player.isPlaying) player.pause()
        } catch (_: IllegalStateException) {
        }
    }

    private fun startFireworksAnimation(x: Float, y: Float) {
        if (isFireworksActive) return
        if (width == 0 || height == 0) return

        isFireworksActive = true
        fireworksParticles.clear()
        val screenRadius = min(width / 2f, height / 2f)
        repeat(fireworksParticleCount) {
            val angle = Random.nextFloat() * 2f * PI.toFloat()
            val speed = (Random.nextFloat() * (fireworksMaxSpeedFactor - fireworksMinSpeedFactor)) + fireworksMinSpeedFactor
            val timeFactor = if (fireworksDurationMs > 0) (fireworksDurationMs / 1000f) else 1f
            val velocityX = (cos(angle) * speed * screenRadius) / timeFactor
            val velocityY = (sin(angle) * speed * screenRadius) / timeFactor
            fireworksParticles.add(FireworkParticle(x, y, velocityX, velocityY, fireworkColors.random()))
        }
        lastFireworksUpdate = SystemClock.elapsedRealtime()
        fireworksAnimator?.cancel()
        fireworksAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = fireworksDurationMs
            interpolator = AccelerateInterpolator(1.5f)
            addUpdateListener {
                val currentTime = SystemClock.elapsedRealtime()
                val deltaTime = (currentTime - lastFireworksUpdate) / 1000f
                lastFireworksUpdate = currentTime
                updateFireworks(deltaTime)
                invalidate()
            }
            addListener(
                object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        isFireworksActive = false
                        fireworksParticles.clear()
                        fireworksAnimator = null
                        deactivateEasterEggMode()
                    }

                    override fun onAnimationCancel(animation: Animator) {
                        isFireworksActive = false
                        fireworksParticles.clear()
                        fireworksAnimator = null
                        if (isEasterEggModeActive) deactivateEasterEggMode()
                    }
                },
            )
        }
        fireworksAnimator?.start()
    }

    private fun updateFireworks(deltaTime: Float) {
        if (deltaTime <= 0f) return
        val iterator = fireworksParticles.iterator()
        val gravity = 9.8f * 50f
        val airResistanceFactor = 1f - ((1f - 0.99f) * deltaTime * 60f)
        while (iterator.hasNext()) {
            val particle = iterator.next()
            particle.velocityY += gravity * deltaTime
            particle.velocityX *= airResistanceFactor
            particle.velocityY *= airResistanceFactor
            particle.x += particle.velocityX * deltaTime
            particle.y += particle.velocityY * deltaTime
            particle.life -= deltaTime / (fireworksDurationMs / 1000f)
            if (particle.life <= 0f) {
                iterator.remove()
            } else {
                val fadeStart = 0.2f
                val alphaFactor = if (particle.life < fadeStart) (particle.life / fadeStart) else 1f
                particle.alpha = (255 * alphaFactor).toInt().coerceIn(0, 255)
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        if (width == 0 || height == 0) return
        super.onDraw(canvas)
        canvas.drawColor(Color.BLACK)

        val cx = width / 2f
        val cy = height / 2f
        canvas.translate(cx, cy)
        if (isAmbientMode) canvas.translate(burnInShiftX, burnInShiftY)

        val burnInInset = if (burnInProtectionRequired) 10f else 0f
        val edgeRadius = min(cx, cy) - burnInInset
        val mainRadius = edgeRadius * 0.90f
        ensureThemePaints()

        if (!isAmbientMode) drawCachedBezel(canvas, edgeRadius) else drawAmbientBezel(canvas, edgeRadius)
        if (!isAmbientMode) drawBearingMarker(canvas, edgeRadius)

        if (isEasterEggModeActive && !isAmbientMode) {
            drawChaseScene(canvas)
            if (isFireworksActive) drawFireworks(canvas)
        } else {
            val decl = declDeg ?: 0f
            if (!isAmbientMode) canvas.withRotation(-magneticNeedleDeg) {
                drawNorthMarker(this, edgeRadius, magneticNeedlePaint)
                canvas.withRotation(-decl) {
                    drawNorthMarker(this, edgeRadius, trueNorthNeedlePaint)
                }
            }
            if (!isAmbientMode) {
                if (waypointArrived) {
                    drawHere(canvas, mainRadius)
                } else {
                    val trueHeading = wrap360(magneticNeedleDeg + decl)
                    waypointBearing?.let { wpBearing ->
                        canvas.withRotation(-(trueHeading - wpBearing)) {
                            drawGoToNeedle(this, mainRadius, goToNeedlePaint)
                        }
                    }
                }
                drawModeSymbol(canvas, mainRadius)
                drawBubbleLevel(canvas, mainRadius)
                drawAccuracyIndicator(canvas, mainRadius)
                if (bezelLocked) drawBezelLock(canvas, edgeRadius)
                if (holdProgress > 0f) drawHoldProgress(canvas, mainRadius)
            }
            drawReadouts(canvas)
            if (!isAmbientMode && sensorAccuracyLevel == SensorManager.SENSOR_STATUS_UNRELIABLE) {
                drawCalibrationWarning(canvas, mainRadius)
            }
        }

        if (showSecretText && !isAmbientMode) drawSecretTextOverlay(canvas)
    }

    private fun ensureThemePaints() {
        if (paintsTheme == currentThemeIndex && paintsAmbient == isAmbientMode && paintsLowBit == isLowBitAmbient) return
        paintsTheme = currentThemeIndex
        paintsAmbient = isAmbientMode
        paintsLowBit = isLowBitAmbient
        applyThemeColors()
    }

    private fun applyThemeColors() {
        if (isAmbientMode) {
            val ambientColor = Color.WHITE
            val ambientAntiAlias = !isLowBitAmbient
            bezelPaint.color = ambientColor
            bezelPaint.strokeWidth = 1f
            bezelPaint.isAntiAlias = ambientAntiAlias
            readoutPaint.color = ambientColor
            readoutPaint.isAntiAlias = ambientAntiAlias
            bezelLabelPaint.color = ambientColor
            bezelLabelPaint.isAntiAlias = ambientAntiAlias
            magneticReadoutPaint.color = ambientColor
            magneticReadoutPaint.isAntiAlias = ambientAntiAlias
            trueNorthReadoutPaint.color = ambientColor
            trueNorthReadoutPaint.isAntiAlias = ambientAntiAlias
            magneticNeedlePaint.color = ambientColor
            trueNorthNeedlePaint.color = ambientColor
            return
        }

        bezelPaint.isAntiAlias = true
        readoutPaint.isAntiAlias = true
        bezelLabelPaint.isAntiAlias = true
        magneticReadoutPaint.isAntiAlias = true
        trueNorthReadoutPaint.isAntiAlias = true

        val primary = when (currentThemeIndex) {
            1 -> Color.RED
            2 -> Color.GREEN
            else -> Color.WHITE
        }
        val accent = when (currentThemeIndex) {
            1 -> Color.RED
            2 -> Color.GREEN
            else -> colorAccentNormal
        }
        val nightTheme = currentThemeIndex != 0
        bezelPaint.color = primary
        bezelPaint.strokeWidth = 2f
        readoutPaint.color = primary
        bezelLabelPaint.color = primary
        magneticReadoutPaint.color = if (nightTheme) primary else Color.RED
        trueNorthReadoutPaint.color = if (nightTheme) primary else Color.BLUE
        magneticNeedlePaint.color = if (nightTheme) primary else Color.RED
        magneticNeedlePaint.style = Paint.Style.FILL
        trueNorthNeedlePaint.color = if (nightTheme) primary else Color.BLUE
        trueNorthNeedlePaint.style = if (nightTheme) Paint.Style.STROKE else Paint.Style.FILL
        trueNorthNeedlePaint.strokeWidth = 5f
        bearingMarkerPaint.color = accent
        catSymbolMagneticPaint.color = if (nightTheme) primary else Color.RED
        catSymbolTrueNorthPaint.color = if (nightTheme) primary else Color.BLUE
        bubbleLevelOutlinePaint.color = if (nightTheme) primary else Color.DKGRAY
        bubbleLevelBubblePaint.color = when (currentThemeIndex) {
            1 -> colorBubbleRed
            2 -> colorBubbleGreen
            else -> colorBubbleNormal
        }
        val needle = if (nightTheme) primary else Color.YELLOW
        goToNeedlePaint.color = needle
        herePaint.color = needle
        holdPaint.color = primary
        lockPaint.color = primary
        accuracyPaintThemed.color = primary
    }

    private fun drawAmbientBezel(canvas: Canvas, radius: Float) {
        for (angle in 0 until 360 step 90) {
            val tickInner = radius * 0.90f
            val rad = Math.toRadians(angle.toDouble()).toFloat()
            canvas.drawLine(
                radius * sin(rad),
                -radius * cos(rad),
                tickInner * sin(rad),
                -tickInner * cos(rad),
                bezelPaint,
            )
        }
    }

    private fun drawCalibrationWarning(canvas: Canvas, radius: Float) {
        warningPaint.apply {
            color = if (currentThemeIndex == 2) Color.GREEN else Color.RED
            textSize = 28f
            alpha = (127 + 128 * sin(SystemClock.elapsedRealtime() * 0.008f)).toInt().coerceIn(0, 255)
        }
        val f8Radius = radius * 0.08f
        val f8CenterY = -radius * 0.55f
        warningPaint.style = Paint.Style.STROKE
        warningPaint.strokeWidth = 3f
        canvas.drawCircle(-f8Radius, f8CenterY, f8Radius, warningPaint)
        canvas.drawCircle(f8Radius, f8CenterY, f8Radius, warningPaint)
        warningPaint.style = Paint.Style.FILL
        canvas.drawText("CALIBRATE (8)", 0f, -radius * 0.4f, warningPaint)
    }

    private fun drawNorthMarker(canvas: Canvas, radius: Float, paint: Paint) {
        val markerInnerY = -radius * 0.90f
        val markerHeight = radius * 0.08f
        val markerOuterY = markerInnerY - markerHeight
        val markerWidth = radius * 0.10f
        val path = scratchPath
        path.reset()
        path.moveTo(0f, markerOuterY)
        path.lineTo(-(markerWidth / 2f), markerInnerY)
        path.lineTo(markerWidth / 2f, markerInnerY)
        path.close()
        canvas.drawPath(path, paint)
    }

    private fun drawBearingMarker(canvas: Canvas, radius: Float) {
        val markerOuterY = -radius
        val markerHeight = radius * 0.1f
        val markerInnerY = markerOuterY + markerHeight
        val markerWidth = radius * 0.12f
        val path = scratchPath
        path.reset()
        path.moveTo(0f, markerOuterY)
        path.lineTo(-(markerWidth / 2f), markerInnerY)
        path.lineTo(markerWidth / 2f, markerInnerY)
        path.close()
        canvas.drawPath(path, bearingMarkerPaint)
    }

    private fun drawBezel(canvas: Canvas, radius: Float) {
        for (angle in 0 until 360 step 15) {
            val isMajor = (angle % 90) == 0
            val tickInner = if (isMajor) radius * 0.90f else radius * 0.95f
            val rad = Math.toRadians(angle.toDouble()).toFloat()
            canvas.drawLine(
                radius * sin(rad),
                -radius * cos(rad),
                tickInner * sin(rad),
                -tickInner * cos(rad),
                bezelPaint,
            )
        }
        val textRadius = radius * 0.80f
        for ((angle, label) in listOf(0 to "N", 90 to "E", 180 to "S", 270 to "W")) {
            val rad = Math.toRadians(angle.toDouble()).toFloat()
            bezelLabelPaint.getTextBounds(label, 0, label.length, tempTextBounds)
            val textHeightOffset = tempTextBounds.height() / 2f
            canvas.drawText(
                label,
                textRadius * sin(rad),
                (-textRadius * cos(rad)) + textHeightOffset,
                bezelLabelPaint,
            )
        }
    }

    private fun drawModeSymbol(canvas: Canvas, radius: Float) {
        val currentSymbol: String
        val currentPaint: Paint
        if (showTrueNorth) {
            currentSymbol = trueNorthSymbol
            currentPaint = catSymbolTrueNorthPaint
        } else {
            currentSymbol = magneticNorthSymbol
            currentPaint = catSymbolMagneticPaint
        }
        ensureModeSymbolMetrics(radius)
        val textHeight = if (showTrueNorth) trueSymbolHeight else magneticSymbolHeight
        val textWidth = if (showTrueNorth) trueSymbolWidth else magneticSymbolWidth
        val symbolBottom = if (showTrueNorth) trueSymbolBottom else magneticSymbolBottom
        val yOffset = (textHeight / 2f) - symbolBottom
        val symbolX = -radius * 0.60f
        val symbolY = 0f
        canvas.drawText(currentSymbol, symbolX, symbolY + yOffset, currentPaint)
        symbolBounds.set(
            symbolX - (textWidth / 2f) - symbolClickPadding,
            (symbolY + yOffset) - (textHeight / 2f) - symbolClickPadding,
            symbolX + (textWidth / 2f) + symbolClickPadding,
            (symbolY + yOffset) + (textHeight / 2f) + symbolClickPadding,
        )
    }

    private fun drawBubbleLevel(canvas: Canvas, radius: Float) {
        val levelCenterX = radius * 0.60f
        val levelCenterY = 0f
        val levelRadius = radius * 0.15f
        canvas.drawCircle(levelCenterX, levelCenterY, levelRadius, bubbleLevelOutlinePaint)
        val (bubbleOffsetX, bubbleOffsetY) = bubbleOffset(levelRadius)
        val bubbleRadius = levelRadius * 0.3f
        canvas.drawCircle(levelCenterX + bubbleOffsetX, levelCenterY + bubbleOffsetY, bubbleRadius, bubbleLevelBubblePaint)
    }

    private fun bubbleOffset(levelRadius: Float): Pair<Float, Float> {
        val maxAngleMap = 45f
        val rollRad = Math.toRadians(rollDeg.toDouble()).toFloat()
        val pitchRad = Math.toRadians(pitchDeg.toDouble()).toFloat()
        var bubbleOffsetX = -levelRadius * sin(rollRad) * (90f / maxAngleMap)
        var bubbleOffsetY = levelRadius * sin(pitchRad) * (90f / maxAngleMap)
        val totalOffset = hypot(bubbleOffsetX, bubbleOffsetY)
        val bubbleRadius = levelRadius * 0.3f
        if (totalOffset > (levelRadius - bubbleRadius) && totalOffset > 0f) {
            val scale = (levelRadius - bubbleRadius) / totalOffset
            bubbleOffsetX *= scale
            bubbleOffsetY *= scale
        }
        return bubbleOffsetX to bubbleOffsetY
    }

    private fun drawSecretTextOverlay(canvas: Canvas) {
        canvas.drawColor(Color.BLACK)
        secretTextPaint.getTextBounds(secretText, 0, secretText.length, tempTextBounds)
        val secretYOffset = (tempTextBounds.height() / 2f) - tempTextBounds.bottom
        canvas.drawText(secretText, 0f, secretYOffset - 50f, secretTextPaint)
        canvas.drawText(versionText, 0f, secretYOffset + 10f, versionTextPaint)
        canvas.drawText("Support: PayPal/Zelle/Interac", 0f, secretYOffset + 60f, donationTextPaint)
        canvas.drawText(donationEmail, 0f, secretYOffset + 90f, donationTextPaint)
    }

    private fun drawReadouts(canvas: Canvas) {
        refreshReadoutCache()
        val textHeight = readoutPaint.descent() - readoutPaint.ascent()
        val lineSpacing = textHeight * 1.05f
        val totalHeight = (readoutLines.size - 1) * lineSpacing
        var currentY = (-totalHeight / 2f) - readoutPaint.ascent()
        val brgPaint = if (showTrueNorth) trueNorthReadoutPaint else magneticReadoutPaint
        for (index in readoutLines.indices) {
            val paintToUse = if (index == 0) brgPaint else readoutPaint
            canvas.drawText(readoutLines[index], 0f, currentY, paintToUse)
            currentY += lineSpacing
        }
    }

    private fun drawGoToNeedle(canvas: Canvas, radius: Float, paint: Paint) {
        val inner = radius * 0.65f
        val outer = radius * 0.80f
        canvas.drawLine(0f, -inner, 0f, -outer, paint)
        val path = scratchPath
        path.reset()
        path.moveTo(0f, -outer - radius * 0.06f)
        path.lineTo(-radius * 0.045f, -outer + radius * 0.02f)
        path.lineTo(radius * 0.045f, -outer + radius * 0.02f)
        path.close()
        val previous = paint.style
        paint.style = Paint.Style.FILL
        canvas.drawPath(path, paint)
        paint.style = previous
    }

    private fun drawHere(canvas: Canvas, radius: Float) {
        canvas.drawText("HERE", 0f, -radius * 0.78f, herePaint)
    }

    private fun drawHoldProgress(canvas: Canvas, radius: Float) {
        val arc = radius * 0.50f
        holdOval.set(-arc, -arc, arc, arc)
        canvas.drawArc(holdOval, -90f, 360f * holdProgress, false, holdPaint)
    }

    private fun drawBezelLock(canvas: Canvas, radius: Float) {
        val cx = radius * 0.22f
        val cy = -radius * 0.78f
        val w = radius * 0.035f
        lockPaint.style = Paint.Style.STROKE
        lockPaint.strokeWidth = 3f
        canvas.drawArc(cx - w, cy - (w * 1.7f), cx + w, cy + (w * 0.2f), 180f, 180f, false, lockPaint)
        lockPaint.style = Paint.Style.FILL
        canvas.drawRoundRect(cx - w, cy, cx + w, cy + (w * 1.5f), 2f, 2f, lockPaint)
    }

    private fun drawAccuracyIndicator(canvas: Canvas, radius: Float) {
        val indicatorRadius = radius * 0.05f
        val indicatorX = radius * 0.60f
        val indicatorY = (radius * 0.15f) + (indicatorRadius * 2.5f)
        val paintToUse = if (currentThemeIndex == 0) {
            when (sensorAccuracyLevel) {
                SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> accuracyPaintHigh
                SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> accuracyPaintMedium
                SensorManager.SENSOR_STATUS_ACCURACY_LOW -> accuracyPaintLow
                else -> accuracyPaintUnreliable
            }
        } else {
            accuracyPaintThemed.alpha = when (sensorAccuracyLevel) {
                SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> 255
                SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> 190
                SensorManager.SENSOR_STATUS_ACCURACY_LOW -> 110
                else -> 70
            }
            accuracyPaintThemed
        }
        canvas.drawCircle(indicatorX, indicatorY, indicatorRadius, paintToUse)
    }

    private fun drawChaseScene(canvas: Canvas) {
        val fireworksMidPoint = fireworksDurationMs / 3f
        val currentPlayTime = (fireworksAnimator?.currentPlayTime ?: 0L).toFloat()
        val drawSymbols = !isFireworksActive || currentPlayTime < fireworksMidPoint ||
            currentPlayTime > (fireworksDurationMs - fireworksMidPoint)
        if (!drawSymbols) return

        val currentCatSymbol: String
        val currentCatPaint: Paint
        if (showTrueNorth) {
            currentCatSymbol = trueNorthSymbol
            currentCatPaint = catSymbolTrueNorthPaint
        } else {
            currentCatSymbol = magneticNorthSymbol
            currentCatPaint = catSymbolMagneticPaint
        }
        currentCatPaint.getTextBounds(currentCatSymbol, 0, currentCatSymbol.length, tempTextBounds)
        val catYOffset = (tempTextBounds.height() / 2f) - tempTextBounds.bottom
        squirrelPaint.getTextBounds(squirrelSymbol, 0, squirrelSymbol.length, tempTextBounds)
        val squirrelYOffset = (tempTextBounds.height() / 2f) - tempTextBounds.bottom
        canvas.drawText(currentCatSymbol, catPositionX, catPositionY + catYOffset, currentCatPaint)
        canvas.drawText(squirrelSymbol, squirrelPositionX, squirrelPositionY + squirrelYOffset, squirrelPaint)
    }

    private fun drawFireworks(canvas: Canvas) {
        if (!isFireworksActive || fireworksParticles.isEmpty()) return
        for (particle in fireworksParticles) {
            fireworksParticlePaint.color = particle.color
            fireworksParticlePaint.alpha = particle.alpha
            val sparkle = 1f + (0.3f * sin(SystemClock.elapsedRealtime() * 0.02f))
            val radius = (fireworksParticlePaint.strokeWidth / 2f) * sparkle
            canvas.drawCircle(particle.x, particle.y, radius, fireworksParticlePaint)
        }
    }

    private fun updateChase(dt: Float) {
        val radius = chaseRadius()
        if (radius <= 0f) return
        val (targetX, targetY) = catTarget(radius)
        if (hypot(targetX - catPositionX, targetY - catPositionY) > 2f) {
            lastCatMoveTimeMs = SystemClock.elapsedRealtime()
        }
        catPositionX = targetX
        catPositionY = targetY
        if (isCaught) {
            squirrelPositionX = catPositionX
            squirrelPositionY = catPositionY
            return
        }
        val deltaX = catPositionX - squirrelPositionX
        val deltaY = catPositionY - squirrelPositionY
        val distance = hypot(deltaX, deltaY)
        if (distance < catchThresholdPx) {
            isCaught = true
            squirrelPositionX = catPositionX
            squirrelPositionY = catPositionY
            performHapticFeedback(HapticFeedbackConstants.REJECT)
            startFireworksAnimation(catPositionX, catPositionY)
            return
        }
        val stillFor = SystemClock.elapsedRealtime() - lastCatMoveTimeMs
        if (stillFor > catMoveTimeoutMs && distance > 0f) {
            val closure = 1f - exp(-dt / 3.3f)
            squirrelPositionX += deltaX * closure
            squirrelPositionY += deltaY * closure
        }
    }

    private fun chaseRadius(): Float {
        if (width == 0 || height == 0) return 0f
        val edge = min(width, height) / 2f
        return edge * 0.90f * 0.90f
    }

    private fun catTarget(chaseRadius: Float): Pair<Float, Float> {
        val maxAngleMap = 45f
        val rollRad = Math.toRadians(rollDeg.toDouble()).toFloat()
        val pitchRad = Math.toRadians(pitchDeg.toDouble()).toFloat()
        var x = -chaseRadius * sin(rollRad) * (90f / maxAngleMap)
        var y = chaseRadius * sin(pitchRad) * (90f / maxAngleMap)
        val offset = hypot(x, y)
        if (offset > chaseRadius && offset > 0f) {
            val scale = chaseRadius / offset
            x *= scale
            y *= scale
        }
        return x to y
    }

    private fun toggleBearingReference() {
        showTrueNorth = !showTrueNorth
        val cardTurn = referenceSwitchCardTurn(showTrueNorth, declDeg ?: 0f)
        if (cardTurn != 0f) {
            bezelAngle.add(cardTurn)
            afterBezelTargetChanged()
        }
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        notifyFaceChanged()
        invalidate()
    }

    private fun afterBezelTargetChanged() {
        if (isAmbientMode || !isShown) {
            bezelAngle.snap()
            publishDrawn()
            invalidate()
            return
        }
        postMotionFrame()
    }

    private fun postMotionFrame() {
        if (motionPosted || isAmbientMode) return
        motionPosted = true
        postOnAnimation(motionRunnable)
    }

    private fun onMotionFrame() {
        motionPosted = false
        val now = System.nanoTime()
        val dt = if (lastFrameNanos == 0L) {
            1f / 60f
        } else {
            ((now - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        }
        lastFrameNanos = now
        val moving = stepMotion(dt)
        publishDrawn()
        invalidate()
        if (moving && isShown && !isAmbientMode) postMotionFrame() else lastFrameNanos = 0L
    }

    private fun stepMotion(dt: Float): Boolean {
        val bezelMoving = bezelAngle.step(dt)
        if (bezelMoving) {
            bezelGliding = true
        } else if (bezelGliding) {
            bezelGliding = false
            bezelAngle.rebase()
            notifyFaceChanged()
        }
        val chasing = isEasterEggModeActive && !isAmbientMode
        if (chasing) updateChase(dt)
        return bezelMoving || chasing
    }

    private fun publishDrawn() {
        bezelRotationDeg = wrap360(bezelAngle.value)
    }

    private fun stopMotion(snap: Boolean) {
        motionPosted = false
        removeCallbacks(motionRunnable)
        lastFrameNanos = 0L
        if (!snap) return
        bezelAngle.snap()
        publishDrawn()
    }

    private fun needsCalibrationPulse(): Boolean {
        return isAttachedToWindow && !isAmbientMode && !isEasterEggModeActive &&
            sensorAccuracyLevel == SensorManager.SENSOR_STATUS_UNRELIABLE
    }

    private fun postCalibrationPulse() {
        if (calibrationPulsePosted || !needsCalibrationPulse()) return
        calibrationPulsePosted = true
        postOnAnimationDelayed(calibrationPulse, 120L)
    }

    private fun stopCalibrationPulse() {
        removeCallbacks(calibrationPulse)
        calibrationPulsePosted = false
    }

    private fun drawCachedBezel(canvas: Canvas, radius: Float) {
        if (radius <= 1f) return
        val bitmap = bezelBitmapFor(radius)
        val bitmapCx = bitmap.width / 2f
        val bitmapCy = bitmap.height / 2f
        bezelDrawMatrix.setTranslate(-bitmapCx, -bitmapCy)
        bezelDrawMatrix.postScale(1f / bezelCacheScale, 1f / bezelCacheScale)
        bezelDrawMatrix.postRotate(bezelRotationDeg)
        canvas.drawBitmap(bitmap, bezelDrawMatrix, bezelBitmapPaint)
    }

    private fun bezelBitmapFor(radius: Float): Bitmap {
        val cached = bezelBitmap
        if (cached != null && !cached.isRecycled && bezelCacheRadius == radius && bezelCacheTheme == currentThemeIndex) {
            return cached
        }
        val diameter = ceil((radius + bezelCachePad) * 2f * bezelCacheScale).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(diameter, diameter, Bitmap.Config.ARGB_8888)
        bitmap.density = resources.displayMetrics.densityDpi
        val cacheCanvas = Canvas(bitmap)
        cacheCanvas.translate(diameter / 2f, diameter / 2f)
        cacheCanvas.scale(bezelCacheScale, bezelCacheScale)
        drawBezel(cacheCanvas, radius)
        val previous = bezelBitmap
        bezelBitmap = bitmap
        bezelCacheRadius = radius
        bezelCacheTheme = currentThemeIndex
        if (previous != null) releaseBezelBitmap(previous)
        return bitmap
    }

    private fun recycleBezelBitmap() {
        val bitmap = bezelBitmap ?: return
        bezelBitmap = null
        bezelCacheRadius = Float.NaN
        bezelCacheTheme = Int.MIN_VALUE
        releaseBezelBitmap(bitmap)
    }

    private fun releaseBezelBitmap(bitmap: Bitmap) {
        if (bitmap.isRecycled) return
        if (!isAttachedToWindow) {
            bitmap.recycle()
            return
        }
        post {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    private fun refreshReadoutCache() {
        val bearing = bezelBearing(bezelRotationDeg)
        if (bearing.toBits() != cachedBearingBits || showTrueNorth != cachedBrgTrue) {
            cachedBearingBits = bearing.toBits()
            cachedBrgTrue = showTrueNorth
            readoutLines[0] = courseReadout("BRG", bearing, showTrueNorth)
        }
        val heading = if (hasHeading && !isAmbientMode) {
            displayedHeading(magneticNeedleDeg, showTrueNorth, declDeg ?: 0f)
        } else {
            null
        }
        val headingKey = headingKey(heading, showTrueNorth)
        if (headingKey != cachedHeadingKey) {
            cachedHeadingKey = headingKey
            readoutLines[1] = courseReadout("HDG", heading, showTrueNorth)
        }
        updateOptionalReadout(2, speedKmh, cachedSpeedKnown, cachedSpeedBits, ::speedReadout) { known, bits ->
            cachedSpeedKnown = known
            cachedSpeedBits = bits
        }
        updateOptionalReadout(3, altitudeM, cachedAltKnown, cachedAltBits, ::altitudeReadout) { known, bits ->
            cachedAltKnown = known
            cachedAltBits = bits
        }
        if (localTime != cachedLocal || readoutLines[4].isEmpty()) {
            cachedLocal = localTime
            readoutLines[4] = "Loc: $localTime"
        }
        updateOptionalReadout(5, declDeg, cachedDeclKnown, cachedDeclBits, ::declinationReadout) { known, bits ->
            cachedDeclKnown = known
            cachedDeclBits = bits
        }
        if (latStr != cachedLat || readoutLines[6].isEmpty()) {
            cachedLat = latStr
            readoutLines[6] = "Lat: $latStr"
        }
        if (lonStr != cachedLon || readoutLines[7].isEmpty()) {
            cachedLon = lonStr
            readoutLines[7] = "Lon: $lonStr"
        }
    }

    private fun updateOptionalReadout(
        index: Int,
        value: Float?,
        known: Boolean,
        bits: Int,
        format: (Float?) -> String,
        store: (Boolean, Int) -> Unit,
    ) {
        val missing = value == null || value.isNaN()
        if (missing) {
            if (known || readoutLines[index].isEmpty()) {
                store(false, 0)
                readoutLines[index] = format(null)
            }
            return
        }
        val valueBits = value.toBits()
        if (!known || valueBits != bits) {
            store(true, valueBits)
            readoutLines[index] = format(value)
        }
    }

    private fun headingKey(heading: Float?, trueNorth: Boolean): Int {
        if (heading == null) return if (trueNorth) -2 else -1
        return roundedBearing(heading) + if (trueNorth) 1_000 else 0
    }

    private fun ensureModeSymbolMetrics(radius: Float) {
        if (modeSymbolRadius == radius) return
        modeSymbolRadius = radius
        catSymbolMagneticPaint.getTextBounds(magneticNorthSymbol, 0, magneticNorthSymbol.length, tempTextBounds)
        magneticSymbolHeight = tempTextBounds.height().toFloat()
        magneticSymbolBottom = tempTextBounds.bottom.toFloat()
        magneticSymbolWidth = catSymbolMagneticPaint.measureText(magneticNorthSymbol)
        catSymbolTrueNorthPaint.getTextBounds(trueNorthSymbol, 0, trueNorthSymbol.length, tempTextBounds)
        trueSymbolHeight = tempTextBounds.height().toFloat()
        trueSymbolBottom = tempTextBounds.bottom.toFloat()
        trueSymbolWidth = catSymbolTrueNorthPaint.measureText(trueNorthSymbol)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        modeSymbolRadius = -1f
        recycleBezelBitmap()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        postCalibrationPulse()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility != VISIBLE) stopMotion(snap = true)
    }

    override fun onDetachedFromWindow() {
        stopMotion(snap = true)
        stopCalibrationPulse()
        recycleBezelBitmap()
        super.onDetachedFromWindow()
        pauseChaseAudio()
        mediaPlayer?.release()
        mediaPlayer = null
        interactionHandler.removeCallbacksAndMessages(null)
        longPressRunnable = null
        singleTapRunnable = null
        fireworksAnimator?.cancel()
        fireworksAnimator = null
    }

    private data class FireworkParticle(
        var x: Float,
        var y: Float,
        var velocityX: Float,
        var velocityY: Float,
        val color: Int,
        var alpha: Int = 255,
        var life: Float = 1f,
    )
}
