package com.roboexpo.navigator.domain.positioning

import com.roboexpo.navigator.data.model.GraphEdge
import com.roboexpo.navigator.data.model.VenueGraph
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/** Current map-matched position and its uncertainty. Heading is degrees clockwise from north. */
data class PositionEstimate(
    val xMetres: Double,
    val yMetres: Double,
    val headingDegrees: Double,
    val confidence: Double,
    val source: PositionSource,
    val uncertaintyMetres: Double,
    val snap: GraphPositionSnap,
)

/** Source used to produce the current position estimate. */
enum class PositionSource {
    QR,
    MANUAL,
    PDR,
    FUSED,
}

/** Sensor data required by PDR and fusion, exposed independently of Android APIs. */
sealed interface MotionSensorEvent {
    data class Availability(
        val stepSensorAvailable: Boolean,
        val accelerometerFallbackAvailable: Boolean,
        val headingSensorAvailable: Boolean,
    ) : MotionSensorEvent

    data object StepDetected : MotionSensorEvent

    data class AccelerationSample(
        val xMetresPerSecondSquared: Float,
        val yMetresPerSecondSquared: Float,
        val zMetresPerSecondSquared: Float,
        val timestampNanos: Long,
    ) : MotionSensorEvent

    data class HeadingChanged(val headingDegrees: Double) : MotionSensorEvent
}

/** Provides lifecycle-bound motion sensor events. */
interface MotionSensorProvider {
    fun observe(): kotlinx.coroutines.flow.Flow<MotionSensorEvent>
}

/** Position state and operations used by QR, manual, motion, and Wi-Fi providers. */
interface PositioningEngine {
    val estimates: StateFlow<PositionEstimate?>

    fun anchor(graph: VenueGraph, nodeId: String, source: PositionSource)

    fun updateHeading(headingDegrees: Double)

    fun onStepDetected()

    fun correctWithWifi(estimate: WifiPositionEstimate)

    fun snapToWifiAnchor(graph: VenueGraph, nodeId: String)

    fun setStepLengthMetres(stepLengthMetres: Double)
}

/** Converts heading and step-length calibration into a map-coordinate displacement. */
class PdrEngine(
    initialStepLengthMetres: Double = DEFAULT_STEP_LENGTH_METRES,
) {
    var stepLengthMetres: Double = initialStepLengthMetres
        private set

    init {
        require(initialStepLengthMetres in MIN_STEP_LENGTH_METRES..MAX_STEP_LENGTH_METRES) {
            "Step length must be between $MIN_STEP_LENGTH_METRES and $MAX_STEP_LENGTH_METRES metres."
        }
    }

    fun calibrate(stepLengthMetres: Double) {
        require(stepLengthMetres in MIN_STEP_LENGTH_METRES..MAX_STEP_LENGTH_METRES) {
            "Step length must be between $MIN_STEP_LENGTH_METRES and $MAX_STEP_LENGTH_METRES metres."
        }
        this.stepLengthMetres = stepLengthMetres
    }

    fun displacement(headingDegrees: Double): Pair<Double, Double> {
        require(headingDegrees.isFinite()) { "Heading must be finite." }
        val radians = Math.toRadians(headingDegrees)
        return sin(radians) * stepLengthMetres to -cos(radians) * stepLengthMetres
    }

    companion object {
        const val DEFAULT_STEP_LENGTH_METRES = 0.36
        const val MIN_STEP_LENGTH_METRES = 0.35
        const val MAX_STEP_LENGTH_METRES = 1.4
    }
}

/** Detects walking steps from filtered accelerometer peaks when a step detector is absent. */
class AccelerometerPeakDetector {
    private var gravityMagnitude = STANDARD_GRAVITY
    private var filteredLinearAcceleration = 0.0
    private var previousFiltered = 0.0
    private var beforePreviousFiltered = 0.0
    private var lastStepTimestampNanos = Long.MIN_VALUE
    private var initialized = false

