"use strict";

const http = require("node:http");
const crypto = require("node:crypto");
const { BioDigitalProxyError } = require("./biodigitalClient");
const {
  RateLimiter,
  applyCorsHeaders,
  createGoogleCertProvider,
  isValidCollectionId,
  isVerifiedOwner,
  logAuditEvent,
  verifyFirebaseIdToken,
} = require("./security");

function sendJson(res, statusCode, payload, extraHeaders = {}) {
  const body = JSON.stringify(payload);
  res.writeHead(statusCode, {
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": "no-store",
    "X-Content-Type-Options": "nosniff",
    "X-Frame-Options": "DENY",
    ...extraHeaders,
  });
  res.end(body);
}

function readBoundedBody(req, maxBytes = 4096) {
  return new Promise((resolve, reject) => {
    let total = 0;
    const chunks = [];
    req.on("data", (chunk) => {
      total += chunk.length;
      if (total > maxBytes) {
        reject(Object.assign(new Error("Request payload too large"), { statusCode: 413, code: "PAYLOAD_TOO_LARGE" }));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on("end", () => resolve(Buffer.concat(chunks).toString("utf8")));
    req.on("error", reject);
  });
}

function createBioDigitalProxyServer({
  bioDigitalClient,
  projectId,
  allowedOwnerEmails = ["mostafa2006m10@gmail.com"],
  allowedOrigins = [],
  tokenVerifier = null,
  certProvider = createGoogleCertProvider(),
  rateLimiter = new RateLimiter({ windowMs: 60_000 }),
  logger = console.log,
} = {}) {
  const verifyToken =
    tokenVerifier ||
    ((bearerToken) =>
      verifyFirebaseIdToken(bearerToken, {
        projectId,
        getCerts: certProvider,
      }));

  return http.createServer(async (req, res) => {
    const startedMs = Date.now();
    const requestId = crypto.randomUUID();
    const clientIp =
      String(req.headers["x-forwarded-for"] || "")
        .split(",")[0]
        .trim() ||
      req.socket?.remoteAddress ||
      "unknown";

    let pathname = "/";
    try {
      const parsedUrl = new URL(req.url || "/", "http://localhost");
      pathname = parsedUrl.pathname;
      if (parsedUrl.searchParams.has("url") || parsedUrl.searchParams.has("target")) {
        return sendJson(res, 400, {
          error: "Arbitrary URL forwarding is prohibited.",
          code: "OPEN_PROXY_BLOCKED",
        });
      }
    } catch {
      return sendJson(res, 400, { error: "Malformed request URL", code: "BAD_REQUEST" });
    }

    const cors = applyCorsHeaders(req, res, allowedOrigins);
    if (!cors.originAllowed) {
      logAuditEvent(logger, {
        requestId,
        method: req.method,
        path: pathname,
        ip: clientIp,
        statusCode: 403,
        reason: "CORS_ORIGIN_REJECTED",
      });
      return sendJson(res, 403, { error: "Origin not permitted", code: "CORS_FORBIDDEN" });
    }

    if (req.method === "OPTIONS") {
      res.writeHead(204, { "Cache-Control": "no-store" });
      res.end();
      return;
    }

    if (pathname === "/healthz") {
      if (req.method !== "GET") {
        return sendJson(res, 405, { error: "Method Not Allowed", code: "METHOD_NOT_ALLOWED" });
      }
      return sendJson(res, 200, { ok: true, service: "rtmustafaa-biodigital-proxy" });
    }

    let claims = null;
    try {
      const authHeader = String(req.headers.authorization || "");
      const match = /^Bearer\s+(.+)$/i.exec(authHeader);
      if (!match) {
        return sendJson(res, 401, {
          error: "Firebase Authentication Bearer token required",
          code: "UNAUTHENTICATED",
        });
      }
      claims = await verifyToken(match[1]);

      const isTestAuthRoute = pathname === "/v1/biodigital/test-auth";
      const rateLimitPerMin = isTestAuthRoute ? 10 : 60;
      const rateResult = rateLimiter.check(
        `${clientIp}:${claims.uid}:${isTestAuthRoute ? "admin_test" : "api"}`,
        rateLimitPerMin
      );
      if (!rateResult.allowed) {
        logAuditEvent(logger, {
          requestId,
          uid: claims.uid,
          method: req.method,
          path: pathname,
          statusCode: 429,
          reason: "RATE_LIMITED",
        });
        return sendJson(
          res,
          429,
          { error: "Rate limit exceeded. Retry later.", code: "RATE_LIMITED" },
          { "Retry-After": String(rateResult.retryAfterSec) }
        );
      }

      if (pathname === "/v1/biodigital/status") {
        if (req.method !== "GET") {
          return sendJson(res, 405, { error: "Method Not Allowed", code: "METHOD_NOT_ALLOWED" });
        }
        const statusPayload = bioDigitalClient.getIntegrationStatus();
        logAuditEvent(logger, {
          requestId,
          uid: claims.uid,
          method: req.method,
          path: pathname,
          statusCode: 200,
          latencyMs: Date.now() - startedMs,
          integrationStatus: statusPayload.status,
        });
        return sendJson(res, 200, statusPayload);
      }

      if (pathname === "/v1/biodigital/test-auth") {
        if (req.method !== "POST") {
          return sendJson(res, 405, { error: "Use POST for admin auth test", code: "METHOD_NOT_ALLOWED" });
        }
        if (!isVerifiedOwner(claims, allowedOwnerEmails)) {
          logAuditEvent(logger, {
            requestId,
            uid: claims.uid,
            method: req.method,
            path: pathname,
            statusCode: 403,
            reason: "OWNER_REQUIRED",
          });
          return sendJson(res, 403, {
            error: "Verified RT.Mustafaa owner authorization required",
            code: "FORBIDDEN",
          });
        }
        await readBoundedBody(req, 4096);
        const result = await bioDigitalClient.testAuthentication();
        logAuditEvent(logger, {
          requestId,
          uid: claims.uid,
          method: req.method,
          path: pathname,
          statusCode: 200,
          latencyMs: Date.now() - startedMs,
          integrationStatus: result.status,
          modelsCount: result.modelsCount,
        });
        return sendJson(res, 200, result);
      }

      if (pathname === "/v1/biodigital/content") {
        if (req.method !== "GET") {
          return sendJson(res, 405, { error: "Method Not Allowed", code: "METHOD_NOT_ALLOWED" });
        }
        const result = await bioDigitalClient.getAuthorizedAnatomyContent();
        logAuditEvent(logger, {
          requestId,
          uid: claims.uid,
          method: req.method,
          path: pathname,
          statusCode: 200,
          latencyMs: Date.now() - startedMs,
          count: result.count,
        });
        return sendJson(res, 200, result);
      }

      if (pathname === "/v1/biodigital/collections") {
        if (req.method !== "GET") {
          return sendJson(res, 405, { error: "Method Not Allowed", code: "METHOD_NOT_ALLOWED" });
        }
        const result = await bioDigitalClient.getAuthorizedCollections();
        logAuditEvent(logger, {
          requestId,
          uid: claims.uid,
          method: req.method,
          path: pathname,
          statusCode: 200,
          latencyMs: Date.now() - startedMs,
          count: result.count,
        });
        return sendJson(res, 200, result);
      }

      const collectionContentMatch = /^\/v1\/biodigital\/collections\/([^/]+)\/content$/.exec(pathname);
      if (collectionContentMatch) {
        if (req.method !== "GET") {
          return sendJson(res, 405, { error: "Method Not Allowed", code: "METHOD_NOT_ALLOWED" });
        }
        const collectionId = decodeURIComponent(collectionContentMatch[1]);
        if (!isValidCollectionId(collectionId)) {
          return sendJson(res, 400, { error: "Invalid collection ID", code: "INVALID_COLLECTION_ID" });
        }
        const result = await bioDigitalClient.getCollectionContent(collectionId);
        logAuditEvent(logger, {
          requestId,
          uid: claims.uid,
          method: req.method,
          path: pathname,
          statusCode: 200,
          latencyMs: Date.now() - startedMs,
          count: result.count,
        });
        return sendJson(res, 200, result);
      }

      return sendJson(res, 404, { error: "Endpoint not found", code: "NOT_FOUND" });
    } catch (err) {
      const statusCode = err instanceof BioDigitalProxyError || err?.statusCode ? err.statusCode : 500;
      const code = err?.code || "INTERNAL_ERROR";
      logAuditEvent(logger, {
        requestId,
        uid: claims?.uid || null,
        method: req.method,
        path: pathname,
        statusCode,
        latencyMs: Date.now() - startedMs,
        errorCode: code,
      });
      return sendJson(res, statusCode, {
        error: err?.message || "Unexpected proxy error",
        code,
        connected: false,
      });
    }
  });
}

module.exports = {
  createBioDigitalProxyServer,
};
