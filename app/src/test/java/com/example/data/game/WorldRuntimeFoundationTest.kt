package com.example.data.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorldRuntimeFoundationTest {

    @Test
    fun worldCoordinatesNormalizeAcrossPositiveAndNegativeCells() {
        val position = WorldPosition.fromMeters(-1.0, 25.0, 1_001.0)
        assertEquals(-1L, position.cellX)
        assertEquals(999.0, position.localX, 0.0)
        assertEquals(1L, position.cellZ)
        assertEquals(1.0, position.localZ, 0.0)
        assertEquals(25.0, position.yMeters, 0.0)
    }

    @Test
    fun originRebasingReturnsNearbyCoordinatesAndRejectsDistantCells() {
        val near = WorldPosition.fromCell(3L, 250.0, 8.0, -2L, 750.0)
        val relative = near.relativeTo(WorldOrigin(2L, -1L), maxCellDelta = 2L)
        assertNotNull(relative)
        assertEquals(1_250.0, relative!!.xMeters, 0.0)
        assertEquals(8.0, relative.yMeters, 0.0)
        assertEquals(-250.0, relative.zMeters, 0.0)

        val distant = WorldPosition.fromCell(10L, 0.0, 0.0, 0L, 0.0)
        assertNull(distant.relativeTo(WorldOrigin(0L, 0L)))
    }

    @Test
    fun originRebasingSubtractsOriginLocalOffsetAndHeight() {
        val originPosition = WorldPosition.fromCell(3L, 250.0, 10.0, -2L, 750.0)
        val origin = WorldOrigin.at(originPosition)

        val atOrigin = originPosition.relativeTo(origin)
        assertNotNull(atOrigin)
        assertEquals(0.0, atOrigin!!.xMeters, 0.0)
        assertEquals(0.0, atOrigin.yMeters, 0.0)
        assertEquals(0.0, atOrigin.zMeters, 0.0)

        val nearby = WorldPosition.fromCell(4L, 400.0, 15.0, -1L, 900.0)
        val relative = nearby.relativeTo(origin)
        assertNotNull(relative)
        assertEquals(1_150.0, relative!!.xMeters, 0.0)
        assertEquals(5.0, relative.yMeters, 0.0)
        assertEquals(1_150.0, relative.zMeters, 0.0)
    }

    @Test
    fun translatingWorldPositionCrossesCellBoundaries() {
        val start = WorldPosition.fromCell(0L, 1.0, 3.0, 0L, 999.0)
        val moved = start.translated(deltaX = -2.0, deltaY = 4.0, deltaZ = 2.0)
        assertEquals(-1L, moved.cellX)
        assertEquals(999.0, moved.localX, 0.0)
        assertEquals(1L, moved.cellZ)
        assertEquals(1.0, moved.localZ, 0.0)
        assertEquals(7.0, moved.yMeters, 0.0)
    }

    @Test
    fun worldCoordinatesRejectNonFiniteValuesAndCellOverflow() {
        expectIllegalArgument { WorldPosition.fromMeters(Double.NaN, 0.0, 0.0) }
        expectArithmetic { WorldPosition.fromCell(Long.MAX_VALUE, 1_000.0, 0.0, 0L, 0.0) }
        expectArithmetic { WorldPosition.fromCell(Long.MIN_VALUE, -1.0, 0.0, 0L, 0.0) }
    }

    @Test
    fun rendererFloatConversionRequiresNearbyRebasedCoordinates() {
        val render = RelativeWorldPosition(10.0, 2.0, -25.0).toRenderPosition()
        assertEquals(10.0f, render.x, 0.0f)
        assertEquals(2.0f, render.y, 0.0f)
        assertEquals(-25.0f, render.z, 0.0f)
        expectIllegalArgument { RelativeWorldPosition(5_000.0, 0.0, 0.0).toRenderPosition() }
    }

    @Test
    fun q16Point16ArithmeticUsesFixedIntegerRepresentation() {
        val oneAndHalf = FixedQ16.of(1.5)
        val two = FixedQ16.of(2.0)
        assertEquals(98_304, oneAndHalf.raw)
        assertEquals(3.0, (oneAndHalf * two).toDouble(), 0.0)
        assertEquals(0.75, (oneAndHalf / two).toDouble(), 0.0)
        assertEquals(3.5, (oneAndHalf + two).toDouble(), 0.0)
        assertEquals(0.5, (two - oneAndHalf).toDouble(), 0.0)
    }

    @Test
    fun q16Point16RejectsDivisionByZeroAndOverflow() {
        expectIllegalArgument { FixedQ16.ONE / FixedQ16.ZERO }
        expectIllegalArgument { FixedQ16.of(Double.NaN) }
        expectIllegalArgument { FixedQ16.of(40_000.0) }
        expectArithmetic { FixedQ16.fromRaw(Int.MAX_VALUE) + FixedQ16.ONE }
        expectArithmetic { -FixedQ16.fromRaw(Int.MIN_VALUE) }
    }

    @Test
    fun fixedStepClockProducesStableTicksForTheSameElapsedSequence() {
        val first = FixedStepClock()
        val second = FixedStepClock()
        val deltas = listOf(8_333_334L, 8_333_333L, 16_666_667L, 33_333_334L)
        val firstFrames = deltas.map(first::advance)
        val secondFrames = deltas.map(second::advance)

        assertEquals(firstFrames, secondFrames)
        assertEquals(4L, first.totalTick)
        assertTrue(firstFrames.all { it.interpolationAlpha >= 0.0 && it.interpolationAlpha < 1.0 })
    }

    @Test
    fun fixedStepClockBoundsCatchUpAndReportsDroppedTime() {
        val clock = FixedStepClock()
        val frame = clock.advance(1_000_000_000L)
        assertEquals(4, frame.executedSteps)
        assertEquals(4L, frame.totalTick)
        assertTrue(frame.droppedElapsedNanos > 0L)
        assertTrue(frame.interpolationAlpha >= 0.0 && frame.interpolationAlpha < 1.0)
        expectIllegalArgument { clock.advance(-1L) }
    }

    @Test
    fun seededRandomStreamsAreReproducibleAndRestorable() {
        val first = DeterministicRandom(1234L)
        val second = DeterministicRandom(1234L)
        repeat(20) { assertEquals(first.nextLong(), second.nextLong()) }

        val state = first.snapshotState()
        val expected = first.nextLong()
        first.restoreState(state)
        assertEquals(expected, first.nextLong())

        repeat(100) { assertTrue(first.nextInt(7) in 0 until 7) }
        repeat(100) { assertTrue(first.nextUnitDouble() >= 0.0 && first.nextUnitDouble() < 1.0) }
    }

    @Test
    fun lowRamPolicyCapsWorkersQueuesAndSimulationRate() {
        val lowRam = MobileExecutionPolicy.forDevice(availableProcessors = 8, lowRamDevice = true)
        assertEquals(2, lowRam.workerCount)
        assertEquals(16, lowRam.maxQueuedJobs)
        assertEquals(30, lowRam.targetSimulationHz)
        assertEquals(2, lowRam.maxCatchUpSteps)

        val singleCore = MobileExecutionPolicy.forDevice(availableProcessors = 1, lowRamDevice = false)
        assertEquals(1, singleCore.workerCount)
        assertEquals(60, singleCore.targetSimulationHz)
    }

    @Test
    fun fixedStepClockCanUseTheDevicePolicy() {
        val policy = MobileExecutionPolicy.forDevice(availableProcessors = 4, lowRamDevice = true)
        val clock = FixedStepClock.forPolicy(policy)
        assertEquals(33_333_334L, clock.stepNanos)
        assertEquals(2, clock.maxStepsPerFrame)
    }

    @Test
    fun engineBudgetIsAConservativeFractionOfTheManagedHeap() {
        val budget = EngineMemoryBudget.forHeap(256L * 1024L * 1024L, lowRamDevice = true)
        assertEquals(64L * 1024L * 1024L, budget.budgetBytes)
        assertTrue(budget.byPoolBytes.values.sum() <= budget.budgetBytes)
        assertEquals(100, EngineMemoryPool.entries.sumOf { it.weightPercent })
    }

    @Test
    fun memoryLedgerPreventsOverReservationAndSupportsRelease() {
        val budget = EngineMemoryBudget.forHeap(128L * 1024L * 1024L, lowRamDevice = true)
        val ledger = EngineMemoryLedger(budget)
        val limit = budget.byPoolBytes.getValue(EngineMemoryPool.TEXTURES)

        assertTrue(ledger.tryReserve(EngineMemoryPool.TEXTURES, limit))
        assertFalse(ledger.tryReserve(EngineMemoryPool.TEXTURES, 1L))
        assertEquals(limit, ledger.snapshot().totalUsedBytes)

        ledger.release(EngineMemoryPool.TEXTURES, limit)
        assertEquals(0L, ledger.snapshot().totalUsedBytes)
        expectIllegalState { ledger.release(EngineMemoryPool.TEXTURES, 1L) }
    }

    @Test
    fun memoryLedgerRejectsNegativeReservations() {
        val ledger = EngineMemoryLedger(
            EngineMemoryBudget.forHeap(128L * 1024L * 1024L, lowRamDevice = false)
        )
        expectIllegalArgument { ledger.tryReserve(EngineMemoryPool.AUDIO, -1L) }
        expectIllegalArgument { ledger.release(EngineMemoryPool.AUDIO, -1L) }
    }

    private fun expectIllegalArgument(block: () -> Unit) {
        var thrown = false
        try {
            block()
        } catch (_: IllegalArgumentException) {
            thrown = true
        }
        assertTrue("Expected IllegalArgumentException", thrown)
    }

    private fun expectIllegalState(block: () -> Unit) {
        var thrown = false
        try {
            block()
        } catch (_: IllegalStateException) {
            thrown = true
        }
        assertTrue("Expected IllegalStateException", thrown)
    }

    private fun expectArithmetic(block: () -> Unit) {
        var thrown = false
        try {
            block()
        } catch (_: ArithmeticException) {
            thrown = true
        }
        assertTrue("Expected ArithmeticException", thrown)
    }
}
