import test from "node:test";
import assert from "node:assert/strict";
import worker, { buildDeterministicBrief } from "./index.js";

test("GET /health returns 200 ok", async () => {
  const res = await worker.fetch(new Request("https://circuitforge-ai.bedir-ai.workers.dev/health"), {});
  assert.equal(res.status, 200);
  const body = await res.json();
  assert.equal(body.ok, true);
  assert.equal(body.service, "circuitforge-ai");
});

test("POST /api/circuit-copilot returns grounded debug brief", async () => {
  const req = new Request("https://circuitforge-ai.bedir-ai.workers.dev/api/circuit-copilot", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ task: "debug", circuitName: "LED Current Limiter", voltageV: 5.0, resistanceOhm: 220, currentMa: 13.64, powerMw: 40.9, safetyStatus: "NOMINAL", kvlResidualV: 0, forceFallback: true })
  });
  const res = await worker.fetch(req, {});
  assert.equal(res.status, 200);
  const body = await res.json();
  assert.equal(body.ok, true);
  assert.match(body.answer, /13\.64 mA/);
});

test("Safety brief flags overcurrent > 25mA", () => {
  const text = buildDeterministicBrief({ task: "safety", circuitName: "LED", voltageV: 12, resistanceOhm: 100, currentMa: 100, powerMw: 1000, safetyStatus: "OVERLOAD" });
  assert.match(text, /EXCEEDS 1\/4W/);
});

test("Power OFF brief reports 0 mA", () => {
  const text = buildDeterministicBrief({ task: "debug", circuitName: "RC Filter", powerOn: false });
  assert.match(text, /0\.00 mA/);
});

test("Invalid JSON returns 400", async () => {
  const req = new Request("https://circuitforge-ai.bedir-ai.workers.dev/api/circuit-copilot", { method: "POST", body: "{bad" });
  const res = await worker.fetch(req, {});
  assert.equal(res.status, 400);
});

test("Unknown path returns 404", async () => {
  const res = await worker.fetch(new Request("https://circuitforge-ai.bedir-ai.workers.dev/nope"), {});
  assert.equal(res.status, 404);
});
