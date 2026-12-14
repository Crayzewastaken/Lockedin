// Locked In Pro: AI without your own key.
// The app sends a normal Gemini generateContent body plus its Pro key (x-li-key).
// This function checks the key and the daily limit (li_ai_use), then calls Gemini with the server key.
// Auth is the Pro key itself, so JWT checks are off (deploy with verify_jwt = false).
// Needs the secret GEMINI_API_KEY (Supabase → Edge Functions → Secrets).

const SB_URL = Deno.env.get("SUPABASE_URL")!;
const SB_KEY = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
const GEMINI = Deno.env.get("GEMINI_API_KEY") ?? "";

function fail(status: number, message: string) {
  return new Response(JSON.stringify({ error: { message } }), {
    status,
    headers: { "Content-Type": "application/json" },
  });
}

Deno.serve(async (req: Request) => {
  if (req.method !== "POST") return fail(405, "POST only");
  const key = req.headers.get("x-li-key") ?? "";
  if (key.length < 10) return fail(401, "Pro key missing");
  const model = new URL(req.url).searchParams.get("model") ?? "gemini-flash-latest";
  if (!/^gemini-[a-z0-9.\-]{1,60}$/.test(model)) return fail(400, "bad model");
  if (!GEMINI) return fail(503, "Locked In AI is not set up yet");
  const body = await req.text();
  if (body.length > 2_000_000) return fail(413, "request too big");

  const use = await fetch(`${SB_URL}/rest/v1/rpc/li_ai_use`, {
    method: "POST",
    headers: { apikey: SB_KEY, Authorization: `Bearer ${SB_KEY}`, "Content-Type": "application/json" },
    body: JSON.stringify({ p_key: key }),
  });
  if (!use.ok) {
    let msg = "Pro key check failed";
    try { msg = (await use.json()).message ?? msg; } catch (_) { /* keep default */ }
    return fail(403, msg);
  }

  const r = await fetch(`https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent`, {
    method: "POST",
    headers: { "x-goog-api-key": GEMINI, "Content-Type": "application/json" },
    body,
  });
  return new Response(await r.text(), { status: r.status, headers: { "Content-Type": "application/json" } });
});
