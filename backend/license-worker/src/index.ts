interface Env {
  DB: D1Database;
  GUMROAD_PRODUCT_ID: string;
  LICENSE_SIGNING_PRIVATE_KEY: string;
}

interface GumroadPurchase {
  email?: string;
  refunded?: boolean;
  chargebacked?: boolean;
  disputed?: boolean;
  dispute_won?: boolean;
  subscription_ended_at?: string | null;
  subscription_failed_at?: string | null;
}

interface GumroadResponse {
  success?: boolean;
  message?: string;
  purchase?: GumroadPurchase;
}

interface LicenseRequest {
  licenseKey?: string;
  deviceId?: string;
  deviceName?: string;
}

interface DeviceRow {
  device_id: string;
  active: number;
}

const MAX_ACTIVE_DEVICES = 2;
const ENTITLEMENT_TTL_SECONDS = 14 * 24 * 60 * 60;
const JSON_HEADERS = {
  "content-type": "application/json; charset=utf-8",
  "cache-control": "no-store",
};

let signingKeyPromise: Promise<CryptoKey> | undefined;

class RequestTooLargeError extends Error {}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);

    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: corsHeaders() });
    }
    if (url.pathname === "/health" && request.method === "GET") {
      return json({ ok: true, service: "stockrender-license" });
    }
    if (request.method !== "POST") return json({ error: "Method not allowed" }, 405);

    try {
      const body = await readRequest(request);
      switch (url.pathname) {
        case "/activate":
          return await activate(body, env);
        case "/validate":
          return await validate(body, env);
        case "/deactivate":
          return await deactivate(body, env);
        default:
          return json({ error: "Not found" }, 404);
      }
    } catch (error) {
      if (error instanceof RequestTooLargeError) return json({ error: "Ukuran request melebihi batas 4 KB." }, 413);
      if (error instanceof SyntaxError) return json({ error: "JSON request tidak valid." }, 400);
      if (error instanceof Error && error.message.includes("DEVICE_LIMIT")) {
        return json({
          error: "Batas 2 perangkat aktif sudah tercapai. Nonaktifkan perangkat lama terlebih dahulu.",
          code: "DEVICE_LIMIT",
        }, 409);
      }
      console.error("License worker error:", error);
      return json({ error: "Layanan lisensi mengalami gangguan. Coba lagi nanti." }, 500);
    }
  },
};

async function activate(body: LicenseRequest, env: Env): Promise<Response> {
  const input = validateInput(body);
  if (input instanceof Response) return input;

  const gumroad = await verifyGumroad(input.licenseKey, env);
  if (!gumroad.valid) return json({ error: gumroad.reason, code: "LICENSE_INVALID" }, 403);

  // Validate/import the signing secret and create the entitlement before touching D1.
  // A missing or malformed key must never consume a device slot.
  const keyHash = await sha256Hex(input.licenseKey);
  const entitlement = await createEntitlement(keyHash, input.deviceId, env);
  const now = Math.floor(Date.now() / 1000);
  const emailMasked = maskEmail(gumroad.email);

  // D1 batch is transactional. SQLite triggers enforce the two-device limit
  // atomically, including simultaneous activations from separate requests.
  await env.DB.batch([
    env.DB.prepare(
      `INSERT INTO licenses (key_hash, email_masked, status, created_at, updated_at)
       VALUES (?, ?, 'active', ?, ?)
       ON CONFLICT(key_hash) DO UPDATE SET
         email_masked = excluded.email_masked,
         status = 'active',
         updated_at = excluded.updated_at`
    ).bind(keyHash, emailMasked, now, now),
    env.DB.prepare(
      `INSERT INTO devices
         (license_key_hash, device_id, device_name, active, created_at, last_seen_at, deactivated_at)
       VALUES (?, ?, ?, 1, ?, ?, NULL)
       ON CONFLICT(license_key_hash, device_id) DO UPDATE SET
         device_name = excluded.device_name,
         active = 1,
         last_seen_at = excluded.last_seen_at,
         deactivated_at = NULL`
    ).bind(keyHash, input.deviceId, input.deviceName, now, now),
  ]);

  return json({
    ok: true,
    emailMasked,
    activeDeviceLimit: MAX_ACTIVE_DEVICES,
    entitlement,
  });
}

