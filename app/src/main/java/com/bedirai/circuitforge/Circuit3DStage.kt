package com.bedirai.circuitforge

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.DirectionalLightComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.PointLightComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.design.Badge
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.windows.Toolbar
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialDragGesture
import com.pico.spatial.ui.foundation.gesture.detectSpatialScaleGesture
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.pico.spatial.ui.platform.containers.StageStyle
import com.pico.spatial.ui.platform.containers.WindowContainerScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

const val WINDOW_CONTAINER_3D_VOLUME = "circuit_3d_volume"
const val STAGE_3D_CIRCUIT = "circuit_3d_stage"
const val VOLUME_INSTANCE_ID = "circuit_volume_main"
private const val STAGE_PANEL_ID = "circuit_stage_panel"
private const val VOLUME_HUD_ID = "circuit_volume_hud"
private const val PULSE_POOL = 16

private fun c4(r: Float, g: Float, b: Float, a: Float = 1f) = Color4(r, g, b, a)

private class CircuitSceneHandles(
    val sceneRoot: Entity,
    val boardGroup: Entity,
    val boardMat: PhysicallyBasedMaterial,
    val batteryMat: PhysicallyBasedMaterial,
    val resistorMat: PhysicallyBasedMaterial,
    val bandMats: List<PhysicallyBasedMaterial>,
    val ledDome: ModelEntity,
    val ledDomeMat: PhysicallyBasedMaterial,
    val ledHalo: ModelEntity,
    val ledHaloMat: PhysicallyBasedMaterial,
    val capBody: ModelEntity,
    val capTop: ModelEntity,
    val capMat: PhysicallyBasedMaterial,
    val coilRings: List<ModelEntity>,
    val coilMat: PhysicallyBasedMaterial,
    val bridgeLegs: List<ModelEntity>,
    val bridgeMat: PhysicallyBasedMaterial,
    val pulses: List<ModelEntity>,
    val pulseMat: PhysicallyBasedMaterial,
    val ledLight: Entity,
    val hudAttachment: Entity?,
    val meshesToClose: List<MeshResource>,
    val collisionShape: ShapeResource,
    val physicsMaterial: PhysicsMaterialResource
)

