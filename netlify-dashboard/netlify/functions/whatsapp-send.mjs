import crypto from "node:crypto";

function verifyBearer(request) {
  const expected = process.env.AGENT_SYNC_TOKEN || "";
  if (!expected) return false;
  const auth = request.headers.get("authorization") || "";
  const token = auth.startsWith("Bearer ") ? auth.slice(7).trim() : "";
  const a = Buffer.from(token);
  const b = Buffer.from(expected);
  return token.length > 0 && a.length === b.length && crypto.timingSafeEqual(a, b);
}

export default async (request) => {
  if (request.method !== "POST") {
    return new Response(JSON.stringify({ ok: false, message: "Method not allowed" }), { status: 405 });
  }
  if (!verifyBearer(request)) {
    return new Response(JSON.stringify({ ok: false, message: "Unauthorized" }), { status: 401 });
  }

  const waToken = process.env.WHATSAPP_ACCESS_TOKEN;
  if (!waToken) {
    return new Response(
      JSON.stringify({ ok: false, message: "WHATSAPP_ACCESS_TOKEN not configured on Netlify." }),
      { status: 503, headers: { "Content-Type": "application/json" } }
    );
  }

  const { phoneNumberId, recipientPhone, messageBody } = await request.json();
  if (!phoneNumberId || !recipientPhone || !messageBody) {
    return new Response(
      JSON.stringify({ ok: false, message: "phoneNumberId, recipientPhone, and messageBody are required." }),
      { status: 400, headers: { "Content-Type": "application/json" } }
    );
  }

  const resp = await fetch(`https://graph.facebook.com/v21.0/${encodeURIComponent(phoneNumberId)}/messages`, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${waToken}`,
      "Content-Type": "application/json"
    },
    body: JSON.stringify({
      messaging_product: "whatsapp",
      to: String(recipientPhone).replace(/[^\d]/g, ""),
      type: "text",
      text: { body: String(messageBody) }
    })
  });

  const result = await resp.json();
  return new Response(
    JSON.stringify({
      ok: resp.ok,
      externalId: result?.messages?.[0]?.id || null,
      message: resp.ok ? "WhatsApp Cloud API message dispatched." : (result?.error?.message || "Meta API error")
    }),
    { status: resp.status, headers: { "Content-Type": "application/json" } }
  );
};
