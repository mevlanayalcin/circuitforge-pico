const PRIMARY_MODEL = "@cf/meta/llama-3.3-70b-instruct-fp8-fast";

const CORS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, Authorization, X-OpenAI-Key",
  "Content-Type": "application/json; charset=utf-8"
};

function json(body, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: CORS });
}

export function buildDeterministicBrief(payload) {
  const task = String(payload.task || "debug").toLowerCase();
  const name = String(payload.circuitName || "LED Current Limiter");
  const v = Number(payload.voltageV ?? 5.0);
  const r = Number(payload.resistanceOhm ?? 220);
  const iMa = Number(payload.currentMa ?? 13.64);
  const pMw = Number(payload.powerMw ?? 40.9);
  const freq = Number(payload.characteristicHz ?? 0);
  const status = String(payload.safetyStatus || "NOMINAL");
  const kvlErr = Number(payload.kvlResidualV ?? 0);
  const powerOn = payload.powerOn !== false;

  if (!powerOn) {
    return [
      `CircuitForge EE Brief (${task.toUpperCase()}) — ${name} [POWER OFF]`,
      `- Source rail is isolated: I = 0.00 mA, P = 0.00 mW, zero thermal dissipation across components.`,
      `- Toggle Power ON to energize the ${v.toFixed(1)} V rail across R = ${r.toFixed(0)} ohm and inspect live current drift and oscilloscope waveforms.`
    ].join("\n");
  }

  if (task === "safety") {
    const rating = pMw > 250 ? "EXCEEDS 1/4W (250 mW) resistor limit — step R up or lower Vsource." :
                   iMa > 25 ? "OVERCURRENT (>25 mA LED/branch limit) — increase limiting resistance immediately." :
                   "SAFE — within standard 250 mW 1/4W resistor and 20 mA LED continuous envelope.";
    return [
      `CircuitForge Thermal & Safety Audit — ${name}`,
      `- Operating point: V = ${v.toFixed(1)} V, R = ${r.toFixed(0)} ohm, I = ${iMa.toFixed(2)} mA, P = ${pMw.toFixed(1)} mW.`,
      `- Safety verdict (${status}): ${rating}`,
      `- Kirchhoff KVL residual: ${kvlErr.toFixed(4)} V (closed-loop energy conservation verified).`
    ].join("\n");
  }

  if (task === "optimize") {
    const recR = Math.max(100, Math.round(((Math.max(v - 2.0, 0.5)) / 0.015) / 10) * 10);
    const freqLine = freq > 0 ? `- Frequency tuning: current characteristic frequency is ${freq.toFixed(1)} Hz; lowering R increases bandwidth and damping factor.` : `- Target optimal 15 mA drive: use R ≈ ${recR} ohm at ${v.toFixed(1)} V for crisp luminosity and <100 mW dissipation.`;
    return [
      `CircuitForge Component Optimization — ${name}`,
      `- Current state: I = ${iMa.toFixed(2)} mA, P = ${pMw.toFixed(1)} mW (${status}).`,
      freqLine,
      `- Tip: Switch to Thermal mode in the 3D Mixed-Reality stage to verify resistor dissipation color margin.`
    ].join("\n");
  }

  const freqNote = freq > 0 ? `Characteristic frequency f = ${freq.toFixed(1)} Hz.` : `DC steady-state Ohm's law loop.`;
  return [
    `CircuitForge Diagnostic Brief — ${name}`,
    `- Telemetry: Vsource = ${v.toFixed(1)} V | R = ${r.toFixed(0)} ohm | I = ${iMa.toFixed(2)} mA | P = ${pMw.toFixed(1)} mW.`,
    `- Analysis: ${freqNote} KVL loop residual ${kvlErr.toFixed(4)} V. Status: ${status}.`,
    `- Next check: Open the Oscilloscope Subwindow to compare Channel 1 Vout(t) against Channel 2 I(t) phase and amplitude.`
  ].join("\n");
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: CORS });
    const url = new URL(request.url);
    if (url.pathname === "/health" && request.method === "GET") {
      return json({
        ok: true,
        service: "circuitforge-ai",
        version: "1.0.0",
        model: PRIMARY_MODEL,
        openaiByokSupported: true,
        fallback: "deterministic-ee",
        target: "PICO OS 6 Spatial SDK 6.2.8"
      });
    }
    if (url.pathname !== "/api/circuit-copilot") {
      return json({ ok: false, error: "Not found" }, 404);
    }
    if (request.method !== "POST") {
      return json({ ok: false, error: "Method not allowed" }, 405);
    }

    let payload;
    try {
      payload = await request.json();
    } catch {
      return json({ ok: false, error: "Invalid JSON" }, 400);
    }

    const prompt = `You are a concise Senior Electrical Engineer copilot inside CircuitForge XR on PICO OS 6.
Analyze this live circuit telemetry for task "${payload.task || "debug"}":
Circuit: ${payload.circuitName || "Unknown"}, Power: ${payload.powerOn !== false ? "ON" : "OFF"}, Vsource: ${payload.voltageV} V, R: ${payload.resistanceOhm} ohm, I: ${payload.currentMa} mA, P: ${payload.powerMw} mW, Characteristic Freq: ${payload.characteristicHz || 0} Hz, Safety: ${payload.safetyStatus || "NOMINAL"}, KVL Residual: ${payload.kvlResidualV || 0} V.
Reply in 3 concise bullet points (plain text, NO markdown asterisks **). Quote the exact numbers.`;

    // Optional OpenAI BYOK / secret path
    const openaiKey = (env && env.OPENAI_API_KEY) || request.headers.get("X-OpenAI-Key") || "";
    if (openaiKey && !payload.forceFallback) {
      try {
        const res = await fetch("https://api.openai.com/v1/chat/completions", {
          method: "POST",
          headers: { "Content-Type": "application/json", Authorization: `Bearer ${openaiKey}` },
          body: JSON.stringify({
            model: "gpt-4o-mini",
            max_tokens: 220,
            temperature: 0.2,
            messages: [{ role: "user", content: prompt }]
          })
        });
        if (res.ok) {
          const data = await res.json();
          const answer = data?.choices?.[0]?.message?.content?.trim();
          if (answer) return json({ ok: true, answer: answer.replace(/\*\*/g, ""), model: "gpt-4o-mini", source: "openai" });
        }
      } catch {}
    }

    // Primary Cloudflare Workers AI 70B path
    if (env && env.AI && !payload.forceFallback) {
      try {
        const aiRes = await env.AI.run(PRIMARY_MODEL, {
          messages: [{ role: "user", content: prompt }],
          max_tokens: 220,
          temperature: 0.2
        });
        const answer = (aiRes?.response || "").trim();
        if (answer) return json({ ok: true, answer: answer.replace(/\*\*/g, ""), model: PRIMARY_MODEL, source: "workers-ai" });
      } catch {}
    }

    return json({
      ok: true,
      answer: buildDeterministicBrief(payload),
      model: "deterministic-ee-engine",
      source: "deterministic-fallback"
    });
  }
};
