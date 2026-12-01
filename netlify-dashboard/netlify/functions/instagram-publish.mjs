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

  const igToken = process.env.INSTAGRAM_ACCESS_TOKEN;
  if (!igToken) {
    return new Response(
      JSON.stringify({ ok: false, message: "INSTAGRAM_ACCESS_TOKEN not configured on Netlify." }),
      { status: 503, headers: { "Content-Type": "application/json" } }
    );
  }

  const { igUserId, imageUrl, caption } = await request.json();
  if (!igUserId || !imageUrl) {
    return new Response(
      JSON.stringify({ ok: false, message: "igUserId and HTTPS imageUrl are required." }),
      { status: 400, headers: { "Content-Type": "application/json" } }
    );
  }

  // Step 1: Create media container via Official Instagram Graph API
  const createResp = await fetch(`https://graph.facebook.com/v21.0/${encodeURIComponent(igUserId)}/media`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      image_url: imageUrl,
      caption: caption || "",
      access_token: igToken
    })
  });
  const container = await createResp.json();
  if (!createResp.ok || !container.id) {
    return new Response(
      JSON.stringify({ ok: false, message: container?.error?.message || "Failed to create IG media container." }),
      { status: createResp.status, headers: { "Content-Type": "application/json" } }
    );
  }

  // Step 2: Publish container
  const publishResp = await fetch(`https://graph.facebook.com/v21.0/${encodeURIComponent(igUserId)}/media_publish`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      creation_id: container.id,
      access_token: igToken
    })
  });
  const published = await publishResp.json();
  return new Response(
    JSON.stringify({
      ok: publishResp.ok,
      externalId: published?.id || null,
      message: publishResp.ok ? "Published to Instagram via Graph API." : (published?.error?.message || "Publish failed")
    }),
    { status: publishResp.status, headers: { "Content-Type": "application/json" } }
  );
};
