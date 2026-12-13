package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.i18n.AppStrings
import com.example.data.catalog.VerifiedExternalAnatomyCatalog
import com.example.data.model.*
import com.example.data.network.ExternalUrlValidator
import com.example.ui.theme.*

private data class EmbedViewerSession(
    val sourceKey: String,
    val title: String,
    val originalUrl: String,
    val embedUrl: String,
    val bioDigitalHtml: String?
)

@Composable
fun AnatomyResourcesScreen(
    strings: AppStrings,
    isArabic: Boolean,
    policies: List<AnatomySourcePolicyRecord>,
    bioDigitalModels: List<BioDigitalModelItem>,
    testReports: Map<String, ConnectionTestReport>,
    testingSourceKey: String?,
    onBuildBioDigitalHtml: (String) -> String?,
    onTestTeachMeUrl: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current

    var selectedSourceFilter by remember { mutableStateOf<String?>(null) } // null = All
    var selectedCategory by remember { mutableStateOf<ExternalAnatomyCategory?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var activeEmbedSession by remember { mutableStateOf<EmbedViewerSession?>(null) }

    val policyByKey = remember(policies) { policies.associateBy { it.sourceKey } }

    val mergedResources = remember(policies) {
        val allStatic = VerifiedExternalAnatomyCatalog.platformResources + VerifiedExternalAnatomyCatalog.teachMeAnatomyLibrary
        allStatic.map { item ->
            val policy = policyByKey[item.sourceKey]
            if (policy == null) item
            else item.copy(
                sourceName = policy.sourceName.ifBlank { item.sourceName },
                originalUrl = policy.originalUrl.ifBlank { item.originalUrl },
                licenseStatusEn = policy.licenseStatus.ifBlank { item.licenseStatusEn },
                licenseStatusAr = policy.licenseStatus.ifBlank { item.licenseStatusAr },
                embeddingPermitted = policy.embeddingPermitted && policy.commercialUsePermitted &&
                    ExternalUrlValidator.isAllowedEmbedUrl(item.sourceKey, policy.embedUrl),
                commercialUsePermitted = policy.commercialUsePermitted,
                embedUrl = policy.embedUrl.takeIf { it.isNotBlank() }
            )
        }
    }

    val filteredResources = remember(mergedResources, selectedSourceFilter, selectedCategory, searchQuery) {
        val q = searchQuery.trim().lowercase()
        mergedResources.filter { res ->
            val srcMatch = selectedSourceFilter == null || res.sourceKey == selectedSourceFilter
            val catMatch = selectedCategory == null || res.category == selectedCategory
            val qMatch = q.isBlank() ||
                res.sourceName.lowercase().contains(q) ||
                res.titleEn.lowercase().contains(q) ||
                res.titleAr.contains(q) ||
                res.category.titleEn.lowercase().contains(q) ||
                res.category.titleAr.contains(q)
            srcMatch && catMatch && qMatch
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("ext_anatomy_back_btn")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.close, tint = NavyPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(strings.extAnatomyHubTitle, style = MaterialTheme.typography.titleLarge, color = NavyPrimary)
                Text(
                    text = if (isArabic) {
                        "تضمين مصرح به فقط عند توفر الترخيص • روابط خارجية موثقة دون أي نسخ غير مرخص"
                    } else {
                        "Authorized embedding only when licensed • Direct external attribution with zero scraping"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Search
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            if (isArabic) "ابحث في المصادر والفئات (Zygote, BioDigital, الصدر, الدماغ...)"
                            else "Search resources & categories (Zygote, BioDigital, Thorax, MRI...)"
                        )
                    },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = NavyPrimary) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ext_anatomy_search")
                )
            }

            // Source Filter Chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val sourceChips = listOf(
                        null to (if (isArabic) "كل المصادر" else "All Sources"),
                        VerifiedExternalAnatomyCatalog.SOURCE_KEY_ZYGOTE to "Zygote Body",
                        VerifiedExternalAnatomyCatalog.SOURCE_KEY_BIODIGITAL to "BioDigital Human",
                        VerifiedExternalAnatomyCatalog.SOURCE_KEY_TEACHME to "TeachMeAnatomy"
                    )
                    sourceChips.forEach { (key, label) ->
                        FilterChip(
                            selected = selectedSourceFilter == key,
                            onClick = { selectedSourceFilter = key },
                            label = { Text(label) },
                            modifier = Modifier.testTag("ext_source_chip_${key ?: "all"}")
                        )
                    }
                }
            }

            // Category Filter Chips (All 10 TeachMeAnatomy categories + 3D Atlas)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text(if (isArabic) "كل الفئات" else "All Categories") }
                    )
                    ExternalAnatomyCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                            label = { Text(if (isArabic) cat.titleAr else cat.titleEn) }
                        )
                    }
                }
            }

            // Authorized BioDigital Content API Models (when synced via Commercial API)
            if (bioDigitalModels.isNotEmpty() &&
                (selectedSourceFilter == null || selectedSourceFilter == VerifiedExternalAnatomyCatalog.SOURCE_KEY_BIODIGITAL)
            ) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = NavyPrimary),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = if (isArabic) "نماذج BioDigital المصرح بها عبر Content API" else "Authorized BioDigital Content API Models",
                                style = MaterialTheme.typography.titleMedium,
                                color = GoldBright
                            )
                            bioDigitalModels.forEach { model ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = model.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    FilledTonalButton(
                                        onClick = {
                                            val html = onBuildBioDigitalHtml(model.viewerUrl)
                                            if (html != null) {
                                                activeEmbedSession = EmbedViewerSession(
                                                    sourceKey = VerifiedExternalAnatomyCatalog.SOURCE_KEY_BIODIGITAL,
                                                    title = model.title,
                                                    originalUrl = model.viewerUrl,
                                                    embedUrl = model.viewerUrl,
                                                    bioDigitalHtml = html
                                                )
                                            }
                                        },
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = GoldBright,
                                            contentColor = NavyPrimary
                                        )
                                    ) {
                                        Text("Viewer API")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Unified Resource Cards
            items(filteredResources, key = { it.id }) { resource ->
                val policy = policyByKey[resource.sourceKey]
                val statusEnum = policy?.connectionStatus?.let { raw ->
                    ConnectionHealthStatus.entries.firstOrNull { it.name == raw }
                }
                val liveReport = testReports[resource.originalUrl] ?: testReports[resource.sourceKey]

                ExternalResourceCard(
                    resource = resource,
                    strings = strings,
                    isArabic = isArabic,
                    status = liveReport?.status ?: statusEnum,
                    statusDetail = liveReport?.detailMessage ?: policy?.connectionDetail,
                    isTesting = testingSourceKey == resource.sourceKey,
                    onOpenEmbed = {
                        val targetEmbed = resource.embedUrl.orEmpty()
                        if (resource.embeddingPermitted && resource.commercialUsePermitted &&
                            ExternalUrlValidator.isAllowedEmbedUrl(resource.sourceKey, targetEmbed)
                        ) {
                            val html = if (resource.sourceKey == VerifiedExternalAnatomyCatalog.SOURCE_KEY_BIODIGITAL) {
                                onBuildBioDigitalHtml(targetEmbed)
                            } else null
                            activeEmbedSession = EmbedViewerSession(
                                sourceKey = resource.sourceKey,
                                title = if (isArabic) resource.titleAr else resource.titleEn,
                                originalUrl = resource.originalUrl,
                                embedUrl = targetEmbed,
                                bioDigitalHtml = html
                            )
                        }
                    },
                    onOpenExternal = {
                        if (ExternalUrlValidator.isSafeExternalHttpsUrl(resource.originalUrl)) {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(resource.originalUrl)))
                        }
                    },
                    onVerifyLink = if (resource.sourceKey == VerifiedExternalAnatomyCatalog.SOURCE_KEY_TEACHME) {
                        { onTestTeachMeUrl(resource.originalUrl) }
                    } else null
                )
            }
        }
    }

    activeEmbedSession?.let { session ->
        AuthorizedExternalEmbedDialog(
            session = session,
            strings = strings,
            isArabic = isArabic,
            onDismiss = { activeEmbedSession = null }
        )
    }
}

