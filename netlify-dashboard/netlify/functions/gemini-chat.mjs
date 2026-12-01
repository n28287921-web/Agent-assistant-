export default async (request) => {
  if (request.method !== "POST") {
    return new Response(JSON.stringify({ ok: false, message: "Method not allowed" }), { status: 405 });
  }

  const apiKey = process.env.GEMINI_API_KEY;
  if (!apiKey) {
    return new Response(
      JSON.stringify({ ok: false, message: "GEMINI_API_KEY is not configured in Netlify Environment Variables." }),
      { status: 503, headers: { "Content-Type": "application/json" } }
    );
  }

  let body;
  try {
    body = await request.json();
  } catch {
    return new Response(JSON.stringify({ ok: false, message: "Invalid JSON" }), { status: 400 });
  }

  const prompt = String(body.prompt || "").trim();
  if (!prompt) {
    return new Response(JSON.stringify({ ok: false, message: "Prompt is required" }), { status: 400 });
  }

  const endpoint = `https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=${encodeURIComponent(apiKey)}`;
  const upstream = await fetch(endpoint, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      contents: [{ role: "user", parts: [{ text: prompt }] }],
      systemInstruction: {
        parts: [{
          text: "You are AI Mobile Agent 2.0 Web Companion (bilingual Hindi + English female assistant)."
        }]
      }
    })
  });

  const data = await upstream.json();
  const reply = data?.candidates?.[0]?.content?.parts?.[0]?.text || "No response from Gemini.";
  return new Response(JSON.stringify({ ok: upstream.ok, reply }), {
    status: upstream.status,
    headers: { "Content-Type": "application/json" }
  });
};
