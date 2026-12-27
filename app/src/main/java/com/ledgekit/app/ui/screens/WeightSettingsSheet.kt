package com.ledgekit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.WeightImportMode
import com.ledgekit.app.ui.components.LedgeKitButtonShape
import com.ledgekit.app.ui.components.ledgeKitOutlinedButtonColors
import com.ledgekit.app.ui.components.ledgeKitPrimaryButtonColors
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import com.ledgekit.app.ui.components.ledgeKitSwitchColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WeightSettingsSheet(
    selectedPerson: String,
    existingEntryCount: Int,
    importMode: WeightImportMode,
    includeInBackup: Boolean,
    accent: Color,
    onSelectImportMode: (WeightImportMode) -> Unit,
    onImportFileClick: () -> Unit,
    onExportCsvClick: () -> Unit,
    onExportExcelClick: () -> Unit,
    onExportJsonClick: () -> Unit,
    onToggleIncludeInBackup: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = cs.surfacePrimary,
        contentColor = cs.textPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = cs.borderTertiary) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "My Weight Settings",
                    color = cs.textPrimary,
                    fontSize = LedgeKitTextStyles.Title1.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Import, export, and LedgeKit full backup options",
                    color = cs.textSecondary,
                    fontSize = LedgeKitTextStyles.Caption5.fontSize
                )
            }

            // 1. Import Section (CSV / Excel / JSON + Add vs Replace)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = cs.surfacePrimarySubtle,
                border = BorderStroke(1.dp, cs.borderPrimary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Upload,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Import weight data",
                            color = cs.textPrimary,
                            fontSize = LedgeKitTextStyles.Body3.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Text(
                        text = "Supports CSV (Date,Weight,Note or Date,Person,Weight,Note), Excel (.xlsx), and LedgeKit JSON.",
                        color = cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize
                    )

                    // Add vs Replace Segmented Switcher
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cs.surfaceSecondary,
                        border = BorderStroke(1.dp, cs.borderPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val isAdd = importMode == WeightImportMode.ADD
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isAdd) accent else cs.surfaceSecondary,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clickable { onSelectImportMode(WeightImportMode.ADD) }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "Add (Merge)",
                                        color = if (isAdd) CoreColors.Grayscale00 else cs.textSecondary,
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (!isAdd) cs.actionError else cs.surfaceSecondary,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clickable { onSelectImportMode(WeightImportMode.REPLACE) }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "Replace all",
                                        color = if (!isAdd) CoreColors.Grayscale00 else cs.textSecondary,
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    if (importMode == WeightImportMode.REPLACE) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = cs.surfaceErrorSubtle,
                            border = BorderStroke(1.dp, cs.borderError),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.WarningAmber,
                                    contentDescription = null,
                                    tint = cs.textError,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Replace will completely remove $existingEntryCount existing " +
                                        "${if (existingEntryCount == 1) "entry" else "entries"} for \"$selectedPerson\" " +
                                        "and replace them with the imported file.",
                                    color = cs.textError,
                                    fontSize = LedgeKitTextStyles.Micro.fontSize
                                )
                            }
                        }
                    }

                    Button(
                        onClick = onImportFileClick,
                        shape = LedgeKitButtonShape,
                        colors = if (importMode == WeightImportMode.REPLACE) {
                            ButtonDefaults.buttonColors(
                                containerColor = cs.actionError,
                                contentColor = CoreColors.Grayscale00
                            )
                        } else {
                            ledgeKitPrimaryButtonColors()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Upload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (importMode == WeightImportMode.REPLACE) {
                                "Pick CSV / Excel / JSON to Replace"
                            } else {
                                "Pick CSV / Excel / JSON to Add"
                            },
                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // 2. Export Section (CSV / Excel / JSON)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = cs.surfacePrimarySubtle,
                border = BorderStroke(1.dp, cs.borderPrimary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Export weight data",
                            color = cs.textPrimary,
                            fontSize = LedgeKitTextStyles.Body3.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onExportCsvClick,
                            shape = LedgeKitButtonShape,
                            colors = ledgeKitOutlinedButtonColors(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("CSV", fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = onExportExcelClick,
                            shape = LedgeKitButtonShape,
                            colors = ledgeKitOutlinedButtonColors(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Excel", fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = onExportJsonClick,
                            shape = LedgeKitButtonShape,
                            colors = ledgeKitOutlinedButtonColors(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("JSON", fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // 3. Include in LedgeKit Full Backup Data File
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = cs.surfacePrimarySubtle,
                border = BorderStroke(1.dp, cs.borderPrimary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Include in LedgeKit data file",
                            color = cs.textPrimary,
                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Bundle profiles & weight logs inside full LedgeKit JSON & Drive backups.",
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Micro.fontSize
                        )
                    }
                    Switch(
                        checked = includeInBackup,
                        onCheckedChange = onToggleIncludeInBackup,
                        colors = ledgeKitSwitchColors()
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}
