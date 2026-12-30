package com.example.data.game

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Precision-safe world coordinates for large streamed worlds.
 *
 * X/Z use signed 1 km cells plus normalized local offsets. Keep these values
 * as doubles/cells and convert to floats only after rebasing near the camera.
 */
class WorldPosition private constructor(
    val cellX: Long,
    val cellZ: Long,
    val localX: Double,
    val yMeters: Double,
    val localZ: Double
) {
    init {
        require(localX.isFinite() && localX >= 0.0 && localX < CELL_METERS)
        require(localZ.isFinite() && localZ >= 0.0 && localZ < CELL_METERS)
        require(yMeters.isFinite())
    }

    fun translated(deltaX: Double, deltaY: Double, deltaZ: Double): WorldPosition {
        require(deltaX.isFinite() && deltaY.isFinite() && deltaZ.isFinite())
        return fromCell(
            cellX = cellX,
            localX = localX + deltaX,
            yMeters = yMeters + deltaY,
            cellZ = cellZ,
            localZ = localZ + deltaZ
        )
    }

    /**
     * Returns a nearby coordinate relative to the supplied origin, or null
     * outside the requested cell radius. Never cast global coordinates to float.
     */
    fun relativeTo(origin: WorldOrigin, maxCellDelta: Long = 2L): RelativeWorldPosition? {
        require(maxCellDelta >= 0L)
        val deltaCellX = try {
            Math.subtractExact(cellX, origin.cellX)
        } catch (_: ArithmeticException) {
            return null
        }
        val deltaCellZ = try {
            Math.subtractExact(cellZ, origin.cellZ)
        } catch (_: ArithmeticException) {
            return null
        }
        if (deltaCellX < -maxCellDelta || deltaCellX > maxCellDelta) return null
        if (deltaCellZ < -maxCellDelta || deltaCellZ > maxCellDelta) return null

        return RelativeWorldPosition(
            xMeters = deltaCellX.toDouble() * CELL_METERS + localX - origin.localX,
            yMeters = yMeters - origin.yMeters,
            zMeters = deltaCellZ.toDouble() * CELL_METERS + localZ - origin.localZ
        )
    }

    companion object {
        const val CELL_METERS: Double = 1_000.0

        fun fromMeters(xMeters: Double, yMeters: Double, zMeters: Double): WorldPosition {
            require(xMeters.isFinite() && yMeters.isFinite() && zMeters.isFinite())
            val xCellAsDouble = floor(xMeters / CELL_METERS)
            val zCellAsDouble = floor(zMeters / CELL_METERS)
            val xCell = checkedCellIndex(xCellAsDouble)
            val zCell = checkedCellIndex(zCellAsDouble)
            return fromCell(
                cellX = xCell,
                localX = xMeters - xCellAsDouble * CELL_METERS,
                yMeters = yMeters,
                cellZ = zCell,
                localZ = zMeters - zCellAsDouble * CELL_METERS
            )
        }

        fun fromCell(
            cellX: Long,
            localX: Double,
            yMeters: Double,
            cellZ: Long,
            localZ: Double
        ): WorldPosition {
            require(yMeters.isFinite())
            val normalizedX = normalizeAxis(cellX, localX)
            val normalizedZ = normalizeAxis(cellZ, localZ)
            return WorldPosition(
                cellX = normalizedX.first,
                cellZ = normalizedZ.first,
                localX = normalizedX.second,
                yMeters = yMeters,
                localZ = normalizedZ.second
            )
        }

        private fun checkedCellIndex(value: Double): Long {
            require(value.isFinite())
            // Long.MAX_VALUE rounds up to 2^63 as a Double, so use a strict upper bound.
            require(value >= Long.MIN_VALUE.toDouble() && value < Long.MAX_VALUE.toDouble()) {
                "World coordinate exceeds the supported cell-index range."
            }
            return value.toLong()
        }

        private fun normalizeAxis(cell: Long, offsetMeters: Double): Pair<Long, Double> {
            require(offsetMeters.isFinite())
            val shiftAsDouble = floor(offsetMeters / CELL_METERS)
            val shift = checkedCellIndex(shiftAsDouble)
            var normalizedCell = Math.addExact(cell, shift)
            var normalizedOffset = offsetMeters - shiftAsDouble * CELL_METERS

            if (normalizedOffset < 0.0) {
                normalizedCell = Math.subtractExact(normalizedCell, 1L)
                normalizedOffset += CELL_METERS
            }
            if (normalizedOffset >= CELL_METERS) {
                normalizedCell = Math.addExact(normalizedCell, 1L)
                normalizedOffset -= CELL_METERS
            }
            if (normalizedOffset == 0.0) normalizedOffset = 0.0
            require(normalizedOffset.isFinite() && normalizedOffset >= 0.0 && normalizedOffset < CELL_METERS) {
                "Could not normalize world-cell offset."
            }
            return normalizedCell to normalizedOffset
        }
    }
}

