"use strict";

const { isValidCollectionId } = require("./security");

const BIODIGITAL_OAUTH_URL = "https://apis.biodigital.com/oauth2/v1/token";
const BIODIGITAL_CONTENT_COLLECTIONS_BASE =
  "https://apis.biodigital.com/services/v2/content/collections";

class BioDigitalProxyError extends Error {
  constructor(message, { statusCode = 502, code = "BIODIGITAL_ERROR", upstreamStatus = null } = {}) {
    super(message);
    this.statusCode = statusCode;
    this.code = code;
    this.upstreamStatus = upstreamStatus;
  }
}

class BioDigitalApiClient {
  constructor({
    developerKey = "",
    developerSecret = "",
    licenseVerified = false,
    planTier = "personal",
    fetchFn = globalThis.fetch,
    nowMs = () => Date.now(),
    refreshBufferMs = 60_000,
  } = {}) {
    this.developerKey = String(developerKey || "").trim();
    this.developerSecret = String(developerSecret || "").trim();
    this.licenseVerified = Boolean(licenseVerified);
    this.planTier = String(planTier || "personal").trim().toLowerCase();
    this.fetchFn = fetchFn;
    this.nowMs = nowMs;
    this.refreshBufferMs = refreshBufferMs;

    this.cachedToken = null;
    this.tokenExpiresAtMs = 0;
    this.inFlightTokenPromise = null;

    this.hasVerifiedAuth = false;
    this.lastAuthSuccessAtUtc = null;
    this.lastError = null;
  }

  hasCredentials() {
    return Boolean(this.developerKey && this.developerSecret);
  }

  isLicensePermitted() {
    return this.licenseVerified && this.planTier !== "personal";
  }

  getIntegrationStatus() {
    if (!this.isLicensePermitted()) {
      return {
        status: "LICENSE_RESTRICTED",
        connected: false,
        licensePermitted: false,
        planTier: this.planTier,
        requiredPlan:
          "BioDigital School (Web API / Institution) or Business (Startup / Commercial Developer) Plan with registered domain/bundle ID",
        credentialsConfigured: this.hasCredentials(),
        tokenCached: false,
        tokenExpiresAtUtc: null,
        lastAuthSuccessAtUtc: this.lastAuthSuccessAtUtc,
        lastError:
          this.lastError ||
          "Personal BioDigital plan does not permit commercial embedding or Content API access.",
      };
    }

    if (!this.hasCredentials()) {
      return {
        status: "NOT_CONFIGURED",
        connected: false,
        licensePermitted: true,
        planTier: this.planTier,
        credentialsConfigured: false,
        tokenCached: false,
        tokenExpiresAtUtc: null,
        lastAuthSuccessAtUtc: this.lastAuthSuccessAtUtc,
        lastError:
          "Server-side BIODIGITAL_DEVELOPER_KEY and BIODIGITAL_DEVELOPER_SECRET are not configured in Secret Manager.",
      };
    }

    const now = this.nowMs();
    const tokenValid = Boolean(this.cachedToken && now < this.tokenExpiresAtMs - this.refreshBufferMs);

    return {
      status: this.hasVerifiedAuth ? "CONNECTED" : "NOT_CONNECTED",
      connected: this.hasVerifiedAuth,
      licensePermitted: true,
      planTier: this.planTier,
      credentialsConfigured: true,
      tokenCached: tokenValid,
      tokenExpiresAtUtc: tokenValid ? new Date(this.tokenExpiresAtMs).toISOString() : null,
      lastAuthSuccessAtUtc: this.lastAuthSuccessAtUtc,
      lastError: this.lastError,
    };
  }

  assertLicenseAndCredentials() {
    if (!this.isLicensePermitted()) {
      throw new BioDigitalProxyError(
        "BioDigital integration blocked: Personal plan does not permit commercial embedding or Content API access. Verify a School or Business Commercial Developer license first.",
        { statusCode: 403, code: "LICENSE_RESTRICTED" }
      );
    }
    if (!this.hasCredentials()) {
      throw new BioDigitalProxyError(
        "Server-side BioDigital Developer Key and Developer Secret are not configured.",
        { statusCode: 503, code: "NOT_CONFIGURED" }
      );
    }
  }

  async getAccessToken({ forceRefresh = false } = {}) {
    this.assertLicenseAndCredentials();

    const now = this.nowMs();
    if (!forceRefresh && this.cachedToken && now < this.tokenExpiresAtMs - this.refreshBufferMs) {
      return this.cachedToken;
    }

    if (!forceRefresh && this.inFlightTokenPromise) {
      return this.inFlightTokenPromise;
    }

    const requestPromise = (async () => {
      const encodedCredentials = Buffer.from(
        `${encodeURIComponent(this.developerKey)}:${encodeURIComponent(this.developerSecret)}`,
        "utf8"
      ).toString("base64");

      const resp = await this.fetchFn(BIODIGITAL_OAUTH_URL, {
        method: "POST",
        headers: {
          Authorization: `Basic ${encodedCredentials}`,
          Accept: "application/json",
          "Content-Type": "application/json;charset=UTF-8",
        },
        body: JSON.stringify({
          grant_type: "client_credentials",
          scope: "contentapi",
        }),
      });

      const bodyText = await resp.text();
      let parsed = null;
      try {
        parsed = bodyText ? JSON.parse(bodyText) : null;
      } catch {
        parsed = null;
      }

      if (!resp.ok || !parsed?.access_token) {
        this.cachedToken = null;
        this.tokenExpiresAtMs = 0;
        this.hasVerifiedAuth = false;
        const msg =
          parsed?.error_description ||
          parsed?.error ||
          `BioDigital OAuth2 token request failed with HTTP ${resp.status}`;
        this.lastError = msg;
        throw new BioDigitalProxyError(msg, {
          statusCode: resp.status === 401 || resp.status === 403 ? 502 : 502,
          code: "BIODIGITAL_AUTH_FAILED",
          upstreamStatus: resp.status,
        });
      }

      const expiresInSec =
        typeof parsed.expires_in === "number" && parsed.expires_in > 0 ? parsed.expires_in : 3600;
      this.cachedToken = parsed.access_token;
      this.tokenExpiresAtMs = this.nowMs() + expiresInSec * 1000;
      return this.cachedToken;
    })();

    this.inFlightTokenPromise = requestPromise;
    try {
      return await requestPromise;
    } finally {
      if (this.inFlightTokenPromise === requestPromise) {
        this.inFlightTokenPromise = null;
      }
    }
  }

