package com.bedirai.circuitforge

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class CircuitPreset(
    val id: String,
    val shortName: String,
    val title: String,
    val summary: String,
    val defaultVoltageV: Double,
    val defaultResistanceOhm: Double,
    val capacitanceUf: Double,
    val inductanceMh: Double
) {
    LED_LIMITER(
        id = "led",
        shortName = "LED DC",
        title = "LED Current Limiter (DC Ohm's Law)",
        summary = "DC rail through precision 4-band resistor into forward-biased cyan-emerald LED (Vf = 2.0 V).",
        defaultVoltageV = 5.0,
        defaultResistanceOhm = 220.0,
        capacitanceUf = 0.0,
        inductanceMh = 0.0
    ),
    RC_LOWPASS(
        id = "rc",
        shortName = "RC Filter",
        title = "RC Low-Pass Filter (Transient & Bode)",
        summary = "First-order RC integrator computing time constant tau = RC, -3 dB cutoff fc, and step response.",
        defaultVoltageV = 5.0,
        defaultResistanceOhm = 1000.0,
        capacitanceUf = 10.0,
        inductanceMh = 0.0
    ),
    RLC_TANK(
        id = "rlc",
        shortName = "RLC Tank",
        title = "RLC Resonant Tank Oscillator",
        summary = "Series RLC resonator computing natural frequency f0, quality factor Q, damping zeta, and ringing.",
        defaultVoltageV = 9.0,
        defaultResistanceOhm = 100.0,
        capacitanceUf = 4.7,
        inductanceMh = 22.0
    ),
    WHEATSTONE(
        id = "bridge",
        shortName = "Bridge",
        title = "Wheatstone Precision Sensor Bridge",
        summary = "4-resistor differential sensor bridge (R1=R2=R3=470 ohm) measuring strain/temperature imbalance Vbridge.",
        defaultVoltageV = 5.0,
        defaultResistanceOhm = 470.0,
        capacitanceUf = 0.0,
        inductanceMh = 0.0
    )
}

enum class VisualMode(val id: String, val label: String) {
    PHYSICAL("physical", "Physical"),
    CURRENT_FLOW("flow", "Flow"),
    THERMAL("thermal", "Thermal")
}

data class ResistorBands(
    val d1: Int,
    val d2: Int,
    val multiplier: Int,
    val label: String
)

data class BomComponent(
    val designator: String,
    val part: String,
    val value: String,
    val dropV: Double,
    val powerMw: Double,
    val thermalRatio: Float
)

data class CircuitAnalysis(
    val preset: CircuitPreset,
    val powerOn: Boolean,
    val voltageV: Double,
    val resistanceOhm: Double,
    val currentMa: Double,
    val resistorPowerMw: Double,
    val totalPowerMw: Double,
    val ledDropV: Double,
    val resistorDropV: Double,
    val ledBrightness: Float,
    val timeConstantMs: Double,
    val characteristicHz: Double,
    val qualityFactor: Double,
    val dampingRatio: Double,
    val bridgeVoltageMv: Double,
    val gainDbAtFc: Double,
    val phaseDegAtFc: Double,
    val kvlResidualV: Double,
    val safetyStatus: String,
    val isOverload: Boolean,
    val resistorBands: ResistorBands,
    val bom: List<BomComponent>
)

data class Waypoint3D(val x: Float, val y: Float, val z: Float)

object CircuitEngine {
    const val LED_VF = 2.0
    const val BRIDGE_REF_OHM = 470.0
    val VOLTAGE_STEPS = listOf(3.3, 5.0, 6.0, 9.0, 12.0)
    val RESISTANCE_STEPS = listOf(100.0, 220.0, 330.0, 470.0, 680.0, 1000.0, 1500.0, 2200.0)

    private val BAND_NAMES = arrayOf(
        "Black", "Brown", "Red", "Orange", "Yellow", "Green", "Blue", "Violet", "Gray", "White"
    )