    fun addSample(x: Float, y: Float, z: Float, timestampNanos: Long): Boolean {
        val magnitude = sqrt((x * x + y * y + z * z).toDouble())
        if (!initialized) {
            gravityMagnitude = magnitude
            initialized = true
        } else {
            gravityMagnitude =
                GRAVITY_LOW_PASS_ALPHA * gravityMagnitude + (1.0 - GRAVITY_LOW_PASS_ALPHA) * magnitude
        }
        val linearAcceleration = magnitude - gravityMagnitude
        filteredLinearAcceleration =
            ACCELERATION_LOW_PASS_ALPHA * filteredLinearAcceleration +
            (1.0 - ACCELERATION_LOW_PASS_ALPHA) * linearAcceleration

        val isPeak = previousFiltered > beforePreviousFiltered &&
            previousFiltered >= filteredLinearAcceleration &&
            previousFiltered >= MIN_STEP_PEAK_ACCELERATION
        val outsideRefractoryPeriod = lastStepTimestampNanos == Long.MIN_VALUE ||
            timestampNanos - lastStepTimestampNanos >= STEP_REFRACTORY_NANOS
        beforePreviousFiltered = previousFiltered
        previousFiltered = filteredLinearAcceleration

        if (!isPeak || !outsideRefractoryPeriod) return false
        lastStepTimestampNanos = timestampNanos
        return true
    }

    private companion object {
        const val STANDARD_GRAVITY = 9.80665
        const val GRAVITY_LOW_PASS_ALPHA = 0.9
        const val ACCELERATION_LOW_PASS_ALPHA = 0.65
        const val MIN_STEP_PEAK_ACCELERATION = 0.55
        const val STEP_REFRACTORY_NANOS = 350_000_000L
    }
}

/** Complementary fusion of hard anchors, PDR displacement, and bounded Wi-Fi corrections. */
class FusionEngine @Inject constructor() : PositioningEngine {
    private val mutableEstimates = kotlinx.coroutines.flow.MutableStateFlow<PositionEstimate?>(null)
    override val estimates: StateFlow<PositionEstimate?> = mutableEstimates
    private val pdrEngine = PdrEngine()
    private var graph: VenueGraph? = null
    private var currentSnap: GraphPositionSnap? = null

    @Synchronized
    override fun anchor(graph: VenueGraph, nodeId: String, source: PositionSource) {
        require(source == PositionSource.QR || source == PositionSource.MANUAL) {
            "Only QR and manual fixes can set a hard position anchor."
        }
        val node = graph.nodes[nodeId] ?: throw IllegalArgumentException("Unknown position anchor '$nodeId'.")
        val snap = GraphPositionSnap(
            xMetres = node.xMetres,
            yMetres = node.yMetres,
            distanceMetres = 0.0,
            edgeFromNodeId = node.id,
            edgeToNodeId = node.id,
            edgeFraction = 0.0,
            nodeId = node.id,
        )
        this.graph = graph
        currentSnap = snap
        mutableEstimates.value = PositionEstimate(
            xMetres = node.xMetres,
            yMetres = node.yMetres,
            headingDegrees = mutableEstimates.value?.headingDegrees ?: DEFAULT_HEADING_DEGREES,
            confidence = FULL_CONFIDENCE,
            source = source,
            uncertaintyMetres = 0.0,
            snap = snap,
        )
    }

    @Synchronized
    override fun updateHeading(headingDegrees: Double) {
        require(headingDegrees.isFinite()) { "Heading must be finite." }
        val current = mutableEstimates.value ?: return
        val normalized = ((headingDegrees % FULL_CIRCLE_DEGREES) + FULL_CIRCLE_DEGREES) % FULL_CIRCLE_DEGREES
        mutableEstimates.value = current.copy(headingDegrees = normalized)
    }