async function validate(body: LicenseRequest, env: Env): Promise<Response> {
  const input = validateInput(body);
  if (input instanceof Response) return input;

  const keyHash = await sha256Hex(input.licenseKey);
  const device = await env.DB.prepare(
    `SELECT d.device_id, d.active
     FROM devices d JOIN licenses l ON l.key_hash = d.license_key_hash
     WHERE d.license_key_hash = ? AND d.device_id = ? AND d.active = 1 AND l.status = 'active'`
  ).bind(keyHash, input.deviceId).first<DeviceRow>();

  if (!device) {
    return json({ error: "Perangkat ini belum aktif untuk lisensi tersebut.", code: "DEVICE_NOT_ACTIVE" }, 403);
  }

  const gumroad = await verifyGumroad(input.licenseKey, env);
  if (!gumroad.valid) {
    await revokeLicense(keyHash, env);
    return json({ error: gumroad.reason, code: "LICENSE_REVOKED" }, 403);
  }

  // Sign first so a signing-key/configuration error cannot partially update D1.
  const entitlement = await createEntitlement(keyHash, input.deviceId, env);
  const now = Math.floor(Date.now() / 1000);
  await env.DB.prepare(
    "UPDATE devices SET last_seen_at = ? WHERE license_key_hash = ? AND device_id = ? AND active = 1"
  ).bind(now, keyHash, input.deviceId).run();

  return json({ ok: true, emailMasked: maskEmail(gumroad.email), entitlement });
}

async function deactivate(body: LicenseRequest, env: Env): Promise<Response> {
  const input = validateInput(body);
  if (input instanceof Response) return input;

  const keyHash = await sha256Hex(input.licenseKey);
  const now = Math.floor(Date.now() / 1000);
  const result = await env.DB.prepare(
    `UPDATE devices SET active = 0, deactivated_at = ?
     WHERE license_key_hash = ? AND device_id = ? AND active = 1`
  ).bind(now, keyHash, input.deviceId).run();

  return json({ ok: true, released: (result.meta.changes ?? 0) > 0 });
}

async function verifyGumroad(
  licenseKey: string,
  env: Env,
): Promise<{ valid: true; email: string } | { valid: false; reason: string }> {
  if (!env.GUMROAD_PRODUCT_ID || env.GUMROAD_PRODUCT_ID.startsWith("REPLACE_")) {
    throw new Error("GUMROAD_PRODUCT_ID belum dikonfigurasi");
  }

  const response = await fetch("https://api.gumroad.com/v2/licenses/verify", {
    method: "POST",
    headers: { "content-type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      product_id: env.GUMROAD_PRODUCT_ID,
      license_key: licenseKey,
      increment_uses_count: "false",
    }),
    signal: AbortSignal.timeout(10_000),
  });

  if (!response.ok) {
    if (response.status === 404) return { valid: false, reason: "Kode lisensi tidak ditemukan." };
    throw new Error(`Gumroad HTTP ${response.status}`);
  }

  const data = await response.json() as GumroadResponse;
  if (!data.success || !data.purchase) {
    return { valid: false, reason: data.message || "Kode lisensi tidak valid." };
  }

  const purchase = data.purchase;
  if (purchase.refunded) return { valid: false, reason: "Pembelian telah di-refund." };
  if (purchase.chargebacked) return { valid: false, reason: "Pembelian terkena chargeback." };
  if (purchase.disputed && !purchase.dispute_won) {
    return { valid: false, reason: "Pembelian sedang dalam sengketa." };
  }
  // A cancellation request may still leave paid access until period end.
  // Revoke on ended/failed status, not merely on a cancellation timestamp.
  if (purchase.subscription_ended_at || purchase.subscription_failed_at) {
    return { valid: false, reason: "Masa langganan lisensi telah berakhir atau gagal diperpanjang." };
  }

  return { valid: true, email: purchase.email || "" };
}

async function revokeLicense(keyHash: string, env: Env): Promise<void> {
  const now = Math.floor(Date.now() / 1000);
  await env.DB.batch([
    env.DB.prepare("UPDATE licenses SET status = 'revoked', updated_at = ? WHERE key_hash = ?").bind(now, keyHash),
    env.DB.prepare("UPDATE devices SET active = 0, deactivated_at = ? WHERE license_key_hash = ?").bind(now, keyHash),
  ]);
}

