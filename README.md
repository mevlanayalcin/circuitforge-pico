# CircuitForge XR v1.0

A native Kotlin + PICO SpatialUI **3D Mixed-Reality Electronic Circuit, Animated Current-Flow & Live Oscilloscope Lab** for the **PICO Space Program 2027** (Track A + Best Use of Frontier Models). Zero Material/Material3 dependencies; built on PICO Spatial SDK `6.2.8`.

## Features
- **4 Real Interactive Electronic Circuits (`CircuitEngine.kt`):**
  1. **LED Current Limiter (DC Ohm's Law):** Adjustable `3.3V–12.0V` rail, `100Ω–2.2kΩ` 4-band resistor, LED `Vf = 2.0V`, live luminosity, thermal/overcurrent fault warnings.
  2. **RC Low-Pass Filter:** Real time constant `τ = RC`, `-3 dB` cutoff `fc`, `-45°` phase shift, and exponential charging/discharging waveform.
  3. **RLC Resonant Tank Oscillator:** Natural frequency `f0`, quality factor `Q`, damping ratio `ζ`, underdamped/overdamped sinusoidal traces, and copper inductor coil.
  4. **Wheatstone Precision Sensor Bridge:** 4-resistor differential sensor bridge with exact imbalance millivolt readout (`BALANCED` vs `DEFLECTION`).
- **3D Mixed-Reality Stage (`StageStyle.Mixed`) + Volumetric Container (`Form.Volumetric`):**
  - Sculpted PBR PCB breadboard, copper traces, brass standoffs, battery terminals, live color-coded 4-band resistor, glowing LED dome + halo, electrolytic capacitor, copper inductor turns, Wheatstone diamond legs, and **16 animated current-pulse spheres** racing along the 3D wire loop at speed proportional to live `I_mA`.
  - **3 Visual Modes:** `Physical`, `Flow` (luminous electron drift), and `Thermal` (infrared `P = I²R` heat coloring).
- **Planar Electronics Workbench + 3 Detached Spatial Subwindows:**
  - Live animated Dual-Channel Oscilloscope Canvas (`CH1 Vout(t)` cyan + `CH2 I(t)` amber).
  - Detached **Oscilloscope & Bode Subwindow**, **Component BOM & Kirchhoff KVL Audit Subwindow**, and **Frontier AI EE Copilot Subwindow** backed by `https://circuitforge-ai.bedir-ai.workers.dev`.

## Build & Test
```bash
ANDROID_HOME=/home/ubuntu/android-sdk ./gradlew clean testDebugUnitTest assembleDebug --no-daemon
```

## License
MIT — see `LICENSE`.

## Live PICO OS 6 Emulator Screenshots (`6.2.1`)

All screenshots below are captured directly from the official PICO OS 6 Emulator (`6.2.1`, ARM64) running `com.bedirai.circuitforge` v1.0.0 with zero crashes:

| Spatial Circuit Workbench (LED DC) | RLC Tank + Oscilloscope & Bode Subwindow |
|---|---|
| ![Workbench](docs/screenshots/01_workbench_led.png) | ![Scope RLC](docs/screenshots/02_subwindow_scope_rlc.png) |

| 3D Mixed-Reality PCB — LED & 4-Band Resistor | 3D RLC Tank — Inductor Coil, Cap & Flow + 6DoF |
|---|---|
| ![LED 3D](docs/screenshots/03_stage_led_physical.png) | ![RLC Flow](docs/screenshots/04_stage_rlc_flow_6dof.png) |

| 3D Infrared Thermal Overload (`9V / 100Ω / 490mW`) | Native PICO OS 6 3D Volume Container |
|---|---|
| ![Thermal Overload](docs/screenshots/05_stage_thermal_overload.png) | ![3D Volume](docs/screenshots/06_volume_container.png) |

## Verification Summary
- **Unit & Worker Tests:** `24/24` JUnit 4 tests (`CircuitEngineTest.kt`) + `6/6` Node.js Worker tests (`index.test.mjs`) — `0` failures, `0` errors
- **Live AI EE Backend:** `https://circuitforge-ai.bedir-ai.workers.dev/health` (`HTTP 200`), `POST /api/circuit-copilot` (`HTTP 200`)
- **APK Release:** Installable debug APK `circuitforge-xr-v1.0.0-debug.apk` in GitHub Release `v1.0.0`