data class WorldOrigin(
    val cellX: Long,
    val cellZ: Long,
    val localX: Double = 0.0,
    val yMeters: Double = 0.0,
    val localZ: Double = 0.0
) {
    init {
        require(localX.isFinite() && localX >= 0.0 && localX < WorldPosition.CELL_METERS)
        require(localZ.isFinite() && localZ >= 0.0 && localZ < WorldPosition.CELL_METERS)
        require(yMeters.isFinite())
    }

    companion object {
        fun at(position: WorldPosition): WorldOrigin = WorldOrigin(
            cellX = position.cellX,
            cellZ = position.cellZ,
            localX = position.localX,
            yMeters = position.yMeters,
            localZ = position.localZ
        )
    }
}

data class RelativeWorldPosition(
    val xMeters: Double,
    val yMeters: Double,
    val zMeters: Double
) {
    fun toRenderPosition(maxAbsMeters: Double = 4_000.0): RenderWorldPosition {
        require(maxAbsMeters.isFinite() && maxAbsMeters > 0.0)
        require(xMeters.isFinite() && yMeters.isFinite() && zMeters.isFinite())
        require(abs(xMeters) <= maxAbsMeters && abs(yMeters) <= maxAbsMeters && abs(zMeters) <= maxAbsMeters) {
            "Position is outside the safe render-relative range."
        }
        return RenderWorldPosition(xMeters.toFloat(), yMeters.toFloat(), zMeters.toFloat())
    }
}

data class RenderWorldPosition(val x: Float, val y: Float, val z: Float)

/**
 * Signed Q16.16 arithmetic. Overflow and division-by-zero fail explicitly.
 * This is a scalar primitive, not a complete deterministic physics solver.
 */
@JvmInline
value class FixedQ16 private constructor(val raw: Int) {
    operator fun plus(other: FixedQ16): FixedQ16 =
        fromRaw(Math.addExact(raw, other.raw))

    operator fun minus(other: FixedQ16): FixedQ16 =
        fromRaw(Math.subtractExact(raw, other.raw))

    operator fun times(other: FixedQ16): FixedQ16 {
        val scaled = (raw.toLong() * other.raw.toLong()) / SCALE_LONG
        return fromCheckedLong(scaled)
    }

    operator fun div(other: FixedQ16): FixedQ16 {
        require(other.raw != 0) { "Fixed-point division by zero." }
        val scaled = (raw.toLong() shl FRACTION_BITS) / other.raw.toLong()
        return fromCheckedLong(scaled)
    }

    operator fun unaryMinus(): FixedQ16 = fromRaw(Math.negateExact(raw))

    fun toDouble(): Double = raw.toDouble() / SCALE_DOUBLE

    companion object {
        private const val FRACTION_BITS = 16
        private const val SCALE_LONG = 1L shl FRACTION_BITS
        private const val SCALE_DOUBLE = 65_536.0

        val ZERO: FixedQ16 = FixedQ16(0)
        val ONE: FixedQ16 = FixedQ16(1 shl FRACTION_BITS)

        fun fromRaw(raw: Int): FixedQ16 = FixedQ16(raw)

        /** Rounds half away from zero and rejects values outside Q16.16 range. */
        fun of(value: Double): FixedQ16 {
            require(value.isFinite())
            val scaled = value * SCALE_DOUBLE
            require(scaled >= Int.MIN_VALUE.toDouble() && scaled <= Int.MAX_VALUE.toDouble()) {
                "Value is outside the Q16.16 range."
            }
            val rounded = if (scaled >= 0.0) floor(scaled + 0.5) else ceil(scaled - 0.5)
            require(rounded >= Int.MIN_VALUE.toDouble() && rounded <= Int.MAX_VALUE.toDouble())
            return FixedQ16(rounded.toInt())
        }

        private fun fromCheckedLong(value: Long): FixedQ16 {
            require(value >= Int.MIN_VALUE.toLong() && value <= Int.MAX_VALUE.toLong()) {
                "Q16.16 arithmetic overflow."
            }
            return FixedQ16(value.toInt())
        }
    }
}

