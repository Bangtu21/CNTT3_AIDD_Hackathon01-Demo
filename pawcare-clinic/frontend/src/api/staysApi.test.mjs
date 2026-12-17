import test from "node:test";
import assert from "node:assert/strict";
import { cancelStay, fetchStayHistory, fetchStays, rescheduleStay } from "./staysApi.js";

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

test("rescheduleStay posts newCheckInDate and returns stay, fee, history", async () => {
  const originalFetch = globalThis.fetch;
  try {
    let calledUrl = "";
    let calledOptions = null;
    globalThis.fetch = async (url, options) => {
      calledUrl = url;
      calledOptions = options;
      return {
        ok: true,
        json: async () => ({
          stay: { id: 15, checkInDate: "2026-12-25", rescheduleCount: 1, totalFee: 60000 },
          fee: 60000,
          history: [
            {
              id: 1,
              stayId: 15,
              oldCheckInDate: "2026-12-21",
              newCheckInDate: "2026-12-25",
              noticeDays: 1,
              fee: 60000,
              rescheduledDate: "2026-12-20",
            },
          ],
        }),
      };
    };

    const res = await rescheduleStay(15, "2026-12-25");
    assert.equal(calledUrl, "/api/stays/15/reschedule");
    assert.equal(calledOptions.method, "POST");
    assert.equal(calledOptions.headers["Content-Type"], "application/json");
    assert.equal(calledOptions.body, JSON.stringify({ newCheckInDate: "2026-12-25" }));
    assert.equal(res.fee, 60000);
    assert.equal(res.history.length, 1);

    globalThis.fetch = async () => ({
      ok: false,
      status: 409,
      json: async () => ({ error: "Maximum reschedule limit (2) reached" }),
    });
    await assert.rejects(() => rescheduleStay(10, "2026-12-29"), /Maximum reschedule limit \(2\) reached/);
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test("fetchStayHistory requests /api/stays/:id/history and surfaces 404", async () => {
  const originalFetch = globalThis.fetch;
  try {
    let calledUrl = "";
    globalThis.fetch = async (url) => {
      calledUrl = url;
      return { ok: true, json: async () => ({ stay: { id: 15 }, history: [] }) };
    };

    const res = await fetchStayHistory(15);
    assert.equal(calledUrl, "/api/stays/15/history");
    assert.deepEqual(res.history, []);

    globalThis.fetch = async () => ({
      ok: false,
      status: 404,
      json: async () => ({ error: "Stay not found" }),
    });
    await assert.rejects(() => fetchStayHistory(999), /Stay not found/);
  } finally {
    globalThis.fetch = originalFetch;
  }
});
