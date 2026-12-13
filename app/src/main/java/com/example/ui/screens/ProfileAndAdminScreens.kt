package com.example.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.automirrored.filled.Logout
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
import androidx.credentials.CredentialManager
import com.example.core.i18n.AppStrings
import com.example.data.firebase.signOutFromGoogle
import com.example.data.model.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.UiState

@Composable
fun ProfileScreen(
    strings: AppStrings,
    isArabic: Boolean,
    profileState: UiState<UserProfile?>,
    subscription: SubscriptionRecord?,
    caseAttempts: List<CaseAttemptRecord>,
    flashcardProgress: List<FlashcardProgressRecord>,
    customResources: List<CustomResourceRecord>,
    isOwner: Boolean,
    onOpenSources: () -> Unit,
    onOpenAdmin: () -> Unit,
    onSubmitErrorReport: (targetId: String, targetType: String, description: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val profile = (profileState as? UiState.Success)?.data
    var showReportDialog by remember { mutableStateOf(false) }
    var reportTarget by remember { mutableStateOf("platform_general") }
    var reportDesc by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NavyPrimary),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profile?.displayName?.ifBlank { "Radiology Student" } ?: strings.loading,
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = profile?.email ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.8f)
                            )
                        }
                        Surface(
                            color = GoldBright,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = (subscription?.tier ?: "free").uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = NavyPrimary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.2f))

                    val solved = (profile?.casesSolvedCount ?: 0L).toInt()
                    val correct = (profile?.casesCorrectCount ?: 0L).toInt()
                    val accuracy = if (solved > 0) "${(correct * 100 / solved)}%" else "—"
                    val masteredCards = flashcardProgress.count { it.confidence == "know" }

                    Text(
                        text = "${strings.completedLessons}: ${profile?.completedLessonsCount ?: 0} • ${strings.casesSolved}: $solved ($accuracy) • ${strings.flashcardsReviewed}: ${profile?.flashcardsReviewedCount ?: 0} ($masteredCards mastered)",
                        style = MaterialTheme.typography.bodySmall,
                        color = GoldBright
                    )
                }
            }
        }

        // Achievements
        val achievements = profile?.achievements.orEmpty()
        if (achievements.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ClinicalOutline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(strings.achievements, style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            achievements.forEach { badge ->
                                AssistChip(
                                    onClick = {},
                                    label = { Text(badge) },
                                    leadingIcon = { Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(16.dp)) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bookmarks & Attempt Summary
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ClinicalOutline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(strings.bookmarks, style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
                    val bm = profile?.bookmarkedIds.orEmpty()
                    if (bm.isEmpty()) {
                        Text(
                            text = if (isArabic) "لا توجد عناصر محفوظة بعد." else "No bookmarked studies or cards yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    } else {
                        bm.take(8).forEach { id ->
                            Text("• $id", style = MaterialTheme.typography.labelSmall, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text(
                        text = if (isArabic) "إجمالي محاولات الحالات المسجلة: ${caseAttempts.size}" else "Recorded Case Attempts: ${caseAttempts.size}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        // Custom Published Resources from Owner
        if (customResources.isNotEmpty()) {
            item {
                Text(
                    text = if (isArabic) "موارد تعليمية منشورة من المشرف" else "Curated Platform Resources",
                    style = MaterialTheme.typography.titleMedium,
                    color = NavyPrimary
                )
            }
            items(customResources, key = { it.id }) { res ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ClinicalOutline.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(if (isArabic) res.titleAr else res.titleEn, style = MaterialTheme.typography.titleSmall, color = NavyPrimary, modifier = Modifier.weight(1f))
                            Surface(color = GoldSoftContainer, shape = RoundedCornerShape(6.dp)) {
                                Text(res.accessTier.uppercase(), style = MaterialTheme.typography.labelSmall, color = OnGoldContainer, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                        }
                        Text(if (isArabic) res.bodyAr else res.bodyEn, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                        Text("${res.modality} • ${res.bodyRegion} • ${res.license}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                }
            }
        }

        // Quick Actions (Sources, Admin if owner, Report Issue, Sign Out)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onOpenSources,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_sources_btn")
                ) {
                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.sourceRegistryTitle)
                }

                if (isOwner) {
                    Button(
                        onClick = onOpenAdmin,
                        colors = ButtonDefaults.buttonColors(containerColor = GoldAccent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_admin_btn")
                    ) {
                        Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.ownerAdminTitle)
                    }
                }

                OutlinedButton(
                    onClick = { showReportDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_report_issue_btn")
                ) {
                    Icon(Icons.Filled.Flag, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.reportIssue)
                }

                OutlinedButton(
                    onClick = {
                        signOutFromGoogle(
                            credentialManager = credentialManager,
                            scope = scope
                        )
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ClinicalError),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_sign_out_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.signOut)
                }
            }
        }
    }

    if (showReportDialog) {
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text(strings.reportIssue) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = reportTarget,
                        onValueChange = { reportTarget = it },
                        label = { Text(if (isArabic) "معرّف العنصر أو المصدر" else "Target ID / Dataset") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = reportDesc,
                        onValueChange = { reportDesc = it },
                        label = { Text(if (isArabic) "وصف الخلل (5 أحرف فأكثر)" else "Issue Description (min 5 chars)") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = reportDesc.trim().length >= 5,
                    onClick = {
                        onSubmitErrorReport(reportTarget.trim().ifBlank { "general" }, "general", reportDesc.trim())
                        reportDesc = ""
                        showReportDialog = false
                    }
                ) {
                    Text(strings.submitReport)
                }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) { Text(strings.close) }
            }
        )
    }
}

@Composable
fun SourceRegistryScreen(
    strings: AppStrings,
    isArabic: Boolean,
    sources: List<DataSourceRegistryEntry>,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    BackHandler(onBack = onBack)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("sources_back_btn")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.close, tint = NavyPrimary)
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(strings.sourceRegistryTitle, style = MaterialTheme.typography.titleLarge, color = NavyPrimary)
            }
        }

        items(sources, key = { it.id }) { src ->
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ClinicalOutline.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(src.sourceTitle, style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
                    Text("${src.provider} • ${src.datasetIdentifier}", style = MaterialTheme.typography.labelMedium, color = GoldAccent)
                    Text("${strings.originalLicense}: ${src.license}", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                    Text(
                        text = if (isArabic) "طريقة الوصول: ${src.accessMethod} • الاستخدام التجاري: ${if (src.commercialUseAllowed) "مسموح وفق الترخيص" else "غير تجاري"}" else "Access: ${src.accessMethod} • Commercial use: ${if (src.commercialUseAllowed) "Permitted per license" else "Non-commercial"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Text("${strings.sourceAttribution}: ${src.attributionText}", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                    Text(
                        text = "${if (isArabic) "آخر تحقق" else "Last verified"}: ${src.lastVerifiedDate}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    OutlinedButton(onClick = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(src.originalUrl)))
                    }) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(src.originalUrl, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
fun OwnerAdminScreen(
    strings: AppStrings,
    isArabic: Boolean,
    isOwner: Boolean,
    students: List<UserProfile>,
    sources: List<DataSourceRegistryEntry>,
    resources: List<CustomResourceRecord>,
    errorReports: List<ErrorReportRecord>,
    subscriptions: List<SubscriptionRecord>,
    anatomyPolicies: List<AnatomySourcePolicyRecord> = emptyList(),
    ownerIntegrations: List<OwnerIntegrationCredentialRecord> = emptyList(),
    connectionTestReports: Map<String, ConnectionTestReport> = emptyMap(),
    testingSourceKey: String? = null,
    bioDigitalModelsCount: Int = 0,
    onSaveSource: (DataSourceRegistryEntry) -> Unit,
    onDeleteSource: (String) -> Unit,
    onSaveResource: (CustomResourceRecord) -> Unit,
    onTogglePublishResource: (String, Boolean) -> Unit,
    onUpdateSubscription: (targetUid: String, tier: String, status: String) -> Unit,
    onResolveReport: (String) -> Unit,
    onSaveAnatomyPolicy: (AnatomySourcePolicyRecord) -> Unit = {},
    onSaveOwnerIntegration: (OwnerIntegrationCredentialRecord) -> Unit = {},
    onTestExternalSource: (AnatomySourcePolicyRecord, OwnerIntegrationCredentialRecord?) -> Unit = { _, _ -> },
    onBuildBioDigitalTestHtml: (AnatomySourcePolicyRecord, OwnerIntegrationCredentialRecord?) -> String? = { _, _ -> null },
    onReportBioDigitalViewerResult: (AnatomySourcePolicyRecord, OwnerIntegrationCredentialRecord?, Boolean, String) -> Unit = { _, _, _, _ -> },
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var adminTab by remember { mutableIntStateOf(0) } // 0=Stats, 1=External APIs, 2=Sources, 3=Resources, 4=Students, 5=Reports

    // Source Form State
    var srcTitle by remember { mutableStateOf("") }
    var srcProvider by remember { mutableStateOf("") }
    var srcUrl by remember { mutableStateOf("https://") }
    var srcIdentifier by remember { mutableStateOf("") }
    var srcLicense by remember { mutableStateOf("CC BY 4.0") }
    var srcAttribution by remember { mutableStateOf("") }
    var srcAccessMethod by remember { mutableStateOf("HTTPS API / External Link") }
    var srcCommercial by remember { mutableStateOf(true) }

    // Custom Resource Form State
    var resType by remember { mutableStateOf("lesson") }
    var resTitleEn by remember { mutableStateOf("") }
    var resTitleAr by remember { mutableStateOf("") }
    var resBodyEn by remember { mutableStateOf("") }
    var resBodyAr by remember { mutableStateOf("") }
    var resModality by remember { mutableStateOf("CT") }
    var resRegion by remember { mutableStateOf("Thorax") }
    var resSourceUrl by remember { mutableStateOf("https://www.cancerimagingarchive.net/") }
    var resLicense by remember { mutableStateOf("CC BY 4.0") }
    var resAttribution by remember { mutableStateOf("RT.Mustafaa Verified Source") }
    var resTier by remember { mutableStateOf("free") }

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
            IconButton(onClick = onBack, modifier = Modifier.testTag("admin_back_btn")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.close, tint = NavyPrimary)
            }
            Text(strings.ownerAdminTitle, style = MaterialTheme.typography.titleLarge, color = NavyPrimary)
        }

        if (!isOwner) {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Surface(color = ClinicalErrorContainer, shape = RoundedCornerShape(16.dp)) {
                    Text(
                        text = strings.ownerOnlyNotice,
                        style = MaterialTheme.typography.bodyLarge,
                        color = ClinicalError,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
            return@Column
        }

        ScrollableTabRow(
            selectedTabIndex = adminTab,
            containerColor = Color.White,
            contentColor = NavyPrimary,
            edgePadding = 12.dp
        ) {
            val tabs = if (isArabic) listOf("الإحصائيات", "التكاملات الخارجية", "المصادر", "الموارد", "الطلاب", "البلاغات")
            else listOf("Stats", "External APIs", "Sources", "Resources", "Students", "Reports")
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = adminTab == idx,
                    onClick = { adminTab = idx },
                    text = { Text(label) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (adminTab) {
                0 -> {
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = NavyPrimary), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(if (isArabic) "ملخص المنصة الفعلي" else "Live Platform Telemetry", style = MaterialTheme.typography.titleMedium, color = GoldBright)
                                Text("Students Registered: ${students.size}", color = Color.White)
                                Text("Data Sources in Registry: ${sources.size}", color = Color.White)
                                Text("External Anatomy Policies: ${anatomyPolicies.size}", color = Color.White)
                                Text("Custom Resources: ${resources.size} (${resources.count { it.published }} published)", color = Color.White)
                                Text("Open Error Reports: ${errorReports.count { it.status == "open" }}", color = Color.White)
                                Text("Pro Subscriptions: ${subscriptions.count { it.tier == "pro" && it.status == "active" }}", color = Color.White)
                            }
                        }
                    }
                }

                1 -> {
                    item {
                        OwnerExternalIntegrationsSection(
                            isArabic = isArabic,
                            policies = anatomyPolicies,
                            credentials = ownerIntegrations,
                            testReports = connectionTestReports,
                            testingSourceKey = testingSourceKey,
                            bioDigitalModelsCount = bioDigitalModelsCount,
                            onSavePolicy = onSaveAnatomyPolicy,
                            onSaveCredential = onSaveOwnerIntegration,
                            onTestConnection = onTestExternalSource,
                            onBuildBioDigitalTestHtml = onBuildBioDigitalTestHtml,
                            onReportBioDigitalViewerResult = onReportBioDigitalViewerResult
                        )
                    }
                }

                2 -> {
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = Color.White), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(if (isArabic) "إضافة مصدر بيانات موثق" else "Add Verified Data Source", style = MaterialTheme.typography.titleSmall, color = NavyPrimary)
                                OutlinedTextField(srcTitle, { srcTitle = it }, label = { Text("Source Title") }, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(srcProvider, { srcProvider = it }, label = { Text("Provider") }, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(srcUrl, { srcUrl = it }, label = { Text("Original URL (https://...)") }, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(srcIdentifier, { srcIdentifier = it }, label = { Text("Dataset Identifier") }, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(srcLicense, { srcLicense = it }, label = { Text("License") }, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(srcAttribution, { srcAttribution = it }, label = { Text("Attribution Text") }, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(srcAccessMethod, { srcAccessMethod = it }, label = { Text("Access Method") }, modifier = Modifier.fillMaxWidth())
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = srcCommercial, onCheckedChange = { srcCommercial = it })
                                    Text("Commercial Use Allowed")
                                }
                                Button(
                                    enabled = srcTitle.isNotBlank() && srcProvider.isNotBlank() && srcUrl.length >= 8 && srcIdentifier.isNotBlank() && srcAttribution.isNotBlank(),
                                    onClick = {
                                        onSaveSource(
                                            DataSourceRegistryEntry(
                                                sourceTitle = srcTitle.trim(),
                                                provider = srcProvider.trim(),
                                                originalUrl = srcUrl.trim(),
                                                datasetIdentifier = srcIdentifier.trim(),
                                                license = srcLicense.trim(),
                                                attributionText = srcAttribution.trim(),
                                                commercialUseAllowed = srcCommercial,
                                                accessMethod = srcAccessMethod.trim(),
                                                lastVerifiedDate = "2026-12-13",
                                                published = true
                                            )
                                        )
                                        srcTitle = ""; srcProvider = ""; srcIdentifier = ""; srcAttribution = ""
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Save Data Source")
                                }
                            }
                        }
                    }

                    items(sources, key = { it.id }) { src ->
                        Card(colors = CardDefaults.cardColors(containerColor = Color.White), modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(src.sourceTitle, style = MaterialTheme.typography.titleSmall, color = NavyPrimary)
                                    Text("${src.license} • ${src.provider}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                }
                                IconButton(onClick = { onDeleteSource(src.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = ClinicalError)
                                }
                            }
                        }
                    }
                }

                3 -> {
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = Color.White), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(if (isArabic) "نشر مورد تعليمي جديد" else "Publish Custom Resource", style = MaterialTheme.typography.titleSmall, color = NavyPrimary)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("lesson", "case", "flashcard", "anatomy").forEach { t ->
                                        FilterChip(selected = resType == t, onClick = { resType = t }, label = { Text(t) })
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("free", "pro").forEach { tier ->
                                        FilterChip(selected = resTier == tier, onClick = { resTier = tier }, label = { Text(tier.uppercase()) })
                                    }
                                }
                                OutlinedTextField(resTitleEn, { resTitleEn = it }, label = { Text("Title (EN)") }, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(resTitleAr, { resTitleAr = it }, label = { Text("Title (AR)") }, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(resBodyEn, { resBodyEn = it }, label = { Text("Body (EN)") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(resBodyAr, { resBodyAr = it }, label = { Text("Body (AR)") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(resModality, { resModality = it }, label = { Text("Modality") }, modifier = Modifier.weight(1f))
                                    OutlinedTextField(resRegion, { resRegion = it }, label = { Text("Region") }, modifier = Modifier.weight(1f))
                                }
                                OutlinedTextField(resSourceUrl, { resSourceUrl = it }, label = { Text("Source URL") }, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(resLicense, { resLicense = it }, label = { Text("License") }, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(resAttribution, { resAttribution = it }, label = { Text("Attribution") }, modifier = Modifier.fillMaxWidth())
                                Button(
                                    enabled = resTitleEn.isNotBlank() && resTitleAr.isNotBlank() && resBodyEn.isNotBlank() && resBodyAr.isNotBlank(),
                                    onClick = {
                                        onSaveResource(
                                            CustomResourceRecord(
                                                resourceType = resType,
                                                titleEn = resTitleEn.trim(),
                                                titleAr = resTitleAr.trim(),
                                                bodyEn = resBodyEn.trim(),
                                                bodyAr = resBodyAr.trim(),
                                                modality = resModality.trim(),
                                                bodyRegion = resRegion.trim(),
                                                sourceUrl = resSourceUrl.trim(),
                                                license = resLicense.trim(),
                                                attribution = resAttribution.trim(),
                                                accessTier = resTier,
                                                published = true
                                            )
                                        )
                                        resTitleEn = ""; resTitleAr = ""; resBodyEn = ""; resBodyAr = ""
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Publish Resource")
                                }
                            }
                        }
                    }

                    items(resources, key = { it.id }) { res ->
                        Card(colors = CardDefaults.cardColors(containerColor = Color.White), modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(if (isArabic) res.titleAr else res.titleEn, style = MaterialTheme.typography.titleSmall, color = NavyPrimary)
                                    Text("${res.resourceType} • ${res.accessTier.uppercase()} • ${res.modality}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                }
                                Switch(
                                    checked = res.published,
                                    onCheckedChange = { onTogglePublishResource(res.id, it) }
                                )
                            }
                        }
                    }
                }

                4 -> {
                    items(students, key = { it.userId }) { st ->
                        val sub = subscriptions.firstOrNull { it.userId == st.userId }
                        val currentTier = sub?.tier ?: "free"
                        val currentStatus = sub?.status ?: "active"
                        Card(colors = CardDefaults.cardColors(containerColor = Color.White), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("${st.displayName} (${st.role})", style = MaterialTheme.typography.titleSmall, color = NavyPrimary)
                                Text(st.email, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                Text("Cases solved: ${st.casesSolvedCount} • Tier: $currentTier ($currentStatus)", style = MaterialTheme.typography.labelSmall, color = GoldAccent)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = {
                                        onUpdateSubscription(st.userId, if (currentTier == "pro") "free" else "pro", currentStatus)
                                    }) {
                                        Text(if (currentTier == "pro") "Set Free" else "Grant Pro")
                                    }
                                    OutlinedButton(onClick = {
                                        onUpdateSubscription(st.userId, currentTier, if (currentStatus == "active") "suspended" else "active")
                                    }) {
                                        Text(if (currentStatus == "active") "Suspend" else "Activate")
                                    }
                                }
                            }
                        }
                    }
                }

                5 -> {
                    items(errorReports, key = { it.id }) { rep ->
                        Card(colors = CardDefaults.cardColors(containerColor = Color.White), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("${rep.targetType} • ${rep.targetId}", style = MaterialTheme.typography.titleSmall, color = NavyPrimary)
                                    Surface(
                                        color = if (rep.status == "resolved") ClinicalSuccessContainer else GoldSoftContainer,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(rep.status.uppercase(), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                    }
                                }
                                Text(rep.description, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                if (rep.status != "resolved") {
                                    Button(
                                        onClick = { onResolveReport(rep.id) },
                                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
                                    ) {
                                        Text(if (isArabic) "تحديد كمحلول" else "Mark Resolved")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
