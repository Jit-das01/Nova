// Nova backend: keeps the Gemini key on the server. Set GEMINI_API_KEY in Vercel.
const MODELS = ["gemini-flash-latest", "gemini-3.5-flash-lite", "gemini-2.5-flash-lite"];
const recent = new Map(); // simple per-server limit: 20 requests per minute per visitor

module.exports = async (req, res) => {
  if (req.method !== "POST") return res.status(405).json({ error: "Use POST" });
  const prompt = req.body && req.body.prompt;
  if (typeof prompt !== "string" || !prompt.trim() || prompt.length > 1000)
    return res.status(400).json({ error: "Send a prompt of up to 1000 characters" });
  const key = process.env.GEMINI_API_KEY;
  if (!key) return res.status(500).json({ error: "The server has no AI key yet" });

  const who = String(req.headers["x-forwarded-for"] || "?").split(",")[0];
  const now = Date.now();
  const times = (recent.get(who) || []).filter((t) => now - t < 60000);
  if (times.length >= 20) return res.status(429).json({ error: "Too many requests, wait a minute" });
  recent.set(who, [...times, now]);

  let status = 502;
  for (const model of MODELS) {
    try {
      const r = await fetch(`https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent`, {
        method: "POST",
        headers: { "Content-Type": "application/json", "x-goog-api-key": key },
        body: JSON.stringify({ contents: [{ parts: [{ text: prompt }] }] }),
      });
      status = r.status;
      if (!r.ok) continue;
      const data = await r.json();
      const answer = (data.candidates?.[0]?.content?.parts || []).map((p) => p.text || "").join("").replace(/[*#`]/g, "").trim();
      if (answer) return res.status(200).json({ answer });
    } catch (e) {
      status = 502;
    }
  }
  return res.status(502).json({ error: `The AI service refused (code ${status})` });
};
