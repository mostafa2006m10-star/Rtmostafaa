"use strict";

const { BioDigitalApiClient } = require("./biodigitalClient");
const { createBioDigitalProxyServer } = require("./server");

const port = parseInt(process.env.PORT || "8080", 10);
const projectId = (process.env.FIREBASE_PROJECT_ID || "gen-lang-client-0273709406").trim();
const allowedOwnerEmails = (process.env.ALLOWED_OWNER_EMAILS || "mostafa2006m10@gmail.com")
  .split(",")
  .map((s) => s.trim().toLowerCase())
  .filter(Boolean);
const allowedOrigins = (
  process.env.ALLOWED_ORIGINS ||
  "https://ais-dev-tq5co43awc2rlhlwkcoovl-457351556259.europe-west2.run.app,https://ais-pre-tq5co43awc2rlhlwkcoovl-457351556259.europe-west2.run.app"
)
  .split(",")
  .map((s) => s.trim())
  .filter(Boolean);

const bioDigitalClient = new BioDigitalApiClient({
  developerKey: process.env.BIODIGITAL_DEVELOPER_KEY || "",
  developerSecret: process.env.BIODIGITAL_DEVELOPER_SECRET || "",
  licenseVerified: String(process.env.BIODIGITAL_LICENSE_VERIFIED || "false").toLowerCase() === "true",
  planTier: process.env.BIODIGITAL_PLAN_TIER || "personal",
});

const server = createBioDigitalProxyServer({
  bioDigitalClient,
  projectId,
  allowedOwnerEmails,
  allowedOrigins,
});

server.listen(port, "0.0.0.0", () => {
  console.log(
    JSON.stringify({
      timestamp: new Date().toISOString(),
      event: "SERVER_STARTED",
      port,
      projectId,
      licensePermitted: bioDigitalClient.isLicensePermitted(),
      credentialsConfigured: bioDigitalClient.hasCredentials(),
      status: bioDigitalClient.getIntegrationStatus().status,
    })
  );
});