    @Synchronized
    override fun onStepDetected() {
        val current = mutableEstimates.value ?: return
        val activeGraph = graph ?: return
        val snap = currentSnap ?: return
        val (deltaX, deltaY) = pdrEngine.displacement(current.headingDegrees)
        val targetX = current.xMetres + deltaX
        val targetY = current.yMetres + deltaY
        val nextSnap = GraphConstrainedMotionMatcher.advance(
            graph = activeGraph,
            current = snap,
            targetXMetres = targetX,
            targetYMetres = targetY,
            headingDegrees = current.headingDegrees,
            maxTravelMetres = pdrEngine.stepLengthMetres,
        )
        currentSnap = nextSnap
        mutableEstimates.value = current.copy(
            xMetres = nextSnap.xMetres,
            yMetres = nextSnap.yMetres,
            confidence = (current.confidence - PDR_CONFIDENCE_DECAY).coerceAtLeast(MIN_PDR_CONFIDENCE),
            source = PositionSource.PDR,
            uncertaintyMetres = current.uncertaintyMetres + pdrEngine.stepLengthMetres * STEP_UNCERTAINTY_RATIO,
            snap = nextSnap,
        )
    }

    @Synchronized
    override fun correctWithWifi(estimate: WifiPositionEstimate) {
        val current = mutableEstimates.value ?: return
        val activeGraph = graph ?: return
        val snap = currentSnap ?: return
        if (estimate.confidence < MIN_WIFI_CONFIDENCE) return

        val gain = (MAX_WIFI_CORRECTION_GAIN * estimate.confidence).coerceIn(
            MIN_WIFI_CORRECTION_GAIN,
            MAX_WIFI_CORRECTION_GAIN,
        )
        val targetX = current.xMetres + (estimate.xMetres - current.xMetres) * gain
        val targetY = current.yMetres + (estimate.yMetres - current.yMetres) * gain
        val corrected = GraphConstrainedMotionMatcher.advance(
            graph = activeGraph,
            current = snap,
            targetXMetres = targetX,
            targetYMetres = targetY,
            headingDegrees = null,
            maxTravelMetres = MAX_WIFI_CORRECTION_DISTANCE_METRES,
        )
        currentSnap = corrected
        mutableEstimates.value = current.copy(
            xMetres = corrected.xMetres,
            yMetres = corrected.yMetres,
            confidence = (current.confidence * (1.0 - gain) + estimate.confidence * gain).coerceIn(
                MIN_PDR_CONFIDENCE,
                FULL_CONFIDENCE,
            ),
            source = PositionSource.FUSED,
            uncertaintyMetres = (current.uncertaintyMetres * (1.0 - gain)).coerceAtLeast(MIN_UNCERTAINTY_METRES),
            snap = corrected,
        )
    }

    @Synchronized
    override fun snapToWifiAnchor(graph: VenueGraph, nodeId: String) {
        val node = graph.nodes[nodeId] ?: throw IllegalArgumentException("Unknown Wi-Fi anchor '$nodeId'.")
        val snap = GraphPositionSnap(
            xMetres = node.xMetres,
            yMetres = node.yMetres,
            distanceMetres = 0.0,
            edgeFromNodeId = node.id,
            edgeToNodeId = node.id,
            edgeFraction = 0.0,
            nodeId = node.id,
        )
        this.graph = graph
        currentSnap = snap
        mutableEstimates.value = PositionEstimate(
            xMetres = node.xMetres,
            yMetres = node.yMetres,
            headingDegrees = mutableEstimates.value?.headingDegrees ?: DEFAULT_HEADING_DEGREES,
            confidence = FULL_CONFIDENCE,
            source = PositionSource.FUSED,
            uncertaintyMetres = 0.0,
            snap = snap,
        )
    }

    @Synchronized
    override fun setStepLengthMetres(stepLengthMetres: Double) {
        pdrEngine.calibrate(stepLengthMetres)
    }

