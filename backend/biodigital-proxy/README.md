# RT.Mustafaa — BioDigital Content API Proxy (Google Cloud Run)

Secure server-side OAuth2 & Content API v2.0 proxy for the **RT.Mustafaa** radiology and anatomy learning platform.

> **Important Status & Licensing Notice**
> - By default (`BIODIGITAL_LICENSE_VERIFIED=false`, `BIODIGITAL_PLAN_TIER=personal`), every Content API endpoint returns HTTP `403 LICENSE_RESTRICTED` and `/v1/biodigital/status` reports `LICENSE_RESTRICTED` / `connected: false`.
> - BioDigital's **Personal ($0)** plan **does not permit** commercial embedding, publishing, Content API access, or Viewer SDK usage. Do **not** set `BIODIGITAL_LICENSE_VERIFIED=true` unless your organization holds an active **School (Web API / Institution)** or **Business (Startup / Commercial Developer)** license with your registered web origin / Android bundle ID (`com.aistudio.rtmustafaa.*`) allowlisted in the BioDigital Developer Portal.
> - Never store `BIODIGITAL_DEVELOPER_KEY` or `BIODIGITAL_DEVELOPER_SECRET` in Android `.env`, `BuildConfig`, client code, or Firestore.

---

## Architecture & Security Controls

- **Runtime**: Node.js `>= 22.0.0` (standard library `node:http`, `node:crypto`, built-in `fetch` — zero third-party runtime dependencies).
- **OAuth2 `client_credentials` Flow**:
  - `POST https://apis.biodigital.com/oauth2/v1/token`
  - Header: `Authorization: Basic base64(encodeURIComponent(BIODIGITAL_DEVELOPER_KEY):encodeURIComponent(BIODIGITAL_DEVELOPER_SECRET))`
  - Header: `Content-Type: application/json;charset=UTF-8`
  - Body: `{"grant_type":"client_credentials","scope":"contentapi"}`
- **Token Caching**: Access tokens are cached in server memory with a 60-second pre-expiry refresh buffer, in-flight promise coalescing, and single-retry refresh on upstream `401`.
- **Fixed Allowlisted Endpoints (No Open Proxy)**:
  - `GET /healthz` — container liveness probe (unauthenticated).
  - `GET /v1/biodigital/status` — returns integration health (`LICENSE_RESTRICTED`, `NOT_CONFIGURED`, `NOT_CONNECTED`, or `CONNECTED`).
  - `POST /v1/biodigital/test-auth` — **Owner-only** (`ALLOWED_OWNER_EMAILS` + verified email in Firebase ID token). Forces live OAuth2 + `/myhuman` verification.
  - `GET /v1/biodigital/content` — fetches `/services/v2/content/collections/myhuman`.
  - `GET /v1/biodigital/collections` — fetches `/services/v2/content/collections/mycollections`.
  - `GET /v1/biodigital/collections/:collectionId/content` — validates `collectionId` (`/^[a-zA-Z0-9_-]{1,128}$/`) and fetches `/services/v2/content/collections/mycollections/:id/content_list`.
- **Hardening**:
  - Rejects arbitrary URL forwarding query params (`?url=`, `?target=`) with `400 OPEN_PROXY_BLOCKED`.
  - Verifies Firebase ID tokens (RS256 against Google SecureToken X.509 certificates for project `gen-lang-client-0273709406`).
  - Strict CORS allowlist (`ALLOWED_ORIGINS`) for browser requests while allowing native Android requests that omit an `Origin` header.
  - Fixed-window rate limiting (`10 req/min` on `/v1/biodigital/test-auth`, `60 req/min` on other authenticated routes).
  - Structured JSON audit logs with recursive redaction of keys/secrets/tokens.

---

## Exact Environment Requirements

| Variable | Required | Default / Example | Storage |
| --- | --- | --- | --- |
| `PORT` | Managed by Cloud Run | `8080` | Cloud Run runtime |
| `FIREBASE_PROJECT_ID` | Yes | `gen-lang-client-0273709406` | Cloud Run env var |
| `ALLOWED_OWNER_EMAILS` | Yes | `mostafa2006m10@gmail.com` | Cloud Run env var |
| `ALLOWED_ORIGINS` | Yes | `https://ais-dev-tq5co43awc2rlhlwkcoovl-457351556259.europe-west2.run.app,https://ais-pre-tq5co43awc2rlhlwkcoovl-457351556259.europe-west2.run.app` | Cloud Run env var |
| `BIODIGITAL_LICENSE_VERIFIED` | Yes | `false` (only set `true` after commercial/school plan verification) | Cloud Run env var |
| `BIODIGITAL_PLAN_TIER` | Yes | `personal` (`school`, `startup`, or `business` when licensed) | Cloud Run env var |
| `BIODIGITAL_DEVELOPER_KEY` | Yes (for live auth) | *(Secret)* | Google Cloud Secret Manager |
| `BIODIGITAL_DEVELOPER_SECRET` | Yes (for live auth) | *(Secret)* | Google Cloud Secret Manager |

---

## Local Verification (Tests)

```bash
cd backend/biodigital-proxy
node --version   # requires >= 22.0.0
node --test test/*.test.js
```