  async requestContentPath(fixedRelativePath, { forceTokenRefresh = false } = {}) {
    this.assertLicenseAndCredentials();

    let token = await this.getAccessToken({ forceRefresh: forceTokenRefresh });
    const targetUrl = `${BIODIGITAL_CONTENT_COLLECTIONS_BASE}${fixedRelativePath}`;

    let resp = await this.fetchFn(targetUrl, {
      method: "GET",
      headers: {
        Authorization: `Bearer ${token}`,
        Accept: "application/json",
      },
    });

    if (resp.status === 401 && !forceTokenRefresh) {
      this.cachedToken = null;
      this.tokenExpiresAtMs = 0;
      token = await this.getAccessToken({ forceRefresh: true });
      resp = await this.fetchFn(targetUrl, {
        method: "GET",
        headers: {
          Authorization: `Bearer ${token}`,
          Accept: "application/json",
        },
      });
    }

    const rawText = await resp.text();
    let parsed = null;
    try {
      parsed = rawText ? JSON.parse(rawText) : {};
    } catch {
      parsed = null;
    }

    if (!resp.ok || !parsed) {
      this.hasVerifiedAuth = false;
      this.lastError = `BioDigital Content API returned HTTP ${resp.status}`;
      throw new BioDigitalProxyError(this.lastError, {
        statusCode: 502,
        code: "BIODIGITAL_UPSTREAM_ERROR",
        upstreamStatus: resp.status,
      });
    }

    this.hasVerifiedAuth = true;
    this.lastAuthSuccessAtUtc = new Date(this.nowMs()).toISOString();
    this.lastError = null;
    return parsed;
  }

  async testAuthentication() {
    const data = await this.requestContentPath("/myhuman", { forceTokenRefresh: true });
    const models = sanitizeContentItems(data?.myhuman || []);
    return {
      status: "CONNECTED",
      connected: true,
      modelsCount: models.length,
      myhuman: models,
      verifiedAtUtc: this.lastAuthSuccessAtUtc,
    };
  }

  async getAuthorizedAnatomyContent() {
    const data = await this.requestContentPath("/myhuman");
    const models = sanitizeContentItems(data?.myhuman || []);
    return {
      myhuman: models,
      count: models.length,
    };
  }

  async getAuthorizedCollections() {
    const data = await this.requestContentPath("/mycollections");
    const collections = Array.isArray(data?.mycollections)
      ? data.mycollections.map((c) => ({
          collection_id: String(c?.collection_id || c?.id || ""),
          collection_name: String(c?.collection_name || c?.name || ""),
          description: typeof c?.description === "string" ? c.description : "",
          content_count: typeof c?.content_count === "number" ? c.content_count : null,
        }))
      : [];
    return {
      mycollections: collections,
      count: collections.length,
    };
  }

  async getCollectionContent(collectionId) {
    if (!isValidCollectionId(collectionId)) {
      throw new BioDigitalProxyError("Invalid collectionId format", {
        statusCode: 400,
        code: "INVALID_COLLECTION_ID",
      });
    }
    const safeId = encodeURIComponent(collectionId);
    const data = await this.requestContentPath(`/mycollections/${safeId}/content_list`);
    const items = sanitizeContentItems(data?.content_list || data?.myhuman || []);
    return {
      collection_id: collectionId,
      myhuman: items,
      count: items.length,
    };
  }
}

function sanitizeContentItems(rawList) {
  if (!Array.isArray(rawList)) return [];
  return rawList
    .filter((item) => item && typeof item === "object")
    .map((item) => ({
      content_id: String(item.content_id || item.id || ""),
      content_title: String(item.content_title || item.title || item.content_id || ""),
      content_url:
        typeof item.content_url === "string" && item.content_url.startsWith("https://human.biodigital.com/")
          ? item.content_url
          : "",
      content_thumbnail_url:
        typeof item.content_thumbnail_url === "string" &&
        item.content_thumbnail_url.startsWith("https://")
          ? item.content_thumbnail_url
          : "",
      content_flags: item.content_flags && typeof item.content_flags === "object"
        ? {
            is_animated: Boolean(item.content_flags.is_animated),
            is_tour: Boolean(item.content_flags.is_tour),
            is_quiz: Boolean(item.content_flags.is_quiz),
          }
        : undefined,
    }))
    .filter((item) => item.content_id.length > 0);
}

module.exports = {
  BioDigitalApiClient,
  BioDigitalProxyError,
  BIODIGITAL_OAUTH_URL,
  BIODIGITAL_CONTENT_COLLECTIONS_BASE,
};
