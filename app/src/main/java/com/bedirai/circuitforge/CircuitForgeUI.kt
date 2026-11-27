package com.bedirai.circuitforge

import android.os.Bundle
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.Badge
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.LocalContentColor
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.windows.Subwindow
import com.pico.spatial.ui.design.windows.TabBar
import com.pico.spatial.ui.foundation.dsl.DefaultWindowContainer
import com.pico.spatial.ui.foundation.dsl.Form
import com.pico.spatial.ui.foundation.dsl.Immersion
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope
import com.pico.spatial.ui.foundation.dsl.Stage
import com.pico.spatial.ui.foundation.dsl.WindowContainer
import com.pico.spatial.ui.foundation.dsl.WindowContainerSize
import com.pico.spatial.ui.foundation.dsl.WorldScale
import com.pico.spatial.ui.platform.ViewPoint
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.pico.spatial.ui.platform.resize.ContainerResizeType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val VOLUME_SIZE = 1100.dp
private val BG = Color(0xFF071120)
private val PANEL = Color(0xFF0F1E36)
private val TILE = Color(0xFF132642)
private val SKY = Color(0xFF38BDF8)
private val EMERALD = Color(0xFF34D399)
private val AMBER = Color(0xFFFBBF24)
private val ROSE = Color(0xFFF87171)
private val MUTED = Color(0xFF94A3B8)

fun circuitMainApp(scope: SpatialAppScope) =
    with(scope) {
        DefaultWindowContainer {
            PicoTheme {
                CircuitWorkspace(modifier = Modifier.windowConstraints(minWidth = 1280.dp, minHeight = 720.dp))
            }
        }

        WindowContainer(
            id = WINDOW_CONTAINER_3D_VOLUME,
            resizeType = ContainerResizeType.ContentSize,
            defaultSize = WindowContainerSize(width = VOLUME_SIZE, height = VOLUME_SIZE, depth = VOLUME_SIZE),
            form = Form.Volumetric,
            worldScale = WorldScale.Fixed,
            enableMaterialBackground = false
        ) {
            PicoTheme {
                CircuitVolume(
                    modifier = Modifier.windowConstraints(width = VOLUME_SIZE, height = VOLUME_SIZE, depth = VOLUME_SIZE)
                )
            }
        }

        Stage(
            id = STAGE_3D_CIRCUIT,
            immersion = Immersion(default = 20, min = 0, max = 100)
        ) {
            PicoTheme {
                CircuitMixedStage()
            }
        }
    }

@Composable
private fun WbBtn(modifier: Modifier, id: String, label: String, onClick: () -> Unit) {
    Button(
        modifier = modifier.semantics { contentDescription = id },
        onClick = onClick
    ) { Text(label, maxLines = 1, softWrap = false) }
}

