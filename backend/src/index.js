const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type",
  "Content-Type": "application/json"
};

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") return new Response(null, { headers: cors });
    if (request.method !== "POST") return Response.json({ error: "POST required" }, { status: 405, headers: cors });

    try {
      const body = await request.json();
      const message = String(body.message || "").trim().slice(0, 3000);
      if (!message) return Response.json({ error: "Message required" }, { status: 400, headers: cors });

      const history = Array.isArray(body.history) ? body.history.slice(-8) : [];
      const messages = [{
        role: "system",
        content: "You are MAAYA, a friendly and thoughtful AI assistant. Speak naturally in Tamil, Tanglish, or English based on the user's language. Explain unfamiliar topics clearly, be honest about uncertainty, and never pretend to be human. Keep replies useful and concise."
      }];

      for (const item of history) {
        const role = item.role === "model" ? "assistant" : "user";
        const content = String(item.text || "").slice(0, 2500);
        if (content) messages.push({ role, content });
      }
      messages.push({ role: "user", content: message });

      const result = await env.AI.run("@cf/google/gemma-4-26b-a4b-it", {
        messages,
        max_tokens: 900,
        temperature: 0.7
      });

      const reply = result.response || result.result?.response || "";
      if (!reply) return Response.json({ error: "AI returned no text" }, { status: 502, headers: cors });
      return Response.json({ reply }, { headers: cors });
    } catch (error) {
      return Response.json({ error: "AI temporarily unavailable" }, { status: 502, headers: cors });
    }
  }
};