const tokenInput = document.getElementById("syncToken");
const refreshBtn = document.getElementById("refreshBtn");
const devicesList = document.getElementById("devicesList");
const commandForm = document.getElementById("commandForm");
const cmdStatus = document.getElementById("cmdStatus");
const geminiForm = document.getElementById("geminiForm");
const geminiReply = document.getElementById("geminiReply");

function getAuthHeaders() {
  const token = tokenInput.value.trim();
  const headers = { "Content-Type": "application/json" };
  if (token) headers.Authorization = `Bearer ${token}`;
  return headers;
}

function renderDevices(devices) {
  devicesList.replaceChildren();
  if (!devices || devices.length === 0) {
    const empty = document.createElement("div");
    empty.className = "empty";
    empty.textContent = "No synced Android devices yet.";
    devicesList.appendChild(empty);
    return;
  }

  for (const dev of devices) {
    const box = document.createElement("div");
    box.className = "device-card";

    const title = document.createElement("strong");
    title.textContent = `${dev.deviceModel || "Android"} (${dev.deviceId})`;
    box.appendChild(title);

    const meta = document.createElement("div");
    meta.className = "muted";
    meta.textContent = `${dev.androidVersion || ""} • App v${dev.appVersion || "2.0"} • Last seen: ${dev.lastSeen || ""}`;
    box.appendChild(meta);

    const pills = document.createElement("div");
    pills.className = "pill-row";
    const perms = dev.permissionsSummary || {};
    for (const [key, enabled] of Object.entries(perms)) {
      const pill = document.createElement("span");
      pill.className = enabled ? "pill" : "pill off";
      pill.textContent = `${key}: ${enabled ? "ON" : "OFF"}`;
      pills.appendChild(pill);
    }
    box.appendChild(pills);
    devicesList.appendChild(box);
  }
}

refreshBtn.addEventListener("click", async () => {
  try {
    const resp = await fetch("/.netlify/functions/agent-sync", {
      method: "GET",
      headers: getAuthHeaders()
    });
    const data = await resp.json();
    if (!resp.ok) {
      devicesList.replaceChildren();
      const err = document.createElement("div");
      err.className = "empty";
      err.textContent = data.message || `HTTP ${resp.status}`;
      devicesList.appendChild(err);
      return;
    }
    renderDevices(data.devices);
  } catch (err) {
    devicesList.textContent = `Network error: ${err.message}`;
  }
});

commandForm.addEventListener("submit", async (e) => {
  e.preventDefault();
  cmdStatus.textContent = "Sending command...";
  try {
    const resp = await fetch("/.netlify/functions/agent-sync", {
      method: "POST",
      headers: getAuthHeaders(),
      body: JSON.stringify({
        mode: "queue_command",
        deviceId: document.getElementById("cmdDeviceId").value.trim(),
        actionType: document.getElementById("cmdActionType").value,
        target: document.getElementById("cmdTarget").value.trim(),
        payload: document.getElementById("cmdPayload").value.trim()
      })
    });
    const data = await resp.json();
    cmdStatus.textContent = data.message || (resp.ok ? "Queued!" : `Error ${resp.status}`);
  } catch (err) {
    cmdStatus.textContent = `Network error: ${err.message}`;
  }
});

geminiForm.addEventListener("submit", async (e) => {
  e.preventDefault();
  const prompt = document.getElementById("geminiPrompt").value.trim();
  if (!prompt) return;
  geminiReply.textContent = "Thinking...";
  try {
    const resp = await fetch("/.netlify/functions/gemini-chat", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ prompt })
    });
    const data = await resp.json();
    geminiReply.textContent = data.reply || data.message || "Done.";
  } catch (err) {
    geminiReply.textContent = `Network error: ${err.message}`;
  }
});
