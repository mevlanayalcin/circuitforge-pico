package com.bedirai.circuitforge

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CircuitEngineTest {

    @Test fun ledNominalOhmsLaw() {
        val a = CircuitEngine.analyze(CircuitPreset.LED_LIMITER, 5.0, 220.0, true)
        assertEquals(3.0 / 220.0 * 1000.0, a.currentMa, 0.01)
        assertEquals(2.0, a.ledDropV, 0.001)
        assertEquals(3.0, a.resistorDropV, 0.001)
        assertEquals(0.0, a.kvlResidualV, 1e-6)
        assertFalse(a.isOverload)
        assertEquals("NOMINAL", a.safetyStatus)
    }

    @Test fun ledOvercurrentDetected() {
        val a = CircuitEngine.analyze(CircuitPreset.LED_LIMITER, 12.0, 100.0, true)
        assertEquals(100.0, a.currentMa, 0.01)
        assertEquals(1000.0, a.resistorPowerMw, 0.1)
        assertTrue(a.isOverload)
        assertEquals("THERMAL OVERLOAD", a.safetyStatus)
    }

    @Test fun ledOvercurrentBeforeThermal() {
        val a = CircuitEngine.analyze(CircuitPreset.LED_LIMITER, 6.0, 100.0, true)
        assertEquals(40.0, a.currentMa, 0.01)
        assertEquals(160.0, a.resistorPowerMw, 0.1)
        assertTrue(a.isOverload)
        assertEquals("LED OVERCURRENT", a.safetyStatus)
    }

    @Test fun ledPowerOffZeroCurrent() {
        val a = CircuitEngine.analyze(CircuitPreset.LED_LIMITER, 5.0, 220.0, false)
        assertEquals(0.0, a.currentMa, 1e-9)
        assertEquals(0.0, a.resistorPowerMw, 1e-9)
        assertFalse(a.isOverload)
        assertEquals("STANDBY (OFF)", a.safetyStatus)
    }

    @Test fun ledBelowForwardThreshold() {
        val a = CircuitEngine.analyze(CircuitPreset.LED_LIMITER, 1.5, 220.0, true)
        assertEquals(0.0, a.currentMa, 1e-9)
        assertEquals("BELOW VF THRESHOLD", a.safetyStatus)
    }

    @Test fun rcLowPassTimeConstantAndCutoff() {
        val a = CircuitEngine.analyze(CircuitPreset.RC_LOWPASS, 5.0, 1000.0, true)
        assertEquals(10.0, a.timeConstantMs, 0.01)
        val expectedFc = 1.0 / (2.0 * PI * 0.010)
        assertEquals(expectedFc, a.characteristicHz, 0.05)
        assertEquals(-3.01, a.gainDbAtFc, 0.02)
        assertEquals(-45.0, a.phaseDegAtFc, 0.02)
        assertEquals(0.0, a.kvlResidualV, 1e-6)
    }

    @Test fun rcHigherResistanceLowersCutoff() {
        val low = CircuitEngine.analyze(CircuitPreset.RC_LOWPASS, 5.0, 220.0, true)
        val high = CircuitEngine.analyze(CircuitPreset.RC_LOWPASS, 5.0, 2200.0, true)
        assertTrue(low.characteristicHz > high.characteristicHz * 9.5)
    }

    @Test fun rlcResonantFrequencyAndQ() {
        val a = CircuitEngine.analyze(CircuitPreset.RLC_TANK, 9.0, 100.0, true)
        val l = 22e-3
        val c = 4.7e-6
        val expectedF0 = 1.0 / (2.0 * PI * sqrt(l * c))
        val expectedQ = sqrt(l / c) / 100.0
        assertEquals(expectedF0, a.characteristicHz, 0.2)
        assertEquals(expectedQ, a.qualityFactor, 0.01)
        assertEquals(0.0, a.kvlResidualV, 1e-6)
        assertTrue(a.bom.size == 4)
    }

    @Test fun rlcHighResistanceOverdamped() {
        val a = CircuitEngine.analyze(CircuitPreset.RLC_TANK, 5.0, 1000.0, true)
        assertTrue(a.dampingRatio > 1.0)
        assertEquals("OVERDAMPED", a.safetyStatus)
    }

    @Test fun wheatstoneBalancedAt470Ohm() {
        val a = CircuitEngine.analyze(CircuitPreset.WHEATSTONE, 5.0, 470.0, true)
        assertEquals(0.0, a.bridgeVoltageMv, 1e-6)
        assertEquals("BALANCED (0 mV)", a.safetyStatus)
        assertEquals(0.0, a.kvlResidualV, 1e-6)
    }

    @Test fun wheatstoneImbalancePositiveWhenRxGreater() {
        val a = CircuitEngine.analyze(CircuitPreset.WHEATSTONE, 5.0, 1000.0, true)
        assertTrue(a.bridgeVoltageMv > 800.0)
        assertTrue(a.safetyStatus.startsWith("DEFLECTION +"))
    }

    @Test fun wheatstoneImbalanceNegativeWhenRxSmaller() {
        val a = CircuitEngine.analyze(CircuitPreset.WHEATSTONE, 5.0, 220.0, true)
        assertTrue(a.bridgeVoltageMv < -800.0)
        assertTrue(a.safetyStatus.startsWith("DEFLECTION -"))
    }

    @Test fun resistorBand220Ohm() {
        val b = CircuitEngine.encodeResistorBands(220.0)
        assertEquals(2, b.d1)
        assertEquals(2, b.d2)
        assertEquals(1, b.multiplier)
        assertEquals("Red-Red-Brown-Gold", b.label)
    }

    @Test fun resistorBand470Ohm() {
        val b = CircuitEngine.encodeResistorBands(470.0)
        assertEquals("Yellow-Violet-Brown-Gold", b.label)
    }

    @Test fun resistorBand1000Ohm() {
        val b = CircuitEngine.encodeResistorBands(1000.0)
        assertEquals("Brown-Black-Red-Gold", b.label)
    }

    @Test fun resistorBand2200Ohm() {
        val b = CircuitEngine.encodeResistorBands(2200.0)
        assertEquals("Red-Red-Red-Gold", b.label)
    }

    @Test fun oscilloscopeBoundsAcrossAllPresets() {
        CircuitPreset.values().forEach { preset ->
            val a = CircuitEngine.analyze(preset, preset.defaultVoltageV, preset.defaultResistanceOhm, true)
            for (k in 0..20) {
                val (v, i) = CircuitEngine.sampleOscilloscope(a, k / 20f, 0.3f)
                assertTrue("V out of bounds for $preset: $v", v in 0.05f..0.95f)
                assertTrue("I out of bounds for $preset: $i", i in 0.05f..0.95f)
            }
        }
    }

    @Test fun oscilloscopeFlatMidlineWhenPowerOff() {
        val a = CircuitEngine.analyze(CircuitPreset.RLC_TANK, 9.0, 100.0, false)
        val (v, i) = CircuitEngine.sampleOscilloscope(a, 0.42f, 1.5f)
        assertEquals(0.5f, v, 1e-6f)
        assertEquals(0.5f, i, 1e-6f)
    }

    @Test fun wireLoopInterpolationPeriodicAndBounded() {
        val p0 = CircuitEngine.interpolateWireLoop(0f)
        val p1 = CircuitEngine.interpolateWireLoop(1f)
        assertEquals(p0.x, p1.x, 1e-5f)
        assertEquals(p0.y, p1.y, 1e-5f)
        assertEquals(p0.z, p1.z, 1e-5f)
        for (i in 0..50) {
            val w = CircuitEngine.interpolateWireLoop(i / 50f)
            assertTrue(abs(w.x) <= 0.30f && abs(w.z) <= 0.20f)
        }
    }

    @Test fun thermalGradientCoolToHot() {
        val cool = CircuitEngine.thermalRgb(0f)
        val hot = CircuitEngine.thermalRgb(1f)
        assertTrue(cool[2] > cool[0]) // blue dominant when cool
        assertTrue(hot[0] > hot[2])   // red dominant when hot
    }

    @Test fun storePresetAndSteppingControls() {
        CircuitStore.selectPreset(CircuitPreset.LED_LIMITER)
        assertEquals(5.0, CircuitStore.voltageV, 0.01)
        CircuitStore.stepVoltage(+1)
        assertEquals(6.0, CircuitStore.voltageV, 0.01)
        CircuitStore.stepResistance(-1)
        assertEquals(100.0, CircuitStore.resistanceOhm, 0.01)
        CircuitStore.cyclePreset()
        assertEquals(CircuitPreset.RC_LOWPASS, CircuitStore.preset)
    }

    @Test fun copilotOfflineFallbackGrounded() {
        val a = CircuitEngine.analyze(CircuitPreset.LED_LIMITER, 5.0, 220.0, true)
        val brief = CircuitCopilotClient.offlineFallback(CopilotTask.DEBUG, a)
        assertTrue(brief.contains("13.64 mA"))
        assertTrue(brief.contains("220 Ω"))
        assertFalse(brief.contains("**"))
    }

    @Test fun copilotOfflinePowerOffNotice() {
        val a = CircuitEngine.analyze(CircuitPreset.RC_LOWPASS, 5.0, 1000.0, false)
        val brief = CircuitCopilotClient.offlineFallback(CopilotTask.SAFETY, a)
        assertTrue(brief.contains("POWER OFF"))
        assertTrue(brief.contains("0.00 mA"))
    }

    @Test fun kvlConservedAcrossAllPresets() {
        CircuitPreset.values().forEach { p ->
            val a = CircuitEngine.analyze(p, p.defaultVoltageV, p.defaultResistanceOhm, true)
            assertEquals("KVL violated for $p", 0.0, a.kvlResidualV, 1e-5)
        }
    }
}