    val BAND_RGB: Array<FloatArray> = arrayOf(
        floatArrayOf(0.10f, 0.10f, 0.12f), // 0 Black
        floatArrayOf(0.45f, 0.24f, 0.10f), // 1 Brown
        floatArrayOf(0.86f, 0.16f, 0.16f), // 2 Red
        floatArrayOf(0.96f, 0.48f, 0.08f), // 3 Orange
        floatArrayOf(0.95f, 0.82f, 0.12f), // 4 Yellow
        floatArrayOf(0.16f, 0.72f, 0.34f), // 5 Green
        floatArrayOf(0.18f, 0.46f, 0.92f), // 6 Blue
        floatArrayOf(0.58f, 0.28f, 0.84f), // 7 Violet
        floatArrayOf(0.54f, 0.58f, 0.64f), // 8 Gray
        floatArrayOf(0.94f, 0.96f, 0.98f)  // 9 White
    )

    fun encodeResistorBands(ohm: Double): ResistorBands {
        val clamped = ohm.coerceIn(10.0, 99_000_000.0)
        var exp = 0
        var v = clamped
        while (v >= 100.0) {
            v /= 10.0
            exp++
        }
        while (v < 10.0 && exp > 0) {
            v *= 10.0
            exp--
        }
        val rounded = kotlin.math.round(v).toInt().coerceIn(10, 99)
        val d1 = rounded / 10
        val d2 = rounded % 10
        val mult = exp.coerceIn(0, 6)
        return ResistorBands(
            d1 = d1,
            d2 = d2,
            multiplier = mult,
            label = "${BAND_NAMES[d1]}-${BAND_NAMES[d2]}-${BAND_NAMES[mult]}-Gold"
        )
    }

