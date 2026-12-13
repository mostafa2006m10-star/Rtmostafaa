package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import com.example.data.catalog.VerifiedClinicalCatalog
import com.example.data.model.*
import com.example.ui.components.DicomImageViewport
import com.example.ui.theme.*
import com.example.ui.viewmodel.DicomViewerState
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun CaseChallengeScreen(
    strings: AppStrings,
    isArabic: Boolean,
    initialCaseId: String?,
    inlineDicomState: DicomViewerState,
    caseAttempts: List<CaseAttemptRecord>,
    onLoadCaseDicom: (ImagingStudyRecord, String?) -> Unit,
    onUpdateInlineWindow: (Float, Float) -> Unit,
    onToggleInlineInvert: () -> Unit,
    onNavigateInlineSlice: (Int) -> Unit,
    onOpenFullscreenPacs: (ImagingStudyRecord) -> Unit,
    onOpenOhif: (String) -> Unit,
    onSubmitAttempt: (RadiologyCase, Int, Int, Int) -> Unit
) {
    val context = LocalContext.current
    var difficultyFilter by remember { mutableStateOf<CaseDifficulty?>(null) }
    val filteredCases = remember(difficultyFilter) {
        VerifiedClinicalCatalog.cases.filter { difficultyFilter == null || it.difficulty == difficultyFilter }
    }

    var activeCaseId by remember(initialCaseId) {
        mutableStateOf(initialCaseId ?: VerifiedClinicalCatalog.cases.first().id)
    }
    val activeCase = remember(activeCaseId, filteredCases) {
        filteredCases.firstOrNull { it.id == activeCaseId }
            ?: filteredCases.firstOrNull()
            ?: VerifiedClinicalCatalog.cases.first()
    }

    var selectedOptionIndex by remember(activeCase.id) { mutableStateOf<Int?>(null) }
    var hintsRevealedCount by remember(activeCase.id) { mutableIntStateOf(0) }
    var answerSubmitted by remember(activeCase.id) { mutableStateOf(false) }
    var elapsedSeconds by remember(activeCase.id) { mutableIntStateOf(0) }

    // Live response timer until answer submitted
    LaunchedEffect(activeCase.id, answerSubmitted) {
        while (!answerSubmitted) {
            delay(1000L)
            elapsedSeconds++
        }
    }

    // Linked study for active case
    val linkedStudy = remember(activeCase.id) {
        VerifiedClinicalCatalog.featuredTciaStudies.firstOrNull {
            it.seriesInstanceUid == activeCase.tciaSeriesUid
        } ?: ImagingStudyRecord(
            id = activeCase.tciaSeriesUid,
            studyInstanceUid = activeCase.tciaStudyUid,
            seriesInstanceUid = activeCase.tciaSeriesUid,
            patientAnonId = "ANON",
            modality = activeCase.modality,
            bodyRegion = activeCase.anatomicalRegionEn,
            seriesDescription = activeCase.titleEn,
            datasetName = activeCase.sourceCitation,
            sourceUrl = activeCase.originalSourceUrl,
            license = activeCase.licenseAndReuse,
            permittedUse = activeCase.licenseAndReuse,
            clinicalMetadata = activeCase.clinicalInfoEn,
            anonymizationStatus = AnonymizationStatus.VERIFIED_DEIDENTIFIED,
            diagnosisOrCohortNote = null,
            imageCount = 1,
            defaultSopInstanceUid = activeCase.tciaSopUid.takeIf { it.isNotBlank() },
            idcViewerSupported = true
        )
    }

    LaunchedEffect(activeCase.id) {
        onLoadCaseDicom(linkedStudy, activeCase.tciaSopUid.takeIf { it.isNotBlank() })
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(strings.caseChallengeTitle, style = MaterialTheme.typography.titleLarge, color = NavyPrimary)
                    Text(
                        text = if (isArabic) "حالات مرتبطة مباشرة بأرشيف TCIA الحقيقي" else "Live TCIA DICOM studies with citation-verified explanations",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Surface(color = GoldSoftContainer, shape = RoundedCornerShape(10.dp)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Timer, contentDescription = null, tint = OnGoldContainer, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("${elapsedSeconds}s", style = MaterialTheme.typography.labelLarge, color = OnGoldContainer)
                    }
                }
            }
        }

        // Difficulty Filter Chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = difficultyFilter == null,
                    onClick = { difficultyFilter = null },
                    label = { Text(strings.difficultyAll) }
                )
                FilterChip(
                    selected = difficultyFilter == CaseDifficulty.BEGINNER,
                    onClick = { difficultyFilter = CaseDifficulty.BEGINNER },
                    label = { Text(strings.beginner) }
                )
                FilterChip(
                    selected = difficultyFilter == CaseDifficulty.INTERMEDIATE,
                    onClick = { difficultyFilter = CaseDifficulty.INTERMEDIATE },
                    label = { Text(strings.intermediate) }
                )
                FilterChip(
                    selected = difficultyFilter == CaseDifficulty.ADVANCED,
                    onClick = { difficultyFilter = CaseDifficulty.ADVANCED },
                    label = { Text(strings.advanced) }
                )
            }
        }

        // Case Selector Pills
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                filteredCases.forEachIndexed { idx, item ->
                    val selected = item.id == activeCase.id
                    AssistChip(
                        onClick = { activeCaseId = item.id },
                        label = {
                            Text(
                                text = "${idx + 1}. ${if (isArabic) item.titleAr else item.titleEn}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = if (selected) NavyPrimary else Color.White,
                            labelColor = if (selected) GoldBright else NavyPrimary
                        ),
                        modifier = Modifier.testTag("case_selector_${item.id}")
                    )
                }
            }
        }

        // Honest Classification Banner when dataset omits per-case confirmed diagnosis
        if (!activeCase.confirmedDiagnosisAvailable) {
            item {
                Surface(
                    color = GoldSoftContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, GoldAccent.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Verified, contentDescription = null, tint = OnGoldContainer, modifier = Modifier.size(18.dp))
                        Text(strings.noDiagnosisExerciseNotice, style = MaterialTheme.typography.labelSmall, color = OnGoldContainer)
                    }
                }
            }
        }

        // Real Embedded Interactive DICOM Viewer
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = PacsSurface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DicomImageViewport(
                        parsed = inlineDicomState.parsedDicom,
                        windowWidth = inlineDicomState.windowWidth,
                        windowLevel = inlineDicomState.windowLevel,
                        invert = inlineDicomState.invert,
                        isLoading = inlineDicomState.isLoading,
                        errorMessage = inlineDicomState.errorMessage,
                        onOpenOhif = { onOpenOhif(activeCase.tciaStudyUid) }
                    )

                    if (inlineDicomState.sopUids.size > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "${strings.sliceLabel} ${inlineDicomState.currentSliceIndex + 1}/${inlineDicomState.sopUids.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = GoldBright
                            )
                            Slider(
                                value = inlineDicomState.currentSliceIndex.toFloat(),
                                onValueChange = { onNavigateInlineSlice(it.roundToInt()) },
                                valueRange = 0f..(inlineDicomState.sopUids.size - 1).toFloat(),
                                colors = SliderDefaults.colors(thumbColor = GoldBright, activeTrackColor = GoldBright),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        VerifiedClinicalCatalog.ctWindowPresets.forEach { preset ->
                            AssistChip(
                                onClick = { onUpdateInlineWindow(preset.width, preset.level) },
                                label = { Text(if (isArabic) preset.nameAr else preset.nameEn, color = Color.White) },
                                colors = AssistChipDefaults.assistChipColors(containerColor = NavySecondary)
                            )
                        }
                        AssistChip(
                            onClick = onToggleInlineInvert,
                            label = { Text(strings.invertImage, color = GoldBright) },
                            colors = AssistChipDefaults.assistChipColors(containerColor = NavyPrimary)
                        )
                        AssistChip(
                            onClick = { onOpenFullscreenPacs(linkedStudy) },
                            label = { Text(if (isArabic) "عارض PACS كامل" else "Full PACS", color = GoldBright) },
                            colors = AssistChipDefaults.assistChipColors(containerColor = NavyPrimary)
                        )
                    }
                }
            }
        }

        // Clinical Context + Question + Options
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ClinicalOutline.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(color = NavyContainer, shape = RoundedCornerShape(6.dp)) {
                            Text(activeCase.modality, style = MaterialTheme.typography.labelSmall, color = NavyPrimary, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                        }
                        Surface(color = GoldSoftContainer, shape = RoundedCornerShape(6.dp)) {
                            Text(
                                text = when (activeCase.difficulty) {
                                    CaseDifficulty.BEGINNER -> strings.beginner
                                    CaseDifficulty.INTERMEDIATE -> strings.intermediate
                                    CaseDifficulty.ADVANCED -> strings.advanced
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = OnGoldContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Text(if (isArabic) activeCase.titleAr else activeCase.titleEn, style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
                    Text(if (isArabic) activeCase.clinicalInfoAr else activeCase.clinicalInfoEn, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    HorizontalDivider(color = ClinicalOutline.copy(alpha = 0.5f))
                    Text(if (isArabic) activeCase.questionAr else activeCase.questionEn, style = MaterialTheme.typography.titleSmall, color = TextPrimary)

                    val options = if (isArabic) activeCase.optionsAr else activeCase.optionsEn
                    options.forEachIndexed { idx, optText ->
                        val isSelected = selectedOptionIndex == idx
                        val isCorrectOpt = idx == activeCase.correctIndex
                        val bg = when {
                            answerSubmitted && isCorrectOpt -> ClinicalSuccessContainer
                            answerSubmitted && isSelected && !isCorrectOpt -> ClinicalErrorContainer
                            isSelected -> NavyContainer
                            else -> ClinicalSurfaceVariant.copy(alpha = 0.45f)
                        }
                        val borderColor = when {
                            answerSubmitted && isCorrectOpt -> ClinicalSuccess
                            answerSubmitted && isSelected && !isCorrectOpt -> ClinicalError
                            isSelected -> NavyPrimary
                            else -> ClinicalOutline.copy(alpha = 0.4f)
                        }
                        Surface(
                            onClick = { if (!answerSubmitted) selectedOptionIndex = idx },
                            color = bg,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, borderColor, RoundedCornerShape(12.dp))
                                .testTag("case_option_$idx")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = { if (!answerSubmitted) selectedOptionIndex = idx }
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(optText, style = MaterialTheme.typography.bodyMedium, color = TextPrimary, modifier = Modifier.weight(1f))
                            }
                        }
                    }

                    // Progressive Hints
                    val hints = if (isArabic) activeCase.hintsAr else activeCase.hintsEn
                    if (hintsRevealedCount > 0) {
                        Surface(
                            color = GoldSoftContainer.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                hints.take(hintsRevealedCount).forEachIndexed { hIdx, hintText ->
                                    Text("${strings.showHint} ${hIdx + 1}: $hintText", style = MaterialTheme.typography.bodySmall, color = OnGoldContainer)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (hintsRevealedCount < hints.size) hintsRevealedCount++
                            },
                            enabled = !answerSubmitted && hintsRevealedCount < hints.size,
                            modifier = Modifier.testTag("case_hint_btn")
                        ) {
                            Icon(Icons.Filled.Lightbulb, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("${strings.showHint} ($hintsRevealedCount/${hints.size})")
                        }

                        Button(
                            onClick = {
                                val sel = selectedOptionIndex ?: return@Button
                                answerSubmitted = true
                                onSubmitAttempt(activeCase, sel, hintsRevealedCount, elapsedSeconds)
                            },
                            enabled = !answerSubmitted && selectedOptionIndex != null,
                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("case_submit_btn")
                        ) {
                            Text(strings.submitAnswer)
                        }
                    }
                }
            }
        }

        // Verified Findings, Explanation & Source Citation (after submit)
        if (answerSubmitted) {
            item {
                val isCorrect = selectedOptionIndex == activeCase.correctIndex
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isCorrect) ClinicalSuccessContainer else GoldSoftContainer
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (isCorrect) Icons.Filled.CheckCircle else Icons.Filled.Info,
                                contentDescription = null,
                                tint = if (isCorrect) ClinicalSuccess else OnGoldContainer
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = strings.verifiedExplanation,
                                style = MaterialTheme.typography.titleMedium,
                                color = NavyPrimary
                            )
                        }
                        Text(
                            text = "${strings.imagingFindings}: ${if (isArabic) activeCase.findingsAr else activeCase.findingsEn}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                        Text(
                            text = if (isArabic) activeCase.explanationAr else activeCase.explanationEn,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary
                        )
                        HorizontalDivider(color = ClinicalOutline.copy(alpha = 0.5f))
                        Text(
                            text = "${strings.sourceCitation}: ${activeCase.sourceCitation} (${activeCase.licenseAndReuse})",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                        OutlinedButton(onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(activeCase.originalSourceUrl)))
                        }) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.openOriginalSource)
                        }
                    }
                }
            }
        }

        // Attempt History
        if (caseAttempts.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ClinicalOutline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (isArabic) "سجل المحاولات المحفوظ (${caseAttempts.size})" else "Saved Case History (${caseAttempts.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = NavyPrimary
                        )
                        caseAttempts.take(5).forEach { att ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(att.caseId, style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                                Text(
                                    text = "${if (att.correct) "✓" else "✕"} • ${att.hintsUsed} hints • ${att.responseTimeSec}s",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (att.correct) ClinicalSuccess else ClinicalError
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
