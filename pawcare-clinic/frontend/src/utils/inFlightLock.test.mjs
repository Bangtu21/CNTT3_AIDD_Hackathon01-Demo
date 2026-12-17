import test from "node:test";
import assert from "node:assert/strict";
import { acquireLock, releaseLock } from "./inFlightLock.js";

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