    companion object {
        private const val DEFAULT_HEADING_DEGREES = 0.0
        private const val FULL_CIRCLE_DEGREES = 360.0
        private const val FULL_CONFIDENCE = 1.0
        private const val PDR_CONFIDENCE_DECAY = 0.012
        private const val MIN_PDR_CONFIDENCE = 0.25
        private const val STEP_UNCERTAINTY_RATIO = 0.15
        const val MIN_WIFI_CONFIDENCE = 0.2
        private const val MAX_WIFI_CORRECTION_GAIN = 0.3
        private const val MIN_WIFI_CORRECTION_GAIN = 0.05
        private const val MAX_WIFI_CORRECTION_DISTANCE_METRES = 1.5
        private const val MIN_UNCERTAINTY_METRES = 0.2
    }
}

/** Moves a map-matched position only over its current edge and directly connected edges. */
object GraphConstrainedMotionMatcher {
    fun advance(
        graph: VenueGraph,
        current: GraphPositionSnap,
        targetXMetres: Double,
        targetYMetres: Double,
        headingDegrees: Double?,
        maxTravelMetres: Double,
    ): GraphPositionSnap {
        require(targetXMetres.isFinite() && targetYMetres.isFinite()) { "Target coordinates must be finite." }
        require(headingDegrees == null || headingDegrees.isFinite()) { "Heading must be finite." }
        require(maxTravelMetres >= 0.0 && maxTravelMetres.isFinite()) {
            "Travel limit must be finite and non-negative."
        }
        val candidates = graph.edges.mapNotNull { edge ->
            val projectedFraction = projectFraction(graph, edge, targetXMetres, targetYMetres)
            buildPath(graph, current, edge, projectedFraction)?.let { path ->
                val finalSnap = advanceAlongPath(graph, path, maxTravelMetres)
                val positionError = hypot(targetXMetres - finalSnap.xMetres, targetYMetres - finalSnap.yMetres)
                val firstHeading = path.segments.firstNotNullOfOrNull { segment ->
                    val start = pointOnEdge(graph, segment.edge, segment.startFraction)
                    val end = pointOnEdge(graph, segment.edge, segment.endFraction)
                    if (start == end) null else headingBetween(start, end)
                }
                val directionPenalty = if (headingDegrees == null) {
                    0.0
                } else {
                    firstHeading?.let {
                        headingDifferenceDegrees(it, headingDegrees) * HEADING_PENALTY_METRES_PER_DEGREE
                    } ?: 0.0
                }
                finalSnap.copy(distanceMetres = positionError) to (positionError + directionPenalty)
            }
        }
        return candidates.minByOrNull { it.second }?.first ?: current
    }

    private fun buildPath(
        graph: VenueGraph,
        current: GraphPositionSnap,
        targetEdge: GraphEdge,
        targetFraction: Double,
    ): MotionPath? {
        if (current.nodeId != null) {
            val startFraction = when (current.nodeId) {
                targetEdge.fromId -> 0.0
                targetEdge.toId -> 1.0
                else -> return null
            }
            return MotionPath(listOf(MotionSegment(targetEdge, startFraction, targetFraction)))
        }
        if (
            current.edgeFromNodeId == targetEdge.fromId &&
            current.edgeToNodeId == targetEdge.toId
        ) {
            return MotionPath(listOf(MotionSegment(targetEdge, current.edgeFraction, targetFraction)))
        }

        val currentEdge = graph.edges.firstOrNull {
            it.fromId == current.edgeFromNodeId && it.toId == current.edgeToNodeId
        } ?: return null
        val sharedNodeId = listOf(currentEdge.fromId, currentEdge.toId)
            .firstOrNull { it == targetEdge.fromId || it == targetEdge.toId }
            ?: return null
        val currentEndpointFraction = if (sharedNodeId == currentEdge.fromId) 0.0 else 1.0
        val targetEndpointFraction = if (sharedNodeId == targetEdge.fromId) 0.0 else 1.0
        return MotionPath(
            listOf(
                MotionSegment(currentEdge, current.edgeFraction, currentEndpointFraction),
                MotionSegment(targetEdge, targetEndpointFraction, targetFraction),
            ),
        )
    }