private fun buildCircuitScene(
    content: com.pico.spatial.core.container.SpatialViewContent,
    rootPos: Vector3,
    hudEntity: Entity?
): CircuitSceneHandles {
    val meshes = mutableListOf<MeshResource>()
    fun track(m: MeshResource): MeshResource {
        meshes.add(m)
        return m
    }

    val root = Entity().apply {
        setName("circuit_root")
        components.set(TransformComponent(rootPos, EulerAngles(0f, 0f, 0f), Vector3(1f)))
    }
    root.addChild(Entity().apply {
        setName("circuit_key_light")
        components.set(TransformComponent(Vector3(0.9f, 1.1f, 0.9f), EulerAngles(-38f, 34f, 0f), Vector3(1f)))
        components.set(DirectionalLightComponent(c4(1.0f, 0.97f, 0.92f), 3.4f))
    })
    root.addChild(Entity().apply {
        setName("circuit_rim_light")
        components.set(TransformComponent(Vector3(-0.8f, 0.4f, -0.8f), EulerAngles(20f, -145f, 0f), Vector3(1f)))
        components.set(DirectionalLightComponent(c4(0.24f, 0.72f, 1.0f), 1.6f))
    })

    val boardGroup = Entity().apply {
        setName("circuit_board_group")
        components.set(TransformComponent(Vector3.ZERO, EulerAngles(22f, 0f, 0f), Vector3(1f)))
    }
    root.addChild(boardGroup)

    val boxMesh = track(MeshResource.createBox(Vector3(1f, 1f, 1f)))
    val cylMesh = track(MeshResource.createCylinder(height = 1f, radius = 1f))
    val sphereMesh = track(MeshResource.createSphere(1f))

    // PCB Baseboard (dark solder-mask emerald-slate)
    val boardMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
        setBaseColor(c4(0.06f, 0.22f, 0.19f))
        setMetallic(0.18f)
        setRoughness(0.42f)
    }
    boardGroup.addChild(ModelEntity(boxMesh, boardMat).apply {
        setName("pcb_base")
        components[TransformComponent::class.java]?.apply {
            setPosition(Vector3(0f, 0f, 0f))
            setScaleVector(Vector3(0.68f, 0.024f, 0.40f))
        }
    })

    // Copper trace perimeter rails + brass mounting standoffs
    val copperMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
        setBaseColor(c4(0.86f, 0.56f, 0.24f))
        setMetallic(0.85f)
        setRoughness(0.24f)
    }
    val traces = listOf(
        Pair(Vector3(0f, 0.016f, -0.14f), Vector3(0.54f, 0.008f, 0.016f)),
        Pair(Vector3(0f, 0.016f, 0.14f), Vector3(0.54f, 0.008f, 0.016f)),
        Pair(Vector3(-0.26f, 0.016f, 0f), Vector3(0.016f, 0.008f, 0.296f)),
        Pair(Vector3(0.26f, 0.016f, 0f), Vector3(0.016f, 0.008f, 0.296f))
    )
    traces.forEachIndexed { i, (pos, scl) ->
        boardGroup.addChild(ModelEntity(boxMesh, copperMat).apply {
            setName("copper_trace_$i")
            components[TransformComponent::class.java]?.apply {
                setPosition(pos)
                setScaleVector(scl)
            }
        })
    }
    listOf(
        Vector3(-0.31f, 0.018f, -0.17f), Vector3(0.31f, 0.018f, -0.17f),
        Vector3(-0.31f, 0.018f, 0.17f), Vector3(0.31f, 0.018f, 0.17f)
    ).forEachIndexed { i, pos ->
        boardGroup.addChild(ModelEntity(cylMesh, copperMat).apply {
            setName("standoff_$i")
            components[TransformComponent::class.java]?.apply {
                setPosition(pos)
                setScaleVector(Vector3(0.016f, 0.016f, 0.016f))
            }
        })
    }

    // Battery / DC Power Rail Pack (left side, x = -0.26)
    val batteryMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
        setBaseColor(c4(0.14f, 0.18f, 0.26f))
        setMetallic(0.42f)
        setRoughness(0.32f)
    }
    boardGroup.addChild(ModelEntity(boxMesh, batteryMat).apply {
        setName("power_pack")
        components[TransformComponent::class.java]?.apply {
            setPosition(Vector3(-0.26f, 0.056f, 0f))
            setScaleVector(Vector3(0.095f, 0.088f, 0.155f))
        }
    })
    val posTermMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
        setBaseColor(c4(0.92f, 0.22f, 0.22f))
        setMetallic(0.6f)
        setRoughness(0.25f)
    }
    val negTermMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
        setBaseColor(c4(0.22f, 0.52f, 0.96f))
        setMetallic(0.6f)
        setRoughness(0.25f)
    }
    boardGroup.addChild(ModelEntity(cylMesh, posTermMat).apply {
        setName("term_pos")
        components[TransformComponent::class.java]?.apply {
            setPosition(Vector3(-0.26f, 0.108f, -0.042f))
            setScaleVector(Vector3(0.015f, 0.022f, 0.015f))
        }
    })
    boardGroup.addChild(ModelEntity(cylMesh, negTermMat).apply {
        setName("term_neg")
        components[TransformComponent::class.java]?.apply {
            setPosition(Vector3(-0.26f, 0.108f, 0.042f))
            setScaleVector(Vector3(0.015f, 0.022f, 0.015f))
        }
    })

    // Horizontal Precision Resistor R1 (back-center rail, z = -0.14)
    val resistorMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
        setBaseColor(c4(0.86f, 0.74f, 0.56f))
        setMetallic(0.10f)
        setRoughness(0.38f)
    }
    boardGroup.addChild(ModelEntity(cylMesh, resistorMat).apply {
        setName("resistor_body")
        components[TransformComponent::class.java]?.apply {
            setPosition(Vector3(0f, 0.052f, -0.14f))
            setEulerAngles(EulerAngles(0f, 0f, 90f))
            setScaleVector(Vector3(0.028f, 0.17f, 0.028f))
        }
    })
    // 4 resistor color bands
    val bandMats = List(4) { idx ->
        PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(if (idx == 3) c4(0.88f, 0.72f, 0.22f) else c4(0.85f, 0.18f, 0.18f))
            setMetallic(if (idx == 3) 0.85f else 0.12f)
            setRoughness(0.30f)
        }
    }
    val bandXs = floatArrayOf(-0.050f, -0.018f, 0.014f, 0.052f)
    bandXs.forEachIndexed { idx, bx ->
        boardGroup.addChild(ModelEntity(cylMesh, bandMats[idx]).apply {
            setName("resistor_band_$idx")
            components[TransformComponent::class.java]?.apply {
                setPosition(Vector3(bx, 0.052f, -0.14f))
                setEulerAngles(EulerAngles(0f, 0f, 90f))
                setScaleVector(Vector3(0.0305f, 0.014f, 0.0305f))
            }
        })
    }

    // Load Position (right side, x = +0.26, z = 0): LED + Halo / Capacitor / Inductor Coil / Bridge Legs
    val ledDomeMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
        setBaseColor(c4(0.16f, 0.92f, 0.62f))
        setEmissiveColor(c4(0.10f, 0.75f, 0.45f))
        setRoughness(0.18f)
    }
    val ledDome = ModelEntity(sphereMesh, ledDomeMat).apply {
        setName("led_dome")
        components[TransformComponent::class.java]?.apply {
            setPosition(Vector3(0.26f, 0.088f, 0f))
            setScaleVector(Vector3(0.044f, 0.056f, 0.044f))
        }
        boardGroup.addChild(this)
    }
    val ledHaloMat = PhysicallyBasedMaterial.create(BlendingMode.TRANSPARENT).apply {
        setBaseColor(c4(0.20f, 0.95f, 0.70f, 0.30f))
        setEmissiveColor(c4(0.16f, 0.85f, 0.60f, 0.30f))
        setOpacity(0.30f)
        setDepthWrite(false)
        setRoughness(0.15f)
    }
    val ledHalo = ModelEntity(sphereMesh, ledHaloMat).apply {
        setName("led_halo")
        components[TransformComponent::class.java]?.apply {
            setPosition(Vector3(0.26f, 0.088f, 0f))
            setScaleVector(Vector3(0.085f))
        }
        boardGroup.addChild(this)
    }

    // Electrolytic Capacitor (visible for RC & RLC)
    val capMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
        setBaseColor(c4(0.12f, 0.38f, 0.84f))
        setMetallic(0.35f)
        setRoughness(0.26f)
    }
    val capBody = ModelEntity(cylMesh, capMat).apply {
        setName("cap_body")
        components[TransformComponent::class.java]?.apply {
            setPosition(Vector3(0.26f, 0.078f, 0f))
            setScaleVector(Vector3(0.042f, 0.120f, 0.042f))
        }
        enabled = false
        boardGroup.addChild(this)
    }
    val capTopMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
        setBaseColor(c4(0.84f, 0.88f, 0.92f))
        setMetallic(0.90f)
        setRoughness(0.20f)
    }
    val capTop = ModelEntity(cylMesh, capTopMat).apply {
        setName("cap_top")
        components[TransformComponent::class.java]?.apply {
            setPosition(Vector3(0.26f, 0.140f, 0f))
            setScaleVector(Vector3(0.039f, 0.008f, 0.039f))
        }
        enabled = false
        boardGroup.addChild(this)
    }

    // Copper Inductor Coil stack (visible for RLC on front rail z = +0.14)
    val coilMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
        setBaseColor(c4(0.90f, 0.48f, 0.18f))
        setMetallic(0.88f)
        setRoughness(0.22f)
    }
    val coilRings = List(6) { idx ->
        ModelEntity(cylMesh, coilMat).apply {
            setName("inductor_turn_$idx")
            components[TransformComponent::class.java]?.apply {
                setPosition(Vector3(-0.075f + idx * 0.030f, 0.056f, 0.14f))
                setEulerAngles(EulerAngles(0f, 0f, 90f))
                setScaleVector(Vector3(0.040f, 0.018f, 0.040f))
            }
            enabled = false
            boardGroup.addChild(this)
        }
    }

    // Wheatstone Bridge diamond legs (visible for BRIDGE in center of board)
    val bridgeMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
        setBaseColor(c4(0.26f, 0.68f, 0.88f))
        setMetallic(0.32f)
        setRoughness(0.32f)
    }
    val bridgeCoords = listOf(
        Pair(Vector3(-0.07f, 0.044f, -0.05f), EulerAngles(0f, 45f, 90f)),
        Pair(Vector3(0.07f, 0.044f, -0.05f), EulerAngles(0f, -45f, 90f)),
        Pair(Vector3(-0.07f, 0.044f, 0.05f), EulerAngles(0f, -45f, 90f)),
        Pair(Vector3(0.07f, 0.044f, 0.05f), EulerAngles(0f, 45f, 90f))
    )
    val bridgeLegs = bridgeCoords.mapIndexed { i, (pos, rot) ->
        ModelEntity(cylMesh, bridgeMat).apply {
            setName("bridge_leg_$i")
            components[TransformComponent::class.java]?.apply {
                setPosition(pos)
                setEulerAngles(rot)
                setScaleVector(Vector3(0.018f, 0.115f, 0.018f))
            }
            enabled = false
            boardGroup.addChild(this)
        }
    }

    // 16 Pooled Animated Current-Flow Electron Pulses
    val pulseMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
        setBaseColor(c4(0.22f, 0.92f, 1.0f))
        setEmissiveColor(c4(0.18f, 0.82f, 1.0f))
        setRoughness(0.12f)
    }
    val pulses = List(PULSE_POOL) { idx ->
        ModelEntity(sphereMesh, pulseMat).apply {
            setName("current_pulse_$idx")
            components[TransformComponent::class.java]?.setScaleVector(Vector3(0.015f))
            boardGroup.addChild(this)
        }
    }

    // Dynamic LED / Thermal Point Light
    val ledLight = Entity().apply {
        setName("circuit_status_light")
        components.set(TransformComponent(Vector3(0.26f, 0.18f, 0f), EulerAngles(0f, 0f, 0f), Vector3(1f)))
        components.set(PointLightComponent(c4(0.20f, 0.95f, 0.65f), 2.8f, 1.2f))
    }
    boardGroup.addChild(ledLight)

    val collisionShape = ShapeResource.createBox(Vector3(0.9f, 0.6f, 0.7f))
    val physicsMaterial = PhysicsMaterialResource()
    root.components.set(InteractableComponent())
    root.components.set(CollisionComponent(listOf(collisionShape), physicsMaterial))

    content.addEntity(root)
    return CircuitSceneHandles(
        sceneRoot = root, boardGroup = boardGroup, boardMat = boardMat,
        batteryMat = batteryMat, resistorMat = resistorMat, bandMats = bandMats,
        ledDome = ledDome, ledDomeMat = ledDomeMat, ledHalo = ledHalo, ledHaloMat = ledHaloMat,
        capBody = capBody, capTop = capTop, capMat = capMat,
        coilRings = coilRings, coilMat = coilMat, bridgeLegs = bridgeLegs, bridgeMat = bridgeMat,
        pulses = pulses, pulseMat = pulseMat, ledLight = ledLight, hudAttachment = hudEntity,
        meshesToClose = meshes, collisionShape = collisionShape, physicsMaterial = physicsMaterial
    )
}