    fun analyze(
        preset: CircuitPreset,
        voltageV: Double,
        resistanceOhm: Double,
        powerOn: Boolean
    ): CircuitAnalysis {
        val r = resistanceOhm.coerceAtLeast(10.0)
        val v = if (powerOn) voltageV.coerceIn(0.0, 24.0) else 0.0
        val bands = encodeResistorBands(r)

        return when (preset) {
            CircuitPreset.LED_LIMITER -> {
                val ledDrop = if (powerOn && v > LED_VF) LED_VF else v
                val rDrop = (v - ledDrop).coerceAtLeast(0.0)
                val iAmp = if (powerOn && v > LED_VF) rDrop / r else 0.0
                val iMa = iAmp * 1000.0
                val pResMw = iAmp * iAmp * r * 1000.0
                val pLedMw = iAmp * ledDrop * 1000.0
                val totalMw = pResMw + pLedMw
                val kvl = abs(v - (rDrop + ledDrop))
                val brightness = (iMa / 20.0).toFloat().coerceIn(0f, 1.4f)
                val overload = powerOn && (iMa > 25.0 || pResMw > 250.0)
                val safety = when {
                    !powerOn -> "STANDBY (OFF)"
                    pResMw > 250.0 -> "THERMAL OVERLOAD"
                    iMa > 25.0 -> "LED OVERCURRENT"
                    iMa < 1.0 -> "BELOW VF THRESHOLD"
                    else -> "NOMINAL"
                }
                val resHeat = (pResMw / 250.0).toFloat().coerceIn(0f, 1f)
                val ledHeat = (iMa / 30.0).toFloat().coerceIn(0f, 1f)
                CircuitAnalysis(
                    preset = preset, powerOn = powerOn, voltageV = voltageV, resistanceOhm = r,
                    currentMa = iMa, resistorPowerMw = pResMw, totalPowerMw = totalMw,
                    ledDropV = ledDrop, resistorDropV = rDrop, ledBrightness = brightness,
                    timeConstantMs = 0.0, characteristicHz = 0.0, qualityFactor = 0.0, dampingRatio = 0.0,
                    bridgeVoltageMv = 0.0, gainDbAtFc = 0.0, phaseDegAtFc = 0.0, kvlResidualV = kvl,
                    safetyStatus = safety, isOverload = overload, resistorBands = bands,
                    bom = listOf(
                        BomComponent("V1", "DC Regulated Rail", "${String.format("%.1f", voltageV)} V", -v, totalMw, (totalMw / 350.0).toFloat().coerceIn(0f, 1f)),
                        BomComponent("R1", "Metal-Film 1/4W", "${r.toInt()} Ω (${bands.label})", rDrop, pResMw, resHeat),
                        BomComponent("D1", "Emerald Spatial LED", "Vf 2.0 V / 20 mA", ledDrop, pLedMw, ledHeat)
                    )
                )
            }

            CircuitPreset.RC_LOWPASS -> {
                val cFarad = preset.capacitanceUf * 1e-6
                val tauSec = r * cFarad
                val fc = 1.0 / (2.0 * PI * tauSec)
                val iPeakAmp = v / r
                val iPeakMa = iPeakAmp * 1000.0
                val pPeakMw = iPeakAmp * iPeakAmp * r * 1000.0
                val pAvgMw = pPeakMw * 0.5
                val gainDb = 20.0 * log10(1.0 / sqrt(2.0)) // -3.01 dB at fc
                val phaseDeg = -atan2(1.0, 1.0) * (180.0 / PI) // -45 deg at fc
                val vcMid = v * (1.0 - exp(-1.0)) // at t = tau
                val vrMid = v - vcMid
                val kvl = abs(v - (vrMid + vcMid))
                val overload = powerOn && pAvgMw > 250.0
                val safety = when {
                    !powerOn -> "STANDBY (OFF)"
                    overload -> "THERMAL OVERLOAD"
                    else -> "NOMINAL (-3dB)"
                }
                CircuitAnalysis(
                    preset = preset, powerOn = powerOn, voltageV = voltageV, resistanceOhm = r,
                    currentMa = iPeakMa, resistorPowerMw = pAvgMw, totalPowerMw = pAvgMw,
                    ledDropV = vcMid, resistorDropV = vrMid, ledBrightness = if (powerOn) 0.75f else 0f,
                    timeConstantMs = tauSec * 1000.0, characteristicHz = fc, qualityFactor = 0.5, dampingRatio = 1.0,
                    bridgeVoltageMv = 0.0, gainDbAtFc = gainDb, phaseDegAtFc = phaseDeg, kvlResidualV = kvl,
                    safetyStatus = safety, isOverload = overload, resistorBands = bands,
                    bom = listOf(
                        BomComponent("V1", "Step / AC Source", "${String.format("%.1f", voltageV)} Vpp", -v, pAvgMw, (pAvgMw / 250.0).toFloat().coerceIn(0f, 1f)),
                        BomComponent("R1", "Series Filter Resistor", "${r.toInt()} Ω (${bands.label})", vrMid, pAvgMw, (pAvgMw / 250.0).toFloat().coerceIn(0f, 1f)),
                        BomComponent("C1", "Electrolytic Capacitor", "${preset.capacitanceUf} µF", vcMid, 0.0, 0.12f)
                    )
                )
            }

            CircuitPreset.RLC_TANK -> {
                val cFarad = preset.capacitanceUf * 1e-6
                val lHenry = preset.inductanceMh * 1e-3
                val f0 = 1.0 / (2.0 * PI * sqrt(lHenry * cFarad))
                val zChar = sqrt(lHenry / cFarad)
                val qFactor = zChar / r
                val zeta = r / (2.0 * zChar)
                val iResAmp = v / r // At exact resonance XL == XC, Z == R
                val iResMa = iResAmp * 1000.0
                val pResMw = iResAmp * iResAmp * r * 1000.0
                val kvl = abs(v - iResAmp * r)
                val overload = powerOn && (pResMw > 250.0 || iResMa > 65.0)
                val regime = when {
                    !powerOn -> "STANDBY (OFF)"
                    overload -> "RESONANCE OVERLOAD"
                    zeta < 1.0 -> "UNDERDAMPED (Q=${String.format("%.2f", qFactor)})"
                    else -> "OVERDAMPED"
                }
                CircuitAnalysis(
                    preset = preset, powerOn = powerOn, voltageV = voltageV, resistanceOhm = r,
                    currentMa = iResMa, resistorPowerMw = pResMw, totalPowerMw = pResMw,
                    ledDropV = 0.0, resistorDropV = v, ledBrightness = if (powerOn) (iResMa / 50.0).toFloat().coerceIn(0.2f, 1.3f) else 0f,
                    timeConstantMs = (2.0 * lHenry / r) * 1000.0, characteristicHz = f0, qualityFactor = qFactor,
                    dampingRatio = zeta, bridgeVoltageMv = 0.0, gainDbAtFc = 20.0 * log10(qFactor.coerceAtLeast(0.05)),
                    phaseDegAtFc = 0.0, kvlResidualV = kvl, safetyStatus = regime, isOverload = overload,
                    resistorBands = bands,
                    bom = listOf(
                        BomComponent("V1", "AC Oscillator Rail", "${String.format("%.1f", voltageV)} V", -v, pResMw, (pResMw / 300.0).toFloat().coerceIn(0f, 1f)),
                        BomComponent("R1", "Damping Resistor", "${r.toInt()} Ω (${bands.label})", v, pResMw, (pResMw / 250.0).toFloat().coerceIn(0f, 1f)),
                        BomComponent("L1", "Copper Toroid Coil", "${preset.inductanceMh} mH", 0.0, pResMw * 0.08, 0.25f),
                        BomComponent("C1", "Polypropylene Tank Cap", "${preset.capacitanceUf} µF", 0.0, 0.0, 0.10f)
                    )
                )
            }

            CircuitPreset.WHEATSTONE -> {
                val rRef = BRIDGE_REF_OHM
                val vLeft = v * (rRef / (rRef + rRef)) // V/2
                val vRight = v * (r / (rRef + r))
                val vBridge = vRight - vLeft
                val iLeft = v / (rRef + rRef)
                val iRight = v / (rRef + r)
                val totalI = iLeft + iRight
                val pRxMw = iRight * iRight * r * 1000.0
                val pTotalMw = v * totalI * 1000.0
                val kvl = abs(v - (iRight * rRef + iRight * r))
                val balanced = abs(vBridge) < 0.005
                val overload = powerOn && pTotalMw > 300.0
                val safety = when {
                    !powerOn -> "STANDBY (OFF)"
                    overload -> "BRIDGE OVERLOAD"
                    balanced -> "BALANCED (0 mV)"
                    else -> "DEFLECTION ${String.format("%+.0f", vBridge * 1000.0)} mV"
                }
                CircuitAnalysis(
                    preset = preset, powerOn = powerOn, voltageV = voltageV, resistanceOhm = r,
                    currentMa = totalI * 1000.0, resistorPowerMw = pRxMw, totalPowerMw = pTotalMw,
                    ledDropV = abs(vBridge), resistorDropV = iRight * r,
                    ledBrightness = if (powerOn) (abs(vBridge) / 1.5).toFloat().coerceIn(0.15f, 1.2f) else 0f,
                    timeConstantMs = 0.0, characteristicHz = 0.0, qualityFactor = 0.0, dampingRatio = 0.0,
                    bridgeVoltageMv = vBridge * 1000.0, gainDbAtFc = 0.0, phaseDegAtFc = 0.0, kvlResidualV = kvl,
                    safetyStatus = safety, isOverload = overload, resistorBands = bands,
                    bom = listOf(
                        BomComponent("V1", "Excitation Rail", "${String.format("%.1f", voltageV)} V", -v, pTotalMw, (pTotalMw / 300.0).toFloat().coerceIn(0f, 1f)),
                        BomComponent("R1-R3", "Reference Legs (3x)", "${rRef.toInt()} Ω Precision", vLeft, iLeft * iLeft * rRef * 1000.0, 0.22f),
                        BomComponent("Rx", "Active Sensor Leg", "${r.toInt()} Ω (${bands.label})", iRight * r, pRxMw, (pRxMw / 250.0).toFloat().coerceIn(0f, 1f))
                    )
                )
            }
        }
    }

