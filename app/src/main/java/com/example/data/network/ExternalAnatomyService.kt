package com.example.data.network

import com.example.data.catalog.VerifiedExternalAnatomyCatalog
import com.example.data.model.AnatomySourcePolicyRecord
import com.example.data.model.BioDigitalModelItem
import com.example.data.model.ConnectionHealthStatus
import com.example.data.model.ConnectionTestReport
import com.example.data.model.OwnerIntegrationCredentialRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.InetAddress
import java.net.URI
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

object ExternalUrlValidator {
    private val zygoteHosts = setOf("zygotebody.com", "www.zygotebody.com")
    private val biodigitalHosts = setOf("human.biodigital.com")

    fun isSafeExternalHttpsUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return false
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase() ?: return false
        if (isPrivateOrLoopbackHost(host)) return false
        return true
    }

    fun isAllowedEmbedUrl(sourceKey: String, rawUrl: String): Boolean {
        if (!isSafeExternalHttpsUrl(rawUrl)) return false
        val host = runCatching { URI(rawUrl.trim()).host?.lowercase() }.getOrNull() ?: return false
        return when (sourceKey) {
            VerifiedExternalAnatomyCatalog.SOURCE_KEY_ZYGOTE -> host in zygoteHosts
            VerifiedExternalAnatomyCatalog.SOURCE_KEY_BIODIGITAL -> host in biodigitalHosts
            else -> false // TeachMeAnatomy is link-only unless formal institutional proxy verified
        }
    }

    private fun isPrivateOrLoopbackHost(host: String): Boolean {
        if (host == "localhost" || host == "127.0.0.1" || host == "::1" || host == "169.254.169.254") {
            return true
        }
        val ip = runCatching { InetAddress.getByName(host) }.getOrNull() ?: return false
        return ip.isLoopbackAddress || ip.isSiteLocalAddress || ip.isLinkLocalAddress || ip.isAnyLocalAddress
    }
}

