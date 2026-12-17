import test from "node:test";
import assert from "node:assert/strict";
import { acquireLock, createRequestGate, releaseLock } from "./inFlightLock.js";

test("inFlightLock tracks concurrent row IDs independently without overwriting", () => {
  const inFlight = new Set();

  assert.equal(acquireLock(inFlight, 1), true);
  assert.equal(acquireLock(inFlight, 1), false);
  assert.equal(acquireLock(inFlight, 2), true);
  assert.equal(inFlight.has(1), true);
  assert.equal(inFlight.has(2), true);

  releaseLock(inFlight, 2);
  assert.equal(inFlight.has(1), true);
  assert.equal(inFlight.has(2), false);
  assert.equal(acquireLock(inFlight, 1), false);

  releaseLock(inFlight, 1);
  assert.equal(inFlight.has(1), false);
  assert.equal(acquireLock(inFlight, 1), true);
});

test("createRequestGate invalidates stale requests on supersede and close", () => {
  const gate = createRequestGate();

  const t1 = gate.issue();
  assert.equal(gate.isCurrent(t1), true);

  const t2 = gate.issue();
  assert.equal(gate.isCurrent(t1), false);
  assert.equal(gate.isCurrent(t2), true);

  gate.invalidate();
  assert.equal(gate.isCurrent(t2), false);
});
