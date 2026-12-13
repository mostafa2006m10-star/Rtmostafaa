package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.i18n.AppStrings
import com.example.data.catalog.VerifiedClinicalCatalog
import com.example.data.model.*
import com.example.ui.theme.*

enum class LabSubTab {
    FLASHCARDS, POSITIONING, CT_MRI
}

@Composable
fun LabsHubScreen(
    strings: AppStrings,
    isArabic: Boolean,
    initialTab: LabSubTab,
    flashcardProgress: List<FlashcardProgressRecord>,
    onFlashcardReview: (cardId: String, knowIt: Boolean, saved: Boolean) -> Unit,
    onOpenTciaSeriesInViewer: (ImagingStudyRecord, String?) -> Unit,
    onRecordLessonOpened: (title: String, completed: Boolean) -> Unit
) {
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TabRow(
            selectedTabIndex = activeTab.ordinal,
            containerColor = Color.White,
            contentColor = NavyPrimary
        ) {
            Tab(
                selected = activeTab == LabSubTab.FLASHCARDS,
                onClick = { activeTab = LabSubTab.FLASHCARDS },
                text = { Text(strings.flashcardsTitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.testTag("lab_tab_flashcards")
            )
            Tab(
                selected = activeTab == LabSubTab.POSITIONING,
                onClick = { activeTab = LabSubTab.POSITIONING },
                text = { Text(strings.positioningLabTitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.testTag("lab_tab_positioning")
            )
            Tab(
                selected = activeTab == LabSubTab.CT_MRI,
                onClick = { activeTab = LabSubTab.CT_MRI },
                text = { Text("CT & MRI", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.testTag("lab_tab_ct_mri")
            )
        }

        when (activeTab) {
            LabSubTab.FLASHCARDS -> FlashcardsLabContent(
                strings = strings,
                isArabic = isArabic,
                progressList = flashcardProgress,
                onReview = onFlashcardReview
            )
            LabSubTab.POSITIONING -> PositioningLabContent(
                strings = strings,
                isArabic = isArabic,
                onOpenLinkedRadiograph = onOpenTciaSeriesInViewer,
                onRecordLessonOpened = onRecordLessonOpened
            )
            LabSubTab.CT_MRI -> CtMriLabContent(
                strings = strings,
                isArabic = isArabic,
                onOpenStudy = onOpenTciaSeriesInViewer,
                onRecordLessonOpened = onRecordLessonOpened
            )
        }
    }
}

@Composable
private fun FlashcardsLabContent(
    strings: AppStrings,
    isArabic: Boolean,
    progressList: List<FlashcardProgressRecord>,
    onReview: (String, Boolean, Boolean) -> Unit
) {
    var selectedCategory by remember { mutableStateOf<FlashcardCategory?>(null) }
    var filterMode by remember { mutableStateOf("all") } // all, weak, daily, saved
    var randomSeed by remember { mutableIntStateOf(0) }
    var cardIndex by remember { mutableIntStateOf(0) }
    var flipped by remember { mutableStateOf(false) }

    val progressMap = remember(progressList) { progressList.associateBy { it.cardId } }

    val deck = remember(selectedCategory, filterMode, randomSeed, progressMap) {
        val now = System.currentTimeMillis()
        val base = VerifiedClinicalCatalog.flashcards.filter { card ->
            val matchCat = selectedCategory == null || card.category == selectedCategory
            val rec = progressMap[card.id]
            val matchMode = when (filterMode) {
                "weak" -> rec == null || rec.confidence == "review"
                "daily" -> rec == null || rec.nextReviewEpochMs <= now
                "saved" -> rec?.saved == true
                else -> true
            }
            matchCat && matchMode
        }
        if (randomSeed > 0) base.shuffled() else base
    }

    val safeIndex = if (deck.isEmpty()) 0 else cardIndex.coerceIn(0, deck.lastIndex)
    val currentCard = deck.getOrNull(safeIndex)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Mode chips (Daily, Weak, Saved, Random)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = filterMode == "all",
                    onClick = { filterMode = "all"; cardIndex = 0; flipped = false },
                    label = { Text(strings.modalityAll) }
                )
                FilterChip(
                    selected = filterMode == "daily",
                    onClick = { filterMode = "daily"; cardIndex = 0; flipped = false },
                    label = { Text(strings.dailyRevision) }
                )
                FilterChip(
                    selected = filterMode == "weak",
                    onClick = { filterMode = "weak"; cardIndex = 0; flipped = false },
                    label = { Text(strings.weakCards) }
                )
                FilterChip(
                    selected = filterMode == "saved",
                    onClick = { filterMode = "saved"; cardIndex = 0; flipped = false },
                    label = { Text(strings.bookmarks) }
                )
                AssistChip(
                    onClick = { randomSeed++; cardIndex = 0; flipped = false },
                    label = { Text(strings.randomMode) },
                    leadingIcon = { Icon(Icons.Filled.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
            }
        }

        // All 12 Flashcard Categories
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null; cardIndex = 0; flipped = false },
                    label = { Text(strings.modalityAll) }
                )
                FlashcardCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat; cardIndex = 0; flipped = false },
                        label = { Text(if (isArabic) cat.titleAr else cat.titleEn) }
                    )
                }
            }
        }

        if (currentCard == null) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Color.White), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = if (isArabic) "لا توجد بطاقات مطابقة لهذا المرشح حالياً." else "No flashcards match this filter right now.",
                        modifier = Modifier.padding(20.dp),
                        color = TextSecondary
                    )
                }
            }
        } else {
            val rec = progressMap[currentCard.id]
            val isSaved = rec?.saved == true
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.5.dp, GoldAccent.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
                        .clickable { flipped = !flipped }
                        .testTag("flashcard_card_surface")
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(color = NavyContainer, shape = RoundedCornerShape(8.dp)) {
                                Text(
                                    text = if (isArabic) currentCard.category.titleAr else currentCard.category.titleEn,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NavyPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Surface(
                                color = if (currentCard.isSourceDerived) ClinicalSuccessContainer else GoldSoftContainer,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = if (currentCard.isSourceDerived) {
                                        if (isArabic) "مشتقة من مصدر" else "Source-Derived"
                                    } else {
                                        if (isArabic) "مراجعة مرجعية" else "Curated Reference"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (currentCard.isSourceDerived) ClinicalSuccess else OnGoldContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Text(
                            text = "${currentCard.termEn}  •  ${currentCard.termAr}",
                            style = MaterialTheme.typography.titleMedium,
                            color = NavyPrimary,
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            text = if (isArabic) currentCard.questionAr else currentCard.questionEn,
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )

                        if (flipped) {
                            HorizontalDivider(color = GoldAccent.copy(alpha = 0.4f))
                            Surface(
                                color = NavyContainer.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = if (isArabic) currentCard.answerAr else currentCard.answerEn,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = NavyPrimary
                                    )
                                    Text(
                                        text = if (isArabic) currentCard.explanationAr else currentCard.explanationEn,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = currentCard.sourceReference,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = if (isArabic) "اضغط على البطاقة لإظهار الإجابة والتفسير" else "Tap card to reveal verified answer & explanation",
                                style = MaterialTheme.typography.labelMedium,
                                color = GoldAccent
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${safeIndex + 1} / ${deck.size}", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                            IconButton(
                                onClick = {
                                    onReview(currentCard.id, rec?.confidence == "know", !isSaved)
                                },
                                modifier = Modifier.testTag("flashcard_save_btn")
                            ) {
                                Icon(
                                    imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                                    contentDescription = strings.saveCard,
                                    tint = if (isSaved) GoldAccent else TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onReview(currentCard.id, false, isSaved)
                            flipped = false
                            cardIndex = (safeIndex + 1) % deck.size
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("flashcard_review_again_btn")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.reviewAgain)
                    }
                    Button(
                        onClick = {
                            onReview(currentCard.id, true, isSaved)
                            flipped = false
                            cardIndex = (safeIndex + 1) % deck.size
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("flashcard_know_it_btn")
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.knowIt)
                    }
                }
            }
        }
    }
}

@Composable
private fun PositioningLabContent(
    strings: AppStrings,
    isArabic: Boolean,
    onOpenLinkedRadiograph: (ImagingStudyRecord, String?) -> Unit,
    onRecordLessonOpened: (String, Boolean) -> Unit
) {
    var selectedRegion by remember { mutableStateOf(PositioningRegion.CHEST) }
    val projections = remember(selectedRegion) {
        VerifiedClinicalCatalog.positioningProjections.filter { it.region == selectedRegion }
    }

    LaunchedEffect(selectedRegion) {
        onRecordLessonOpened("Positioning: ${selectedRegion.titleEn}", false)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PositioningRegion.entries.forEach { reg ->
                    FilterChip(
                        selected = selectedRegion == reg,
                        onClick = { selectedRegion = reg },
                        label = { Text(if (isArabic) reg.titleAr else reg.titleEn) },
                        modifier = Modifier.testTag("pos_region_${reg.name.lowercase()}")
                    )
                }
            }
        }

        items(projections, key = { it.id }) { proj ->
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ClinicalOutline.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isArabic) proj.nameAr else proj.nameEn,
                        style = MaterialTheme.typography.titleLarge,
                        color = NavyPrimary
                    )
                    PosField(strings.patientPosition, if (isArabic) proj.patientPositionAr else proj.patientPositionEn)
                    PosField(strings.partPosition, if (isArabic) proj.partPositionAr else proj.partPositionEn)
                    PosField(strings.centralRay, if (isArabic) proj.centralRayAr else proj.centralRayEn)
                    PosField(strings.sidLabel, proj.sid)
                    PosField(strings.collimationLabel, if (isArabic) proj.collimationAr else proj.collimationEn)
                    PosField(strings.imageReceptor, proj.imageReceptor)
                    PosField(strings.anatomyDemonstrated, if (isArabic) proj.anatomyDemonstratedAr else proj.anatomyDemonstratedEn)
                    PosField(strings.evaluationCriteria, if (isArabic) proj.evaluationCriteriaAr else proj.evaluationCriteriaEn)
                    PosField(strings.commonErrors, if (isArabic) proj.commonErrorsAr else proj.commonErrorsEn)

                    Text(proj.referenceCitation, style = MaterialTheme.typography.labelSmall, color = TextSecondary)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onRecordLessonOpened(proj.nameEn, true) },
                            colors = ButtonDefaults.buttonColors(containerColor = GoldAccent),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.TaskAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isArabic) "إتمام الدرس" else "Mark Complete", maxLines = 1)
                        }

                        if (!proj.linkedTciaSeriesUid.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = {
                                    val study = VerifiedClinicalCatalog.featuredTciaStudies.firstOrNull {
                                        it.seriesInstanceUid == proj.linkedTciaSeriesUid
                                    } ?: ImagingStudyRecord(
                                        id = proj.linkedTciaSeriesUid,
                                        studyInstanceUid = "",
                                        seriesInstanceUid = proj.linkedTciaSeriesUid,
                                        patientAnonId = "ANON",
                                        modality = "DX",
                                        bodyRegion = proj.region.titleEn,
                                        seriesDescription = proj.nameEn,
                                        datasetName = "TCIA",
                                        sourceUrl = "https://www.cancerimagingarchive.net/",
                                        license = "CC BY",
                                        permittedUse = "Educational",
                                        clinicalMetadata = proj.referenceCitation,
                                        anonymizationStatus = AnonymizationStatus.VERIFIED_DEIDENTIFIED,
                                        diagnosisOrCohortNote = null,
                                        imageCount = 1,
                                        defaultSopInstanceUid = proj.linkedTciaSopUid
                                    )
                                    onOpenLinkedRadiograph(study, proj.linkedTciaSopUid)
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isArabic) "صورة TCIA" else "TCIA Image", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PosField(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = GoldAccent, fontWeight = FontWeight.Bold)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
    }
}

