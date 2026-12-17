import test from "node:test";
import assert from "node:assert/strict";
import { cancelStay, fetchStays } from "./staysApi.js";

test("fetchStays builds combined status and petName query params", async () => {
  const originalFetch = globalThis.fetch;
  try {
    let calledUrl = "";
    globalThis.fetch = async (url) => {
      calledUrl = url;
      return { ok: true, json: async () => ({ stays: [] }) };
    };

    await fetchStays({ status: "BOOKED", petName: " milo " });
    assert.equal(calledUrl, "/api/stays?status=BOOKED&petName=+milo+");

    await fetchStays({ petName: " milo " });
    assert.equal(calledUrl, "/api/stays?petName=+milo+");

    await fetchStays({});
    assert.equal(calledUrl, "/api/stays");
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test("cancelStay posts to /api/stays/:id/cancel and surfaces backend error", async () => {
  const originalFetch = globalThis.fetch;
  try {
    let calledUrl = "";
    let calledMethod = "";
    globalThis.fetch = async (url, options) => {
      calledUrl = url;
      calledMethod = options?.method;
      return { ok: true, json: async () => ({ stay: { id: 1, status: "CANCELLED" } }) };
    };

    const okRes = await cancelStay(1);
    assert.equal(calledUrl, "/api/stays/1/cancel");
    assert.equal(calledMethod, "POST");
    assert.equal(okRes.stay.status, "CANCELLED");

    globalThis.fetch = async () => ({
      ok: false,
      status: 409,
      json: async () => ({ error: "Only BOOKED stays can be cancelled" }),
    });
    await assert.rejects(() => cancelStay(4), /Only BOOKED stays can be cancelled/);
  } finally {
    globalThis.fetch = originalFetch;
  }
});