private fun applyCircuitState(
    h: CircuitSceneHandles,
    analysis: CircuitAnalysis,
    mode: VisualMode,
    pulsePhase: Float,
    pitchDeg: Float,
    yawDeg: Float,
    scale: Float
) {
    h.boardGroup.components[TransformComponent::class.java]?.apply {
        setEulerAngles(EulerAngles(pitchDeg, yawDeg, 0f))
        setScaleVector(Vector3(scale))
    }

    // Resistor 4-band colors reflect exact resistance value live
    val b = analysis.resistorBands
    val bColors = listOf(CircuitEngine.BAND_RGB[b.d1], CircuitEngine.BAND_RGB[b.d2], CircuitEngine.BAND_RGB[b.multiplier])
    for (i in 0..2) {
        h.bandMats[i].setBaseColor(c4(bColors[i][0], bColors[i][1], bColors[i][2]))
    }

    // Show preset-specific 3D components
    val isLed = analysis.preset == CircuitPreset.LED_LIMITER
    val isRc = analysis.preset == CircuitPreset.RC_LOWPASS
    val isRlc = analysis.preset == CircuitPreset.RLC_TANK
    val isBridge = analysis.preset == CircuitPreset.WHEATSTONE

    h.ledDome.enabled = isLed || isBridge
    h.ledHalo.enabled = (isLed || isBridge) && analysis.powerOn && analysis.ledBrightness > 0.1f
    h.capBody.enabled = isRc || isRlc
    h.capTop.enabled = isRc || isRlc
    h.coilRings.forEach { it.enabled = isRlc }
    h.bridgeLegs.forEach { it.enabled = isBridge }

    // Materials by visualization mode
    val resHeat = (analysis.resistorPowerMw / 250.0).toFloat().coerceIn(0f, 1f)
    when (mode) {
        VisualMode.PHYSICAL -> {
            h.boardMat.setBaseColor(c4(0.06f, 0.22f, 0.19f))
            h.batteryMat.setBaseColor(c4(0.14f, 0.18f, 0.26f))
            h.resistorMat.setBaseColor(c4(0.86f, 0.74f, 0.56f))
            h.resistorMat.setEmissiveColor(c4(0f, 0f, 0f))
            h.capMat.setBaseColor(c4(0.12f, 0.38f, 0.84f))
            h.coilMat.setBaseColor(c4(0.90f, 0.48f, 0.18f))
            h.bridgeMat.setBaseColor(c4(0.26f, 0.68f, 0.88f))
        }
        VisualMode.CURRENT_FLOW -> {
            h.boardMat.setBaseColor(c4(0.04f, 0.08f, 0.16f))
            h.batteryMat.setBaseColor(c4(0.08f, 0.16f, 0.28f))
            h.resistorMat.setBaseColor(c4(0.24f, 0.32f, 0.48f))
            h.resistorMat.setEmissiveColor(c4(0.04f, 0.14f, 0.24f))
            h.capMat.setBaseColor(c4(0.10f, 0.46f, 0.78f))
            h.coilMat.setBaseColor(c4(0.22f, 0.76f, 0.96f))
            h.bridgeMat.setBaseColor(c4(0.16f, 0.72f, 0.96f))
        }
        VisualMode.THERMAL -> {
            val rgb = CircuitEngine.thermalRgb(if (analysis.powerOn) resHeat else 0f)
            val cool = CircuitEngine.thermalRgb(0.10f)
            h.boardMat.setBaseColor(c4(0.06f, 0.10f, 0.24f))
            h.batteryMat.setBaseColor(c4(cool[0], cool[1], cool[2]))
            h.resistorMat.setBaseColor(c4(rgb[0], rgb[1], rgb[2]))
            h.resistorMat.setEmissiveColor(c4(rgb[0] * 0.55f, rgb[1] * 0.55f, rgb[2] * 0.55f))
            h.capMat.setBaseColor(c4(cool[0], cool[1], cool[2]))
            val coilRgb = CircuitEngine.thermalRgb(if (analysis.powerOn) resHeat * 0.45f else 0f)
            h.coilMat.setBaseColor(c4(coilRgb[0], coilRgb[1], coilRgb[2]))
            h.bridgeMat.setBaseColor(c4(rgb[0] * 0.8f, rgb[1] * 0.8f, rgb[2] * 0.8f))
        }
    }

    // LED glow intensity & overload crimson shift
    val bright = if (analysis.powerOn) analysis.ledBrightness.coerceIn(0.08f, 1.3f) else 0.05f
    if (analysis.isOverload) {
        h.ledDomeMat.setBaseColor(c4(0.98f, 0.22f, 0.24f))
        h.ledDomeMat.setEmissiveColor(c4(0.95f, 0.15f, 0.15f))
        h.ledHaloMat.setBaseColor(c4(1.0f, 0.25f, 0.20f, 0.38f))
        h.ledHaloMat.setEmissiveColor(c4(1.0f, 0.20f, 0.15f, 0.38f))
        h.ledLight.components[PointLightComponent::class.java]?.color = c4(1.0f, 0.24f, 0.22f)
    } else if (analysis.powerOn) {
        h.ledDomeMat.setBaseColor(c4(0.14f, 0.94f, 0.64f))
        h.ledDomeMat.setEmissiveColor(c4(0.10f * bright, 0.80f * bright, 0.52f * bright))
        h.ledHaloMat.setBaseColor(c4(0.18f, 0.96f, 0.72f, 0.28f))
        h.ledHaloMat.setEmissiveColor(c4(0.14f * bright, 0.82f * bright, 0.60f * bright, 0.28f))
        h.ledLight.components[PointLightComponent::class.java]?.color = c4(0.20f, 0.95f, 0.68f)
    } else {
        h.ledDomeMat.setBaseColor(c4(0.20f, 0.30f, 0.28f))
        h.ledDomeMat.setEmissiveColor(c4(0f, 0f, 0f))
        h.ledLight.components[PointLightComponent::class.java]?.color = c4(0.12f, 0.22f, 0.35f)
    }

    // Current-flow pulse spheres along exact 3D wire loop
    val showPulses = analysis.powerOn && analysis.currentMa > 0.2
    val pulseRadius = if (mode == VisualMode.CURRENT_FLOW) 0.022f else 0.013f
    if (analysis.isOverload) {
        h.pulseMat.setBaseColor(c4(1.0f, 0.42f, 0.14f))
        h.pulseMat.setEmissiveColor(c4(1.0f, 0.30f, 0.08f))
    } else if (mode == VisualMode.CURRENT_FLOW) {
        h.pulseMat.setBaseColor(c4(0.22f, 0.95f, 1.0f))
        h.pulseMat.setEmissiveColor(c4(0.18f, 0.88f, 1.0f))
    } else {
        h.pulseMat.setBaseColor(c4(0.98f, 0.80f, 0.24f))
        h.pulseMat.setEmissiveColor(c4(0.92f, 0.68f, 0.14f))
    }
    h.pulses.forEachIndexed { idx, e ->
        if (showPulses) {
            val wp = CircuitEngine.interpolateWireLoop(pulsePhase + idx.toFloat() / PULSE_POOL.toFloat())
            e.components[TransformComponent::class.java]?.apply {
                setPosition(Vector3(wp.x, wp.y, wp.z))
                setScaleVector(Vector3(pulseRadius))
            }
            e.enabled = true
        } else {
            e.enabled = false
        }
    }
}