@Composable
fun CircuitWorkspace(modifier: Modifier = Modifier) {
    val spatialNavigator = LocalSpatialNavigator.current
    val scope = rememberCoroutineScope()

    val a = CircuitStore.analysis
    val mode = CircuitStore.visualMode
    val showScope = CircuitStore.showScopeSubwindow
    val showBom = CircuitStore.showBomSubwindow
    val showCopilot = CircuitStore.showCopilotSubwindow
    val isMixed = CircuitStore.isMixedStageOpen
    val isVolume = CircuitStore.isVolumeOpen

    var activeTab by remember { mutableIntStateOf(0) }
    var scopePhase by remember { mutableFloatStateOf(0f) }
    var copilotAnswer by remember {
        mutableStateOf("Pick Debug, Optimize, or Safety to run the Frontier AI Electrical Engineer Copilot on live circuit telemetry.")
    }
    var copilotLoading by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(40L)
            scopePhase = (scopePhase + 0.035f) % 100f
        }
    }

    fun toggleStage() = scope.launch { toggleCircuitStage(spatialNavigator) }
    fun toggleVolume() = scope.launch {
        if (CircuitStore.isVolumeOpen) {
            spatialNavigator.closeWindowContainer(WINDOW_CONTAINER_3D_VOLUME, VOLUME_INSTANCE_ID)
            CircuitStore.isVolumeOpen = false
        } else {
            spatialNavigator.openWindowContainer(WINDOW_CONTAINER_3D_VOLUME, VOLUME_INSTANCE_ID, Bundle())
            CircuitStore.isVolumeOpen = true
        }
    }
    fun askCopilot(task: CopilotTask) {
        copilotLoading = true
        scope.launch {
            copilotAnswer = CircuitCopilotClient.askCopilot(task, CircuitStore.analysis)
            copilotLoading = false
        }
    }

    Box(modifier = modifier.fillMaxSize().background(BG)) {
        Row(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Left control column (436.dp — crisp zero-wrap buttons)
            Column(
                modifier = Modifier
                    .width(436.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(22.dp))
                    .background(PANEL)
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("CIRCUITFORGE XR v1.0 • PICO OS 6", style = PicoTheme.typography.labelMedium, color = SKY, maxLines = 1)
                Text("Spatial Circuit Lab", style = PicoTheme.typography.headlineMedium, color = Color.White, maxLines = 1)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WbBtn(Modifier.weight(1f), "launch_3d_stage_btn", if (isMixed) "Exit 3D" else "Enter 3D Stage") { toggleStage() }
                    WbBtn(Modifier.weight(1f), "launch_3d_volume_btn", if (isVolume) "Close Volume" else "3D Volume") { toggleVolume() }
                }

                Text("Circuit Presets", style = PicoTheme.typography.labelMedium, color = MUTED, maxLines = 1)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WbBtn(Modifier.weight(1f), "circuit_led", if (a.preset == CircuitPreset.LED_LIMITER) "•LED DC" else "LED DC") { CircuitStore.selectPreset(CircuitPreset.LED_LIMITER) }
                    WbBtn(Modifier.weight(1f), "circuit_rc", if (a.preset == CircuitPreset.RC_LOWPASS) "•RC Filter" else "RC Filter") { CircuitStore.selectPreset(CircuitPreset.RC_LOWPASS) }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WbBtn(Modifier.weight(1f), "circuit_rlc", if (a.preset == CircuitPreset.RLC_TANK) "•RLC Tank" else "RLC Tank") { CircuitStore.selectPreset(CircuitPreset.RLC_TANK) }
                    WbBtn(Modifier.weight(1f), "circuit_bridge", if (a.preset == CircuitPreset.WHEATSTONE) "•Bridge" else "Bridge") { CircuitStore.selectPreset(CircuitPreset.WHEATSTONE) }
                }

                Text("Parameters: ${String.format("%.1f", a.voltageV)} V  |  ${a.resistanceOhm.toInt()} Ω", style = PicoTheme.typography.labelMedium, color = MUTED, maxLines = 1)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WbBtn(Modifier.weight(1f), "volt_down_btn", "V-") { CircuitStore.stepVoltage(-1) }
                    WbBtn(Modifier.weight(1f), "volt_up_btn", "V+") { CircuitStore.stepVoltage(+1) }
                    WbBtn(Modifier.weight(1f), "res_down_btn", "R-") { CircuitStore.stepResistance(-1) }
                    WbBtn(Modifier.weight(1f), "res_up_btn", "R+") { CircuitStore.stepResistance(+1) }
                }
                WbBtn(Modifier.fillMaxWidth(), "power_toggle_btn", if (a.powerOn) "Power Rail: ON" else "Power Rail: OFF") {
                    CircuitStore.powerOn = !CircuitStore.powerOn
                }

                Text("Visual Mode: ${mode.label}", style = PicoTheme.typography.labelMedium, color = MUTED, maxLines = 1)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WbBtn(Modifier.weight(1f), "mode_physical", "Physical") { CircuitStore.visualMode = VisualMode.PHYSICAL }
                    WbBtn(Modifier.weight(1f), "mode_flow", "Flow") { CircuitStore.visualMode = VisualMode.CURRENT_FLOW }
                    WbBtn(Modifier.weight(1f), "mode_thermal", "Thermal") { CircuitStore.visualMode = VisualMode.THERMAL }
                }

                Text("Inspectors", style = PicoTheme.typography.labelMedium, color = MUTED, maxLines = 1)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WbBtn(Modifier.weight(1f), "toggle_scope_subwindow", "Scope") { CircuitStore.showScopeSubwindow = !showScope }
                    WbBtn(Modifier.weight(1f), "toggle_bom_subwindow", "BOM") { CircuitStore.showBomSubwindow = !showBom }
                    WbBtn(Modifier.weight(1f), "toggle_copilot_subwindow", "AI EE") { CircuitStore.showCopilotSubwindow = !showCopilot }
                }

                Text(a.preset.summary, style = PicoTheme.typography.bodySmall, color = Color(0xFFCBD5E1))
            }

            // Right workbench column: Live Dual-Channel Oscilloscope + KPI strip
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF0C182B))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(a.preset.title, style = PicoTheme.typography.headlineSmall, color = Color.White, maxLines = 1)
                        Text(
                            "CH1 Vout(t) Cyan  •  CH2 I(t) Amber  •  Band: ${a.resistorBands.label}",
                            style = PicoTheme.typography.bodySmall, color = MUTED, maxLines = 1
                        )
                    }
                    Badge { Text(a.safetyStatus, maxLines = 1) }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF050B16))
                ) {
                    OscilloscopeCanvas(analysis = a, phase = scopePhase)
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    KpiTile(Modifier.weight(1f), "CURRENT", "${String.format("%.2f", a.currentMa)} mA", SKY)
                    KpiTile(Modifier.weight(1f), "RESISTOR PWR", "${String.format("%.1f", a.resistorPowerMw)} mW", if (a.isOverload) ROSE else EMERALD)
                    val thirdLabel = if (a.characteristicHz > 0.0) "FREQ fc/f0" else if (a.preset == CircuitPreset.WHEATSTONE) "VBRIDGE" else "LED DROP"
                    val thirdVal = if (a.characteristicHz > 0.0) "${String.format("%.1f", a.characteristicHz)} Hz" else if (a.preset == CircuitPreset.WHEATSTONE) "${String.format("%+.0f", a.bridgeVoltageMv)} mV" else "${String.format("%.2f", a.ledDropV)} V"
                    KpiTile(Modifier.weight(1f), thirdLabel, thirdVal, AMBER)
                    KpiTile(Modifier.weight(1f), "KVL AUDIT", "ΣV=${String.format("%.3f", a.kvlResidualV)} V", EMERALD)
                }
            }
        }

        TabBar(followViewpoints = setOf(ViewPoint.Front, ViewPoint.Left)) {
            item(
                selected = activeTab == 0,
                onClick = { activeTab = 0 },
                mainContent = { Icon(painter = painterResource(R.drawable.feeds), contentDescription = "Workbench", tint = LocalContentColor.current) },
                supportContent = { Text("Bench") }
            )
            item(
                selected = isMixed,
                onClick = { activeTab = 1; toggleStage() },
                mainContent = { Icon(painter = painterResource(R.drawable.ic_immersive), contentDescription = "3D Stage", tint = LocalContentColor.current) },
                supportContent = { Text("3D Stage") }
            )
            item(
                selected = showScope,
                onClick = { activeTab = 2; CircuitStore.showScopeSubwindow = !showScope },
                mainContent = { Icon(painter = painterResource(R.drawable.search), contentDescription = "Scope", tint = LocalContentColor.current) },
                supportContent = { Text("Scope") }
            )
            item(
                selected = showBom,
                onClick = { activeTab = 3; CircuitStore.showBomSubwindow = !showBom },
                mainContent = { Icon(painter = painterResource(R.drawable.cube), contentDescription = "BOM", tint = LocalContentColor.current) },
                supportContent = { Text("BOM") }
            )
            item(
                selected = showCopilot,
                onClick = { activeTab = 4; CircuitStore.showCopilotSubwindow = !showCopilot },
                mainContent = { Icon(painter = painterResource(R.drawable.star), contentDescription = "AI EE", tint = LocalContentColor.current) },
                supportContent = { Text("AI EE") }
            )
        }

        // Subwindow 1: Dual-Channel Oscilloscope & Bode Analyzer
        if (showScope) {
            Subwindow {
                Column(
                    modifier = Modifier.fillMaxSize().background(PANEL).padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Dual-Channel Oscilloscope & Bode", style = PicoTheme.typography.headlineSmall, color = Color.White)
                    Text("${a.preset.title} • ${if (a.powerOn) "ENERGIZED" else "ISOLATED"}", style = PicoTheme.typography.bodySmall, color = SKY)
                    Box(
                        modifier = Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(14.dp)).background(Color(0xFF050B16))
                    ) {
                        OscilloscopeCanvas(analysis = a, phase = scopePhase)
                    }
                    MetricRow("Source / Load", "${String.format("%.1f", a.voltageV)} V  /  ${a.resistanceOhm.toInt()} Ω", EMERALD)
                    MetricRow("Branch Current", "${String.format("%.2f", a.currentMa)} mA", SKY)
                    MetricRow("Time Constant τ", "${String.format("%.2f", a.timeConstantMs)} ms", AMBER)
                    MetricRow("Cutoff / Resonance", "${String.format("%.1f", a.characteristicHz)} Hz  (Q=${String.format("%.2f", a.qualityFactor)})", SKY)
                    MetricRow("Bode Gain / Phase", "${String.format("%.2f", a.gainDbAtFc)} dB  /  ${String.format("%.1f", a.phaseDegAtFc)}°", Color.White)
                    Button(modifier = Modifier.fillMaxWidth(), onClick = { CircuitStore.showScopeSubwindow = false }) { Text("Close Scope") }
                }
            }
        }

        // Subwindow 2: Component BOM & Kirchhoff KVL Audit
        if (showBom) {
            Subwindow {
                Column(
                    modifier = Modifier.fillMaxSize().background(Color(0xFF0F1D34)).padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Component BOM & Kirchhoff Audit", style = PicoTheme.typography.headlineSmall, color = Color.White)
                    Text("4-Band Code: ${a.resistorBands.label}  •  KVL ΣV = ${String.format("%.4f", a.kvlResidualV)} V", style = PicoTheme.typography.bodySmall, color = EMERALD)
                    Column(
                        modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        a.bom.forEach { c ->
                            Column(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(TILE).padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${c.designator} • ${c.part}", style = PicoTheme.typography.titleSmall, color = Color.White)
                                    Text("${String.format("%.1f", c.powerMw)} mW", style = PicoTheme.typography.titleSmall, color = if (c.thermalRatio > 0.85f) ROSE else AMBER)
                                }
                                Text("${c.value}  |  ΔV = ${String.format("%+.2f", c.dropV)} V", style = PicoTheme.typography.bodySmall, color = Color(0xFFCBD5E1))
                            }
                        }
                    }
                    Button(modifier = Modifier.fillMaxWidth(), onClick = { CircuitStore.showBomSubwindow = false }) { Text("Close BOM Audit") }
                }
            }
        }

        // Subwindow 3: Frontier AI Electrical Engineer Copilot
        if (showCopilot) {
            Subwindow {
                Column(
                    modifier = Modifier.fillMaxSize().background(Color(0xFF0E1B31)).padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Frontier AI EE Copilot", style = PicoTheme.typography.headlineSmall, color = Color.White)
                    Text(
                        "Grounded in ${a.preset.shortName} (${String.format("%.1f", a.voltageV)} V, ${a.resistanceOhm.toInt()} Ω, ${String.format("%.2f", a.currentMa)} mA) telemetry.",
                        style = PicoTheme.typography.bodySmall, color = MUTED
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CopilotTask.values().forEach { t ->
                            WbBtn(Modifier.weight(1f), "copilot_${t.id}", if (t == CopilotTask.OPTIMIZE) "Tune" else t.label) { askCopilot(t) }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(BG)
                            .padding(16.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = if (copilotLoading) "Querying Frontier AI Electrical Engineer Copilot…" else copilotAnswer.replace("**", ""),
                            style = PicoTheme.typography.bodyMedium,
                            color = Color(0xFFE2E8F0)
                        )
                    }
                    Button(modifier = Modifier.fillMaxWidth(), onClick = { CircuitStore.showCopilotSubwindow = false }) { Text("Close AI Copilot") }
                }
            }
        }
    }
}

