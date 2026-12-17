// Sends "there is news" to phones with Firebase Cloud Messaging (HTTP v1).
// Only the database calls it (lockedin.push in supabase/lockedin_push.sql), with a password in x-li-hook.
// Body: {fids: string[], k: "study" | "cheer" | "alert" | "challenge", high: boolean}. The message has only the kind: no names, no text.
// Secrets live in Supabase Vault (li_push_secrets): lipush_key (the service account file) and lipush_hook.
// Deploy with verify_jwt = false: the password is the check.

const SB_URL = Deno.env.get("SUPABASE_URL")!;
const SB_KEY = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
const enc = new TextEncoder();
const KINDS: Record<string, number> = { study: 900, cheer: 86400, alert: 86400, challenge: 86400 }; // seconds that Google keeps it for a phone that is off

async function rpc(fn: string, args: Record<string, unknown> = {}) {
  const r = await fetch(`${SB_URL}/rest/v1/rpc/${fn}`, {
    method: "POST",
    headers: { apikey: SB_KEY, Authorization: `Bearer ${SB_KEY}`, "Content-Type": "application/json" },
    body: JSON.stringify(args),
  });
  const t = await r.text();
  if (!r.ok) throw new Error(`${fn}: ${r.status}`);
  return t ? JSON.parse(t) : null;
}

type Account = { client_email: string; private_key: string; token_uri: string; project_id: string };
let hook = "", account: Account | null = null, readAt = 0;
async function secrets() {
  if (account && hook && Date.now() - readAt < 300_000) return;
  const s = await rpc("li_push_secrets");
  hook = s.lipush_hook ?? "";
  account = s.lipush_key ? JSON.parse(s.lipush_key) : null;
  readAt = Date.now();
}

function same(a: string, b: string) {
  const x = enc.encode(a), y = enc.encode(b);
  if (x.length !== y.length || y.length === 0) return false;
  let d = 0;
  for (let i = 0; i < x.length; i++) d |= x[i] ^ y[i];
  return d === 0;
}

const b64 = (b: Uint8Array) => btoa(String.fromCharCode(...b)).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
let token = "", tokenEnd = 0;
async function access(a: Account): Promise<string> {
  if (token && Date.now() < tokenEnd) return token;
  const der = Uint8Array.from(atob(a.private_key.replace(/-----[^-]+-----|\s/g, "")), (c) => c.charCodeAt(0));
  const key = await crypto.subtle.importKey("pkcs8", der, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"]);
  const now = Math.floor(Date.now() / 1000);
  const part = (o: unknown) => b64(enc.encode(JSON.stringify(o)));
  const text = part({ alg: "RS256", typ: "JWT" }) + "." + part({
    iss: a.client_email, scope: "https://www.googleapis.com/auth/firebase.messaging", aud: a.token_uri, iat: now, exp: now + 3600,
  });
  const sig = new Uint8Array(await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, enc.encode(text)));
  const r = await fetch(a.token_uri, {
    method: "POST",
    body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion: `${text}.${b64(sig)}` }),
  });
  if (!r.ok) throw new Error(`token: ${r.status}`);
  const j = await r.json();
  token = j.access_token;
  tokenEnd = Date.now() + (j.expires_in - 300) * 1000;
  return token;
}

/** "ok", "gone" (the app is not on that phone any more) or the HTTP status. */
async function send(a: Account, fid: string, k: string, high: boolean): Promise<string> {
  for (let i = 0; ; i++) {
    const r = await fetch(`https://fcm.googleapis.com/v1/projects/${a.project_id}/messages:send`, {
      method: "POST",
      headers: { Authorization: `Bearer ${await access(a)}`, "Content-Type": "application/json" },
      body: JSON.stringify({ message: { fid, data: { k }, android: { priority: high ? "high" : "normal", ttl: `${KINDS[k]}s`, collapse_key: k } } }),
    });
    const t = await r.text();
    if (r.ok) return "ok";
    if (r.status === 404 && t.includes("UNREGISTERED")) return "gone";
    if (r.status === 401) token = "";
    if (i >= 1 || !(r.status === 401 || r.status === 429 || r.status >= 500)) return String(r.status);
    await new Promise((d) => setTimeout(d, 1500));
  }
}

Deno.serve(async (req: Request) => {
  const out = (status: number, body: unknown) => new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });
  if (req.method !== "POST") return out(405, { error: "POST only" });
  try {
    await secrets();
    if (!same(req.headers.get("x-li-hook") ?? "", hook)) return out(401, { error: "no" });
    if (!account) return out(503, { error: "no key" });
    const { fids, k, high } = await req.json();
    if (!Array.isArray(fids) || !(k in KINDS)) return out(400, { error: "bad body" });
    const list = fids.slice(0, 100).map(String);
    const res = await Promise.all(list.map((f) => send(account!, f, k, high === true).catch(() => "error")));
    const gone = list.filter((_, i) => res[i] === "gone");
    if (gone.length) await rpc("li_push_gone", { p_fids: gone });
    const count: Record<string, number> = {};
    for (const r of res) count[r] = (count[r] ?? 0) + 1;
    return out(200, count);
  } catch (e) {
    console.error("li-push", (e as Error).message);
    return out(500, { error: "failed" });
  }
});
