package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import com.example.core.i18n.AppStrings
import com.example.data.model.AnonymizationStatus
import com.example.data.model.ImagingStudyRecord
import com.example.data.model.ModalityType
import com.example.ui.theme.*

@Composable
fun ImagingLibraryScreen(
    strings: AppStrings,
    isArabic: Boolean,
    studies: List<ImagingStudyRecord>,
    collections: List<String>,
    bookmarkedIds: List<String>,
    isFetchingTcia: Boolean,
    tciaError: String?,
    initialCollectionFilter: String? = null,
    initialBodyPartFilter: String? = null,
    onFetchCollection: (collection: String, modality: String?) -> Unit,
    onOpenDicomViewer: (ImagingStudyRecord) -> Unit,
    onOpenOhifViewer: (String) -> Unit,
    onToggleBookmark: (String) -> Unit,
    onReportIssue: (targetId: String, targetType: String, description: String) -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf(initialBodyPartFilter ?: "") }
    var selectedModality by remember { mutableStateOf<String?>(null) }
    var selectedCollection by remember(initialCollectionFilter) {
        mutableStateOf(initialCollectionFilter)
    }
    var selectedRegionFilter by remember { mutableStateOf<String?>(null) }
    var collectionMenuExpanded by remember { mutableStateOf(false) }
    var reportTargetStudy by remember { mutableStateOf<ImagingStudyRecord?>(null) }
    var reportText by remember { mutableStateOf("") }

    // Fetch live TCIA series if routed from 3D Anatomy Lab for a collection not yet loaded
    LaunchedEffect(initialCollectionFilter) {
        if (!initialCollectionFilter.isNullOrBlank() &&
            studies.none { it.datasetName.equals(initialCollectionFilter, ignoreCase = true) }
        ) {
            onFetchCollection(initialCollectionFilter, null)
        }
    }

    val availableRegions = remember(studies) {
        studies.map { it.bodyRegion.trim().uppercase() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }

    val filteredStudies = remember(studies, searchQuery, selectedModality, selectedCollection, selectedRegionFilter) {
        val q = searchQuery.trim().lowercase()
        studies.filter { study ->
            val matchMod = selectedModality == null || study.modality.equals(selectedModality, ignoreCase = true)
            val matchCol = selectedCollection == null || study.datasetName.equals(selectedCollection, ignoreCase = true)
            val matchReg = selectedRegionFilter == null || study.bodyRegion.equals(selectedRegionFilter, ignoreCase = true)
            val matchQuery = q.isEmpty() ||
                study.datasetName.lowercase().contains(q) ||
                study.seriesDescription.lowercase().contains(q) ||
                study.bodyRegion.lowercase().contains(q) ||
                study.modality.lowercase().contains(q) ||
                study.studyInstanceUid.lowercase().contains(q) ||
                study.seriesInstanceUid.lowercase().contains(q) ||
                (study.diagnosisOrCohortNote?.lowercase()?.contains(q) == true)
            matchMod && matchCol && matchReg && matchQuery
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(strings.imagingLibraryTitle, style = MaterialTheme.typography.titleLarge, color = NavyPrimary)
                Text(
                    text = if (isArabic) {
                        "اتصال حي بواجهة TCIA NBIA v1 مع عارض DICOM مدمج، فحص إخفاء الهوية، ورابط OHIF عبر NCI IDC."
                    } else {
                        "Live TCIA NBIA REST API v1 integration with native DICOM Part 10 viewer, de-identification audit & NCI IDC OHIF Viewer."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        // Search input
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(strings.searchPlaceholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = NavyPrimary) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = strings.close)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White,
                    focusedBorderColor = NavyPrimary,
                    unfocusedBorderColor = ClinicalOutline
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("imaging_search_input")
            )
        }

        // Modality Filters (CR, DX, CT, MR, MG, US)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedModality == null,
                    onClick = { selectedModality = null },
                    label = { Text(strings.modalityAll) },
                    modifier = Modifier.testTag("modality_chip_all")
                )
                ModalityType.entries.forEach { mod ->
                    FilterChip(
                        selected = selectedModality == mod.code,
                        onClick = { selectedModality = if (selectedModality == mod.code) null else mod.code },
                        label = { Text(if (isArabic) mod.labelAr else mod.labelEn) },
                        modifier = Modifier.testTag("modality_chip_${mod.code.lowercase()}")
                    )
                }
            }
        }

        // Dataset / Collection Picker + Live Fetch Button
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ClinicalOutline.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            OutlinedButton(
                                onClick = { collectionMenuExpanded = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("imaging_collection_dropdown")
                            ) {
                                Icon(Icons.Filled.FolderShared, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = selectedCollection ?: (if (isArabic) "كل المجموعات (${collections.size})" else "All Datasets (${collections.size})"),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                            }
                            DropdownMenu(
                                expanded = collectionMenuExpanded,
                                onDismissRequest = { collectionMenuExpanded = false },
                                modifier = Modifier.heightIn(max = 320.dp)
                            ) {
                                DropdownMenuItem(
                                    text = { Text(if (isArabic) "الكل (المجموعات المميزة)" else "All Featured Collections") },
                                    onClick = {
                                        selectedCollection = null
                                        collectionMenuExpanded = false
                                    }
                                )
                                collections.take(60).forEach { col ->
                                    DropdownMenuItem(
                                        text = { Text(col) },
                                        onClick = {
                                            selectedCollection = col
                                            collectionMenuExpanded = false
                                            onFetchCollection(col, selectedModality)
                                        }
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = {
                                val targetCol = selectedCollection ?: "LIDC-IDRI"
                                selectedCollection = targetCol
                                onFetchCollection(targetCol, selectedModality)
                            },
                            enabled = !isFetchingTcia,
                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                            modifier = Modifier.testTag("imaging_fetch_live_btn")
                        ) {
                            if (isFetchingTcia) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = GoldBright
                                )
                            } else {
                                Icon(Icons.Filled.CloudSync, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.fetchLiveTcia, maxLines = 1)
                        }
                    }

                    // Body-region filter chips
                    if (availableRegions.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = selectedRegionFilter == null,
                                onClick = { selectedRegionFilter = null },
                                label = { Text(if (isArabic) "كل المناطق" else "All Regions") }
                            )
                            availableRegions.forEach { reg ->
                                FilterChip(
                                    selected = selectedRegionFilter == reg,
                                    onClick = { selectedRegionFilter = if (selectedRegionFilter == reg) null else reg },
                                    label = { Text(reg) }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (tciaError != null) {
            item {
                Surface(
                    color = ClinicalErrorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = ClinicalError)
                        Text(tciaError, style = MaterialTheme.typography.bodySmall, color = ClinicalError)
                    }
                }
            }
        }

        if (filteredStudies.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.ImageSearch, contentDescription = null, tint = NavyPrimary, modifier = Modifier.size(36.dp))
                        Text(
                            text = if (isArabic) "لا توجد دراسات مطابقة للمرشحات الحالية. اختر مجموعة أو اضغط تحديث من خادم TCIA." else "No studies match current filters. Select a collection or tap Refresh Live TCIA.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        items(filteredStudies, key = { it.seriesInstanceUid }) { study ->
            val isBookmarked = study.seriesInstanceUid in bookmarkedIds
            StudyRecordCard(
                study = study,
                strings = strings,
                isArabic = isArabic,
                isBookmarked = isBookmarked,
                onOpenDicom = { onOpenDicomViewer(study) },
                onOpenOhif = { onOpenOhifViewer(study.studyInstanceUid) },
                onToggleBookmark = { onToggleBookmark(study.seriesInstanceUid) },
                onOpenSource = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(study.sourceUrl)))
                },
                onReport = { reportTargetStudy = study }
            )
        }
    }

    if (reportTargetStudy != null) {
        val target = reportTargetStudy!!
        AlertDialog(
            onDismissRequest = { reportTargetStudy = null },
            title = { Text(strings.reportIssue) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${target.datasetName} • ${target.seriesInstanceUid}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    OutlinedTextField(
                        value = reportText,
                        onValueChange = { reportText = it },
                        label = { Text(if (isArabic) "وصف المشكلة (5 أحرف على الأقل)" else "Issue description (min 5 chars)") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = reportText.trim().length >= 5,
                    onClick = {
                        onReportIssue(target.seriesInstanceUid, "imaging_study", reportText.trim())
                        reportText = ""
                        reportTargetStudy = null
                    }
                ) {
                    Text(strings.submitReport)
                }
            },
            dismissButton = {
                TextButton(onClick = { reportTargetStudy = null }) {
                    Text(strings.close)
                }
            }
        )
    }
}

