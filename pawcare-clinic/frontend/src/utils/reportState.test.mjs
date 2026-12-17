import test from "node:test";
import assert from "node:assert/strict";
import { onReportError, onReportSuccess } from "./reportState.js";

test("onReportError returns both inline reportError and top error banner", () => {
  const next = onReportError("date must be a valid YYYY-MM-DD date");
  assert.equal(next.reportError, "date must be a valid YYYY-MM-DD date");
  assert.deepEqual(next.banner, { type: "err", text: "date must be a valid YYYY-MM-DD date" });
});

test("onReportSuccess clears stale error banner on manual recovery but keeps ok banner on auto-refresh", () => {
  const recovered = onReportSuccess({ type: "err", text: "date must be a valid YYYY-MM-DD date" }, true);
  assert.equal(recovered.reportError, null);
  assert.equal(recovered.banner, null);

  const autoRefreshed = onReportSuccess({ type: "ok", text: "Đã hoàn tất đơn #14" }, false);
  assert.equal(autoRefreshed.reportError, null);
  assert.deepEqual(autoRefreshed.banner, { type: "ok", text: "Đã hoàn tất đơn #14" });
});