private fun disposeCircuitScene(h: CircuitSceneHandles?) {
    h ?: return
    h.hudAttachment?.removeFromParent()
    h.sceneRoot.removeFromParent()
    h.sceneRoot.takeIf { it.valid }?.destroy()
    h.collisionShape.takeIf { it.valid }?.close()
    h.physicsMaterial.takeIf { it.valid }?.close()
    h.meshesToClose.forEach { m -> m.takeIf { it.valid }?.close() }
}

@Composable
private fun CircuitSpatialScene(
    modifier: Modifier,
    rootPos: Vector3,
    panelId: String,
    panelPos: Vector3,
    panelEuler: EulerAngles,
    panelScale: Vector3,
    initialScale: Float,
    onOpen: (Boolean) -> Unit,
    panelContent: @Composable () -> Unit
) {
    val context = LocalContext.current
    val analysis = CircuitStore.analysis
    val mode = CircuitStore.visualMode

    var handles by remember { mutableStateOf<CircuitSceneHandles?>(null) }
    var pulsePhase by remember { mutableFloatStateOf(0f) }
    var yaw by remember { mutableFloatStateOf(0f) }
    var pitch by remember { mutableFloatStateOf(22f) }
    var userScale by remember { mutableFloatStateOf(initialScale) }
    var isScaling by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(33L)
            val a = CircuitStore.analysis
            if (a.powerOn && a.currentMa > 0.2) {
                val speed = (0.0025f + (a.currentMa / 40.0).toFloat() * 0.0085f).coerceIn(0.002f, 0.016f)
                pulsePhase = (pulsePhase + speed) % 1f
            }
        }
    }

    DisposableEffect(Unit) {
        onOpen(true)
        onDispose {
            onOpen(false)
            disposeCircuitScene(handles)
            handles = null
        }
    }

    SpatialView(
        modifier = modifier
            .pointerInput(Unit) {
                detectSpatialDragGesture(
                    targetedToEntity = handles?.sceneRoot?.let { TargetEntity.hit(it) },
                    context = context,
                    onDrag = { drag ->
                        if (!isScaling) {
                            yaw = (yaw + drag.dragAmount.x * 160f) % 360f
                            pitch = (pitch - drag.dragAmount.y * 120f).coerceIn(-35f, 70f)
                        }
                    }
                )
            }
            .pointerInput(Unit) {
                detectSpatialScaleGesture(
                    targetedToEntity = handles?.sceneRoot?.let { TargetEntity.hit(it) },
                    context = context,
                    onScaleStart = { isScaling = true },
                    onScaleEnd = { isScaling = false },
                    onScale = { sv -> userScale = (userScale * sv.scaleValue).coerceIn(0.45f, 2.0f) }
                )
            },
        initial = { content, attachments ->
            val panel = attachments.entity(panelId)?.apply {
                components[TransformComponent::class.java]?.apply {
                    setPosition(panelPos)
                    setEulerAngles(panelEuler)
                    setScaleVector(panelScale)
                }
                content.addEntity(this)
            }
            val h = buildCircuitScene(content, rootPos, panel)
            applyCircuitState(h, analysis, mode, pulsePhase, pitch, yaw, userScale)
            handles = h
        },
        update = { _, _ ->
            handles?.let { applyCircuitState(it, analysis, mode, pulsePhase, pitch, yaw, userScale) }
        },
        attachments = {
            AttachmentPanel(id = panelId) { panelContent() }
        }
    )
}