@Composable
private fun StudyRecordCard(
    study: ImagingStudyRecord,
    strings: AppStrings,
    isArabic: Boolean,
    isBookmarked: Boolean,
    onOpenDicom: () -> Unit,
    onOpenOhif: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenSource: () -> Unit,
    onReport: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ClinicalOutline.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .testTag("study_card_${study.datasetName}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(color = NavyPrimary, shape = RoundedCornerShape(6.dp)) {
                            Text(
                                text = study.modality,
                                style = MaterialTheme.typography.labelSmall,
                                color = GoldBright,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Surface(color = NavyContainer, shape = RoundedCornerShape(6.dp)) {
                            Text(
                                text = study.bodyRegion,
                                style = MaterialTheme.typography.labelSmall,
                                color = NavyPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        val isVerified = study.anonymizationStatus == AnonymizationStatus.VERIFIED_DEIDENTIFIED
                        Surface(
                            color = if (isVerified) ClinicalSuccessContainer else GoldSoftContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = if (isVerified) strings.verifiedAnonymized else strings.anonymizationCheck,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isVerified) ClinicalSuccess else OnGoldContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Text(
                        text = "${study.datasetName} — ${study.seriesDescription}",
                        style = MaterialTheme.typography.titleMedium,
                        color = NavyPrimary
                    )
                }

                IconButton(onClick = onToggleBookmark) {
                    Icon(
                        imageVector = if (isBookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                        contentDescription = strings.bookmarks,
                        tint = if (isBookmarked) GoldAccent else TextSecondary
                    )
                }
            }

            Text(
                text = "Study UID: ${study.studyInstanceUid}\nSeries UID: ${study.seriesInstanceUid}\nAnon ID: ${study.patientAnonId} • ${study.imageCount} ${if (isArabic) "صورة/شريحة" else "frames"}",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )

            Text(
                text = "${study.clinicalMetadata}\n${strings.originalLicense}: ${study.license}",
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary
            )

            if (!study.diagnosisOrCohortNote.isNullOrBlank()) {
                Surface(
                    color = GoldSoftContainer.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = study.diagnosisOrCohortNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = OnGoldContainer,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onOpenDicom,
                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("open_dicom_btn_${study.seriesInstanceUid.takeLast(6)}")
                ) {
                    Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.openDicomViewer, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (study.idcViewerSupported) {
                    OutlinedButton(
                        onClick = onOpenOhif,
                        modifier = Modifier.testTag("open_ohif_btn_${study.seriesInstanceUid.takeLast(6)}")
                    ) {
                        Text("OHIF", color = NavyPrimary)
                    }
                }
                IconButton(onClick = onOpenSource) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = strings.openOriginalSource, tint = NavyPrimary)
                }
                IconButton(onClick = onReport) {
                    Icon(Icons.Filled.Flag, contentDescription = strings.reportIssue, tint = TextSecondary)
                }
            }
        }
    }
}