class ExternalAnatomyIntegrationService(
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {
    private fun utcNow(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date())
    }

    // Only the public domain/bundle-restricted Viewer API Developer Key (dk) is used on the client.
    // The Developer Secret MUST remain strictly server-side behind backendProxyUrl.
    fun resolveBioDigitalDeveloperKey(ownerCred: OwnerIntegrationCredentialRecord?): String {
        return ownerCred?.developerKey?.trim().orEmpty()
    }

    suspend fun testZygoteBodyIntegration(policy: AnatomySourcePolicyRecord): ConnectionTestReport =
        withContext(Dispatchers.IO) {
            val targetUrl = policy.embedUrl.trim().takeIf { it.isNotBlank() } ?: policy.originalUrl.trim()
            if (!ExternalUrlValidator.isSafeExternalHttpsUrl(targetUrl)) {
                return@withContext ConnectionTestReport(
                    sourceKey = policy.sourceKey,
                    sourceName = policy.sourceName,
                    status = ConnectionHealthStatus.ERROR,
                    detailMessage = "Invalid or non-HTTPS URL: $targetUrl",
                    testedAtUtc = utcNow()
                )
            }

            val probe = probeUrl(targetUrl)
            val xfo = probe.xFrameOptions?.lowercase().orEmpty()
            val csp = probe.cspFrameAncestors?.lowercase().orEmpty()
            val blockedByHeader = xfo.contains("deny") || xfo.contains("sameorigin") || csp.contains("frame-ancestors 'none'") || csp.contains("frame-ancestors 'self'")

            val status = when {
                probe.httpCode == null -> ConnectionHealthStatus.ERROR
                !policy.commercialUsePermitted || !policy.embeddingPermitted -> ConnectionHealthStatus.LICENSE_RESTRICTED
                policy.embedUrl.isBlank() || !ExternalUrlValidator.isAllowedEmbedUrl(policy.sourceKey, policy.embedUrl) ->
                    ConnectionHealthStatus.NOT_CONFIGURED
                blockedByHeader -> ConnectionHealthStatus.EMBED_BLOCKED
                probe.httpCode in 200..399 -> ConnectionHealthStatus.AUTHORIZED_EMBED_READY
                else -> ConnectionHealthStatus.ERROR
            }

            val detail = buildString {
                append("HTTP ${probe.httpCode ?: "N/A"} (${probe.latencyMs} ms)")
                probe.xFrameOptions?.let { append(" • XFO: $it") }
                probe.cspFrameAncestors?.let { append(" • CSP: $it") }
                append(" • ")
                append(
                    when (status) {
                        ConnectionHealthStatus.LICENSE_RESTRICTED ->
                            "Endpoint reachable, but commercial embedding permission is NOT verified (Personal/free Zygote viewer is non-commercial)."
                        ConnectionHealthStatus.NOT_CONFIGURED ->
                            "Commercial permission toggled, but valid https://www.zygotebody.com/... embed URL is missing."
                        ConnectionHealthStatus.EMBED_BLOCKED ->
                            "Target URL returned framing restriction header; open externally instead."
                        ConnectionHealthStatus.AUTHORIZED_EMBED_READY ->
                            "Verified commercial embed URL reachable and ready for in-app viewer."
                        else -> probe.error ?: "Connection probe returned unexpected response."
                    }
                )
            }

            ConnectionTestReport(
                sourceKey = policy.sourceKey,
                sourceName = policy.sourceName,
                status = status,
                httpCode = probe.httpCode,
                latencyMs = probe.latencyMs,
                xFrameOptions = probe.xFrameOptions,
                cspFrameAncestors = probe.cspFrameAncestors,
                detailMessage = detail,
                testedAtUtc = utcNow()
            )
        }

    suspend fun testBioDigitalIntegration(
        policy: AnatomySourcePolicyRecord,
        ownerCred: OwnerIntegrationCredentialRecord?,
        firebaseIdToken: String? = null
    ): Pair<ConnectionTestReport, List<BioDigitalModelItem>> = withContext(Dispatchers.IO) {
        // Strict guardrail: never attempt commercial integration on Personal plan
        if (!policy.commercialUsePermitted) {
            return@withContext ConnectionTestReport(
                sourceKey = policy.sourceKey,
                sourceName = policy.sourceName,
                status = ConnectionHealthStatus.LICENSE_RESTRICTED,
                detailMessage = "Blocked per policy: BioDigital Personal plan does not permit commercial embedding or API integration. Verify Commercial/School plan first.",
                testedAtUtc = utcNow(),
                apiAuthSucceeded = false,
                viewerLoadSucceeded = false
            ) to emptyList()
        }

        val devKey = resolveBioDigitalDeveloperKey(ownerCred)
        val proxyUrl = ownerCred?.backendProxyUrl?.trim().orEmpty()
        if (proxyUrl.isBlank()) {
            return@withContext ConnectionTestReport(
                sourceKey = policy.sourceKey,
                sourceName = policy.sourceName,
                status = ConnectionHealthStatus.NOT_CONFIGURED,
                detailMessage = "Server-side Content API proxy URL is not configured. Keep BIODIGITAL_DEVELOPER_KEY and BIODIGITAL_DEVELOPER_SECRET strictly on your backend server — never in the Android APK or BuildConfig.",
                testedAtUtc = utcNow(),
                apiAuthSucceeded = false,
                viewerLoadSucceeded = ownerCred?.viewerLoadVerified == true
            ) to emptyList()
        }

        if (!ExternalUrlValidator.isSafeExternalHttpsUrl(proxyUrl)) {
            return@withContext ConnectionTestReport(
                sourceKey = policy.sourceKey,
                sourceName = policy.sourceName,
                status = ConnectionHealthStatus.ERROR,
                detailMessage = "Rejected: Server-side Content API proxy URL must be a valid public HTTPS endpoint.",
                testedAtUtc = utcNow(),
                apiAuthSucceeded = false,
                viewerLoadSucceeded = ownerCred?.viewerLoadVerified == true
            ) to emptyList()
        }

        val started = System.currentTimeMillis()
        try {
            val baseProxyUrl = proxyUrl
                .removeSuffix("/v1/biodigital/test-auth")
                .removeSuffix("/v1/biodigital/content")
                .trimEnd('/')
            val testAuthUrl = "$baseProxyUrl/v1/biodigital/test-auth"
            val emptyJsonBody = okhttp3.RequestBody.run {
                "{}".toRequestBody(
                    okhttp3.MediaType.run { "application/json; charset=utf-8".toMediaType() }
                )
            }
            val reqBuilder = Request.Builder()
                .url(testAuthUrl)
                .addHeader("Accept", "application/json")
                .post(emptyJsonBody)
            if (!firebaseIdToken.isNullOrBlank()) {
                reqBuilder.addHeader("Authorization", "Bearer $firebaseIdToken")
            }

            var contentCode = 0
            var contentBody = ""
            okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                contentCode = resp.code
                contentBody = resp.body?.string().orEmpty()
            }
            val totalLatency = System.currentTimeMillis() - started

            val rootJson = runCatching { JSONObject(contentBody) }.getOrNull()
            val errorCode = rootJson?.optString("code").orEmpty()
            val errorMsg = rootJson?.optString("error").orEmpty()

            if (contentCode == 403 && errorCode == "LICENSE_RESTRICTED") {
                return@withContext ConnectionTestReport(
                    sourceKey = policy.sourceKey,
                    sourceName = policy.sourceName,
                    status = ConnectionHealthStatus.LICENSE_RESTRICTED,
                    httpCode = contentCode,
                    latencyMs = totalLatency,
                    detailMessage = errorMsg.ifBlank { "Backend reported LICENSE_RESTRICTED: Commercial/School BioDigital license required." },
                    testedAtUtc = utcNow(),
                    apiAuthSucceeded = false,
                    viewerLoadSucceeded = false
                ) to emptyList()
            }

            if (contentCode !in 200..299) {
                return@withContext ConnectionTestReport(
                    sourceKey = policy.sourceKey,
                    sourceName = policy.sourceName,
                    status = ConnectionHealthStatus.API_AUTH_FAILED,
                    httpCode = contentCode,
                    latencyMs = totalLatency,
                    detailMessage = "Server-side BioDigital Content API proxy returned HTTP $contentCode: ${errorMsg.ifBlank { contentBody.take(180) }}",
                    testedAtUtc = utcNow(),
                    apiAuthSucceeded = false,
                    viewerLoadSucceeded = ownerCred?.viewerLoadVerified == true
                ) to emptyList()
            }

            val models = parseBioDigitalModels(contentBody, devKey)
            val viewerVerified = ownerCred?.viewerLoadVerified == true
            val finalStatus = if (viewerVerified) {
                ConnectionHealthStatus.API_AUTH_SUCCESS
            } else {
                ConnectionHealthStatus.API_AUTH_PENDING_VIEWER
            }

            ConnectionTestReport(
                sourceKey = policy.sourceKey,
                sourceName = policy.sourceName,
                status = finalStatus,
                httpCode = contentCode,
                latencyMs = totalLatency,
                detailMessage = if (viewerVerified) {
                    "Connected: Server-side Content API proxy HTTP $contentCode (${models.size} models) + real 3D WebView HumanAPI load both verified."
                } else {
                    "Server-side Content API proxy HTTP $contentCode (${models.size} models) succeeded, but real 3D Viewer load is NOT verified yet. Run 'Test 3D Viewer' before reporting Connected."
                },
                testedAtUtc = utcNow(),
                apiAuthSucceeded = true,
                viewerLoadSucceeded = viewerVerified
            ) to models
        } catch (e: Exception) {
            ConnectionTestReport(
                sourceKey = policy.sourceKey,
                sourceName = policy.sourceName,
                status = ConnectionHealthStatus.ERROR,
                latencyMs = System.currentTimeMillis() - started,
                detailMessage = e.localizedMessage ?: "Network exception while reaching server-side BioDigital Content API proxy",
                testedAtUtc = utcNow(),
                apiAuthSucceeded = false,
                viewerLoadSucceeded = ownerCred?.viewerLoadVerified == true
            ) to emptyList()
        }
    }

    suspend fun testTeachMeAnatomyLink(url: String): ConnectionTestReport = withContext(Dispatchers.IO) {
        if (!ExternalUrlValidator.isSafeExternalHttpsUrl(url)) {
            return@withContext ConnectionTestReport(
                sourceKey = VerifiedExternalAnatomyCatalog.SOURCE_KEY_TEACHME,
                sourceName = "TeachMeAnatomy",
                status = ConnectionHealthStatus.ERROR,
                detailMessage = "Invalid HTTPS URL: $url",
                testedAtUtc = utcNow()
            )
        }
        val probe = probeUrl(url)
        val ok = probe.httpCode != null && probe.httpCode in 200..399
        ConnectionTestReport(
            sourceKey = VerifiedExternalAnatomyCatalog.SOURCE_KEY_TEACHME,
            sourceName = "TeachMeAnatomy",
            status = if (ok) ConnectionHealthStatus.VERIFIED_REACHABLE else ConnectionHealthStatus.ERROR,
            httpCode = probe.httpCode,
            latencyMs = probe.latencyMs,
            xFrameOptions = probe.xFrameOptions,
            cspFrameAncestors = probe.cspFrameAncestors,
            detailMessage = if (ok) {
                "HTTP ${probe.httpCode} (${probe.latencyMs} ms) • Link-only educational reference verified (no scraping/embedding)."
            } else {
                "HTTP ${probe.httpCode ?: "N/A"} (${probe.latencyMs} ms) • ${probe.error ?: "Unreachable"}"
            },
            testedAtUtc = utcNow()
        )
    }

    fun buildBioDigitalViewerHtml(embedOrViewerUrl: String, developerKey: String): String {
        val cleanUrl = embedOrViewerUrl.trim()
        val withKey = if (developerKey.isNotBlank() && !cleanUrl.contains("dk=")) {
            val sep = if (cleanUrl.contains("?")) "&" else "?"
            "$cleanUrl${sep}dk=${URLEncoder.encode(developerKey, "UTF-8")}"
        } else {
            cleanUrl
        }
        val escapedUrl = buildString(withKey.length + 8) {
            append('"')
            withKey.forEach { ch ->
                when (ch) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\'' -> append("\\'")
                    '<' -> append("\\u003C")
                    '>' -> append("\\u003E")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    else -> append(ch)
                }
            }
            append('"')
        }
        return """
            <!DOCTYPE html>
            <html>
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
              <style>
                html, body { margin:0; padding:0; width:100%; height:100%; background:#061224; overflow:hidden; }
                iframe { width:100%; height:100%; border:0; }
              </style>
              <script src="https://developer.biodigital.com/builds/api/2/human-api.min.js"></script>
            </head>
            <body>
              <iframe id="biodigital-frame" allow="fullscreen"></iframe>
              <script>
                (function(){
                  var frame = document.getElementById("biodigital-frame");
                  frame.src = $escapedUrl;
                  try {
                    var human = new HumanAPI.Human("biodigital-frame");
                    window.rtBioHuman = human;
                    human.on("ready", function(){
                      if (window.BioBridge) window.BioBridge.onReady();
                    });
                    human.on("error", function(err){
                      if (window.BioBridge) window.BioBridge.onError(JSON.stringify(err || {}));
                    });
                    human.on("unsupported", function(data){
                      if (window.BioBridge) window.BioBridge.onError("WebGL/Viewer unsupported: " + JSON.stringify(data || {}));
                    });
                  } catch (e) {
                    if (window.BioBridge) window.BioBridge.onError(String(e));
                  }
                })();
                window.rtBioResetCamera = function(){
                  if (window.rtBioHuman) { window.rtBioHuman.send("camera.reset"); }
                };
                window.rtBioToggleXray = function(enabled){
                  if (window.rtBioHuman) { window.rtBioHuman.send("scene.xray", { enabled: !!enabled }); }
                };
              </script>
            </body>
            </html>
        """.trimIndent()
    }

    private fun parseBioDigitalModels(jsonText: String, developerKey: String): List<BioDigitalModelItem> {
        return runCatching {
            val root = JSONObject(jsonText)
            val arr = root.optJSONArray("myhuman") ?: root.optJSONArray("models") ?: return@runCatching emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("content_id").ifBlank { obj.optString("id") }
                    val title = obj.optString("content_title").ifBlank { id }
                    var viewerUrl = obj.optString("content_url")
                        .ifBlank { "https://human.biodigital.com/viewer/?id=$id" }
                    if (developerKey.isNotBlank() && !viewerUrl.contains("dk=")) {
                        val sep = if (viewerUrl.contains("?")) "&" else "?"
                        viewerUrl = "$viewerUrl${sep}dk=${URLEncoder.encode(developerKey, "UTF-8")}"
                    }
                    val thumb = obj.optString("content_thumbnail_url").takeIf { it.isNotBlank() }
                    if (id.isNotBlank() && ExternalUrlValidator.isAllowedEmbedUrl(VerifiedExternalAnatomyCatalog.SOURCE_KEY_BIODIGITAL, viewerUrl)) {
                        add(BioDigitalModelItem(contentId = id, title = title, viewerUrl = viewerUrl, thumbnailUrl = thumb))
                    }
                }
            }
        }.getOrElse { emptyList() }
    }

    private data class UrlProbeResult(
        val httpCode: Int?,
        val latencyMs: Long,
        val xFrameOptions: String?,
        val cspFrameAncestors: String?,
        val error: String?
    )

    private fun probeUrl(url: String): UrlProbeResult {
        val start = System.currentTimeMillis()
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "RT.Mustafaa-ClinicalEdu/1.0")
                .get()
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                val xfo = resp.header("X-Frame-Options")
                val csp = resp.header("Content-Security-Policy")
                    ?.split(";")
                    ?.firstOrNull { it.trim().startsWith("frame-ancestors", ignoreCase = true) }
                    ?.trim()
                UrlProbeResult(
                    httpCode = resp.code,
                    latencyMs = System.currentTimeMillis() - start,
                    xFrameOptions = xfo,
                    cspFrameAncestors = csp,
                    error = if (resp.isSuccessful) null else "HTTP ${resp.code}"
                )
            }
        } catch (e: Exception) {
            UrlProbeResult(
                httpCode = null,
                latencyMs = System.currentTimeMillis() - start,
                xFrameOptions = null,
                cspFrameAncestors = null,
                error = e.localizedMessage ?: "Connection failed"
            )
        }
    }
}
