package com.ledgekit.app.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.ledgekit.app.data.HolidayEntry
import com.ledgekit.app.data.HolidayStore
import com.ledgekit.app.data.HolidayType
import com.ledgekit.app.data.OcrPositionedLine
import com.ledgekit.app.ui.components.LedgeKitButtonShape
import com.ledgekit.app.ui.components.ledgeKitCheckboxColors
import com.ledgekit.app.ui.components.ledgeKitOutlinedButtonColors
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

private data class HolidayImportCandidate(
    val entry: HolidayEntry,
    val selected: Boolean,
    val isDuplicate: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HolidayPngImportSheet(
    existingDates: Set<String>,
    defaultYear: Int = LocalDate.now().year,
    onDismiss: () -> Unit,
    onImport: (List<HolidayEntry>) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cs = LedgeKitDesign.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var isScanning by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var candidates by remember { mutableStateOf<List<HolidayImportCandidate>>(emptyList()) }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isScanning = true
        statusMessage = null
        scope.launch {
            val extracted = extractHolidaysFromImageUri(context, uri, defaultYear)
            isScanning = false
            if (extracted.isEmpty()) {
                statusMessage = "No holiday dates detected in this image. Try a sharper holiday list PNG."
            } else {
                candidates = extracted.map { entry ->
                    val dup = entry.dateIso in existingDates
                    HolidayImportCandidate(entry = entry, selected = !dup, isDuplicate = dup)
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = cs.surfacePrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (candidates.isEmpty()) "Import Holiday List PNG" else "Review Extracted Holidays",
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Heading6.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (candidates.isEmpty()) {
                            "On-device OCR reads dates & holiday names privately"
                        } else {
                            "Found ${candidates.size} entries — toggle before importing"
                        },
                        color = cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Micro.fontSize
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = cs.textSecondary)
                }
            }

            if (isScanning) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(color = CoreColors.Primary500, modifier = Modifier.size(30.dp))
                    Text(
                        text = "Scanning holiday image on-device…",
                        color = cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Body6.fontSize
                    )
                }
            } else if (candidates.isEmpty()) {
                HolidayPngUploadContent(
                    statusMessage = statusMessage,
                    onPickImage = { imagePickerLauncher.launch("image/*") },
                    onLoadSample = {
                        candidates = HolidayStore.sample2027Holidays().map { entry ->
                            val dup = entry.dateIso in existingDates
                            HolidayImportCandidate(entry = entry, selected = !dup, isDuplicate = dup)
                        }
                    }
                )
            } else {
                HolidayPngReviewContent(
                    candidates = candidates,
                    onToggleSelect = { idx ->
                        candidates = candidates.mapIndexed { i, item ->
                            if (i == idx) item.copy(selected = !item.selected) else item
                        }
                    },
                    onToggleType = { idx ->
                        candidates = candidates.mapIndexed { i, item ->
                            if (i == idx) {
                                val nextType = if (item.entry.type == HolidayType.OFFICIAL) {
                                    HolidayType.OPTIONAL
                                } else {
                                    HolidayType.OFFICIAL
                                }
                                item.copy(entry = item.entry.copy(type = nextType))
                            } else {
                                item
                            }
                        }
                    },
                    onPickAnother = {
                        candidates = emptyList()
                        statusMessage = null
                    },
                    onConfirm = {
                        onImport(candidates.filter { it.selected }.map { it.entry })
                    }
                )
            }
        }
    }
}

@Composable
private fun HolidayPngUploadContent(
    statusMessage: String?,
    onPickImage: () -> Unit,
    onLoadSample: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = cs.surfaceSecondary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPickImage)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 24.dp, horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Image,
                contentDescription = null,
                tint = CoreColors.Primary500,
                modifier = Modifier.size(34.dp)
            )
            Text(
                text = "Choose Holiday PNG / Screenshot",
                color = cs.textPrimary,
                fontSize = LedgeKitTextStyles.Body5.fontSize,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Company circular, HR list, or calendar screenshot",
                color = cs.textSecondary,
                fontSize = LedgeKitTextStyles.Micro.fontSize
            )
        }
    }

    if (!statusMessage.isNullOrBlank()) {
        Text(
            text = statusMessage,
            color = cs.textError,
            fontSize = LedgeKitTextStyles.Micro.fontSize,
            fontWeight = FontWeight.Medium
        )
    }

    OutlinedButton(
        onClick = onLoadSample,
        shape = LedgeKitButtonShape,
        colors = ledgeKitOutlinedButtonColors(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text("Load Sample 2027 Holiday List", fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun HolidayPngReviewContent(
    candidates: List<HolidayImportCandidate>,
    onToggleSelect: (Int) -> Unit,
    onToggleType: (Int) -> Unit,
    onPickAnother: () -> Unit,
    onConfirm: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    val selectedCount = candidates.count { it.selected }

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 320.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(candidates, key = { idx, c -> "${c.entry.dateIso}_$idx" }) { idx, item ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = cs.surfaceSecondary,
                border = BorderStroke(0.8.dp, cs.borderPrimary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(
                        checked = item.selected,
                        onCheckedChange = { onToggleSelect(idx) },
                        colors = ledgeKitCheckboxColors()
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.entry.name,
                            color = cs.textPrimary,
                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = buildString {
                            append(HolidayStore.formatFullDate(item.entry.dateIso))
                            if (item.isDuplicate) append(" · Already exists")
                        }
                        Text(
                            text = subtitle,
                            color = if (item.isDuplicate) cs.textWarning else cs.textSecondary,
                            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (item.entry.type == HolidayType.OFFICIAL) {
                            cs.surfaceSuccessSubtle
                        } else {
                            cs.surfaceWarningSubtle
                        },
                        modifier = Modifier.clickable { onToggleType(idx) }
                    ) {
                        Text(
                            text = item.entry.type.label,
                            color = if (item.entry.type == HolidayType.OFFICIAL) {
                                cs.textSuccess
                            } else {
                                cs.textWarning
                            },
                            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(4.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedButton(
            onClick = onPickAnother,
            shape = LedgeKitButtonShape,
            colors = ledgeKitOutlinedButtonColors(),
            modifier = Modifier.weight(1f)
        ) {
            Text("Back")
        }
        Button(
            onClick = onConfirm,
            enabled = selectedCount > 0,
            shape = LedgeKitButtonShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = CoreColors.Primary500,
                contentColor = CoreColors.Grayscale00
            ),
            modifier = Modifier.weight(1.4f)
        ) {
            Text("Import ($selectedCount)", fontWeight = FontWeight.SemiBold)
        }
    }
}

private suspend fun extractHolidaysFromImageUri(
    context: Context,
    uri: Uri,
    defaultYear: Int
): List<HolidayEntry> = withContext(Dispatchers.IO) {
    runCatching {
        val image = InputImage.fromFilePath(context, uri)
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val visionText = Tasks.await(recognizer.process(image))
            val positionedLines = visionText.textBlocks.flatMap { block ->
                block.lines.mapNotNull { line ->
                    val box = line.boundingBox ?: return@mapNotNull null
                    OcrPositionedLine(
                        text = line.text,
                        left = box.left,
                        top = box.top,
                        right = box.right,
                        bottom = box.bottom,
                        angleDeg = line.angle
                    )
                }
            }
            HolidayStore.parseHolidayLinesFromPositionedOcr(
                lines = positionedLines,
                rawFallbackText = visionText.text,
                defaultYear = defaultYear
            )
        } finally {
            recognizer.close()
        }
    }.getOrDefault(emptyList())
}
