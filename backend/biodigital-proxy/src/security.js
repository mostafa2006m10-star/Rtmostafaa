"use strict";

const crypto = require("node:crypto");

const GOOGLE_CERTS_URL =
  "https://www.googleapis.com/robot/v1/metadata/x509/securetoken@system.gserviceaccount.com";

function base64UrlToBuffer(segment) {
  const normalized = segment.replace(/-/g, "+").replace(/_/g, "/");
  const padLen = (4 - (normalized.length % 4)) % 4;
  return Buffer.from(normalized + "=".repeat(padLen), "base64");
}

function parseJsonBase64Url(segment) {
  return JSON.parse(base64UrlToBuffer(segment).toString("utf8"));
}

function isValidCollectionId(id) {
  return typeof id === "string" && /^[a-zA-Z0-9_-]{1,128}$/.test(id);
}

function createGoogleCertProvider({ fetchFn = globalThis.fetch, certsUrl = GOOGLE_CERTS_URL } = {}) {
  let cachedCerts = null;
  let expiresAtMs = 0;
  let inFlight = null;

  return async function getCerts(forceRefresh = false) {
    const now = Date.now();
    if (!forceRefresh && cachedCerts && now < expiresAtMs) {
      return cachedCerts;
    }
    if (inFlight) {
      return inFlight;
    }
    inFlight = (async () => {
      try {
        const resp = await fetchFn(certsUrl, {
          method: "GET",
          headers: { Accept: "application/json" },
        });
        if (!resp.ok) {
          throw new Error(`Failed to fetch Firebase public certificates (HTTP ${resp.status})`);
        }
        const certs = await resp.json();
        const cacheControl = resp.headers?.get?.("cache-control") || "";
        const maxAgeMatch = /max-age=(\d+)/i.exec(cacheControl);
        const ttlSec = maxAgeMatch ? Math.max(60, parseInt(maxAgeMatch[1], 10)) : 3600;
        cachedCerts = certs;
        expiresAtMs = Date.now() + ttlSec * 1000;
        return certs;
      } finally {
        inFlight = null;
      }
    })();
    return inFlight;
  };
}

async function verifyFirebaseIdToken(
  token,
  { projectId, getCerts, nowSec = () => Math.floor(Date.now() / 1000) }
) {
  if (typeof token !== "string" || !token.trim()) {
    throw Object.assign(new Error("Missing Bearer Firebase ID token"), { statusCode: 401, code: "UNAUTHENTICATED" });
  }
  const parts = token.trim().split(".");
  if (parts.length !== 3) {
    throw Object.assign(new Error("Malformed JWT token"), { statusCode: 401, code: "INVALID_TOKEN" });
  }

  let header;
  let payload;
  try {
    header = parseJsonBase64Url(parts[0]);
    payload = parseJsonBase64Url(parts[1]);
  } catch {
    throw Object.assign(new Error("Unreadable JWT payload"), { statusCode: 401, code: "INVALID_TOKEN" });
  }

  if (header?.alg !== "RS256" || typeof header?.kid !== "string" || !header.kid) {
    throw Object.assign(new Error("Unsupported JWT algorithm or missing kid"), { statusCode: 401, code: "INVALID_TOKEN" });
  }

  let certs = await getCerts(false);
  let certPem = certs?.[header.kid];
  if (!certPem) {
    certs = await getCerts(true);
    certPem = certs?.[header.kid];
  }
  if (!certPem) {
    throw Object.assign(new Error("Unknown signing certificate kid"), { statusCode: 401, code: "INVALID_TOKEN" });
  }

  const verifier = crypto.createVerify("RSA-SHA256");
  verifier.update(`${parts[0]}.${parts[1]}`);
  verifier.end();
  const signatureBuf = base64UrlToBuffer(parts[2]);
  if (!verifier.verify(certPem, signatureBuf)) {
    throw Object.assign(new Error("Invalid JWT signature"), { statusCode: 401, code: "INVALID_TOKEN" });
  }

  const currentSec = nowSec();
  const expectedIssuer = `https://securetoken.google.com/${projectId}`;
  if (payload.aud !== projectId) {
    throw Object.assign(new Error("JWT audience mismatch"), { statusCode: 401, code: "INVALID_TOKEN" });
  }
  if (payload.iss !== expectedIssuer) {
    throw Object.assign(new Error("JWT issuer mismatch"), { statusCode: 401, code: "INVALID_TOKEN" });
  }
  if (typeof payload.sub !== "string" || payload.sub.length < 1 || payload.sub.length > 128) {
    throw Object.assign(new Error("JWT subject invalid"), { statusCode: 401, code: "INVALID_TOKEN" });
  }
  if (typeof payload.exp !== "number" || payload.exp <= currentSec) {
    throw Object.assign(new Error("Firebase ID token expired"), { statusCode: 401, code: "TOKEN_EXPIRED" });
  }
  if (typeof payload.iat !== "number" || payload.iat > currentSec + 300) {
    throw Object.assign(new Error("JWT issued-at timestamp invalid"), { statusCode: 401, code: "INVALID_TOKEN" });
  }

  return {
    uid: payload.sub,
    email: typeof payload.email === "string" ? payload.email : "",
    emailVerified: payload.email_verified === true,
  };
}