@Composable
private fun CtMriLabContent(
    strings: AppStrings,
    isArabic: Boolean,
    onOpenStudy: (ImagingStudyRecord, String?) -> Unit,
    onRecordLessonOpened: (String, Boolean) -> Unit
) {
    var showMri by remember { mutableStateOf(false) }

    LaunchedEffect(showMri) {
        onRecordLessonOpened(if (showMri) "MRI Sequences Lab" else "CT Protocols & HU Lab", false)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !showMri,
                    onClick = { showMri = false },
                    label = { Text(strings.ctModule) },
                    modifier = Modifier.testTag("ct_mri_toggle_ct")
                )
                FilterChip(
                    selected = showMri,
                    onClick = { showMri = true },
                    label = { Text(strings.mriModule) },
                    modifier = Modifier.testTag("ct_mri_toggle_mri")
                )
            }
        }

        if (!showMri) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = NavyPrimary),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isArabic) "نوافذ الأشعة المقطعية ومقياس HU" else "CT Diagnostic Window Presets & HU Scale",
                            style = MaterialTheme.typography.titleMedium,
                            color = GoldBright
                        )
                        VerifiedClinicalCatalog.ctWindowPresets.forEach { preset ->
                            Text(
                                text = "• ${if (isArabic) preset.nameAr else preset.nameEn} (WW ${preset.width.toInt()} / WL ${preset.level.toInt()}): ${if (isArabic) preset.clinicalNoteAr else preset.clinicalNoteEn}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.9f)
                            )
                        }
                    }
                }
            }

            items(VerifiedClinicalCatalog.ctProtocols, key = { it.id }) { proto ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ClinicalOutline.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (isArabic) proto.titleAr else proto.titleEn, style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
                        PosField(if (isArabic) "المستويات التشريحية" else "Anatomical Planes", if (isArabic) proto.planeAr else proto.planeEn)
                        PosField(if (isArabic) "أطوار الصبغة" else "Contrast Phases", if (isArabic) proto.contrastPhaseAr else proto.contrastPhaseEn)
                        PosField("Hounsfield Units (HU)", if (isArabic) proto.huSummaryAr else proto.huSummaryEn)
                        Text(if (isArabic) proto.protocolDetailsAr else proto.protocolDetailsEn, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                        Text(proto.sourceCitation, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Button(
                            onClick = {
                                onRecordLessonOpened(proto.titleEn, true)
                                val study = VerifiedClinicalCatalog.featuredTciaStudies.firstOrNull {
                                    it.seriesInstanceUid == proto.tciaSeriesUid
                                } ?: ImagingStudyRecord(
                                    id = proto.tciaSeriesUid,
                                    studyInstanceUid = proto.tciaStudyUid,
                                    seriesInstanceUid = proto.tciaSeriesUid,
                                    patientAnonId = "ANON",
                                    modality = "CT",
                                    bodyRegion = "CT",
                                    seriesDescription = proto.titleEn,
                                    datasetName = proto.sourceCitation,
                                    sourceUrl = "https://www.cancerimagingarchive.net/",
                                    license = "CC BY",
                                    permittedUse = "Educational",
                                    clinicalMetadata = proto.sourceCitation,
                                    anonymizationStatus = AnonymizationStatus.VERIFIED_DEIDENTIFIED,
                                    diagnosisOrCohortNote = null,
                                    imageCount = 40,
                                    defaultSopInstanceUid = proto.tciaSopUid.takeIf { it.isNotBlank() }
                                )
                                onOpenStudy(study, proto.tciaSopUid.takeIf { it.isNotBlank() })
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Scanner, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.openDicomViewer)
                        }
                    }
                }
            }
        } else {
            items(VerifiedClinicalCatalog.mriSequences, key = { it.id }) { seq ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ClinicalOutline.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (isArabic) seq.titleAr else seq.titleEn, style = MaterialTheme.typography.titleMedium, color = NavyPrimary, modifier = Modifier.weight(1f))
                            Surface(color = GoldSoftContainer, shape = RoundedCornerShape(6.dp)) {
                                Text(seq.sequenceName, style = MaterialTheme.typography.labelSmall, color = OnGoldContainer, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Surface(color = NavyContainer.copy(alpha = 0.5f), shape = RoundedCornerShape(8.dp), modifier = Modifier.weight(1f)) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text("CSF", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    Text(if (isArabic) seq.csfSignalAr else seq.csfSignalEn, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                }
                            }
                            Surface(color = NavyContainer.copy(alpha = 0.5f), shape = RoundedCornerShape(8.dp), modifier = Modifier.weight(1f)) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text(if (isArabic) "الدهون (Fat)" else "Fat", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    Text(if (isArabic) seq.fatSignalAr else seq.fatSignalEn, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        Text(if (isArabic) seq.clinicalRoleAr else seq.clinicalRoleEn, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                        Text(seq.sourceCitation, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Button(
                            onClick = {
                                onRecordLessonOpened(seq.titleEn, true)
                                val study = VerifiedClinicalCatalog.featuredTciaStudies.firstOrNull {
                                    it.seriesInstanceUid == seq.tciaSeriesUid
                                } ?: ImagingStudyRecord(
                                    id = seq.tciaSeriesUid,
                                    studyInstanceUid = seq.tciaStudyUid,
                                    seriesInstanceUid = seq.tciaSeriesUid,
                                    patientAnonId = "ANON",
                                    modality = "MR",
                                    bodyRegion = "BRAIN / PELVIS",
                                    seriesDescription = seq.sequenceName,
                                    datasetName = seq.sourceCitation,
                                    sourceUrl = "https://www.cancerimagingarchive.net/",
                                    license = "CC BY 4.0",
                                    permittedUse = "Educational",
                                    clinicalMetadata = seq.sourceCitation,
                                    anonymizationStatus = AnonymizationStatus.VERIFIED_DEIDENTIFIED,
                                    diagnosisOrCohortNote = null,
                                    imageCount = 60,
                                    defaultSopInstanceUid = seq.tciaSopUid.takeIf { it.isNotBlank() }
                                )
                                onOpenStudy(study, seq.tciaSopUid.takeIf { it.isNotBlank() })
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.openDicomViewer)
                        }
                    }
                }
            }
        }
    }
}
