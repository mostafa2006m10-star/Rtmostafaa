package com.example.ui.screens

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.catalog.VerifiedExternalAnatomyCatalog
import com.example.data.model.*
import com.example.data.network.ExternalUrlValidator
import com.example.ui.theme.*

private data class BioViewerTestRequest(
    val policy: AnatomySourcePolicyRecord,
    val cred: OwnerIntegrationCredentialRecord,
    val html: String
)

@Composable
fun OwnerExternalIntegrationsSection(
    isArabic: Boolean,
    policies: List<AnatomySourcePolicyRecord>,
    credentials: List<OwnerIntegrationCredentialRecord>,
    testReports: Map<String, ConnectionTestReport>,
    testingSourceKey: String?,
    bioDigitalModelsCount: Int,
    onSavePolicy: (AnatomySourcePolicyRecord) -> Unit,
    onSaveCredential: (OwnerIntegrationCredentialRecord) -> Unit,
    onTestConnection: (AnatomySourcePolicyRecord, OwnerIntegrationCredentialRecord?) -> Unit,
    onBuildBioDigitalTestHtml: (AnatomySourcePolicyRecord, OwnerIntegrationCredentialRecord?) -> String? = { _, _ -> null },
    onReportBioDigitalViewerResult: (AnatomySourcePolicyRecord, OwnerIntegrationCredentialRecord?, Boolean, String) -> Unit = { _, _, _, _ -> }
) {
    val orderedKeys = listOf(
        VerifiedExternalAnatomyCatalog.SOURCE_KEY_ZYGOTE,
        VerifiedExternalAnatomyCatalog.SOURCE_KEY_BIODIGITAL,
        VerifiedExternalAnatomyCatalog.SOURCE_KEY_TEACHME
    )
    val policyByKey = policies.associateBy { it.sourceKey }
    val credByKey = credentials.associateBy { it.sourceKey }
    var activeViewerTest by remember { mutableStateOf<BioViewerTestRequest?>(null) }
    var viewerTestFeedback by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = GoldSoftContainer),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, GoldAccent.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (isArabic) "إدارة التراخيص والربط الخارجي (للمالك فقط)" else "External Anatomy Connections & Licensing (Owner-Only)",
                    style = MaterialTheme.typography.titleSmall,
                    color = NavyPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isArabic) {
                        "لا يُحفظ أي سر (Developer Secret) داخل تطبيق الأندرويد أو BuildConfig. يتطلب BioDigital خادماً وسيطاً (Proxy) للمصادقة مع نجاح اختبار تحميل العارض ثلاثي الأبعاد فعلياً."
                    } else {
                        "Secrets never enter the Android APK or BuildConfig. BioDigital requires both a server-side Content API proxy check and a real 3D WebView HumanAPI load check before reporting Connected."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = OnGoldContainer
                )
            }
        }

        if (!viewerTestFeedback.isNullOrBlank()) {
            Surface(
                color = ClinicalErrorContainer,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = viewerTestFeedback!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = ClinicalError,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        orderedKeys.forEach { key ->
            val defaultPolicy = VerifiedExternalAnatomyCatalog.defaultSourcePolicies.first { it.sourceKey == key }
            val currentPolicy = policyByKey[key] ?: defaultPolicy
            val defaultCred = VerifiedExternalAnatomyCatalog.defaultOwnerIntegrations.first { it.sourceKey == key }
            val currentCred = credByKey[key] ?: defaultCred

            OwnerSingleSourceEditorCard(
                isArabic = isArabic,
                policy = currentPolicy,
                credential = currentCred,
                liveReport = testReports[key],
                isTesting = testingSourceKey == key,
                bioDigitalModelsCount = if (key == VerifiedExternalAnatomyCatalog.SOURCE_KEY_BIODIGITAL) bioDigitalModelsCount else 0,
                onSavePolicy = onSavePolicy,
                onSaveCredential = onSaveCredential,
                onTestConnection = onTestConnection,
                onLaunchBioViewerTest = { draftPolicy, draftCred ->
                    val html = onBuildBioDigitalTestHtml(draftPolicy, draftCred)
                    if (html == null) {
                        viewerTestFeedback = if (isArabic) {
                            "يرجى تفعيل الإذن التجاري وإدخال Developer Key (dk) ورابط BioDigital Viewer قبل اختبار العارض ثلاثي الأبعاد."
                        } else {
                            "Enable commercial permission and enter a valid Developer Key (dk) + https://human.biodigital.com/... URL before testing the 3D Viewer."
                        }
                    } else {
                        viewerTestFeedback = null
                        activeViewerTest = BioViewerTestRequest(draftPolicy, draftCred, html)
                    }
                }
            )
        }
    }

    activeViewerTest?.let { req ->
        BioDigitalOwnerViewerTestDialog(
            html = req.html,
            isArabic = isArabic,
            onResult = { ok, detail ->
                onReportBioDigitalViewerResult(req.policy, req.cred, ok, detail)
                activeViewerTest = null
            },
            onDismiss = { activeViewerTest = null }
        )
    }
}

