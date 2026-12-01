import crypto from "node:crypto";

// In-memory store per warm serverless instance (replace with Netlify Blobs or external DB for multi-instance persistence)
const deviceRegistry = new Map();
const commandQueue = [];

function verifyBearer(request) {
  const expected = process.env.AGENT_SYNC_TOKEN || "";
  if (!expected) return { ok: false, status: 503, error: "AGENT_SYNC_TOKEN not configured on Netlify." };
  const auth = request.headers.get("authorization") || "";
  const token = auth.startsWith("Bearer ") ? auth.slice(7).trim() : "";
  if (!token) return { ok: false, status: 401, error: "Missing Bearer token." };
  const a = Buffer.from(token);
  const b = Buffer.from(expected);
  if (a.length !== b.length || !crypto.timingSafeEqual(a, b)) {
    return { ok: false, status: 403, error: "Invalid Bearer token." };
  }
  return { ok: true };
}

function json(body, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json" }
  });
}

export default async (request) => {
  const authCheck = verifyBearer(request);
  if (!authCheck.ok) {
    return json({ ok: false, message: authCheck.error }, authCheck.status);
  }

  if (request.method === "GET") {
    return json({
      ok: true,
      serverTime: new Date().toISOString(),
      devices: Array.from(deviceRegistry.values()),
      queuedCommands: commandQueue.slice(-25)
    });
  }

  if (request.method !== "POST") {
    return json({ ok: false, message: "Method not allowed" }, 405);
  }

  let body;
  try {
    body = await request.json();
  } catch {
    return json({ ok: false, message: "Invalid JSON payload" }, 400);
  }

  // Web dashboard queueing a remote command for an Android companion device
  if (body.mode === "queue_command") {
    const cmd = {
      commandId: crypto.randomUUID(),
      deviceId: String(body.deviceId || "all"),
      actionType: String(body.actionType || "SPEAK").toUpperCase(),
      target: String(body.target || ""),
      payload: String(body.payload || ""),
      createdAt: new Date().toISOString()
    };
    commandQueue.push(cmd);
    return json({ ok: true, message: "Command queued for Android confirmation.", command: cmd });
  }

  // Android companion sync heartbeat
  const deviceId = String(body.deviceId || "").trim();
  if (!deviceId) {
    return json({ ok: false, message: "deviceId is required" }, 400);
  }

  const ackIds = Array.isArray(body.acknowledgedCommandIds) ? body.acknowledgedCommandIds : [];
  if (ackIds.length > 0) {
    for (let i = commandQueue.length - 1; i >= 0; i--) {
      if (ackIds.includes(commandQueue[i].commandId)) {
        commandQueue.splice(i, 1);
      }
    }
  }

  deviceRegistry.set(deviceId, {
    deviceId,
    deviceModel: String(body.deviceModel || "Android Device"),
    androidVersion: String(body.androidVersion || ""),
    appVersion: String(body.appVersion || "2.0"),
    permissionsSummary: body.permissionsSummary || {},
    tasks: Array.isArray(body.tasks) ? body.tasks : [],
    recentNotifications: Array.isArray(body.recentNotifications) ? body.recentNotifications : [],
    lastSeen: new Date().toISOString()
  });

  const pendingForDevice = commandQueue.filter(
    (c) => c.deviceId === "all" || c.deviceId === deviceId
  );

  return json({
    ok: true,
    serverTime: new Date().toISOString(),
    pendingCommands: pendingForDevice,
    message: `Synced ${deviceId} with Netlify HTTPS backend.`
  });
};