    /** Sample normalized [0..1] Dual-Channel Oscilloscope traces: Pair(VoutNorm, INorm) at phase u in [0..1]. */
    fun sampleOscilloscope(analysis: CircuitAnalysis, u: Float, phaseShift: Float): Pair<Float, Float> {
        if (!analysis.powerOn) return Pair(0.5f, 0.5f)
        val t = u.coerceIn(0f, 1f)
        return when (analysis.preset) {
            CircuitPreset.LED_LIMITER -> {
                val ripple = 0.025f * sin((t * 6f + phaseShift) * 2f * PI.toFloat())
                val vNorm = (0.5f + (analysis.ledDropV / 12.0).toFloat() * 0.42f + ripple).coerceIn(0.08f, 0.94f)
                val iNorm = (0.5f + (analysis.currentMa / 40.0).toFloat() * 0.38f + ripple * 0.6f).coerceIn(0.08f, 0.94f)
                Pair(vNorm, iNorm)
            }
            CircuitPreset.RC_LOWPASS -> {
                val cyc = (t * 2f + phaseShift * 0.35f) % 1f
                val tauScale = (analysis.timeConstantMs / 12.0).toFloat().coerceIn(0.18f, 3.0f)
                val charge = 1f - exp(-cyc * 4.5f / tauScale)
                val cur = exp(-cyc * 4.5f / tauScale)
                Pair((0.18f + 0.68f * charge).coerceIn(0.08f, 0.94f), (0.18f + 0.62f * cur).coerceIn(0.08f, 0.94f))
            }
            CircuitPreset.RLC_TANK -> {
                val cyc = (t + phaseShift * 0.2f) % 1f
                val damp = (analysis.dampingRatio * 2.8).toFloat().coerceIn(0.35f, 4.5f)
                val env = exp(-cyc * damp)
                val omega = (4.5f + (analysis.characteristicHz / 250.0).toFloat().coerceIn(0f, 6f)) * 2f * PI.toFloat()
                val vWave = 0.5f + 0.40f * env * sin(cyc * omega)
                val iWave = 0.5f + 0.36f * env * cos(cyc * omega)
                Pair(vWave.coerceIn(0.08f, 0.94f), iWave.coerceIn(0.08f, 0.94f))
            }
            CircuitPreset.WHEATSTONE -> {
                val imbalance = (analysis.bridgeVoltageMv / 2500.0).toFloat().coerceIn(-0.40f, 0.40f)
                val drift = 0.04f * sin((t * 3f + phaseShift) * 2f * PI.toFloat())
                val vNorm = (0.5f + imbalance + drift).coerceIn(0.08f, 0.94f)
                val iNorm = (0.5f + (analysis.currentMa / 40.0).toFloat() * 0.32f).coerceIn(0.08f, 0.94f)
                Pair(vNorm, iNorm)
            }
        }
    }

