async function parseResponse(res) {
  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    throw new Error(data.error || `Request failed (${res.status})`);
  }
  return data;
}

export async function fetchHealth() {
  return parseResponse(await fetch("/api/health"));
}

export async function fetchStays({ status = "", petName = "" } = {}) {
  const params = new URLSearchParams();
  if (status !== "") {
    params.append("status", status);
  }
  if (petName !== "") {
    params.append("petName", petName);
  }
  const query = params.toString();
  const url = query ? `/api/stays?${query}` : "/api/stays";
  return parseResponse(await fetch(url));
}

export async function createStay(payload) {
  return parseResponse(
    await fetch("/api/stays", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    })
  );
}

export async function cancelStay(id) {
  return parseResponse(
    await fetch(`/api/stays/${id}/cancel`, {
      method: "POST",
    })
  );
}

export async function rescheduleStay(id, newCheckInDate) {
  return parseResponse(
    await fetch(`/api/stays/${id}/reschedule`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ newCheckInDate }),
    })
  );
}

export async function fetchStayHistory(id) {
  return parseResponse(await fetch(`/api/stays/${id}/history`));
}

export async function completeStay(id, loyaltyCode = "") {
  return parseResponse(
    await fetch(`/api/stays/${id}/complete`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ loyaltyCode }),
    })
  );
}

export async function fetchDailyReport(date = "") {
  const params = new URLSearchParams();
  if (date !== "") {
    params.append("date", date);
  }
  const query = params.toString();
  const url = query ? `/api/reports/daily?${query}` : "/api/reports/daily";
  return parseResponse(await fetch(url));
}