function isVerifiedOwner(claims, allowedOwnerEmails) {
  if (!claims || claims.emailVerified !== true || !claims.email) {
    return false;
  }
  return allowedOwnerEmails.includes(claims.email.trim().toLowerCase());
}

class RateLimiter {
  constructor({ windowMs = 60_000, maxEntries = 10_000, nowMs = () => Date.now() } = {}) {
    this.windowMs = windowMs;
    this.maxEntries = maxEntries;
    this.nowMs = nowMs;
    this.buckets = new Map();
  }

  check(key, limit) {
    const now = this.nowMs();
    if (this.buckets.size > this.maxEntries) {
      for (const [k, entry] of this.buckets.entries()) {
        if (entry.resetAt <= now) {
          this.buckets.delete(k);
        }
      }
    }
    const existing = this.buckets.get(key);
    if (!existing || existing.resetAt <= now) {
      const next = { count: 1, resetAt: now + this.windowMs };
      this.buckets.set(key, next);
      return { allowed: true, remaining: Math.max(0, limit - 1), retryAfterSec: 0 };
    }
    if (existing.count >= limit) {
      const retryAfterSec = Math.max(1, Math.ceil((existing.resetAt - now) / 1000));
      return { allowed: false, remaining: 0, retryAfterSec };
    }
    existing.count += 1;
    return { allowed: true, remaining: Math.max(0, limit - existing.count), retryAfterSec: 0 };
  }
}

function applyCorsHeaders(req, res, allowedOrigins) {
  const origin = req.headers?.origin;
  if (!origin) {
    // Native Android OkHttp requests do not send a browser Origin header.
    return { originAllowed: true };
  }
  const normalized = origin.trim();
  const isAllowed = allowedOrigins.includes(normalized);
  if (!isAllowed) {
    return { originAllowed: false };
  }
  res.setHeader("Access-Control-Allow-Origin", normalized);
  res.setHeader("Vary", "Origin");
  res.setHeader("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
  res.setHeader("Access-Control-Allow-Headers", "Authorization, Content-Type");
  res.setHeader("Access-Control-Max-Age", "3600");
  return { originAllowed: true };
}

const SENSITIVE_KEY_PATTERN = /(secret|token|authorization|password|developerKey|clientSecret|apiKey)/i;

function sanitizeLogValue(value) {
  if (value === null || value === undefined) return value;
  if (Array.isArray(value)) return value.map(sanitizeLogValue);
  if (typeof value === "object") {
    const out = {};
    for (const [k, v] of Object.entries(value)) {
      if (SENSITIVE_KEY_PATTERN.test(k)) {
        out[k] = "[REDACTED]";
      } else {
        out[k] = sanitizeLogValue(v);
      }
    }
    return out;
  }
  return value;
}

function logAuditEvent(logger, event) {
  const clean = sanitizeLogValue({
    timestamp: new Date().toISOString(),
    ...event,
  });
  logger(JSON.stringify(clean));
}

module.exports = {
  createGoogleCertProvider,
  verifyFirebaseIdToken,
  isVerifiedOwner,
  isValidCollectionId,
  RateLimiter,
  applyCorsHeaders,
  sanitizeLogValue,
  logAuditEvent,
};
