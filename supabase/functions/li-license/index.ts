// Locked In Pro licence server. Same model as the Video Replay PHP licence server
// (validate.php / check.php / trial.php + a Stripe webhook), as one edge function:
//
//   GET  /config     shop plans and Payment Link URLs (from lockedin.shop)
//   POST /validate   {key, device}  -> signed licence token
//   POST /trial      {device}       -> 7-day key + token (one per phone)
//   POST /check      {device}       -> key + token if this phone bought Pro, else {pending:true}
//   POST /release    {key, device}  -> frees one of the 3 phones for a key
//   POST /recover    {email}        -> emails the paid keys for that address
//   POST /stripe     Stripe webhook (Stripe-Signature checked)
//
// Licence token: "LIP1.<base64url JSON>.<base64url Ed25519 signature>". The app checks it with
// the public key built into it, so editing the app's settings cannot turn Pro on.
// Secrets live in Supabase Vault (names lockedin_*), read with li_lic_secrets():
//   lockedin_signing_key (pkcs8 base64), lockedin_stripe_webhook, lockedin_resend_key (optional).
// Deploy with verify_jwt = false: Stripe and the app call it without a Supabase login.

const SB_URL = Deno.env.get("SUPABASE_URL")!;
const SB_KEY = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
const MAIL_FROM = Deno.env.get("LI_MAIL_FROM") ?? "";
const TOKEN_DAYS = 21; // a token works offline this long; the app renews it every day
const GRACE_DAYS = 3;  // extra days after a subscription period, for late renewals

const enc = new TextEncoder();
const json = (status: number, body: unknown) =>
  new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });
const fail = (status: number, message: string) => json(status, { error: message });

class RpcError extends Error {}

async function rpc<T = unknown>(fn: string, args: Record<string, unknown> = {}): Promise<T> {
  const r = await fetch(`${SB_URL}/rest/v1/rpc/${fn}`, {
    method: "POST",
    headers: { apikey: SB_KEY, Authorization: `Bearer ${SB_KEY}`, "Content-Type": "application/json" },
    body: JSON.stringify(args),
  });
  const text = await r.text();
  if (!r.ok) {
    let msg = "Server error";
    try { msg = JSON.parse(text).message ?? msg; } catch (_) { /* keep */ }
    throw new RpcError(msg);
  }
  return (text ? JSON.parse(text) : null) as T;
}

let secretCache: { at: number; v: Record<string, string> } | null = null;
async function secrets(fresh = false): Promise<Record<string, string>> {
  if (!fresh && secretCache && Date.now() - secretCache.at < 300_000) return secretCache.v;
  const v = await rpc<Record<string, string>>("li_lic_secrets");
  secretCache = { at: Date.now(), v };
  return v;
}

let signKey: CryptoKey | null = null;
async function signer(): Promise<CryptoKey> {
  if (signKey) return signKey;
  const b64 = (await secrets())["lockedin_signing_key"];
  if (!b64) throw new Error("signing key missing");
  const der = Uint8Array.from(atob(b64), (c) => c.charCodeAt(0));
  signKey = await crypto.subtle.importKey("pkcs8", der, { name: "Ed25519" }, false, ["sign"]);
  return signKey;
}

