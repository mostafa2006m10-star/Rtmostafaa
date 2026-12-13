package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.AppStrings
import com.example.data.catalog.VerifiedClinicalCatalog
import com.example.data.dicom.ParsedDicom
import com.example.ui.theme.*
import com.example.ui.viewmodel.DicomViewerState
import kotlin.math.roundToInt

@Composable
fun ClinicalTopBar(
    strings: AppStrings,
    language: AppLanguage,
    isOwner: Boolean,
    onToggleLanguage: () -> Unit,
    onOpenSources: () -> Unit,
    onOpenAdmin: (() -> Unit)? = null
) {
    Surface(
        color = NavyPrimary,
        contentColor = Color.White,
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(GoldBright.copy(alpha = 0.16f))
                        .border(1.dp, GoldBright, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Biotech,
                        contentDescription = null,
                        tint = GoldBright,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = strings.brandName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        if (isOwner) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                color = GoldBright,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "OWNER",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NavyPrimary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = strings.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isOwner && onOpenAdmin != null) {
                    IconButton(
                        onClick = onOpenAdmin,
                        modifier = Modifier.testTag("top_bar_admin_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AdminPanelSettings,
                            contentDescription = strings.ownerAdminTitle,
                            tint = GoldBright
                        )
                    }
                }
                IconButton(
                    onClick = onOpenSources,
                    modifier = Modifier.testTag("top_bar_sources_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.VerifiedUser,
                        contentDescription = strings.sourceRegistryTitle,
                        tint = Color.White.copy(alpha = 0.9f)
                    )
                }
                FilledTonalButton(
                    onClick = onToggleLanguage,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = GoldBright,
                        contentColor = NavyPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("language_switch_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Language,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = strings.switchLangLabel,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
fun PacsDicomViewerDialog(
    state: DicomViewerState,
    strings: AppStrings,
    isArabic: Boolean,
    onWindowChange: (Float, Float) -> Unit,
    onToggleInvert: () -> Unit,
    onSliceChange: (Int) -> Unit,
    onOpenOhif: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val study = state.study ?: return
    val context = LocalContext.current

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
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(PacsSurface)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${study.datasetName} • ${study.modality} (${study.bodyRegion})",
                            style = MaterialTheme.typography.titleSmall,
                            color = GoldBright,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = study.seriesDescription,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row {
                        if (study.idcViewerSupported) {
                            TextButton(
                                onClick = { onOpenOhif(study.studyInstanceUid) },
                                modifier = Modifier.testTag("dicom_open_ohif_btn")
                            ) {
                                Text("OHIF", color = GoldBright)
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("dicom_close_btn")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = strings.close, tint = Color.White)
                        }
                    }
                }

                // Interactive Canvas + Metadata Scroll
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DicomImageViewport(
                        parsed = state.parsedDicom,
                        windowWidth = state.windowWidth,
                        windowLevel = state.windowLevel,
                        invert = state.invert,
                        isLoading = state.isLoading,
                        errorMessage = state.errorMessage,
                        onOpenOhif = if (study.idcViewerSupported) {
                            { onOpenOhif(study.studyInstanceUid) }
                        } else null
                    )

                    // Slice Scrubber (when multi-slice series)
                    if (state.sopUids.size > 1) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = PacsSurface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${strings.sliceLabel}: ${state.currentSliceIndex + 1} / ${state.sopUids.size}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = GoldBright
                                    )
                                    Text(
                                        text = state.parsedDicom?.sliceLocation?.takeIf { it.isNotBlank() }?.let { "Loc: $it mm" } ?: "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.7f)
                                    )
                                }
                                Slider(
                                    value = state.currentSliceIndex.toFloat(),
                                    onValueChange = { onSliceChange(it.roundToInt()) },
                                    valueRange = 0f..(state.sopUids.size - 1).toFloat(),
                                    colors = SliderDefaults.colors(
                                        thumbColor = GoldBright,
                                        activeTrackColor = GoldBright
                                    ),
                                    modifier = Modifier.testTag("dicom_slice_slider")
                                )
                            }
                        }
                    }

                    // Window / Level Controls + Presets
                    Card(
                        colors = CardDefaults.cardColors(containerColor = PacsSurface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                VerifiedClinicalCatalog.ctWindowPresets.forEach { preset ->
                                    AssistChip(
                                        onClick = { onWindowChange(preset.width, preset.level) },
                                        label = {
                                            Text(
                                                text = if (isArabic) preset.nameAr else preset.nameEn,
                                                color = Color.White
                                            )
                                        },
                                        colors = AssistChipDefaults.assistChipColors(
                                            containerColor = NavySecondary
                                        )
                                    )
                                }
                                AssistChip(
                                    onClick = onToggleInvert,
                                    label = { Text(strings.invertImage, color = GoldBright) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Filled.Contrast,
                                            contentDescription = null,
                                            tint = GoldBright,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    colors = AssistChipDefaults.assistChipColors(containerColor = NavyPrimary)
                                )
                            }

                            Text(
                                text = "${strings.windowWidth}: ${state.windowWidth.roundToInt()}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                            Slider(
                                value = state.windowWidth.coerceIn(10f, 4000f),
                                onValueChange = { onWindowChange(it, state.windowLevel) },
                                valueRange = 10f..4000f,
                                colors = SliderDefaults.colors(thumbColor = GoldBright, activeTrackColor = GoldBright)
                            )

                            Text(
                                text = "${strings.windowLevel}: ${state.windowLevel.roundToInt()}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                            Slider(
                                value = state.windowLevel.coerceIn(-1200f, 3000f),
                                onValueChange = { onWindowChange(state.windowWidth, it) },
                                valueRange = -1200f..3000f,
                                colors = SliderDefaults.colors(thumbColor = GoldBright, activeTrackColor = GoldBright)
                            )
                        }
                    }

                    // Anonymization Audit & DICOM Metadata
                    state.parsedDicom?.let { parsed ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = PacsSurface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (parsed.anonymizationAudit.passedAudit) Icons.Filled.VerifiedUser else Icons.Filled.Warning,
                                        contentDescription = null,
                                        tint = if (parsed.anonymizationAudit.passedAudit) Color(0xFF4ADE80) else GoldBright,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = strings.anonymizationCheck,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White
                                    )
                                }
                                Text(
                                    text = "PatientID: ${parsed.anonymizationAudit.patientIdTag} • PatientName: ${parsed.anonymizationAudit.patientNameTag} • DOB: ${parsed.anonymizationAudit.patientBirthDateTag}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                                Text(
                                    text = "IdentityRemoved: ${parsed.anonymizationAudit.patientIdentityRemoved} • Method: ${parsed.anonymizationAudit.deidentificationMethod}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.65f)
                                )
                                HorizontalDivider(color = PacsBorder, modifier = Modifier.padding(vertical = 4.dp))
                                Text(
                                    text = strings.dicomMetadata,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = GoldBright
                                )
                                parsed.metadataSummary.forEach { (k, v) ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(k, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.65f))
                                        Text(v, style = MaterialTheme.typography.labelSmall, color = Color.White)
                                    }
                                }
                            }
                        }
                    }

                    // Source Attribution Footer
                    OutlinedButton(
                        onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(study.sourceUrl)))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = GoldBright)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("${study.datasetName} • ${study.license}", color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
fun DicomImageViewport(
    parsed: ParsedDicom?,
    windowWidth: Float,
    windowLevel: Float,
    invert: Boolean,
    isLoading: Boolean,
    errorMessage: String?,
    onOpenOhif: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var viewportSize by remember { mutableStateOf(IntSize(1, 1)) }
    var probeText by remember { mutableStateOf<String?>(null) }

    val renderedBitmap: Bitmap? = remember(parsed, windowWidth, windowLevel, invert) {
        parsed?.renderBitmap(windowWidth, windowLevel, invert)
    }

    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        scale = (scale * zoomChange).coerceIn(1f, 5f)
        offset = if (scale > 1.05f) offset + panChange else Offset.Zero
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(340.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black)
            .border(1.dp, PacsBorder, RoundedCornerShape(14.dp))
            .onSizeChanged { viewportSize = it }
            .transformable(state = transformState)
            .pointerInput(parsed) {
                detectTapGestures(
                    onDoubleTap = {
                        scale = 1f
                        offset = Offset.Zero
                    },
                    onTap = { tapOffset ->
                        if (parsed != null && viewportSize.width > 0 && viewportSize.height > 0) {
                            val nx = tapOffset.x / viewportSize.width
                            val ny = tapOffset.y / viewportSize.height
                            val valHu = parsed.valueAtNormalized(nx, ny)
                            if (valHu != null) {
                                val unit = if (parsed.modality == "CT") "HU" else "px"
                                probeText = "Probe: ${valHu.roundToInt()} $unit"
                            }
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        when {
            isLoading -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = GoldBright)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Fetching DICOM from TCIA...", style = MaterialTheme.typography.bodySmall, color = Color.White)
                }
            }
            errorMessage != null -> {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Filled.CloudOff, contentDescription = null, tint = GoldBright, modifier = Modifier.size(32.dp))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(errorMessage, style = MaterialTheme.typography.bodySmall, color = Color.White)
                    if (onOpenOhif != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(onClick = onOpenOhif) {
                            Text("Open in OHIF Viewer")
                        }
                    }
                }
            }
            parsed != null && parsed.compressed -> {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = GoldBright, modifier = Modifier.size(32.dp))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Compressed DICOM (${parsed.transferSyntaxUid}) — parsed metadata available. Launch OHIF Viewer for JPEG2000/RLE pixel decoding.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White
                    )
                    if (onOpenOhif != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(onClick = onOpenOhif) { Text("Launch OHIF Viewer") }
                    }
                }
            }
            renderedBitmap != null -> {
                Image(
                    bitmap = renderedBitmap.asImageBitmap(),
                    contentDescription = "DICOM Frame ${parsed?.modality}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offset.x,
                            translationY = offset.y
                        )
                )
                // Clinical Corner Overlay
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                ) {
                    Text(
                        text = "${parsed?.modality ?: ""} • ${parsed?.columns}x${parsed?.rows}",
                        style = MaterialTheme.typography.labelSmall,
                        color = GoldBright
                    )
                    Text(
                        text = "WW ${windowWidth.roundToInt()} / WL ${windowLevel.roundToInt()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
                if (probeText != null) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = probeText!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = GoldBright,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun OhifWebViewerDialog(
    studyInstanceUid: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val ohifUrl = "https://viewer.imaging.datacommons.cancer.gov/v3/viewer/?StudyInstanceUIDs=$studyInstanceUid"
    var isLoading by remember { mutableStateOf(true) }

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
                        Text("OHIF DICOM Viewer (NCI IDC)", style = MaterialTheme.typography.titleSmall, color = GoldBright)
                        Text(studyInstanceUid, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Row {
                        IconButton(onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ohifUrl)))
                        }) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open in Browser", tint = GoldBright)
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                }
                if (isLoading) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = GoldBright
                    )
                }
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    isLoading = false
                                }
                            }
                            webChromeClient = WebChromeClient()
                            loadUrl(ohifUrl)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}