@Composable
private fun OwnerSingleSourceEditorCard(
    isArabic: Boolean,
    policy: AnatomySourcePolicyRecord,
    credential: OwnerIntegrationCredentialRecord,
    liveReport: ConnectionTestReport?,
    isTesting: Boolean,
    bioDigitalModelsCount: Int,
    onSavePolicy: (AnatomySourcePolicyRecord) -> Unit,
    onSaveCredential: (OwnerIntegrationCredentialRecord) -> Unit,
    onTestConnection: (AnatomySourcePolicyRecord, OwnerIntegrationCredentialRecord?) -> Unit,
    onLaunchBioViewerTest: (AnatomySourcePolicyRecord, OwnerIntegrationCredentialRecord) -> Unit
) {
    var sourceName by remember(policy.sourceKey, policy.sourceName) { mutableStateOf(policy.sourceName) }
    var originalUrl by remember(policy.sourceKey, policy.originalUrl) { mutableStateOf(policy.originalUrl) }
    var embedUrl by remember(policy.sourceKey, policy.embedUrl) { mutableStateOf(policy.embedUrl) }
    var category by remember(policy.sourceKey, policy.resourceCategory) { mutableStateOf(policy.resourceCategory) }
    var licenseStatus by remember(policy.sourceKey, policy.licenseStatus) { mutableStateOf(policy.licenseStatus) }
    var commercialAllowed by remember(policy.sourceKey, policy.commercialUsePermitted) { mutableStateOf(policy.commercialUsePermitted) }
    var embedAllowed by remember(policy.sourceKey, policy.embeddingPermitted) { mutableStateOf(policy.embeddingPermitted) }
    var published by remember(policy.sourceKey, policy.published) { mutableStateOf(policy.published) }
    var accessTier by remember(policy.sourceKey, policy.accessTier) { mutableStateOf(policy.accessTier.ifBlank { "free" }) }

    var devKey by remember(credential.sourceKey, credential.developerKey) { mutableStateOf(credential.developerKey) }
    var backendProxyUrl by remember(credential.sourceKey, credential.backendProxyUrl) { mutableStateOf(credential.backendProxyUrl) }
    var modelId by remember(credential.sourceKey, credential.biodigitalModelId) { mutableStateOf(credential.biodigitalModelId) }

    val statusEnum = liveReport?.status
        ?: ConnectionHealthStatus.entries.firstOrNull { it.name == policy.connectionStatus }
        ?: ConnectionHealthStatus.NOT_CONFIGURED

    val updatedPolicyDraft = policy.copy(
        sourceName = sourceName.trim(),
        originalUrl = originalUrl.trim(),
        embedUrl = embedUrl.trim(),
        resourceCategory = category.trim(),
        licenseStatus = licenseStatus.trim(),
        commercialUsePermitted = commercialAllowed,
        embeddingPermitted = embedAllowed && commercialAllowed,
        accessTier = accessTier,
        published = published
    )
    val updatedCredDraft = credential.copy(
        developerKey = devKey.trim(),
        backendProxyUrl = backendProxyUrl.trim(),
        biodigitalModelId = modelId.trim()
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ClinicalOutline.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
            .testTag("owner_integration_card_${policy.sourceKey}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(policy.sourceName, style = MaterialTheme.typography.titleMedium, color = NavyPrimary, fontWeight = FontWeight.Bold)
                    Text(policy.provider, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
                Surface(
                    color = when (statusEnum) {
                        ConnectionHealthStatus.API_AUTH_SUCCESS,
                        ConnectionHealthStatus.AUTHORIZED_EMBED_READY,
                        ConnectionHealthStatus.VERIFIED_REACHABLE -> ClinicalSuccessContainer
                        ConnectionHealthStatus.LICENSE_RESTRICTED,
                        ConnectionHealthStatus.API_AUTH_PENDING_VIEWER,
                        ConnectionHealthStatus.NOT_CONFIGURED -> GoldSoftContainer
                        else -> ClinicalErrorContainer
                    },
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = if (isArabic) statusEnum.labelAr else statusEnum.labelEn,
                        style = MaterialTheme.typography.labelSmall,
                        color = NavyPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (policy.sourceKey == VerifiedExternalAnatomyCatalog.SOURCE_KEY_BIODIGITAL) {
                val apiOk = liveReport?.apiAuthSucceeded ?: credential.apiAuthVerified
                val viewerOk = liveReport?.viewerLoadSucceeded ?: credential.viewerLoadVerified
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        color = if (apiOk) ClinicalSuccessContainer else GoldSoftContainer,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "API Auth: ${if (apiOk) "Verified" else "Pending"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = NavyPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Surface(
                        color = if (viewerOk) ClinicalSuccessContainer else GoldSoftContainer,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "3D Viewer: ${if (viewerOk) "Loaded" else "Pending"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = NavyPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            val detail = liveReport?.detailMessage ?: policy.connectionDetail
            if (detail.isNotBlank()) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
            if (bioDigitalModelsCount > 0) {
                Text(
                    text = if (isArabic) "تمت مزامنة $bioDigitalModelsCount نموذجاً عبر الخادم الوسيط لـ BioDigital" else "Synced $bioDigitalModelsCount models via server-side BioDigital proxy",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF15803D)
                )
            }

            OutlinedTextField(sourceName, { sourceName = it }, label = { Text("Source Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(originalUrl, { originalUrl = it }, label = { Text("Original URL (https://)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(category, { category = it }, label = { Text("Resource Category") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(licenseStatus, { licenseStatus = it }, label = { Text("License Status") }, modifier = Modifier.fillMaxWidth())

            if (policy.sourceKey != VerifiedExternalAnatomyCatalog.SOURCE_KEY_TEACHME) {
                OutlinedTextField(
                    value = embedUrl,
                    onValueChange = { embedUrl = it },
                    label = {
                        Text(
                            if (policy.sourceKey == VerifiedExternalAnatomyCatalog.SOURCE_KEY_BIODIGITAL)
                                "Authorized Embed/Viewer URL (https://human.biodigital.com/...)"
                            else
                                "Authorized Embed URL (https://www.zygotebody.com/...)"
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = accessTier == "free", onClick = { accessTier = "free" }, label = { Text("FREE") })
                FilterChip(selected = accessTier == "pro", onClick = { accessTier = "pro" }, label = { Text("PRO") })
                Spacer(modifier = Modifier.weight(1f))
                Text(if (isArabic) "منشور" else "Published", style = MaterialTheme.typography.bodySmall)
                Switch(checked = published, onCheckedChange = { published = it })
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = commercialAllowed,
                    onCheckedChange = { checked ->
                        commercialAllowed = checked
                        if (!checked) embedAllowed = false
                    }
                )
                Text(
                    text = if (isArabic) "الاستخدام التجاري مصرح به (تم التحقق من الترخيص)" else "Commercial Use Permitted (License Verified)",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = embedAllowed,
                    enabled = commercialAllowed && policy.sourceKey != VerifiedExternalAnatomyCatalog.SOURCE_KEY_TEACHME,
                    onCheckedChange = { embedAllowed = it }
                )
                Text(
                    text = if (policy.sourceKey == VerifiedExternalAnatomyCatalog.SOURCE_KEY_TEACHME) {
                        if (isArabic) "التضمين غير متاح (روابط خارجية فقط لـ TeachMeAnatomy)" else "Embedding Disabled (Link-only policy for TeachMeAnatomy)"
                    } else {
                        if (isArabic) "السماح بالتضمين المدمج للطلاب" else "Permit In-App Embedding for Students"
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            }

            // BioDigital Configuration (NO Developer Secret stored on Android client or BuildConfig)
            if (policy.sourceKey == VerifiedExternalAnatomyCatalog.SOURCE_KEY_BIODIGITAL) {
                HorizontalDivider(color = ClinicalOutline.copy(alpha = 0.4f))
                Text(
                    text = if (isArabic) {
                        "إعداد BioDigital (السر يبقى على الخادم فقط — بدون أسرار في التطبيق)"
                    } else {
                        "BioDigital Viewer & Server Proxy Config (Developer Secret stays server-side)"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = NavyPrimary
                )
                OutlinedTextField(
                    value = devKey,
                    onValueChange = { devKey = it },
                    label = { Text("Viewer Developer Key (dk — Domain-Restricted)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = backendProxyUrl,
                    onValueChange = { backendProxyUrl = it },
                    label = { Text("Server-Side Content API Proxy URL (https://...)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = modelId,
                    onValueChange = { modelId = it },
                    label = { Text("Default Authorized Model ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        onSavePolicy(updatedPolicyDraft)
                        if (policy.sourceKey == VerifiedExternalAnatomyCatalog.SOURCE_KEY_BIODIGITAL) {
                            onSaveCredential(updatedCredDraft)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("owner_save_policy_${policy.sourceKey}")
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isArabic) "حفظ" else "Save", maxLines = 1)
                }

                OutlinedButton(
                    onClick = {
                        onTestConnection(
                            updatedPolicyDraft,
                            if (policy.sourceKey == VerifiedExternalAnatomyCatalog.SOURCE_KEY_BIODIGITAL) updatedCredDraft else null
                        )
                    },
                    enabled = !isTesting,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("owner_test_conn_${policy.sourceKey}")
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isArabic) "فحص API" else "Test API", maxLines = 1)
                    }
                }
            }

            if (policy.sourceKey == VerifiedExternalAnatomyCatalog.SOURCE_KEY_BIODIGITAL) {
                OutlinedButton(
                    onClick = { onLaunchBioViewerTest(updatedPolicyDraft, updatedCredDraft) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("owner_test_biodigital_viewer")
                ) {
                    Icon(Icons.Filled.ViewInAr, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isArabic) "اختبار تحميل العارض ثلاثي الأبعاد (WebView)" else "Test 3D Viewer Load (HumanAPI WebView)")
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun BioDigitalOwnerViewerTestDialog(
    html: String,
    isArabic: Boolean,
    onResult: (Boolean, String) -> Unit,
    onDismiss: () -> Unit
) {
    var statusText by remember { mutableStateOf(if (isArabic) "جاري تحميل العارض ثلاثي الأبعاد..." else "Loading BioDigital HumanAPI 3D Viewer...") }
    var loadDone by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = PacsBackground,
            contentColor = Color.White
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(statusText, style = MaterialTheme.typography.titleSmall, color = GoldBright, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) {
                        Text(if (isArabic) "إغلاق" else "Close", color = Color.White)
                    }
                }
                if (!loadDone) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = GoldBright)
                }
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            addJavascriptInterface(
                                object {
                                    @JavascriptInterface
                                    fun onReady() {
                                        post {
                                            loadDone = true
                                            statusText = "HumanAPI ready"
                                            onResult(true, "HumanAPI ready event received")
                                        }
                                    }

                                    @JavascriptInterface
                                    fun onError(msg: String) {
                                        post {
                                            loadDone = true
                                            statusText = "Error: $msg"
                                            onResult(false, msg.take(300))
                                        }
                                    }
                                },
                                "BioBridge"
                            )
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                    val url = request?.url?.toString().orEmpty()
                                    return !ExternalUrlValidator.isAllowedEmbedUrl(VerifiedExternalAnatomyCatalog.SOURCE_KEY_BIODIGITAL, url)
                                }
                            }
                            webChromeClient = WebChromeClient()
                            loadDataWithBaseURL("https://human.biodigital.com/", html, "text/html", "UTF-8", null)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}
