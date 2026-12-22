/**
 * LedgeKit Live Split Sync Worker (Cloudflare Workers + KV)
 *
 * Zero-knowledge encrypted relay:
 * - Android app encrypts SplitGroup JSON with AES-256-GCM before upload.
 * - Decryption key stays strictly inside the URL #k=... fragment (never sent to Cloudflare).
 * - Each split ID is protected by a random X-Edit-Token (stored only as a SHA-256 hash in KV).
 */

const MAX_BODY_BYTES = 65536;
const TTL_SECONDS = 60 * 60 * 24 * 180; // 180 days (refreshed on each update)
const ID_REGEX = /^[A-Za-z0-9_-]{8,64}$/;

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, PUT, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, X-Edit-Token",
  "Access-Control-Max-Age": "86400",
};

function jsonResponse(obj, status = 200, extraHeaders = {}) {
  return new Response(JSON.stringify(obj), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      ...CORS_HEADERS,
      ...extraHeaders,
    },
  });
}

async function sha256Hex(text) {
  const bytes = new TextEncoder().encode(text);
  const hash = await crypto.subtle.digest("SHA-256", bytes);
  return Array.from(new Uint8Array(hash))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: CORS_HEADERS });
    }

    const url = new URL(request.url);
    const match = url.pathname.match(/^\/v1\/splits\/([A-Za-z0-9_-]{8,64})$/);
    if (!match) {
      return jsonResponse({ error: "Not found" }, 404);
    }

    const splitId = match[1];
    if (!ID_REGEX.test(splitId)) {
      return jsonResponse({ error: "Invalid split ID" }, 400);
    }

    const kvKey = `split:${splitId}`;

    if (request.method === "GET") {
      const raw = await env.SPLIT_KV.get(kvKey);
      if (!raw) {
        return jsonResponse({ error: "Split not found or expired" }, 404);
      }
      const record = JSON.parse(raw);
      return jsonResponse({
        id: splitId,
        payload: record.payload,
        updatedAt: record.updatedAt,
      });
    }

    if (request.method === "PUT") {
      const editToken = (request.headers.get("X-Edit-Token") || "").trim();
      if (editToken.length < 16) {
        return jsonResponse({ error: "Missing or weak X-Edit-Token" }, 401);
      }

      const rawBody = await request.text();
      if (rawBody.length > MAX_BODY_BYTES) {
        return jsonResponse({ error: "Payload exceeds 64 KB limit" }, 413);
      }

      let parsed;
      try {
        parsed = JSON.parse(rawBody);
      } catch (_) {
        return jsonResponse({ error: "Invalid JSON body" }, 400);
      }

      const payload = typeof parsed.payload === "string" ? parsed.payload.trim() : "";
      if (!payload) {
        return jsonResponse({ error: "Missing encrypted payload" }, 400);
      }

      const tokenHash = await sha256Hex(editToken);
      const existingRaw = await env.SPLIT_KV.get(kvKey);
      if (existingRaw) {
        const existing = JSON.parse(existingRaw);
        if (existing.editTokenHash !== tokenHash) {
          return jsonResponse({ error: "Forbidden: invalid edit token" }, 403);
        }
      }

      const updatedAt = Date.now();
      await env.SPLIT_KV.put(
        kvKey,
        JSON.stringify({
          editTokenHash: tokenHash,
          payload,
          updatedAt,
        }),
        { expirationTtl: TTL_SECONDS }
      );

      return jsonResponse({ ok: true, id: splitId, updatedAt }, 200);
    }

    return jsonResponse({ error: "Method not allowed" }, 405);
  },
};
