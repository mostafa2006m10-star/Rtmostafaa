"use strict";

const { test, describe } = require("node:test");
const assert = require("node:assert/strict");
const crypto = require("node:crypto");

const { BioDigitalApiClient } = require("../src/biodigitalClient");
const { createBioDigitalProxyServer } = require("../src/server");
const { RateLimiter, verifyFirebaseIdToken } = require("../src/security");

function toBase64Url(input) {
  return Buffer.from(input)
    .toString("base64")
    .replace(/=/g, "")
    .replace(/\+/g, "-")
    .replace(/\//g, "_");
}

function createRsaTestIssuer() {
  const { publicKey, privateKey } = crypto.generateKeyPairSync("rsa", {
    modulusLength: 2048,
    publicKeyEncoding: { type: "spki", format: "pem" },
    privateKeyEncoding: { type: "pkcs8", format: "pem" },
  });
  const kid = "test-kid-1";
  const signJwt = (claims, overrideHeader = {}) => {
    const header = { alg: "RS256", typ: "JWT", kid, ...overrideHeader };
    const encodedHeader = toBase64Url(JSON.stringify(header));
    const encodedPayload = toBase64Url(JSON.stringify(claims));
    const signer = crypto.createSign("RSA-SHA256");
    signer.update(`${encodedHeader}.${encodedPayload}`);
    signer.end();
    const sig = toBase64Url(signer.sign(privateKey));
    return `${encodedHeader}.${encodedPayload}.${sig}`;
  };
  return { kid, publicKey, signJwt };
}

async function startTestServer(options) {
  const server = createBioDigitalProxyServer(options);
  await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
  const addr = server.address();
  return {
    baseUrl: `http://127.0.0.1:${addr.port}`,
    close: () => new Promise((resolve) => server.close(resolve)),
  };
}

describe("BioDigital Cloud Run Proxy", () => {
  const PROJECT_ID = "gen-lang-client-0273709406";
  const OWNER_EMAIL = "mostafa2006m10@gmail.com";
  const DEV_KEY = "dev_key_public_example";
  const DEV_SECRET = "super_secret_should_never_leak";

  test("Enforces Personal-plan license restriction and keeps status NOT_CONNECTED until real auth succeeds", async () => {
    let upstreamCalls = 0;
    const personalClient = new BioDigitalApiClient({
      developerKey: DEV_KEY,
      developerSecret: DEV_SECRET,
      licenseVerified: false,
      planTier: "personal",
      fetchFn: async () => {
        upstreamCalls += 1;
        throw new Error("Should not call BioDigital on Personal plan");
      },
    });

    const status = personalClient.getIntegrationStatus();
    assert.equal(status.status, "LICENSE_RESTRICTED");
    assert.equal(status.connected, false);

    await assert.rejects(
      () => personalClient.testAuthentication(),
      (err) => err.statusCode === 403 && err.code === "LICENSE_RESTRICTED"
    );
    assert.equal(upstreamCalls, 0);

    const commercialClient = new BioDigitalApiClient({
      developerKey: DEV_KEY,
      developerSecret: DEV_SECRET,
      licenseVerified: true,
      planTier: "commercial",
    });
    const beforeAuth = commercialClient.getIntegrationStatus();
    assert.equal(beforeAuth.status, "NOT_CONNECTED");
    assert.equal(beforeAuth.connected, false);
  });

  test("Implements official OAuth2 client_credentials flow, caches tokens until near expiry, and retries 401 once", async () => {
    let now = 1_700_000_000_000;
    let tokenRequests = 0;
    let contentRequests = 0;
    let firstTokenRejectedOnce = false;

    const mockFetch = async (url, init) => {
      if (url === "https://apis.biodigital.com/oauth2/v1/token") {
        tokenRequests += 1;
        assert.equal(init.method, "POST");
        assert.equal(init.headers["Content-Type"], "application/json;charset=UTF-8");
        const expectedBasic = Buffer.from(
          `${encodeURIComponent(DEV_KEY)}:${encodeURIComponent(DEV_SECRET)}`,
          "utf8"
        ).toString("base64");
        assert.equal(init.headers.Authorization, `Basic ${expectedBasic}`);
        assert.deepEqual(JSON.parse(init.body), {
          grant_type: "client_credentials",
          scope: "contentapi",
        });
        return new Response(
          JSON.stringify({
            access_token: `bd_tok_${tokenRequests}`,
            token_type: "bearer",
            expires_in: 120,
          }),
          { status: 200, headers: { "Content-Type": "application/json" } }
        );
      }

      if (url === "https://apis.biodigital.com/services/v2/content/collections/myhuman") {
        contentRequests += 1;
        if (!firstTokenRejectedOnce && contentRequests === 2) {
          firstTokenRejectedOnce = true;
          return new Response(JSON.stringify({ error: "invalid_token" }), { status: 401 });
        }
        return new Response(
          JSON.stringify({
            myhuman: [
              {
                content_id: "production/maleAdult/heart",
                content_title: "Human Heart",
                content_url: "https://human.biodigital.com/viewer/?id=production/maleAdult/heart",
                content_thumbnail_url: "https://human.biodigital.com/thumb.png",
                content_flags: { is_animated: true, is_tour: false, is_quiz: false },
              },
            ],
          }),
          { status: 200, headers: { "Content-Type": "application/json" } }
        );
      }

      throw new Error(`Unexpected upstream URL: ${url}`);
    };

    const client = new BioDigitalApiClient({
      developerKey: DEV_KEY,
      developerSecret: DEV_SECRET,
      licenseVerified: true,
      planTier: "commercial",
      fetchFn: mockFetch,
      nowMs: () => now,
      refreshBufferMs: 60_000,
    });

    // 1. First request mints token #1
    const first = await client.getAuthorizedAnatomyContent();
    assert.equal(first.count, 1);
    assert.equal(tokenRequests, 1);

    // 2. Subsequent request within cache window reuses token #1, then exercises 401 retry -> mints token #2
    now += 10_000;
    const second = await client.getAuthorizedAnatomyContent();
    assert.equal(second.count, 1);
    assert.equal(tokenRequests, 2);

    // 3. Cached token #2 reused before 60s expiry buffer
    now += 30_000;
    await client.getAuthorizedAnatomyContent();
    assert.equal(tokenRequests, 2);

    // 4. Advance past (120s - 60s) refresh threshold -> mints token #3
    now += 40_000;
    await client.getAuthorizedAnatomyContent();
    assert.equal(tokenRequests, 3);
    assert.equal(client.getIntegrationStatus().status, "CONNECTED");
  });

  test("Enforces Firebase RS256 Auth, owner authorization, CORS, rate limit, anti-open-proxy, and zero secret leaks", async () => {
    const issuer = createRsaTestIssuer();
    const nowSec = Math.floor(Date.now() / 1000);
    const makeClaims = (overrides = {}) => ({
      aud: PROJECT_ID,
      iss: `https://securetoken.google.com/${PROJECT_ID}`,
      sub: "user_123",
      email: "student@med.edu",
      email_verified: true,
      iat: nowSec - 10,
      exp: nowSec + 600,
      ...overrides,
    });

    const studentJwt = issuer.signJwt(makeClaims());
    const ownerJwt = issuer.signJwt(makeClaims({ sub: "owner_1", email: OWNER_EMAIL, email_verified: true }));
    const spoofedOwnerJwt = issuer.signJwt(
      makeClaims({ sub: "owner_spoof", email: OWNER_EMAIL, email_verified: false })
    );
    const expiredJwt = issuer.signJwt(makeClaims({ exp: nowSec - 5 }));

    const auditLogs = [];
    const mockFetch = async (url) => {
      if (url === "https://apis.biodigital.com/oauth2/v1/token") {
        return new Response(
          JSON.stringify({ access_token: "bd_secret_bearer_tok", expires_in: 3600 }),
          { status: 200 }
        );
      }
      if (url.endsWith("/myhuman")) {
        return new Response(
          JSON.stringify({
            myhuman: [
              {
                content_id: "thorax_01",
                content_title: "Thorax",
                content_url: "https://human.biodigital.com/viewer/?id=thorax_01",
              },
            ],
          }),
          { status: 200 }
        );
      }
      if (url.endsWith("/mycollections")) {
        return new Response(
          JSON.stringify({
            mycollections: [{ collection_id: "col_cardio", collection_name: "Cardiology" }],
          }),
          { status: 200 }
        );
      }
      if (url.endsWith("/mycollections/col_cardio/content_list")) {
        return new Response(
          JSON.stringify({
            content_list: [
              {
                content_id: "heart_01",
                content_title: "Heart",
                content_url: "https://human.biodigital.com/viewer/?id=heart_01",
              },
            ],
          }),
          { status: 200 }
        );
      }
      throw new Error(`Unexpected upstream URL: ${url}`);
    };

    const client = new BioDigitalApiClient({
      developerKey: DEV_KEY,
      developerSecret: DEV_SECRET,
      licenseVerified: true,
      planTier: "school",
      fetchFn: mockFetch,
    });

    const srv = await startTestServer({
      bioDigitalClient: client,
      projectId: PROJECT_ID,
      allowedOwnerEmails: [OWNER_EMAIL],
      allowedOrigins: ["https://ais-dev-tq5co43awc2rlhlwkcoovl-457351556259.europe-west2.run.app"],
      tokenVerifier: (tok) =>
        verifyFirebaseIdToken(tok, {
          projectId: PROJECT_ID,
          getCerts: async () => ({ [issuer.kid]: issuer.publicKey }),
        }),
      rateLimiter: new RateLimiter({ windowMs: 60_000 }),
      logger: (line) => auditLogs.push(line),
    });

    try {
      // Unauthenticated rejected
      const unauth = await fetch(`${srv.baseUrl}/v1/biodigital/status`);
      assert.equal(unauth.status, 401);

      // Expired token rejected
      const expRes = await fetch(`${srv.baseUrl}/v1/biodigital/status`, {
        headers: { Authorization: `Bearer ${expiredJwt}` },
      });
      assert.equal(expRes.status, 401);

      // Disallowed CORS origin rejected
      const badCors = await fetch(`${srv.baseUrl}/v1/biodigital/status`, {
        headers: {
          Authorization: `Bearer ${studentJwt}`,
          Origin: "https://evil.example.com",
        },
      });
      assert.equal(badCors.status, 403);

      // Open proxy query param blocked
      const openProxy = await fetch(`${srv.baseUrl}/v1/biodigital/content?url=https://169.254.169.254/`, {
        headers: { Authorization: `Bearer ${studentJwt}` },
      });
      assert.equal(openProxy.status, 400);

      // Path traversal collection ID blocked
      const badCol = await fetch(`${srv.baseUrl}/v1/biodigital/collections/..%2F..%2Fsecret/content`, {
        headers: { Authorization: `Bearer ${studentJwt}` },
      });
      assert.equal(badCol.status, 400);

      // Student & spoofed owner cannot run admin test-auth
      const studentAdmin = await fetch(`${srv.baseUrl}/v1/biodigital/test-auth`, {
        method: "POST",
        headers: { Authorization: `Bearer ${studentJwt}` },
      });
      assert.equal(studentAdmin.status, 403);

      const spoofAdmin = await fetch(`${srv.baseUrl}/v1/biodigital/test-auth`, {
        method: "POST",
        headers: { Authorization: `Bearer ${spoofedOwnerJwt}` },
      });
      assert.equal(spoofAdmin.status, 403);

      // Verified owner succeeds on POST /v1/biodigital/test-auth
      const ownerTest = await fetch(`${srv.baseUrl}/v1/biodigital/test-auth`, {
        method: "POST",
        headers: {
          Authorization: `Bearer ${ownerJwt}`,
          Origin: "https://ais-dev-tq5co43awc2rlhlwkcoovl-457351556259.europe-west2.run.app",
        },
      });
      assert.equal(ownerTest.status, 200);
      assert.equal(
        ownerTest.headers.get("access-control-allow-origin"),
        "https://ais-dev-tq5co43awc2rlhlwkcoovl-457351556259.europe-west2.run.app"
      );
      const ownerBodyText = await ownerTest.text();
      const ownerBody = JSON.parse(ownerBodyText);
      assert.equal(ownerBody.status, "CONNECTED");
      assert.equal(ownerBody.connected, true);
      assert.equal(ownerBody.modelsCount, 1);

      // Collections & collection content endpoints work for signed-in student
      const colRes = await fetch(`${srv.baseUrl}/v1/biodigital/collections`, {
        headers: { Authorization: `Bearer ${studentJwt}` },
      });
      assert.equal(colRes.status, 200);
      const colJson = await colRes.json();
      assert.equal(colJson.mycollections[0].collection_id, "col_cardio");

      const colContentRes = await fetch(`${srv.baseUrl}/v1/biodigital/collections/col_cardio/content`, {
        headers: { Authorization: `Bearer ${studentJwt}` },
      });
      assert.equal(colContentRes.status, 200);
      const colContentJson = await colContentRes.json();
      assert.equal(colContentJson.myhuman[0].content_id, "heart_01");

      // Rate limit triggers 429 on repeated admin test-auth calls (>10/min)
      let hit429 = false;
      for (let i = 0; i < 12; i += 1) {
        const r = await fetch(`${srv.baseUrl}/v1/biodigital/test-auth`, {
          method: "POST",
          headers: { Authorization: `Bearer ${ownerJwt}` },
        });
        if (r.status === 429) {
          hit429 = true;
          assert.ok(r.headers.get("retry-after"));
          break;
        }
      }
      assert.equal(hit429, true);

      // Ensure Developer Key, Developer Secret, and BioDigital access token NEVER appear in logs or responses
      const allOutput = [ownerBodyText, ...auditLogs].join("\n");
      assert.equal(allOutput.includes(DEV_SECRET), false);
      assert.equal(allOutput.includes(DEV_KEY), false);
      assert.equal(allOutput.includes("bd_secret_bearer_tok"), false);
    } finally {
      await srv.close();
    }
  });
});