    private fun advanceAlongPath(
        graph: VenueGraph,
        path: MotionPath,
        maxTravelMetres: Double,
    ): GraphPositionSnap {
        var remaining = maxTravelMetres
        var lastSnap: GraphPositionSnap? = null
        path.segments.forEach { segment ->
            val segmentLength = segment.edge.distanceMetres *
                kotlin.math.abs(segment.endFraction - segment.startFraction)
            if (segmentLength == 0.0) return@forEach
            val fractionOfSegment = if (remaining >= segmentLength) {
                remaining -= segmentLength
                1.0
            } else {
                val progress = remaining / segmentLength
                remaining = 0.0
                progress
            }
            val fraction = segment.startFraction + (segment.endFraction - segment.startFraction) * fractionOfSegment
            lastSnap = snapOnEdge(graph, segment.edge, fraction)
            if (fractionOfSegment < 1.0) return lastSnap
        }
        return lastSnap ?: path.segments.lastOrNull()?.let { snapOnEdge(graph, it.edge, it.endFraction) }
            ?: throw IllegalStateException("A constrained motion path must contain an edge.")
    }

    private fun projectFraction(
        graph: VenueGraph,
        edge: GraphEdge,
        xMetres: Double,
        yMetres: Double,
    ): Double {
        val from = graph.nodes.getValue(edge.fromId)
        val to = graph.nodes.getValue(edge.toId)
        val dx = to.xMetres - from.xMetres
        val dy = to.yMetres - from.yMetres
        val lengthSquared = dx * dx + dy * dy
        if (lengthSquared == 0.0) return 0.0
        return (((xMetres - from.xMetres) * dx + (yMetres - from.yMetres) * dy) / lengthSquared)
            .coerceIn(0.0, 1.0)
    }

    private fun pointOnEdge(graph: VenueGraph, edge: GraphEdge, fraction: Double): PositionPoint {
        val from = graph.nodes.getValue(edge.fromId)
        val to = graph.nodes.getValue(edge.toId)
        return PositionPoint(
            from.xMetres + (to.xMetres - from.xMetres) * fraction,
            from.yMetres + (to.yMetres - from.yMetres) * fraction,
        )
    }

    private fun snapOnEdge(graph: VenueGraph, edge: GraphEdge, fraction: Double): GraphPositionSnap {
        val point = pointOnEdge(graph, edge, fraction)
        val nodeId = when {
            fraction <= ENDPOINT_FRACTION_EPSILON -> edge.fromId
            fraction >= 1.0 - ENDPOINT_FRACTION_EPSILON -> edge.toId
            else -> null
        }
        return GraphPositionSnap(
            xMetres = point.xMetres,
            yMetres = point.yMetres,
            distanceMetres = 0.0,
            edgeFromNodeId = edge.fromId,
            edgeToNodeId = edge.toId,
            edgeFraction = fraction,
            nodeId = nodeId,
        )
    }

    private fun headingBetween(from: PositionPoint, to: PositionPoint): Double =
        ((Math.toDegrees(atan2(to.xMetres - from.xMetres, from.yMetres - to.yMetres)) + FULL_CIRCLE_DEGREES) %
            FULL_CIRCLE_DEGREES)

    private fun headingDifferenceDegrees(first: Double, second: Double): Double {
        val difference = kotlin.math.abs(first - second) % FULL_CIRCLE_DEGREES
        return minOf(difference, FULL_CIRCLE_DEGREES - difference)
    }

    private data class MotionPath(val segments: List<MotionSegment>)

    private data class MotionSegment(
        val edge: GraphEdge,
        val startFraction: Double,
        val endFraction: Double,
    )

    private data class PositionPoint(val xMetres: Double, val yMetres: Double)

    private const val FULL_CIRCLE_DEGREES = 360.0
    private const val ENDPOINT_FRACTION_EPSILON = 1e-6
    private const val HEADING_PENALTY_METRES_PER_DEGREE = 0.002
}