async function createEntitlement(keyHash: string, deviceId: string, env: Env): Promise<string> {
  const now = Math.floor(Date.now() / 1000);
  const payload = {
    v: 1,
    product: "stockrender-pro",
    license: keyHash,
    device: deviceId,
    issuedAt: now,
    expiresAt: now + ENTITLEMENT_TTL_SECONDS,
  };
  const encodedPayload = base64UrlEncode(new TextEncoder().encode(JSON.stringify(payload)));
  const key = await getSigningKey(env);
  const signature = await crypto.subtle.sign(
    "RSASSA-PKCS1-v1_5",
    key,
    new TextEncoder().encode(encodedPayload),
  );
  return `${encodedPayload}.${base64UrlEncode(new Uint8Array(signature))}`;
}

async function getSigningKey(env: Env): Promise<CryptoKey> {
  if (!signingKeyPromise) {
    signingKeyPromise = (async () => {
      const pem = env.LICENSE_SIGNING_PRIVATE_KEY
        ?.replace(/\\n/g, "\n")
        .replace(/-----BEGIN PRIVATE KEY-----|-----END PRIVATE KEY-----|\s/g, "");
      if (!pem) throw new Error("LICENSE_SIGNING_PRIVATE_KEY belum diatur sebagai Worker Secret");
      const binary = Uint8Array.from(atob(pem), (c) => c.charCodeAt(0));
      return crypto.subtle.importKey(
        "pkcs8",
        binary,
        { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
        false,
        ["sign"],
      );
    })().catch((error) => {
      // Do not cache a rejected promise for the lifetime of this Worker isolate.
      signingKeyPromise = undefined;
      throw error;
    });
  }
  return signingKeyPromise;
}

function validateInput(body: LicenseRequest): { licenseKey: string; deviceId: string; deviceName: string } | Response {
  const licenseKey = typeof body.licenseKey === "string" ? body.licenseKey.trim() : "";
  const deviceId = typeof body.deviceId === "string" ? body.deviceId.trim() : "";
  const deviceName = typeof body.deviceName === "string" ? body.deviceName.trim().slice(0, 80) : "";

  if (licenseKey.length < 8 || licenseKey.length > 128 || /[\s\u0000-\u001f]/.test(licenseKey)) {
    return json({ error: "Format kode lisensi tidak valid." }, 400);
  }
  if (deviceId.length < 16 || deviceId.length > 128 || /[^a-zA-Z0-9._:-]/.test(deviceId)) {
    return json({ error: "Identitas perangkat tidak valid." }, 400);
  }
  return { licenseKey, deviceId, deviceName };
}

async function readRequest(request: Request): Promise<LicenseRequest> {
  const contentLength = Number(request.headers.get("content-length") || 0);
  if (contentLength > 4096) throw new RequestTooLargeError();

  const reader = request.body?.getReader();
  if (!reader) throw new SyntaxError("Empty request body");

  const chunks: Uint8Array[] = [];
  let totalBytes = 0;
  while (true) {
    const { done, value } = await reader.read();
    if (done) break;
    totalBytes += value.byteLength;
    if (totalBytes > 4096) {
      await reader.cancel();
      throw new RequestTooLargeError();
    }
    chunks.push(value);
  }

  const bytes = new Uint8Array(totalBytes);
  let offset = 0;
  for (const chunk of chunks) {
    bytes.set(chunk, offset);
    offset += chunk.byteLength;
  }

  const body = JSON.parse(new TextDecoder().decode(bytes)) as LicenseRequest;
  if (!body || typeof body !== "object" || Array.isArray(body)) throw new SyntaxError("Invalid JSON");
  return body;
}

async function sha256Hex(value: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value));
  return [...new Uint8Array(digest)].map((byte) => byte.toString(16).padStart(2, "0")).join("");
}

function maskEmail(email: string): string {
  const at = email.indexOf("@");
  if (at <= 1) return "";
  return `${email.slice(0, 2)}•••${email.slice(at)}`;
}

function base64UrlEncode(bytes: Uint8Array): string {
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function json(data: unknown, status = 200): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: { ...JSON_HEADERS, ...corsHeaders() },
  });
}

function corsHeaders(): Record<string, string> {
  return {
    "access-control-allow-origin": "*",
    "access-control-allow-methods": "GET, POST, OPTIONS",
    "access-control-allow-headers": "content-type",
  };
}
