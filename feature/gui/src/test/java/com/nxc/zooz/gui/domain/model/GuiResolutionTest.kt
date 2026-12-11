package com.nxc.zooz.gui.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class GuiResolutionTest {

    @Test
    fun calculateTargetResolution_presetMode_returnsPresetDimensions() {
        val (w, h) = GuiResolution.calculateTargetResolution(1080, 2340, GuiResolution.HD)
        assertEquals(1280, w)
        assertEquals(720, h)
    }

    @Test
    fun calculateTargetResolution_autoPortrait_calculatesProportionalShortSide720() {
        // Portrait display 1080x2340 -> ratio 2340/1080 = 2.1666...
        // shortSide = minOf(720, 1080) = 720
        // h = (720 * 2340 / 1080) = 1560
        // (1560 / 4) * 4 = 1560
        val (w, h) = GuiResolution.calculateTargetResolution(1080, 2340, GuiResolution.AUTO)
        assertEquals(720, w)
        assertEquals(1560, h)
    }

    @Test
    fun calculateTargetResolution_autoLandscape_calculatesProportionalShortSide720() {
        // Landscape display 2340x1080
        // shortSide = 720
        // w = (720 * 2340 / 1080) = 1560
        val (w, h) = GuiResolution.calculateTargetResolution(2340, 1080, GuiResolution.AUTO)
        assertEquals(1560, w)
        assertEquals(720, h)
    }

    @Test
    fun calculateTargetResolution_zeroOrNegativeViewport_returnsDefault1280x720() {
        val (w, h) = GuiResolution.calculateTargetResolution(0, 0, GuiResolution.AUTO)
        assertEquals(1280, w)
        assertEquals(720, h)
    }

    @Test
    fun calculateTargetResolution_roundingToMultipleOfFour() {
        // Viewport 1080 x 2341 -> raw H = 720 * 2341 / 1080 = 1560.666 -> 1560
        val (w, h) = GuiResolution.calculateTargetResolution(1080, 2341, GuiResolution.AUTO)
        assertEquals(0, w % 4)
        assertEquals(0, h % 4)
    }
}
