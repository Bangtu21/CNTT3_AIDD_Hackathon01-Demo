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

export async function fetchStays({ status = "" } = {}) {
  const query = status ? `?status=${encodeURIComponent(status)}` : "";
  return parseResponse(await fetch(`/api/stays${query}`));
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
