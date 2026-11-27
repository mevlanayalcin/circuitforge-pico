package com.bedirai.circuitforge

import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

enum class CopilotTask(val id: String, val label: String) {
    DEBUG("debug", "Debug"),
    OPTIMIZE("optimize", "Optimize"),
    SAFETY("safety", "Safety")
}

object CircuitCopilotClient {
    private const val ENDPOINT = "https://circuitforge-ai.bedir-ai.workers.dev/api/circuit-copilot"

    fun buildPayload(task: CopilotTask, a: CircuitAnalysis): JSONObject =
        JSONObject().apply {
            put("task", task.id)
            put("circuitName", a.preset.title)
            put("powerOn", a.powerOn)
            put("voltageV", a.voltageV)
            put("resistanceOhm", a.resistanceOhm)
            put("currentMa", a.currentMa)
            put("powerMw", a.resistorPowerMw)
            put("characteristicHz", a.characteristicHz)
            put("safetyStatus", a.safetyStatus)
            put("kvlResidualV", a.kvlResidualV)
        }

    fun offlineFallback(task: CopilotTask, a: CircuitAnalysis): String {
        if (!a.powerOn) {
            return "CircuitForge EE Brief (${task.label}) — ${a.preset.shortName} [POWER OFF]\n" +
                "• Rail isolated: I = 0.00 mA, P = 0.00 mW.\n" +
                "• Toggle Power ON to energize ${String.format("%.1f", a.voltageV)} V across ${a.resistanceOhm.toInt()} Ω."
        }
        val freqLine = if (a.characteristicHz > 0.0) {
            "• Frequency response: f = ${String.format("%.1f", a.characteristicHz)} Hz, τ = ${String.format("%.2f", a.timeConstantMs)} ms."
        } else {
            "• DC steady-state: Resistor drop ${String.format("%.2f", a.resistorDropV)} V, KVL residual ${String.format("%.4f", a.kvlResidualV)} V."
        }
        val action = when (task) {
            CopilotTask.SAFETY -> if (a.isOverload) "• ALERT (${a.safetyStatus}): Increase R or reduce Vsource immediately." else "• PASS (${a.safetyStatus}): Within 1/4W (250 mW) resistor and safe branch limits."
            CopilotTask.OPTIMIZE -> "• Resistor code ${a.resistorBands.label}; adjust R+/R- to tune drive current and thermal margin."
            CopilotTask.DEBUG -> "• Live state: V=${String.format("%.1f", a.voltageV)} V, R=${a.resistanceOhm.toInt()} Ω, I=${String.format("%.2f", a.currentMa)} mA, P=${String.format("%.1f", a.resistorPowerMw)} mW."
        }
        return "CircuitForge EE Brief (${task.label}) — ${a.preset.title}\n$action\n$freqLine"
    }

    suspend fun askCopilot(task: CopilotTask, analysis: CircuitAnalysis): String = withContext(Dispatchers.IO) {
        try {
            val conn = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 4500
                readTimeout = 8000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            OutputStreamWriter(conn.outputStream).use { it.write(buildPayload(task, analysis).toString()) }
            val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
            val body = BufferedReader(InputStreamReader(stream)).use { it.readText() }
            conn.disconnect()
            val parsed = JSONObject(body)
            val ans = parsed.optString("answer", "").trim()
            if (parsed.optBoolean("ok", false) && ans.isNotEmpty()) {
                ans.replace("**", "")
            } else {
                offlineFallback(task, analysis)
            }
        } catch (_: Exception) {
            offlineFallback(task, analysis)
        }
    }
}
