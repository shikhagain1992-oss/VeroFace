package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AcceleratorMode
import com.example.data.DetectionMode
import com.example.data.MAX_SIMILARITY_THRESHOLD
import com.example.data.MIN_SIMILARITY_THRESHOLD
import com.example.data.ScannerSettings
import com.example.ui.theme.AppBackground
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalInk
import com.example.ui.theme.DestructiveRed
import com.example.ui.theme.DestructiveRedContainer
import com.example.ui.theme.DividerHairline
import com.example.ui.theme.SkyBlueContainer
import com.example.ui.theme.SkyBlueHighlight
import com.example.ui.theme.SkyBluePrimary
import com.example.ui.theme.SlateMuted
import com.example.ui.theme.VerifiedGreen
import com.example.viewmodel.ModelStatus
import kotlin.math.roundToInt

/**
 * Airy grouped Settings Sheet strictly mirroring the reference aesthetic:
 * soft #F4F6F9 surface, muted section headers, single white 24.dp grouped cards
 * with leading icons, titles, right-aligned current values, and subtle chevrons.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    settings: ScannerSettings,
    savedFacesCount: Int,
    modelStatus: ModelStatus,
    onDismiss: () -> Unit,
    onToggleCamera: () -> Unit,
    onThresholdChange: (Float) -> Unit,
    onDetectionModeChange: (DetectionMode) -> Unit,
    onAcceleratorModeChange: (AcceleratorMode) -> Unit,
    onHapticsChange: (Boolean) -> Unit,
    onOpenModelGuide: () -> Unit,
    onClearAllData: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showModePicker by remember { mutableStateOf(false) }
    var showAcceleratorPicker by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = AppBackground,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 4.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(DividerHairline)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            // Centered title bar with circular close button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = CardSurface,
                    shadowElevation = 1.dp,
                    border = BorderStroke(1.dp, DividerHairline),
                    modifier = Modifier.align(Alignment.CenterStart)
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("settings_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = CharcoalInk,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.title_settings),
                    style = MaterialTheme.typography.titleLarge,
                    color = CharcoalInk,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Section 1: Recognition & Performance
            SectionHeader(text = stringResource(R.string.section_detection))
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = CardSurface,
                shadowElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    // Similarity Threshold slider row
                    val percent = (settings.similarityThreshold * 100f).roundToInt()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            LeadingIconBadge(Icons.Rounded.Tune)
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.setting_threshold),
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                    color = CharcoalInk
                                )
                                Text(
                                    text = "Cosine similarity cutoff",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateMuted
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = SkyBlueHighlight
                            ) {
                                Text(
                                    text = "$percent%",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = SkyBluePrimary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Slider(
                            value = settings.similarityThreshold,
                            onValueChange = onThresholdChange,
                            valueRange = MIN_SIMILARITY_THRESHOLD..MAX_SIMILARITY_THRESHOLD,
                            colors = SliderDefaults.colors(
                                thumbColor = SkyBluePrimary,
                                activeTrackColor = SkyBluePrimary,
                                inactiveTrackColor = SkyBlueHighlight
                            ),
                            modifier = Modifier.testTag("threshold_slider")
                        )
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Flexible (45%)", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                            Text("Strict (90%)", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                        }
                    }

                    SettingsDivider()

                    SettingsRowItem(
                        icon = Icons.Rounded.Speed,
                        title = stringResource(R.string.setting_detection_mode),
                        value = settings.detectionMode.displayName,
                        onClick = { showModePicker = true },
                        testTag = "setting_detection_mode_row"
                    )

                    SettingsDivider()

                    SettingsRowItem(
                        icon = Icons.Rounded.Memory,
                        title = stringResource(R.string.setting_accelerator),
                        value = settings.acceleratorMode.displayName,
                        onClick = { showAcceleratorPicker = true },
                        testTag = "setting_accelerator_row"
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Section 2: Camera & Hardware
            SectionHeader(text = stringResource(R.string.section_camera))
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = CardSurface,
                shadowElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    SettingsRowItem(
                        icon = Icons.Rounded.Cameraswitch,
                        title = stringResource(R.string.setting_camera_lens),
                        value = if (settings.useFrontCamera) "Front" else "Back",
                        onClick = onToggleCamera,
                        testTag = "setting_camera_lens_row"
                    )

                    SettingsDivider()

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 12.dp)
                    ) {
                        LeadingIconBadge(Icons.Rounded.Vibration)
                        Spacer(modifier = Modifier.width(14.dp))
                        Text(
                            text = stringResource(R.string.setting_haptics),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = CharcoalInk,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = settings.hapticsEnabled,
                            onCheckedChange = onHapticsChange,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = CardSurface,
                                checkedTrackColor = SkyBluePrimary,
                                uncheckedThumbColor = CardSurface,
                                uncheckedTrackColor = DividerHairline,
                                uncheckedBorderColor = Color.Transparent
                            ),
                            modifier = Modifier.testTag("setting_haptics_switch")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Section 3: Local Data & Models
            SectionHeader(text = stringResource(R.string.section_storage))
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = CardSurface,
                shadowElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    SettingsRowItem(
                        icon = Icons.Rounded.ViewInAr,
                        title = stringResource(R.string.setting_model_status),
                        value = if (modelStatus.allModelsReady) {
                            "Ready (${modelStatus.detectorDelegate})"
                        } else {
                            "Checking"
                        },
                        valueColor = if (modelStatus.allModelsReady) VerifiedGreen else SkyBluePrimary,
                        onClick = onOpenModelGuide,
                        testTag = "setting_model_status_row"
                    )

                    SettingsDivider()

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = savedFacesCount > 0) { showClearDialog = true }
                            .padding(horizontal = 18.dp, vertical = 14.dp)
                            .testTag("setting_clear_all_row")
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (savedFacesCount > 0) DestructiveRedContainer else AppBackground,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteForever,
                                    contentDescription = null,
                                    tint = if (savedFacesCount > 0) DestructiveRed else SlateMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Text(
                            text = stringResource(R.string.action_clear_all),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = if (savedFacesCount > 0) DestructiveRed else SlateMuted,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "$savedFacesCount saved",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SlateMuted
                        )
                    }
                }
            }
        }
    }

    if (showModePicker) {
        OptionPickerDialog(
            title = stringResource(R.string.setting_detection_mode),
            options = DetectionMode.entries.map { Triple(it, it.displayName, it.description) },
            selected = settings.detectionMode,
            onSelect = {
                onDetectionModeChange(it)
                showModePicker = false
            },
            onDismiss = { showModePicker = false }
        )
    }

    if (showAcceleratorPicker) {
        OptionPickerDialog(
            title = stringResource(R.string.setting_accelerator),
            options = AcceleratorMode.entries.map { Triple(it, it.displayName, it.description) },
            selected = settings.acceleratorMode,
            onSelect = {
                onAcceleratorModeChange(it)
                showAcceleratorPicker = false
            },
            onDismiss = { showAcceleratorPicker = false }
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            shape = RoundedCornerShape(28.dp),
            containerColor = CardSurface,
            title = {
                Text(
                    text = stringResource(R.string.clear_all_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = CharcoalInk
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.clear_all_dialog_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateMuted
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearAllData()
                        showClearDialog = false
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DestructiveRedContainer,
                        contentColor = DestructiveRed
                    ),
                    modifier = Modifier.testTag("confirm_clear_all_button")
                ) {
                    Text(stringResource(R.string.action_clear_all))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }, shape = CircleShape) {
                    Text(stringResource(R.string.action_cancel), color = SlateMuted)
                }
            }
        )
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = SlateMuted,
        modifier = Modifier.padding(start = 8.dp, bottom = 10.dp)
    )
}

@Composable
private fun LeadingIconBadge(icon: ImageVector) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = SkyBlueHighlight,
        modifier = Modifier.size(38.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = SkyBluePrimary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        color = DividerHairline,
        thickness = 0.75.dp,
        modifier = Modifier.padding(start = 70.dp, end = 18.dp)
    )
}

@Composable
private fun SettingsRowItem(
    icon: ImageVector,
    title: String,
    value: String,
    valueColor: Color = SlateMuted,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp)
            .testTag(testTag)
    ) {
        LeadingIconBadge(icon)
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = CharcoalInk,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = valueColor
        )
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = stringResource(R.string.cd_chevron),
            tint = SlateMuted,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun <T> OptionPickerDialog(
    title: String,
    options: List<Triple<T, String, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = CardSurface,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = CharcoalInk
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { (item, label, subtitle) ->
                    val isSelected = item == selected
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (isSelected) SkyBlueHighlight else AppBackground,
                        border = if (isSelected) BorderStroke(1.dp, SkyBlueContainer) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(item) }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = CharcoalInk
                                )
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateMuted
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = SkyBluePrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, shape = CircleShape) {
                Text(stringResource(R.string.action_close), color = SkyBluePrimary)
            }
        }
    )
}