function b64url(bytes: Uint8Array): string {
  let s = "";
  for (const b of bytes) s += String.fromCharCode(b);
  return btoa(s).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

type Lic = { id: number; kind: string; plan: string | null; expires_at: string | null };

async function token(l: Lic, device: string): Promise<string> {
  const now = Date.now();
  const until = l.expires_at ? Date.parse(l.expires_at) : null;
  const payload = {
    p: "lockedin-pro", v: 1, id: l.id, kind: l.kind, plan: l.plan ?? l.kind,
    dev: device, until, iat: now, exp: now + TOKEN_DAYS * 86_400_000,
  };
  const bytes = enc.encode(JSON.stringify(payload));
  const sig = new Uint8Array(await crypto.subtle.sign({ name: "Ed25519" }, await signer(), bytes));
  return `LIP1.${b64url(bytes)}.${b64url(sig)}`;
}

async function issue(key: string, device: string) {
  const l = await rpc<Lic>("li_lic_validate", { p_key: key, p_device: device });
  return { key, kind: l.kind, plan: l.plan, expires_at: l.expires_at, token: await token(l, device) };
}

const isDevice = (d: unknown): d is string => typeof d === "string" && /^[0-9a-f]{64}$/.test(d);
const cleanKey = (k: unknown) => (typeof k === "string" ? k.trim().toUpperCase() : "");

// ------------------------------------------------------------------ email (Resend, optional)

async function mail(to: string, subject: string, text: string): Promise<boolean> {
  const key = (await secrets())["lockedin_resend_key"];
  if (!key || !to) return false;
  const r = await fetch("https://api.resend.com/emails", {
    method: "POST",
    headers: { Authorization: `Bearer ${key}`, "Content-Type": "application/json" },
    body: JSON.stringify({ from: MAIL_FROM, to: [to], subject, text }),
  });
  if (!r.ok) console.error("resend", r.status, await r.text());
  return r.ok;
}

const PLAN_NAME: Record<string, string> = { monthly: "monthly", yearly: "yearly", lifetime: "lifetime" };

function keyMail(key: string, plan: string) {
  return [
    `Thank you for buying Locked In Pro (${PLAN_NAME[plan] ?? plan}).`,
    "",
    `Your Pro key: ${key}`,
    "",
    "If you bought Pro on this phone, Pro turns on by itself. Open Locked In.",
    "On another phone: open Locked In, go to Settings → Locked In Pro, type the key and tap \"Use this key\".",
    "One key works on up to 3 phones.",
    "",
    "Keep this email. Your key also unlocks your cloud backup on a new phone.",
    "To cancel a subscription, use the link in your Stripe receipt.",
  ].join("\n");
}

// ------------------------------------------------------------------ Stripe webhook

async function hmacHex(secret: string, data: string): Promise<string> {
  const k = await crypto.subtle.importKey("raw", enc.encode(secret), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  const sig = new Uint8Array(await crypto.subtle.sign("HMAC", k, enc.encode(data)));
  return Array.from(sig, (b) => b.toString(16).padStart(2, "0")).join("");
}

function sameText(a: string, b: string): boolean {
  if (a.length !== b.length) return false;
  let d = 0;
  for (let i = 0; i < a.length; i++) d |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return d === 0;
}

async function stripeOk(raw: string, header: string | null, fresh = false): Promise<boolean> {
  if (!header) return false;
  const secret = (await secrets(fresh))["lockedin_stripe_webhook"];
  if (!secret) return fresh ? false : stripeOk(raw, header, true);
  let t = "";
  const v1: string[] = [];
  for (const part of header.split(",")) {
    const [k, v] = part.split("=", 2);
    if (k === "t") t = v;
    if (k === "v1" && v) v1.push(v);
  }
  if (!t || !v1.length || Math.abs(Date.now() / 1000 - Number(t)) > 300) return false;
  const want = await hmacHex(secret, `${t}.${raw}`);
  if (v1.some((s) => sameText(s, want))) return true;
  return fresh ? false : stripeOk(raw, header, true); // the secret may have just changed
}

// deno-lint-ignore no-explicit-any
type Obj = Record<string, any>;
const id = (v: unknown): string | null => (typeof v === "string" ? v : (v as Obj | null)?.id ?? null);
const iso = (sec: number) => new Date(sec * 1000).toISOString();

async function onPaid(s: Obj) {
  if (s.payment_status !== "paid" && s.payment_status !== "no_payment_required") return "not paid yet";
  const plan = s.metadata?.plan ?? (s.mode === "subscription" ? "monthly" : "lifetime");
  const days = plan === "monthly" ? 31 + GRACE_DAYS : plan === "yearly" ? 366 + GRACE_DAYS : null;
  const email = s.customer_details?.email ?? s.customer_email ?? "";
  const r = await rpc<Obj>("li_stripe_paid", {
    p_session: s.id, p_customer: id(s.customer), p_subscription: id(s.subscription),
    p_payment: id(s.payment_intent), p_email: email, p_plan: plan,
    p_device: isDevice(s.client_reference_id) ? s.client_reference_id : null, p_days: days,
  });
  if (r.duplicate) return "duplicate";
  await mail(email, "Your Locked In Pro key", keyMail(r.key, plan));
  return "key made";
}

function invoiceSub(inv: Obj): string | null {
  return id(inv.subscription) ?? id(inv.parent?.subscription_details?.subscription) ??
    id(inv.lines?.data?.find((l: Obj) => l.subscription)?.subscription) ?? null;
}

async function stripe(req: Request) {
  const raw = await req.text();
  if (!(await stripeOk(raw, req.headers.get("stripe-signature")))) return fail(400, "bad signature");
  const ev = JSON.parse(raw) as Obj;
  const o = ev.data?.object as Obj;
  let result = "ignored";
  switch (ev.type) {
    case "checkout.session.completed":
    case "checkout.session.async_payment_succeeded":
      result = await onPaid(o);
      break;
    case "invoice.paid": {
      const sub = invoiceSub(o);
      const end = Math.max(0, ...(o.lines?.data ?? []).map((l: Obj) => l.period?.end ?? 0));
      if (sub && end) result = (await rpc("li_stripe_renew", { p_subscription: sub, p_until: iso(end + GRACE_DAYS * 86400) })) ? "renewed" : "no licence yet";
      break;
    }
    case "customer.subscription.deleted":
      await rpc("li_stripe_end", { p_subscription: o.id, p_at: iso(o.ended_at ?? Date.now() / 1000) });
      result = "ended";
      break;
    case "charge.refunded":
      if (o.refunded) {
        await rpc("li_stripe_refund", { p_payment: id(o.payment_intent), p_customer: id(o.customer) });
        result = "revoked";
      }
      break;
  }
  return json(200, { received: true, result });
}

// ------------------------------------------------------------------ routes

Deno.serve(async (req: Request) => {
  const path = new URL(req.url).pathname.replace(/^.*\/li-license/, "") || "/";
  try {
    if (path === "/stripe" && req.method === "POST") return await stripe(req);
    if (path === "/config" && req.method === "GET") return json(200, { plans: await rpc("li_shop") });
    if (req.method !== "POST") return fail(405, "POST only");

    let b: Obj;
    try { b = await req.json(); } catch (_) { return fail(400, "bad request"); }
    switch (path) {
      case "/validate": {
        const key = cleanKey(b.key);
        if (!key || !isDevice(b.device)) return fail(400, "bad request");
        return json(200, await issue(key, b.device));
      }
      case "/trial": {
        if (!isDevice(b.device)) return fail(400, "bad request");
        const t = await rpc<Obj>("li_trial", { p_device: b.device });
        return json(200, await issue(t.key, b.device));
      }
      case "/check": {
        if (!isDevice(b.device)) return fail(400, "bad request");
        const c = await rpc<Obj | null>("li_lic_claim", { p_device: b.device });
        if (!c?.key) return json(200, { pending: true });
        return json(200, await issue(c.key, b.device));
      }
      case "/release": {
        const key = cleanKey(b.key);
        if (!key || !isDevice(b.device)) return fail(400, "bad request");
        await rpc("li_lic_release", { p_key: key, p_device: b.device });
        return json(200, { ok: true });
      }
      case "/recover": {
        const email = typeof b.email === "string" ? b.email.trim().toLowerCase() : "";
        const r = await rpc<Obj>("li_lic_recover", { p_email: email });
        const keys = (r.keys ?? []) as Obj[];
        if (keys.length) {
          const lines = keys.map((k) => `${k.key}  (${PLAN_NAME[k.plan] ?? k.plan})`).join("\n");
          await mail(email, "Your Locked In Pro key", `Here are your Locked In Pro keys:\n\n${lines}\n\nOpen Locked In, go to Settings → Locked In Pro, type the key and tap "Use this key".`);
        }
        // Same answer either way, so nobody can test which emails bought Pro.
        return json(200, { ok: true });
      }
    }
    return fail(404, "not found");
  } catch (e) {
    if (e instanceof RpcError) return fail(403, e.message);
    console.error(e);
    return fail(500, "Server error. Try again later.");
  }
});