@Composable
private fun MetricRow(label: String, value: String, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(TILE).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = PicoTheme.typography.bodySmall, color = MUTED)
        Text(value, style = PicoTheme.typography.titleSmall, color = color)
    }
}

@Composable
private fun KpiTile(modifier: Modifier, label: String, value: String, accent: Color) {
    Column(
        modifier = modifier.clip(RoundedCornerShape(14.dp)).background(TILE).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(label, style = PicoTheme.typography.labelSmall, color = MUTED, maxLines = 1)
        Text(value, style = PicoTheme.typography.titleMedium, color = accent, maxLines = 1)
    }
}

@Composable
private fun OscilloscopeCanvas(analysis: CircuitAnalysis, phase: Float) {
    Canvas(modifier = Modifier.fillMaxSize().padding(14.dp)) {
        val w = size.width
        val h = size.height
        // Graticule grid
        for (i in 0..8) {
            val x = w * i / 8f
            drawLine(Color(0xFF172A45), Offset(x, 0f), Offset(x, h), strokeWidth = if (i == 4) 2f else 1f)
        }
        for (j in 0..4) {
            val y = h * j / 4f
            drawLine(Color(0xFF172A45), Offset(0f, y), Offset(w, y), strokeWidth = if (j == 2) 2f else 1f)
        }
        val pathV = Path()
        val pathI = Path()
        val samples = 120
        for (i in 0..samples) {
            val u = i.toFloat() / samples.toFloat()
            val (vn, inorm) = CircuitEngine.sampleOscilloscope(analysis, u, phase)
            val px = u * w
            val pyV = (1f - vn) * h
            val pyI = (1f - inorm) * h
            if (i == 0) {
                pathV.moveTo(px, pyV)
                pathI.moveTo(px, pyI)
            } else {
                pathV.lineTo(px, pyV)
                pathI.lineTo(px, pyI)
            }
        }
        drawPath(pathV, color = SKY, style = Stroke(width = 4.5f))
        drawPath(pathI, color = AMBER, style = Stroke(width = 3.5f))
    }
}
