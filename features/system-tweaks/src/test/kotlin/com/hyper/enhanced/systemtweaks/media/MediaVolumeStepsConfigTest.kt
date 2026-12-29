package com.hyper.enhanced.systemtweaks.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaVolumeStepsConfigTest {

    @Test
    fun parseFromJson_handlesBlankAndMalformedInputsWithSafeDefaults() {
        val fromNull = MediaVolumeStepsConfig.parseFromJson(null)
        assertTrue(fromNull.globalEnabled)
        assertTrue(fromNull.systemMasterEnabled)
        assertFalse(fromNull.enabled)
        assertEquals(30, fromNull.effectiveSteps)
        assertTrue(fromNull.syncControlCenter)
        assertFalse(fromNull.isSystemEffective)
        assertFalse(fromNull.isControlCenterEffective)

        val fromMalformed = MediaVolumeStepsConfig.parseFromJson("not-json")
        assertFalse(fromMalformed.isSystemEffective)
        assertEquals(30, fromMalformed.effectiveSteps)
    }

    @Test
    fun parseFromJson_enforcesThreeLayerGatingAndSanitizesSteps() {
        val enabledJson = """
            {
              "globalEnabled": true,
              "systemMasterEnabled": true,
              "systemMediaVolumeStepsEnabled": true,
              "systemMediaVolumeSteps": 50,
              "systemMediaVolumeSyncControlCenter": true
            }
        """.trimIndent()
        val active = MediaVolumeStepsConfig.parseFromJson(enabledJson)
        assertTrue(active.isSystemEffective)
        assertTrue(active.isControlCenterEffective)
        assertEquals(50, active.effectiveSteps)

        val globalOff = MediaVolumeStepsConfig.parseFromJson(
            enabledJson.replace("\"globalEnabled\": true", "\"globalEnabled\": false")
        )
        assertFalse(globalOff.isSystemEffective)
        assertFalse(globalOff.isControlCenterEffective)

        val masterOff = MediaVolumeStepsConfig.parseFromJson(
            enabledJson.replace("\"systemMasterEnabled\": true", "\"systemMasterEnabled\": false")
        )
        assertFalse(masterOff.isSystemEffective)
        assertFalse(masterOff.isControlCenterEffective)

        val syncOff = MediaVolumeStepsConfig.parseFromJson(
            enabledJson.replace("\"systemMediaVolumeSyncControlCenter\": true", "\"systemMediaVolumeSyncControlCenter\": false")
        )
        assertTrue(syncOff.isSystemEffective)
        assertFalse(syncOff.isControlCenterEffective)

        val invalidSteps = MediaVolumeStepsConfig.parseFromJson(
            enabledJson.replace("\"systemMediaVolumeSteps\": 50", "\"systemMediaVolumeSteps\": 42")
        )
        assertEquals(MediaVolumeStepsSpec.DEFAULT_STEPS, invalidSteps.effectiveSteps)
    }

    @Test
    fun computeMusicVolumeStep_returnsExactDivisorsForHyperOs4() {
        val expected = mapOf(
            15 to 10,
            25 to 6,
            30 to 5,
            50 to 3,
            75 to 2,
            150 to 1
        )
        for ((steps, expectedStep) in expected) {
            val actual = MediaVolumeStepsSpec.computeMusicVolumeStep(
                maxVolume = 150,
                targetSteps = steps,
                originalStep = 10
            )
            assertEquals("steps=$steps", expectedStep, actual)
        }
    }

    @Test
    fun computeMusicVolumeStep_preservesOriginalOnCtsOrSmallMaxVolume() {
        assertEquals(1, MediaVolumeStepsSpec.computeMusicVolumeStep(150, 50, originalStep = 1))
        assertEquals(1, MediaVolumeStepsSpec.computeMusicVolumeStep(15, 50, originalStep = 1))
        assertEquals(2, MediaVolumeStepsSpec.computeMusicVolumeStep(15, 50, originalStep = 2))
        assertEquals(10, MediaVolumeStepsSpec.computeMusicVolumeStep(150, 15, originalStep = 10))
        // Unsupported step falls back to default 30 -> 150 / 30 = 5
        assertEquals(5, MediaVolumeStepsSpec.computeMusicVolumeStep(150, 99, originalStep = 10))
    }

    @Test
    fun computeControlCenterSliderKeyStep_switchesCleanlyBetweenCustomAndStock() {
        assertEquals(
            5000,
            MediaVolumeStepsSpec.computeControlCenterSliderKeyStep(
                sliderMaxValue = 150000,
                targetSteps = 30,
                enabled = true
            )
        )
        assertEquals(
            1000,
            MediaVolumeStepsSpec.computeControlCenterSliderKeyStep(
                sliderMaxValue = 150000,
                targetSteps = 150,
                enabled = true
            )
        )
        assertEquals(
            10000,
            MediaVolumeStepsSpec.computeControlCenterSliderKeyStep(
                sliderMaxValue = 150000,
                targetSteps = 50,
                enabled = false,
                fallbackSteps = 15
            )
        )
        assertEquals(
            0,
            MediaVolumeStepsSpec.computeControlCenterSliderKeyStep(
                sliderMaxValue = 0,
                targetSteps = 30,
                enabled = true
            )
        )
    }
}