---

## Google Cloud Setup & Deployment Instructions

### 1. Select Project & Enable Required APIs

```bash
export PROJECT_ID="gen-lang-client-0273709406"
export PROJECT_NUMBER="74736157402"
export REGION="europe-west2"
export SERVICE_NAME="rtmustafaa-biodigital-proxy"

gcloud config set project "$PROJECT_ID"

gcloud services enable \
  run.googleapis.com \
  secretmanager.googleapis.com \
  cloudbuild.googleapis.com \
  artifactregistry.googleapis.com
```

### 2. Create Server-Side Secrets in Secret Manager

Store both BioDigital Developer credentials strictly in Secret Manager (never pass them via `--set-env-vars`):

```bash
# Enter your BioDigital Developer Key (without trailing newline)
printf '%s' "YOUR_BIODIGITAL_DEVELOPER_KEY" | \
  gcloud secrets create BIODIGITAL_DEVELOPER_KEY \
    --data-file=- \
    --replication-policy="automatic"

# Enter your BioDigital Developer Secret (without trailing newline)
printf '%s' "YOUR_BIODIGITAL_DEVELOPER_SECRET" | \
  gcloud secrets create BIODIGITAL_DEVELOPER_SECRET \
    --data-file=- \
    --replication-policy="automatic"
```

*(If a secret already exists, rotate it using `gcloud secrets versions add BIODIGITAL_DEVELOPER_KEY --data-file=-`.)*

### 3. Grant the Cloud Run Service Account Access to Secrets

Create a dedicated least-privilege service account (recommended) or grant access to the Cloud Run runtime service account:

```bash
export PROXY_SA="biodigital-proxy-sa@${PROJECT_ID}.iam.gserviceaccount.com"

gcloud iam service-accounts create biodigital-proxy-sa \
  --display-name="RT.Mustafaa BioDigital Proxy SA"

for SECRET_NAME in BIODIGITAL_DEVELOPER_KEY BIODIGITAL_DEVELOPER_SECRET; do
  gcloud secrets add-iam-policy-binding "$SECRET_NAME" \
    --member="serviceAccount:${PROXY_SA}" \
    --role="roles/secretmanager.secretAccessor"
done
```

### 4. Deploy to Cloud Run

Start with `BIODIGITAL_LICENSE_VERIFIED=false` and `BIODIGITAL_PLAN_TIER=personal` until your BioDigital account license/plan is confirmed:

```bash
gcloud run deploy "$SERVICE_NAME" \
  --source="./backend/biodigital-proxy" \
  --region="$REGION" \
  --platform="managed" \
  --service-account="$PROXY_SA" \
  --allow-unauthenticated \
  --min-instances=0 \
  --max-instances=5 \
  --cpu=1 \
  --memory=256Mi \
  --timeout=30 \
  --set-secrets="BIODIGITAL_DEVELOPER_KEY=BIODIGITAL_DEVELOPER_KEY:latest,BIODIGITAL_DEVELOPER_SECRET=BIODIGITAL_DEVELOPER_SECRET:latest" \
  --set-env-vars="^@^FIREBASE_PROJECT_ID=${PROJECT_ID}@ALLOWED_OWNER_EMAILS=mostafa2006m10@gmail.com@ALLOWED_ORIGINS=https://ais-dev-tq5co43awc2rlhlwkcoovl-457351556259.europe-west2.run.app,https://ais-pre-tq5co43awc2rlhlwkcoovl-457351556259.europe-west2.run.app@BIODIGITAL_LICENSE_VERIFIED=false@BIODIGITAL_PLAN_TIER=personal"
```

> Note: `--allow-unauthenticated` only permits HTTPS reachability at the Cloud Run edge; the proxy itself enforces Firebase ID token verification on every `/v1/biodigital/*` route and verified-owner checks on `POST /v1/biodigital/test-auth`.

### 5. Activate After Confirming a Licensed BioDigital Plan

Once you have verified an active **School** or **Business / Commercial Developer** BioDigital license and registered your app domain / bundle ID in the BioDigital Developer Portal:

```bash
gcloud run services update "$SERVICE_NAME" \
  --region="$REGION" \
  --update-env-vars="BIODIGITAL_LICENSE_VERIFIED=true,BIODIGITAL_PLAN_TIER=business"
```

### 6. Connect in the RT.Mustafaa Owner Dashboard

1. Copy the deployed Cloud Run URL (for example `https://rtmustafaa-biodigital-proxy-xxxxxxxxxx-nw.a.run.app`).
2. Sign in to the RT.Mustafaa Android app as the owner (`mostafa2006m10@gmail.com`).
3. Open **Owner Integrations** (`إدارة المصادر والربط الخارجي`) -> **BioDigital Human**.
4. Paste the Cloud Run URL into **Backend Content API Proxy URL**, and enter only the public **Developer Key (`dk`)** for the Viewer API if using WebView rendering.
5. Run **Test API Authentication** (`POST /v1/biodigital/test-auth`) and **Test 3D Viewer** (`HumanAPI`). Status transitions to `CONNECTED` only after both checks pass.