@Composable
private fun StageBtn(modifier: Modifier, id: String, label: String, onClick: () -> Unit) {
    Button(
        modifier = modifier.semantics { contentDescription = id },
        onClick = onClick
    ) { Text(label, maxLines = 1, softWrap = false) }
}

@Composable
fun CircuitMixedStage() {
    val spatialNavigator = LocalSpatialNavigator.current
    val scope = rememberCoroutineScope()
    val a = CircuitStore.analysis
    val mode = CircuitStore.visualMode

    CircuitSpatialScene(
        modifier = Modifier,
        rootPos = Vector3(-0.34f, 1.32f, -1.72f),
        panelId = STAGE_PANEL_ID,
        panelPos = Vector3(0.68f, 1.42f, -1.78f),
        panelEuler = EulerAngles(0f, -16f, 0f),
        panelScale = Vector3(1.42f),
        initialScale = 1.25f,
        onOpen = { CircuitStore.isMixedStageOpen = it }
    ) {
        Column(
            modifier = Modifier
                .width(480.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xF00B172B))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("CIRCUITFORGE XR • 3D MIXED STAGE", style = PicoTheme.typography.labelMedium, color = Color(0xFF38BDF8), maxLines = 1)
                    Text(a.preset.shortName, style = PicoTheme.typography.headlineSmall, color = Color.White, maxLines = 1)
                }
                Badge { Text(a.safetyStatus, maxLines = 1) }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF132642))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    "V=${String.format("%.1f", a.voltageV)} V  |  R=${a.resistanceOhm.toInt()} Ω  |  I=${String.format("%.2f", a.currentMa)} mA",
                    style = PicoTheme.typography.titleSmall, color = Color.White, maxLines = 1
                )
                Text(
                    "Power ${String.format("%.1f", a.resistorPowerMw)} mW  |  Band: ${a.resistorBands.label}",
                    style = PicoTheme.typography.bodySmall, color = Color(0xFF7DD3FC), maxLines = 1
                )
                val extra = when {
                    a.characteristicHz > 0.0 -> "Freq ${String.format("%.1f", a.characteristicHz)} Hz  |  τ ${String.format("%.2f", a.timeConstantMs)} ms"
                    a.preset == CircuitPreset.WHEATSTONE -> "Vbridge ${String.format("%+.1f", a.bridgeVoltageMv)} mV  |  KVL ${String.format("%.4f", a.kvlResidualV)} V"
                    else -> "Vf ${String.format("%.1f", a.ledDropV)} V  |  KVL Residual ${String.format("%.4f", a.kvlResidualV)} V"
                }
                Text(extra, style = PicoTheme.typography.bodySmall, color = if (a.isOverload) Color(0xFFF87171) else Color(0xFF34D399), maxLines = 1)
            }

            Text("Circuit Preset", style = PicoTheme.typography.labelMedium, color = Color(0xFF94A3B8), maxLines = 1)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StageBtn(Modifier.weight(1f), "stage_circuit_led", "LED DC") { CircuitStore.selectPreset(CircuitPreset.LED_LIMITER) }
                StageBtn(Modifier.weight(1f), "stage_circuit_rc", "RC Filter") { CircuitStore.selectPreset(CircuitPreset.RC_LOWPASS) }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StageBtn(Modifier.weight(1f), "stage_circuit_rlc", "RLC Tank") { CircuitStore.selectPreset(CircuitPreset.RLC_TANK) }
                StageBtn(Modifier.weight(1f), "stage_circuit_bridge", "Bridge") { CircuitStore.selectPreset(CircuitPreset.WHEATSTONE) }
            }

            Text("Visual Mode: ${mode.label}", style = PicoTheme.typography.labelMedium, color = Color(0xFF94A3B8), maxLines = 1)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StageBtn(Modifier.weight(1f), "stage_mode_physical", "Physical") { CircuitStore.visualMode = VisualMode.PHYSICAL }
                StageBtn(Modifier.weight(1f), "stage_mode_flow", "Flow") { CircuitStore.visualMode = VisualMode.CURRENT_FLOW }
                StageBtn(Modifier.weight(1f), "stage_mode_thermal", "Thermal") { CircuitStore.visualMode = VisualMode.THERMAL }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StageBtn(Modifier.weight(1f), "stage_volt_up", "V+") { CircuitStore.stepVoltage(+1) }
                StageBtn(Modifier.weight(1f), "stage_res_up", "R-") { CircuitStore.stepResistance(-1) }
                StageBtn(Modifier.weight(1f), "stage_power_btn", if (a.powerOn) "Power ON" else "Power OFF") {
                    CircuitStore.powerOn = !CircuitStore.powerOn
                }
            }

            Button(
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "stage_exit_btn" },
                onClick = {
                    scope.launch {
                        CircuitStore.isMixedStageOpen = false
                        spatialNavigator.closeStage()
                        spatialNavigator.restoreWindowContainer()
                    }
                }
            ) { Text("Return to Workbench", maxLines = 1, softWrap = false) }
        }
    }
}

