package com.bedirai.circuitforge

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object CircuitStore {
    var preset by mutableStateOf(CircuitPreset.LED_LIMITER)
    var visualMode by mutableStateOf(VisualMode.PHYSICAL)
    var voltageV by mutableDoubleStateOf(CircuitPreset.LED_LIMITER.defaultVoltageV)
    var resistanceOhm by mutableDoubleStateOf(CircuitPreset.LED_LIMITER.defaultResistanceOhm)
    var powerOn by mutableStateOf(true)

    var showScopeSubwindow by mutableStateOf(false)
    var showBomSubwindow by mutableStateOf(false)
    var showCopilotSubwindow by mutableStateOf(false)
    var isMixedStageOpen by mutableStateOf(false)
    var isVolumeOpen by mutableStateOf(false)

    val analysis: CircuitAnalysis
        get() = CircuitEngine.analyze(preset, voltageV, resistanceOhm, powerOn)

    fun selectPreset(p: CircuitPreset) {
        preset = p
        voltageV = p.defaultVoltageV
        resistanceOhm = p.defaultResistanceOhm
        powerOn = true
    }

    fun cyclePreset() {
        val all = CircuitPreset.values()
        selectPreset(all[(preset.ordinal + 1) % all.size])
    }

    fun stepVoltage(delta: Int) {
        val steps = CircuitEngine.VOLTAGE_STEPS
        val cur = steps.indices.minByOrNull { kotlin.math.abs(steps[it] - voltageV) } ?: 1
        voltageV = steps[(cur + delta).coerceIn(0, steps.lastIndex)]
    }

    fun stepResistance(delta: Int) {
        val steps = CircuitEngine.RESISTANCE_STEPS
        val cur = steps.indices.minByOrNull { kotlin.math.abs(steps[it] - resistanceOhm) } ?: 1
        resistanceOhm = steps[(cur + delta).coerceIn(0, steps.lastIndex)]
    }
}