@Composable
private fun ExternalResourceCard(
    resource: ExternalAnatomyResource,
    strings: AppStrings,
    isArabic: Boolean,
    status: ConnectionHealthStatus?,
    statusDetail: String?,
    isTesting: Boolean,
    onOpenEmbed: () -> Unit,
    onOpenExternal: () -> Unit,
    onVerifyLink: (() -> Unit)?
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ClinicalOutline.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
            .testTag("ext_resource_card_${resource.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(color = NavyContainer, shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = resource.sourceName,
                        style = MaterialTheme.typography.labelMedium,
                        color = NavyPrimary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Surface(color = GoldSoftContainer, shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = if (isArabic) resource.category.titleAr else resource.category.titleEn,
                        style = MaterialTheme.typography.labelSmall,
                        color = OnGoldContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = if (isArabic) resource.titleAr else resource.titleEn,
                style = MaterialTheme.typography.titleMedium,
                color = NavyPrimary,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = if (isArabic) resource.descriptionAr else resource.descriptionEn,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            HorizontalDivider(color = ClinicalOutline.copy(alpha = 0.35f))

            // Mandatory metadata fields on EVERY resource
            MetadataFieldRow(
                label = strings.extSourceNameLabel,
                value = resource.sourceName
            )
            MetadataFieldRow(
                label = strings.extCategoryLabel,
                value = if (isArabic) resource.category.titleAr else resource.category.titleEn
            )
            MetadataFieldRow(
                label = "URL",
                value = resource.originalUrl
            )
            MetadataFieldRow(
                label = strings.extLicenseStatusLabel,
                value = if (isArabic) resource.licenseStatusAr else resource.licenseStatusEn
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PermissionBadge(
                    label = "${strings.extEmbeddingLabel}: ${if (resource.embeddingPermitted) strings.permittedLabel else strings.notPermittedLabel}",
                    permitted = resource.embeddingPermitted,
                    modifier = Modifier.weight(1f)
                )
                PermissionBadge(
                    label = "${strings.extCommercialLabel}: ${if (resource.commercialUsePermitted) strings.permittedLabel else strings.notPermittedLabel}",
                    permitted = resource.commercialUsePermitted,
                    modifier = Modifier.weight(1f)
                )
            }

            if (status != null) {
                Surface(
                    color = when (status) {
                        ConnectionHealthStatus.API_AUTH_SUCCESS,
                        ConnectionHealthStatus.AUTHORIZED_EMBED_READY,
                        ConnectionHealthStatus.VERIFIED_REACHABLE -> ClinicalSuccessContainer
                        ConnectionHealthStatus.LICENSE_RESTRICTED,
                        ConnectionHealthStatus.API_AUTH_PENDING_VIEWER,
                        ConnectionHealthStatus.NOT_CONFIGURED -> GoldSoftContainer
                        else -> ClinicalErrorContainer
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (isArabic) status.labelAr else status.labelEn,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = NavyPrimary
                        )
                        if (!statusDetail.isNullOrBlank()) {
                            Text(
                                text = statusDetail,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary
                            )
                        }
                    }
                }
            }

            val embedAllowed = resource.embeddingPermitted && resource.commercialUsePermitted &&
                !resource.embedUrl.isNullOrBlank() &&
                ExternalUrlValidator.isAllowedEmbedUrl(resource.sourceKey, resource.embedUrl)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (embedAllowed) {
                    Button(
                        onClick = onOpenEmbed,
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ext_open_embed_${resource.id}")
                    ) {
                        Icon(Icons.Filled.ViewInAr, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.openEmbeddedViewer, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    Button(
                        onClick = onOpenExternal,
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ext_open_original_${resource.id}")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.openOriginalSource, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                if (onVerifyLink != null) {
                    OutlinedButton(
                        onClick = onVerifyLink,
                        enabled = !isTesting,
                        modifier = Modifier.testTag("ext_verify_link_${resource.id}")
                    ) {
                        Text(if (isTesting) "..." else if (isArabic) "فحص" else "Verify")
                    }
                } else if (embedAllowed) {
                    OutlinedButton(onClick = onOpenExternal) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = strings.openOriginalSource, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun MetadataFieldRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        Text(value, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
    }
}

@Composable
private fun PermissionBadge(label: String, permitted: Boolean, modifier: Modifier = Modifier) {
    Surface(
        color = if (permitted) ClinicalSuccessContainer else ClinicalErrorContainer.copy(alpha = 0.7f),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (permitted) Icons.Filled.CheckCircle else Icons.Filled.Lock,
                contentDescription = null,
                tint = if (permitted) Color(0xFF15803D) else ClinicalError,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (permitted) Color(0xFF14532D) else ClinicalError,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun AuthorizedExternalEmbedDialog(
    session: EmbedViewerSession,
    strings: AppStrings,
    isArabic: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var isLoading by remember { mutableStateOf(true) }
    var bridgeStatus by remember { mutableStateOf<String?>(null) }
    var xrayEnabled by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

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
                        .background(PacsSurface)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(session.title, style = MaterialTheme.typography.titleSmall, color = GoldBright, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = bridgeStatus ?: session.embedUrl,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row {
                        if (session.bioDigitalHtml != null) {
                            TextButton(onClick = {
                                webViewRef?.evaluateJavascript("window.rtBioResetCamera && window.rtBioResetCamera();", null)
                            }) {
                                Text(if (isArabic) "إعادة" else "Reset", color = GoldBright)
                            }
                            TextButton(onClick = {
                                xrayEnabled = !xrayEnabled
                                webViewRef?.evaluateJavascript("window.rtBioToggleXray && window.rtBioToggleXray($xrayEnabled);", null)
                            }) {
                                Text("X-Ray", color = if (xrayEnabled) GoldBright else Color.White)
                            }
                        }
                        IconButton(onClick = {
                            if (ExternalUrlValidator.isSafeExternalHttpsUrl(session.originalUrl)) {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(session.originalUrl)))
                            }
                        }) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = strings.openOriginalSource, tint = GoldBright)
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = strings.close, tint = Color.White)
                        }
                    }
                }

                if (isLoading) {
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
                                            isLoading = false
                                            bridgeStatus = "BioDigital HumanAPI Ready"
                                        }
                                    }

                                    @JavascriptInterface
                                    fun onError(msg: String) {
                                        post {
                                            isLoading = false
                                            bridgeStatus = "BioDigital Viewer Error: $msg"
                                        }
                                    }
                                },
                                "BioBridge"
                            )
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                    val url = request?.url?.toString().orEmpty()
                                    // Keep navigation strictly confined to authorized HTTPS embed domains
                                    return !ExternalUrlValidator.isAllowedEmbedUrl(session.sourceKey, url)
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    isLoading = false
                                }
                            }
                            webChromeClient = WebChromeClient()
                            if (session.bioDigitalHtml != null) {
                                loadDataWithBaseURL("https://human.biodigital.com/", session.bioDigitalHtml, "text/html", "UTF-8", null)
                            } else if (ExternalUrlValidator.isAllowedEmbedUrl(session.sourceKey, session.embedUrl)) {
                                loadUrl(session.embedUrl)
                            }
                            webViewRef = this
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}