@Composable
fun WindowContainerScope.CircuitVolume(modifier: Modifier = Modifier) {
    val spatialNavigator = LocalSpatialNavigator.current
    val a = CircuitStore.analysis
    val mode = CircuitStore.visualMode

    Box(modifier = modifier) {
        CircuitSpatialScene(
            modifier = Modifier,
            rootPos = Vector3(0f, -0.04f, -0.08f),
            panelId = VOLUME_HUD_ID,
            panelPos = Vector3(0f, 0.34f, -0.05f),
            panelEuler = EulerAngles(0f, 0f, 0f),
            panelScale = Vector3(1f),
            initialScale = 1.0f,
            onOpen = { CircuitStore.isVolumeOpen = it }
        ) {
            Column(
                modifier = Modifier
                    .width(440.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xE60B172B))
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("3D VOLUME • ${a.preset.shortName}", style = PicoTheme.typography.titleMedium, color = Color.White, maxLines = 1)
                    Badge { Text("${String.format("%.1f", a.currentMa)} mA", maxLines = 1) }
                }
                Text(
                    "V=${String.format("%.1f", a.voltageV)} V | R=${a.resistanceOhm.toInt()} Ω | ${a.safetyStatus}",
                    style = PicoTheme.typography.bodySmall, color = Color(0xFF34D399), maxLines = 1
                )
            }
        }

        Toolbar(cornerSize = 48.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StageBtn(Modifier, "volume_next_circuit", "Next Circuit") { CircuitStore.cyclePreset() }
                StageBtn(Modifier, "volume_cycle_mode", mode.label) {
                    val all = VisualMode.values()
                    CircuitStore.visualMode = all[(mode.ordinal + 1) % all.size]
                }
                StageBtn(Modifier, "volume_power", if (a.powerOn) "Power ON" else "Power OFF") {
                    CircuitStore.powerOn = !CircuitStore.powerOn
                }
                StageBtn(Modifier, "volume_close", "Close 3D") {
                    CircuitStore.isVolumeOpen = false
                    spatialNavigator.closeWindowContainer(WINDOW_CONTAINER_3D_VOLUME, VOLUME_INSTANCE_ID)
                }
            }
        }
    }
}

suspend fun toggleCircuitStage(spatialNavigator: com.pico.spatial.ui.platform.containers.SpatialNavigator) {
    if (CircuitStore.isMixedStageOpen) {
        CircuitStore.isMixedStageOpen = false
        spatialNavigator.closeStage()
        spatialNavigator.restoreWindowContainer()
    } else {
        if (CircuitStore.isVolumeOpen) {
            spatialNavigator.closeWindowContainer(WINDOW_CONTAINER_3D_VOLUME, VOLUME_INSTANCE_ID)
            CircuitStore.isVolumeOpen = false
        }
        spatialNavigator.openStage(id = STAGE_3D_CIRCUIT, style = StageStyle.Mixed)
        CircuitStore.isMixedStageOpen = true
        delay(150L)
        spatialNavigator.minimizeWindowContainer()
    }
}