data class FixedStepFrame(
    val executedSteps: Int,
    val totalTick: Long,
    val interpolationAlpha: Double,
    val droppedElapsedNanos: Long
)

/**
 * Bounded fixed-step clock. It caps frame stalls and catch-up work to avoid
 * the spiral of death on low-entry devices; discarded time is observable.
 */
class FixedStepClock(
    val stepNanos: Long = 16_666_667L,
    val maxStepsPerFrame: Int = 4,
    val maxFrameDeltaNanos: Long = 250_000_000L
) {
    private var accumulatorNanos: Long = 0L
    var totalTick: Long = 0L
        private set

    init {
        require(stepNanos > 0L)
        require(maxStepsPerFrame in 1..8)
        require(maxFrameDeltaNanos >= stepNanos && maxFrameDeltaNanos <= 10_000_000_000L)
    }

    fun advance(frameDeltaNanos: Long): FixedStepFrame {
        require(frameDeltaNanos >= 0L) { "Frame delta cannot be negative." }
        val acceptedDelta = minOf(frameDeltaNanos, maxFrameDeltaNanos)
        val unacceptedDelta = frameDeltaNanos - acceptedDelta
        val pending = Math.addExact(accumulatorNanos, acceptedDelta)
        val dueSteps = pending / stepNanos
        val executed = minOf(dueSteps, maxStepsPerFrame.toLong()).toInt()
        totalTick = Math.addExact(totalTick, executed.toLong())

        val remainderAfterExecution = pending - executed.toLong() * stepNanos
        val droppedBacklog = remainderAfterExecution - (remainderAfterExecution % stepNanos)
        accumulatorNanos = remainderAfterExecution % stepNanos

        return FixedStepFrame(
            executedSteps = executed,
            totalTick = totalTick,
            interpolationAlpha = accumulatorNanos.toDouble() / stepNanos.toDouble(),
            droppedElapsedNanos = saturatingAdd(unacceptedDelta, droppedBacklog)
        )
    }

    companion object {
        fun forPolicy(policy: MobileExecutionPolicy): FixedStepClock {
            val hz = policy.targetSimulationHz
            val step = (1_000_000_000L + hz - 1L) / hz.toLong()
            return FixedStepClock(stepNanos = step, maxStepsPerFrame = policy.maxCatchUpSteps)
        }

        private fun saturatingAdd(left: Long, right: Long): Long =
            if (Long.MAX_VALUE - left < right) Long.MAX_VALUE else left + right
    }
}

/**
 * Reproducible SplitMix64 stream for simulation and procedural content.
 * This is not cryptographic; never use it for credentials or security tokens.
 */
class DeterministicRandom(seed: Long) {
    private var state: Long = seed

    fun nextLong(): Long {
        state += -7046029254386353131L
        var value = state
        value = (value xor (value ushr 30)) * -4658895280553007687L
        value = (value xor (value ushr 27)) * -7723592293110705685L
        return value xor (value ushr 31)
    }

    fun nextInt(boundExclusive: Int): Int {
        require(boundExclusive > 0)
        return ((nextLong() ushr 1) % boundExclusive.toLong()).toInt()
    }

    fun nextUnitDouble(): Double =
        (nextLong() ushr 11).toDouble() * (1.0 / 9_007_199_254_740_992.0)

    fun snapshotState(): Long = state

    fun restoreState(snapshot: Long) {
        state = snapshot
    }
}

