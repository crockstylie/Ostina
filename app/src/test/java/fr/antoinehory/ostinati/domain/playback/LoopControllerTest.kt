package fr.antoinehory.ostinati.domain.playback

import fr.antoinehory.ostinati.domain.model.RehearsalSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LoopControllerTest {

    @Test
    fun measureTap_createsSortedRangeEvenWhenTappedBackwards() {
        val controller = LoopController()
        val afterA = controller.onMeasureTap(7, totalMeasures = 16)
        assertEquals(7, afterA.pendingStartMeasure)
        assertNull(afterA.activeLoop)

        val afterB = controller.onMeasureTap(3, totalMeasures = 16)
        assertNull(afterB.pendingStartMeasure)
        assertNotNull(afterB.activeLoop)
        assertEquals(3, afterB.activeLoop?.startMeasureIndex)
        assertEquals(7, afterB.activeLoop?.endMeasureIndex)
    }

    @Test
    fun measureTap_retappingPendingA_cancelsSelection() {
        val controller = LoopController()
        val afterA = controller.onMeasureTap(4, totalMeasures = 16)
        assertEquals(4, afterA.pendingStartMeasure)
        assertNull(afterA.activeLoop)

        val afterCancel = controller.onMeasureTap(4, totalMeasures = 16)
        assertNull(afterCancel.pendingStartMeasure)
        assertNull(afterCancel.activeLoop)
    }

    @Test
    fun selectSection_andWholeScore_setExpectedRanges() {
        val controller = LoopController()
        val section = RehearsalSection(label = "Refrain", startMeasureIndex = 8, endMeasureIndex = 15)

        val s1 = controller.selectSection(section, totalMeasures = 32)
        assertEquals(8, s1.activeLoop?.startMeasureIndex)
        assertEquals(15, s1.activeLoop?.endMeasureIndex)
        assertEquals("Refrain", s1.activeLoop?.label)

        val s2 = controller.selectWholeScore(totalMeasures = 24)
        assertEquals(0, s2.activeLoop?.startMeasureIndex)
        assertEquals(23, s2.activeLoop?.endMeasureIndex)
    }

    @Test
    fun namedLoops_canBeSavedActivatedAndRemoved() {
        val controller = LoopController()
        controller.setLoopMeasures(2, 5, totalMeasures = 20)
        controller.saveActiveLoop(id = "l1", name = "Passage dur")
        controller.clearLoop()
        assertNull(controller.state.activeLoop)
        assertEquals(1, controller.state.namedLoops.size)

        controller.activateNamedLoop("l1")
        assertEquals(2, controller.state.activeLoop?.startMeasureIndex)
        assertEquals(5, controller.state.activeLoop?.endMeasureIndex)
        assertEquals("Passage dur", controller.state.activeLoop?.label)

        controller.removeNamedLoop("l1")
        assertEquals(0, controller.state.namedLoops.size)
    }

    @Test
    fun speedTrainer_incrementsTempoAfterPassesPerStep_andClampsAtTarget() {
        val controller = LoopController()
        controller.setLoopMeasures(0, 3, totalMeasures = 16)
        controller.configureSpeedTrainer(
            SpeedTrainerConfig(
                enabled = true,
                startRatio = 0.85f,
                targetRatio = 1.00f,
                stepRatio = 0.05f,
                passesPerStep = 2
            )
        )
        assertEquals(0.85f, controller.state.currentTempoRatio, 0.001f)

        // Pass 1 -> stays 0.85
        assertEquals(0.85f, controller.onLoopIterationCompleted(), 0.001f)
        // Pass 2 -> advances to 0.90
        assertEquals(0.90f, controller.onLoopIterationCompleted(), 0.001f)
        // Pass 3 -> stays 0.90
        assertEquals(0.90f, controller.onLoopIterationCompleted(), 0.001f)
        // Pass 4 -> advances to 0.95
        assertEquals(0.95f, controller.onLoopIterationCompleted(), 0.001f)
        // Pass 5 -> stays 0.95
        assertEquals(0.95f, controller.onLoopIterationCompleted(), 0.001f)
        // Pass 6 -> advances to 1.00
        assertEquals(1.00f, controller.onLoopIterationCompleted(), 0.001f)
        // Pass 7 & 8 -> clamped at 1.00
        assertEquals(1.00f, controller.onLoopIterationCompleted(), 0.001f)
        assertEquals(1.00f, controller.onLoopIterationCompleted(), 0.001f)

        controller.resetSpeedTrainer()
        assertEquals(0.85f, controller.state.currentTempoRatio, 0.001f)
        assertEquals(0, controller.state.completedIterations)
    }
}
