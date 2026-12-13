package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.core.i18n.AppStrings
import com.example.data.catalog.VerifiedAnatomyCatalog
import com.example.data.model.AnatomyStructure
import com.example.data.model.AnatomySystem
import com.example.data.model.BodyRegion
import com.example.ui.theme.*
import org.json.JSONArray
import org.json.JSONObject

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AnatomyLabScreen(
    strings: AppStrings,
    isArabic: Boolean,
    selectedId: String?,
    assetStatusMap: Map<String, String>,
    onSelectStructure: (String) -> Unit,
    onAssetStatusChanged: (String, String) -> Unit,
    onOpenLinkedImaging: (collection: String, bodyPart: String) -> Unit,
    onOpenExternalResources: () -> Unit = {}
) {
    val context = LocalContext.current
    var selectedRegion by remember { mutableStateOf<BodyRegion?>(BodyRegion.THORAX) }
    var visibleSystems by remember { mutableStateOf(AnatomySystem.entries.toSet()) }
    var radiologyMode by remember { mutableStateOf(false) }
    var ghostMode by remember { mutableStateOf(false) }
    var showManifestDialog by remember { mutableStateOf(false) }
    var viewerReady by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val filteredStructures = remember(selectedRegion, visibleSystems) {
        VerifiedAnatomyCatalog.structures.filter { item ->
            (selectedRegion == null || item.region == selectedRegion) && item.system in visibleSystems
        }
    }

    val selectedStructure: AnatomyStructure? = remember(selectedId, filteredStructures) {
        VerifiedAnatomyCatalog.structures.firstOrNull { it.id == selectedId }
            ?: filteredStructures.firstOrNull()
    }

    fun pushStructuresToWebView(autoFrame: Boolean) {
        val wv = webViewRef ?: return
        if (!viewerReady) return
        val arr = JSONArray()
        VerifiedAnatomyCatalog.structures.forEach { s ->
            val shouldBeVisible = (selectedRegion == null || s.region == selectedRegion) && (s.system in visibleSystems)
            if (shouldBeVisible || assetStatusMap[s.id] == "loaded") {
                arr.put(
                    JSONObject().apply {
                        put("id", s.id)
                        put("nameEn", s.nameEn)
                        put("nameAr", s.nameAr ?: s.nameEn)
                        put("system", s.system.name)
                        put("region", s.region.name)
                        put("stlUrl", s.stlUrl)
                        put("colorHex", s.colorHex)
                        put("visible", shouldBeVisible)
                    }
                )
            }
        }
        val escaped = JSONObject.quote(arr.toString())
        wv.post {
            wv.evaluateJavascript("window.syncStructures($escaped, $autoFrame);", null)
        }
    }

    LaunchedEffect(viewerReady, selectedRegion, visibleSystems) {
        if (viewerReady) {
            pushStructuresToWebView(autoFrame = true)
        }
    }

    LaunchedEffect(viewerReady, selectedId) {
        if (viewerReady && selectedId != null) {
            webViewRef?.evaluateJavascript("window.selectStructure(${JSONObject.quote(selectedId)});", null)
        }
    }

    LaunchedEffect(viewerReady, radiologyMode) {
        if (viewerReady) {
            webViewRef?.evaluateJavascript("window.setRadiologyMode($radiologyMode);", null)
        }
    }

    LaunchedEffect(viewerReady, ghostMode) {
        if (viewerReady) {
            webViewRef?.evaluateJavascript("window.setGhostMode($ghostMode);", null)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header + Manifest Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(strings.anatomyLabTitle, style = MaterialTheme.typography.titleLarge, color = NavyPrimary)
                Text(
                    text = "BodyParts3D (DBCLS • CC BY-SA 2.1 JP) • ${VerifiedAnatomyCatalog.structures.size} STL Meshes",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            OutlinedButton(
                onClick = { showManifestDialog = true },
                modifier = Modifier.testTag("anatomy_manifest_button")
            ) {
                Icon(Icons.Filled.Inventory2, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(strings.assetManifest)
            }
        }

        // Direct Bridge to External Anatomy Resources (Zygote Body, BioDigital Human, TeachMeAnatomy)
        FilledTonalButton(
            onClick = onOpenExternalResources,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = GoldSoftContainer,
                contentColor = NavyPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("anatomy_open_external_resources_btn")
        ) {
            Icon(Icons.Filled.Hub, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isArabic) "مصادر التشريح الخارجية (Zygote • BioDigital • TeachMeAnatomy)"
                else "External Anatomy Resources (Zygote • BioDigital • TeachMeAnatomy)"
            )
        }

        // Body Region Selector
        Text(strings.regionsLabel, style = MaterialTheme.typography.labelLarge, color = NavyPrimary)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedRegion == null,
                onClick = { selectedRegion = null },
                label = { Text(strings.modalityAll) }
            )
            BodyRegion.entries.forEach { region ->
                FilterChip(
                    selected = selectedRegion == region,
                    onClick = { selectedRegion = region },
                    label = { Text(if (isArabic) region.titleAr else region.titleEn) },
                    modifier = Modifier.testTag("region_chip_${region.name.lowercase()}")
                )
            }
        }

        // Anatomical Systems Layer Toggles
        Text(strings.systemsLabel, style = MaterialTheme.typography.labelLarge, color = NavyPrimary)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AnatomySystem.entries.forEach { sys ->
                val active = sys in visibleSystems
                FilterChip(
                    selected = active,
                    onClick = {
                        visibleSystems = if (active && visibleSystems.size > 1) {
                            visibleSystems - sys
                        } else {
                            visibleSystems + sys
                        }
                    },
                    label = { Text(if (isArabic) sys.titleAr else sys.titleEn) },
                    leadingIcon = {
                        Icon(
                            if (active) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )
            }
        }

        // Interactive 3D Three.js WebView Viewport
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(320.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(PacsBackground)
                .border(1.dp, PacsBorder, RoundedCornerShape(18.dp))
        ) {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.allowFileAccess = true
                        settings.allowUniversalAccessFromFileURLs = true
                        settings.domStorageEnabled = true
                        webChromeClient = WebChromeClient()
                        webViewClient = WebViewClient()
                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun onViewerReady() {
                                    post { viewerReady = true }
                                }

                                @JavascriptInterface
                                fun onStructureSelected(fmaId: String) {
                                    post { onSelectStructure(fmaId) }
                                }

                                @JavascriptInterface
                                fun onAssetStatus(fmaId: String, status: String, message: String) {
                                    post { onAssetStatusChanged(fmaId, if (status == "error") "error:$message" else status) }
                                }
                            },
                            "AndroidBridge"
                        )
                        loadUrl("file:///android_asset/anatomy/viewer.html")
                        webViewRef = this
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // Overlay Toolbar (Radiology Mode, Ghost Mode, Reset)
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = radiologyMode,
                    onClick = { radiologyMode = !radiologyMode },
                    label = { Text(strings.radiologyMode) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = PacsSurface.copy(alpha = 0.85f),
                        labelColor = Color.White,
                        selectedContainerColor = GoldBright,
                        selectedLabelColor = NavyPrimary
                    ),
                    modifier = Modifier.testTag("anatomy_radiology_mode_btn")
                )
                FilterChip(
                    selected = ghostMode,
                    onClick = { ghostMode = !ghostMode },
                    label = { Text(strings.ghostMode) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = PacsSurface.copy(alpha = 0.85f),
                        labelColor = Color.White,
                        selectedContainerColor = NavyTertiary,
                        selectedLabelColor = Color.White
                    )
                )
                FilledIconButton(
                    onClick = { webViewRef?.evaluateJavascript("window.resetCamera();", null) },
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = PacsSurface.copy(alpha = 0.85f)),
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.Filled.CenterFocusStrong, contentDescription = strings.resetView, tint = GoldBright, modifier = Modifier.size(18.dp))
                }
            }
        }

        // Quick Select Structure Chips in Current Filter
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            filteredStructures.forEach { item ->
                val isSel = selectedStructure?.id == item.id
                AssistChip(
                    onClick = { onSelectStructure(item.id) },
                    label = {
                        Text(
                            text = if (isArabic) (item.nameAr ?: item.nameEn) else item.nameEn,
                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = if (isSel) GoldSoftContainer else Color.White,
                        labelColor = NavyPrimary
                    ),
                    modifier = Modifier.testTag("anatomy_chip_${item.id}")
                )
            }
        }

        // Selected Structure Inspector + Radiology Mode Details
        if (selectedStructure == null) {
            Card(colors = CardDefaults.cardColors(containerColor = Color.White), modifier = Modifier.fillMaxWidth()) {
                Text(strings.selectStructureHint, modifier = Modifier.padding(16.dp), color = TextSecondary)
            }
        } else {
            val status = assetStatusMap[selectedStructure.id] ?: "pending"
            if (status.startsWith("error:")) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = ClinicalErrorContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(strings.unavailableAssetTitle, style = MaterialTheme.typography.titleSmall, color = ClinicalError)
                        Text(
                            "${selectedStructure.id} (${status.removePrefix("error:")})",
                            style = MaterialTheme.typography.bodySmall,
                            color = ClinicalError
                        )
                        OutlinedButton(onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(selectedStructure.sourceUrl)))
                        }) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.openOriginalSource)
                        }
                    }
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ClinicalOutline.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isArabic) (selectedStructure.nameAr ?: selectedStructure.nameEn) else selectedStructure.nameEn,
                                style = MaterialTheme.typography.titleLarge,
                                color = NavyPrimary
                            )
                            Text(
                                text = "${selectedStructure.id} • ${if (isArabic) selectedStructure.system.titleAr else selectedStructure.system.titleEn}",
                                style = MaterialTheme.typography.labelMedium,
                                color = GoldAccent
                            )
                        }
                        Surface(
                            color = if (status == "loaded") ClinicalSuccessContainer else NavyContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = if (status == "loaded") "STL Ready" else status.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (status == "loaded") ClinicalSuccess else NavyPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    DetailRow(strings.englishTerm, selectedStructure.nameEn)
                    DetailRow(strings.arabicTerm, selectedStructure.nameAr ?: "—")
                    DetailRow(strings.anatomicalLocation, if (isArabic) selectedStructure.locationAr else selectedStructure.locationEn)
                    DetailRow(strings.relatedStructures, selectedStructure.relatedStructures.joinToString(" • "))
                    DetailRow(strings.imagingModality, selectedStructure.imagingModalities.joinToString(" • "))

                    // Radiology Appearance Section
                    Surface(
                        color = NavyContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = if (isArabic) "المظهر الإشعاعي (X-Ray / CT / MRI)" else "Radiological Appearance (X-Ray / CT / MRI)",
                                style = MaterialTheme.typography.titleSmall,
                                color = NavyPrimary
                            )
                            Text("• X-Ray: ${if (isArabic) selectedStructure.xrayAppearanceAr else selectedStructure.xrayAppearanceEn}", style = MaterialTheme.typography.bodySmall)
                            Text("• CT: ${if (isArabic) selectedStructure.ctAppearanceAr else selectedStructure.ctAppearanceEn}", style = MaterialTheme.typography.bodySmall)
                            Text("• MRI: ${if (isArabic) selectedStructure.mriAppearanceAr else selectedStructure.mriAppearanceEn}", style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    DetailRow(strings.sourceAttribution, selectedStructure.attribution)
                    DetailRow(strings.originalLicense, "${selectedStructure.license} (${selectedStructure.version})")

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                onOpenLinkedImaging(selectedStructure.linkedTciaCollection, selectedStructure.linkedBodyPartFilter)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("anatomy_view_tcia_btn")
                        ) {
                            Icon(Icons.Filled.MedicalServices, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "TCIA ${selectedStructure.linkedTciaCollection}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(selectedStructure.sourceUrl)))
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = strings.openOriginalSource, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }

    if (showManifestDialog) {
        AlertDialog(
            onDismissRequest = { showManifestDialog = false },
            title = { Text("${strings.assetManifest} (BodyParts3D & Z-Anatomy)") },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        Text(
                            text = "Note: BodyParts3D v4.0 STL meshes load directly at runtime (CC BY-SA 2.1 JP). Z-Anatomy (https://www.z-anatomy.com/, CC BY-SA 4.0) distributes .blend archives requiring offline Blender glTF export and is linked via Source Registry.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    }
                    items(VerifiedAnatomyCatalog.structures) { item ->
                        val st = assetStatusMap[item.id] ?: "on-demand"
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text("${item.id} — ${item.nameEn} (${item.nameAr ?: ""})", style = MaterialTheme.typography.labelLarge, color = NavyPrimary)
                            Text("${item.version} • ${item.license} • Status: $st", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showManifestDialog = false }) { Text(strings.close) }
            }
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
    }
}