/**
 * Device-derived workload ceilings for a future task scheduler.
 * This policy does not create threads or launch jobs itself.
 */
data class MobileExecutionPolicy private constructor(
    val workerCount: Int,
    val maxQueuedJobs: Int,
    val targetSimulationHz: Int,
    val maxCatchUpSteps: Int
) {
    init {
        require(workerCount in 1..4)
        require(maxQueuedJobs in workerCount..32)
        require(targetSimulationHz in 30..60)
        require(maxCatchUpSteps in 1..4)
    }

    companion object {
        fun forDevice(availableProcessors: Int, lowRamDevice: Boolean): MobileExecutionPolicy {
            val cores = availableProcessors.coerceAtLeast(1)
            val ceiling = if (lowRamDevice) 2 else 4
            val workers = (cores - 1).coerceAtLeast(1).coerceAtMost(ceiling)
            return MobileExecutionPolicy(
                workerCount = workers,
                maxQueuedJobs = (workers * 8).coerceAtMost(32),
                targetSimulationHz = if (lowRamDevice) 30 else 60,
                maxCatchUpSteps = if (lowRamDevice) 2 else 4
            )
        }
    }
}

enum class EngineMemoryPool(val weightPercent: Int) {
    TEXTURES(30),
    MESHES(20),
    AUDIO(8),
    WORLD_STATE(20),
    SCRIPTS(7),
    TRANSIENT(15)
}

/**
 * Logical engine-managed heap budget. Native/GPU/driver/other-process memory
 * is not included, and this type is not an allocator or automatic evictor.
 */
data class EngineMemoryBudget private constructor(
    val budgetBytes: Long,
    val byPoolBytes: Map<EngineMemoryPool, Long>
) {
    companion object {
        private const val LOW_RAM_CAP_BYTES = 64L * 1024L * 1024L
        private const val STANDARD_CAP_BYTES = 192L * 1024L * 1024L

        fun forHeap(maxHeapBytes: Long, lowRamDevice: Boolean): EngineMemoryBudget {
            require(maxHeapBytes > 0L)
            val deviceCap = if (lowRamDevice) LOW_RAM_CAP_BYTES else STANDARD_CAP_BYTES
            val budget = minOf(maxHeapBytes / 4L, deviceCap)
            val pools = EngineMemoryPool.entries.associateWith { pool ->
                (budget / 100L) * pool.weightPercent.toLong() +
                    ((budget % 100L) * pool.weightPercent.toLong()) / 100L
            }
            return EngineMemoryBudget(budgetBytes = budget, byPoolBytes = pools)
        }
    }
}

data class EngineMemorySnapshot(
    val totalUsedBytes: Long,
    val usedByPoolBytes: Map<EngineMemoryPool, Long>,
    val limitByPoolBytes: Map<EngineMemoryPool, Long>
)

/**
 * Thread-safe logical reservation ledger. Owners must release reservations;
 * automatic LRU eviction and real resource lifetime management are future work.
 */
class EngineMemoryLedger(private val budget: EngineMemoryBudget) {
    private val lock = Any()
    private val used = EngineMemoryPool.entries.associateWith { 0L }.toMutableMap()

    fun tryReserve(pool: EngineMemoryPool, bytes: Long): Boolean {
        require(bytes >= 0L)
        return synchronized(lock) {
            val current = used.getValue(pool)
            val limit = budget.byPoolBytes.getValue(pool)
            if (bytes > limit - current) {
                false
            } else {
                used[pool] = current + bytes
                true
            }
        }
    }

    fun release(pool: EngineMemoryPool, bytes: Long) {
        require(bytes >= 0L)
        synchronized(lock) {
            val current = used.getValue(pool)
            check(bytes <= current) { "Cannot release more memory than is currently reserved." }
            used[pool] = current - bytes
        }
    }

    fun snapshot(): EngineMemorySnapshot = synchronized(lock) {
        val copied = used.toMap()
        EngineMemorySnapshot(
            totalUsedBytes = copied.values.sum(),
            usedByPoolBytes = copied,
            limitByPoolBytes = budget.byPoolBytes.toMap()
        )
    }
}