    /** Closed rectangular 3D copper loop on top of the PCB breadboard (meters, local breadboard frame). */
    val LOOP_WAYPOINTS: List<Waypoint3D> = listOf(
        Waypoint3D(-0.26f, 0.032f, 0.14f),  // Battery (+) front-left
        Waypoint3D(-0.26f, 0.032f, -0.14f), // Back-left corner
        Waypoint3D(0.00f, 0.032f, -0.14f),  // Resistor / Series top center
        Waypoint3D(0.26f, 0.032f, -0.14f),  // Back-right corner
        Waypoint3D(0.26f, 0.032f, 0.14f),   // Load (LED / Cap / Coil / Bridge) front-right
        Waypoint3D(0.00f, 0.032f, 0.14f)    // Return rail center
    )

    fun interpolateWireLoop(progress: Float): Waypoint3D {
        val n = LOOP_WAYPOINTS.size
        val p = ((progress % 1f) + 1f) % 1f
        val scaled = p * n
        val idx = scaled.toInt() % n
        val next = (idx + 1) % n
        val f = scaled - idx
        val a = LOOP_WAYPOINTS[idx]
        val b = LOOP_WAYPOINTS[next]
        return Waypoint3D(
            x = a.x + (b.x - a.x) * f,
            y = a.y + (b.y - a.y) * f,
            z = a.z + (b.z - a.z) * f
        )
    }

    /** Heat map RGB for thermal ratio t in [0..1]: cool blue -> emerald -> amber -> crimson. */
    fun thermalRgb(ratio: Float): FloatArray {
        val t = ratio.coerceIn(0f, 1f)
        return when {
            t < 0.33f -> {
                val f = t / 0.33f
                floatArrayOf(0.12f + 0.08f * f, 0.45f + 0.38f * f, 0.92f - 0.32f * f)
            }
            t < 0.66f -> {
                val f = (t - 0.33f) / 0.33f
                floatArrayOf(0.20f + 0.76f * f, 0.83f - 0.12f * f, 0.60f - 0.48f * f)
            }
            else -> {
                val f = (t - 0.66f) / 0.34f
                floatArrayOf(0.96f, 0.71f - 0.56f * f, 0.12f)
            }
        }
    }
}
