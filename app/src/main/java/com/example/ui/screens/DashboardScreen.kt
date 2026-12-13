package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.i18n.AppStrings
import com.example.data.catalog.VerifiedAnatomyCatalog
import com.example.data.catalog.VerifiedClinicalCatalog
import com.example.data.catalog.VerifiedExternalAnatomyCatalog
import com.example.data.model.UserProfile
import com.example.ui.theme.*
import com.example.ui.viewmodel.UiState

enum class DashboardDestination {
    ANATOMY, ANATOMY_RESOURCES, IMAGING, CASES, FLASHCARDS, POSITIONING, CT_MRI, SOURCES, ADMIN
}

private data class GlobalSearchHit(
    val title: String,
    val subtitle: String,
    val badge: String,
    val destination: DashboardDestination
)

@Composable
fun DashboardScreen(
    strings: AppStrings,
    isArabic: Boolean,
    profileState: UiState<UserProfile?>,
    isOwner: Boolean,
    onNavigate: (DashboardDestination) -> Unit,
    onStartDailyChallenge: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val profile = (profileState as? UiState.Success)?.data
    val dailyCase = VerifiedClinicalCatalog.cases.first()

    val searchHits = remember(searchQuery, isArabic) {
        val q = searchQuery.trim().lowercase()
        if (q.length < 2) emptyList()
        else buildList {
            VerifiedAnatomyCatalog.structures.filter {
                it.nameEn.lowercase().contains(q) || (it.nameAr?.contains(q) == true) || it.id.lowercase().contains(q)
            }.take(4).forEach {
                add(GlobalSearchHit(if (isArabic) (it.nameAr ?: it.nameEn) else it.nameEn, it.id, "3D", DashboardDestination.ANATOMY))
            }
            VerifiedClinicalCatalog.featuredTciaStudies.filter {
                it.datasetName.lowercase().contains(q) || it.modality.lowercase().contains(q) || it.bodyRegion.lowercase().contains(q)
            }.take(4).forEach {
                add(GlobalSearchHit("${it.datasetName} (${it.modality})", it.seriesDescription, "DICOM", DashboardDestination.IMAGING))
            }
            VerifiedClinicalCatalog.cases.filter {
                it.titleEn.lowercase().contains(q) || it.titleAr.contains(q) || it.modality.lowercase().contains(q)
            }.take(3).forEach {
                add(GlobalSearchHit(if (isArabic) it.titleAr else it.titleEn, it.modality, "CASE", DashboardDestination.CASES))
            }
            VerifiedClinicalCatalog.flashcards.filter {
                it.termEn.lowercase().contains(q) || it.termAr.contains(q) || it.questionEn.lowercase().contains(q) || it.questionAr.contains(q)
            }.take(4).forEach {
                add(GlobalSearchHit(if (isArabic) it.termAr else it.termEn, it.category.titleEn, "CARD", DashboardDestination.FLASHCARDS))
            }
            VerifiedClinicalCatalog.positioningProjections.filter {
                it.nameEn.lowercase().contains(q) || it.nameAr.contains(q)
            }.take(3).forEach {
                add(GlobalSearchHit(if (isArabic) it.nameAr else it.nameEn, it.sid, "POS", DashboardDestination.POSITIONING))
            }
            VerifiedClinicalCatalog.mriSequences.filter {
                it.sequenceName.lowercase().contains(q) || it.titleAr.contains(q)
            }.take(2).forEach {
                add(GlobalSearchHit(if (isArabic) it.titleAr else it.titleEn, it.sequenceName, "MRI", DashboardDestination.CT_MRI))
            }
            (VerifiedExternalAnatomyCatalog.platformResources + VerifiedExternalAnatomyCatalog.teachMeAnatomyLibrary).filter {
                it.sourceName.lowercase().contains(q) || it.titleEn.lowercase().contains(q) ||
                    it.titleAr.contains(q) || it.category.titleEn.lowercase().contains(q) || it.category.titleAr.contains(q)
            }.take(4).forEach {
                add(GlobalSearchHit(if (isArabic) it.titleAr else it.titleEn, it.sourceName, "EXT", DashboardDestination.ANATOMY_RESOURCES))
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Global Search Bar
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
                    .testTag("dashboard_search_input")
            )
        }

        if (searchHits.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        searchHits.forEach { hit ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onNavigate(hit.destination) }
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(hit.title, style = MaterialTheme.typography.titleSmall)
                                    Text(hit.subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Surface(color = NavyContainer, shape = RoundedCornerShape(6.dp)) {
                                    Text(hit.badge, style = MaterialTheme.typography.labelSmall, color = NavyPrimary, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Student Profile & Learning Progress Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Brush.linearGradient(listOf(NavyPrimary, NavySecondary, NavyTertiary)))
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.studentProfile,
                                style = MaterialTheme.typography.labelMedium,
                                color = GoldBright
                            )
                            Text(
                                text = profile?.displayName?.ifBlank { "RT Trainee" } ?: strings.loading,
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = profile?.email ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            color = GoldBright.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.border(1.dp, GoldBright, RoundedCornerShape(12.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.LocalFireDepartment, contentDescription = null, tint = GoldBright, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "${profile?.streakDays ?: 1} ${strings.streakLabel}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    val solved = (profile?.casesSolvedCount ?: 0L).toInt()
                    val correct = (profile?.casesCorrectCount ?: 0L).toInt()
                    val accuracy = if (solved > 0) "${(correct * 100 / solved)}%" else "—"

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ProgressMetricTile("${profile?.completedLessonsCount ?: 0}", strings.completedLessons, Modifier.weight(1f))
                        ProgressMetricTile("$solved", strings.casesSolved, Modifier.weight(1f))
                        ProgressMetricTile(accuracy, strings.accuracyRate, Modifier.weight(1f))
                        ProgressMetricTile("${profile?.flashcardsReviewedCount ?: 0}", strings.flashcardsReviewed, Modifier.weight(1f))
                    }
                }
            }
        }

        // Daily Learning Challenge
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = GoldSoftContainer),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, GoldAccent.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = OnGoldContainer, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.dailyChallenge, style = MaterialTheme.typography.labelLarge, color = OnGoldContainer)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isArabic) dailyCase.titleAr else dailyCase.titleEn,
                            style = MaterialTheme.typography.titleMedium,
                            color = NavyPrimary
                        )
                        Text(
                            text = "${dailyCase.modality} • ${dailyCase.sourceCitation}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Button(
                        onClick = { onStartDailyChallenge(dailyCase.id) },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                        modifier = Modifier.testTag("dashboard_daily_challenge_btn")
                    ) {
                        Text(strings.startChallenge)
                    }
                }
            }
        }

        // Recently Opened Lessons & Cases
        if (profile != null && (profile.recentLessons.isNotEmpty() || profile.recentCases.isNotEmpty())) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (profile.recentLessons.isNotEmpty()) {
                        Text(strings.recentLessons, style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(profile.recentLessons) { lesson ->
                                AssistChip(
                                    onClick = { onNavigate(DashboardDestination.CT_MRI) },
                                    label = { Text(lesson, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                )
                            }
                        }
                    }
                    if (profile.recentCases.isNotEmpty()) {
                        Text(strings.recentCases, style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(profile.recentCases) { caseTitle ->
                                AssistChip(
                                    onClick = { onNavigate(DashboardDestination.CASES) },
                                    label = { Text(caseTitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    leadingIcon = { Icon(Icons.Filled.AssignmentTurnedIn, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Available Learning Modules
        item {
            Text(
                text = strings.availableModules,
                style = MaterialTheme.typography.titleLarge,
                color = NavyPrimary
            )
        }

        val modules = buildList {
            add(Triple(strings.moduleAnatomyTitle, strings.moduleAnatomyDesc, DashboardDestination.ANATOMY) to Icons.Filled.ViewInAr)
            add(Triple(strings.moduleExtAnatomyTitle, strings.moduleExtAnatomyDesc, DashboardDestination.ANATOMY_RESOURCES) to Icons.Filled.Hub)
            add(Triple(strings.moduleImagingTitle, strings.moduleImagingDesc, DashboardDestination.IMAGING) to Icons.Filled.MedicalServices)
            add(Triple(strings.moduleCasesTitle, strings.moduleCasesDesc, DashboardDestination.CASES) to Icons.Filled.Quiz)
            add(Triple(strings.moduleFlashcardsTitle, strings.moduleFlashcardsDesc, DashboardDestination.FLASHCARDS) to Icons.Filled.Style)
            add(Triple(strings.modulePositioningTitle, strings.modulePositioningDesc, DashboardDestination.POSITIONING) to Icons.Filled.AccessibilityNew)
            add(Triple(strings.moduleCtMriTitle, strings.moduleCtMriDesc, DashboardDestination.CT_MRI) to Icons.Filled.Scanner)
            add(Triple(strings.moduleSourcesTitle, strings.moduleSourcesDesc, DashboardDestination.SOURCES) to Icons.Filled.VerifiedUser)
            if (isOwner) {
                add(Triple(strings.moduleAdminTitle, strings.moduleAdminDesc, DashboardDestination.ADMIN) to Icons.Filled.AdminPanelSettings)
            }
        }

        items(modules) { (meta, icon) ->
            val (title, desc, dest) = meta
            ModuleActionCard(
                title = title,
                description = desc,
                icon = icon,
                highlightGold = dest == DashboardDestination.ADMIN,
                onClick = { onNavigate(dest) },
                testTag = "module_card_${dest.name.lowercase()}"
            )
        }
    }
}

@Composable
private fun ProgressMetricTile(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.White.copy(alpha = 0.12f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium, color = GoldBright, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ModuleActionCard(
    title: String,
    description: String,
    icon: ImageVector,
    highlightGold: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = if (highlightGold) GoldSoftContainer else Color.White
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (highlightGold) GoldAccent else ClinicalOutline.copy(alpha = 0.6f),
                RoundedCornerShape(16.dp)
            )
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (highlightGold) NavyPrimary else NavyContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (highlightGold) GoldBright else NavyPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
                Spacer(modifier = Modifier.height(2.dp))
                Text(description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = TextSecondary)
        }
    }
}
