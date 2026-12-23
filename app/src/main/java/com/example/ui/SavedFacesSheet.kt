package com.example.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.FaceEntity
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedFacesSheet(
    savedFaces: List<FaceEntity>,
    faceThumbnails: Map<Long, String>,
    onDismiss: () -> Unit,
    onRename: (id: Long, name: String, label: String) -> Unit,
    onDelete: (id: Long) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var editingFace by remember { mutableStateOf<FaceEntity?>(null) }
    var deletingFace by remember { mutableStateOf<FaceEntity?>(null) }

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
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            // Centered header with circular close button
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
                        modifier = Modifier.testTag("saved_faces_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = CharcoalInk,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Text(
                        text = stringResource(R.string.title_saved_faces),
                        style = MaterialTheme.typography.titleLarge,
                        color = CharcoalInk
                    )
                    Text(
                        text = "${savedFaces.size} ${if (savedFaces.size == 1) "profile" else "profiles"} stored locally",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (savedFaces.isEmpty()) {
                EmptyFacesCard(onClose = onDismiss)
            } else {
                Text(
                    text = "Registered Profiles",
                    style = MaterialTheme.typography.titleSmall,
                    color = SlateMuted,
                    modifier = Modifier.padding(start = 6.dp, bottom = 10.dp)
                )

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = CardSurface,
                    shadowElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 440.dp)
                ) {
                    LazyColumn(
                        contentPadding = PaddingValues(vertical = 6.dp)
                    ) {
                        items(
                            items = savedFaces,
                            key = { it.id }
                        ) { face ->
                            SavedFaceRow(
                                face = face,
                                thumbnailPath = faceThumbnails[face.id],
                                onEdit = { editingFace = face },
                                onDelete = { deletingFace = face }
                            )
                            if (face.id != savedFaces.last().id) {
                                HorizontalDivider(
                                    color = DividerHairline,
                                    thickness = 0.75.dp,
                                    modifier = Modifier.padding(start = 74.dp, end = 20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    editingFace?.let { face ->
        RenameFaceDialog(
            face = face,
            onDismiss = { editingFace = null },
            onSave = { name, label ->
                onRename(face.id, name, label)
                editingFace = null
            }
        )
    }

    deletingFace?.let { face ->
        AlertDialog(
            onDismissRequest = { deletingFace = null },
            shape = RoundedCornerShape(28.dp),
            containerColor = CardSurface,
            title = {
                Text(
                    text = stringResource(R.string.delete_face_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = CharcoalInk
                )
            },
            text = {
                Text(
                    text = "Remove ${face.name} and their biometric embedding from local storage?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateMuted
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDelete(face.id)
                        deletingFace = null
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DestructiveRedContainer,
                        contentColor = DestructiveRed
                    ),
                    modifier = Modifier.testTag("confirm_delete_face_button")
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { deletingFace = null },
                    shape = CircleShape
                ) {
                    Text(stringResource(R.string.action_cancel), color = SlateMuted)
                }
            }
        )
    }
}

@Composable
private fun SavedFaceRow(
    face: FaceEntity,
    thumbnailPath: String?,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val formattedDate = remember(face.createdAt) {
        SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(face.createdAt))
    }
    val initial = remember(face.name) {
        face.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    }
    val thumbnailBitmap = remember(thumbnailPath) {
        thumbnailPath?.let { path ->
            runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp)
            .testTag("saved_face_row_${face.id}")
    ) {
        Surface(
            shape = CircleShape,
            color = SkyBlueHighlight,
            border = BorderStroke(1.dp, DividerHairline),
            modifier = Modifier.size(48.dp)
        ) {
            if (thumbnailBitmap != null) {
                Image(
                    bitmap = thumbnailBitmap,
                    contentDescription = stringResource(R.string.cd_face_avatar),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.clip(CircleShape)
                )
            } else {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = initial,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = SkyBluePrimary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = face.name,
                style = MaterialTheme.typography.titleMedium,
                color = CharcoalInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val subtitle = buildString {
                if (face.label.isNotBlank()) {
                    append(face.label)
                    append(" · ")
                }
                append(formattedDate)
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${face.embeddingDimension}-dim vector",
                style = MaterialTheme.typography.labelSmall,
                color = SkyBluePrimary.copy(alpha = 0.85f),
                modifier = Modifier.padding(top = 2.dp)
            )
        }

        IconButton(
            onClick = onEdit,
            modifier = Modifier.testTag("edit_face_button_${face.id}")
        ) {
            Icon(
                imageVector = Icons.Outlined.Edit,
                contentDescription = stringResource(R.string.action_rename),
                tint = SlateMuted,
                modifier = Modifier.size(20.dp)
            )
        }

        IconButton(
            onClick = onDelete,
            modifier = Modifier.testTag("delete_face_button_${face.id}")
        ) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = stringResource(R.string.action_delete),
                tint = DestructiveRed,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun EmptyFacesCard(onClose: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = CardSurface,
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 28.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_face_scan_hero_1797839597297),
                contentDescription = stringResource(R.string.cd_hero_illustration),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .height(160.dp)
                    .clip(RoundedCornerShape(24.dp))
            )
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.empty_faces_title),
                style = MaterialTheme.typography.titleLarge,
                color = CharcoalInk,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.empty_faces_body),
                style = MaterialTheme.typography.bodyMedium,
                color = SlateMuted,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = onClose,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = SkyBlueContainer,
                    contentColor = CharcoalInk
                ),
                contentPadding = PaddingValues(horizontal = 28.dp, vertical = 14.dp),
                modifier = Modifier.testTag("empty_faces_scan_button")
            ) {
                Text(
                    text = stringResource(R.string.action_scan_now),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun RenameFaceDialog(
    face: FaceEntity,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var name by remember(face.id) { mutableStateOf(face.name) }
    var label by remember(face.id) { mutableStateOf(face.label) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = CardSurface,
        title = {
            Text(
                text = stringResource(R.string.rename_dialog_title),
                style = MaterialTheme.typography.titleLarge,
                color = CharcoalInk
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.register_name_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SkyBluePrimary,
                        unfocusedBorderColor = DividerHairline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rename_name_input")
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text(stringResource(R.string.register_label_optional)) },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SkyBluePrimary,
                        unfocusedBorderColor = DividerHairline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rename_label_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, label) },
                enabled = name.trim().isNotEmpty(),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = SkyBlueContainer,
                    contentColor = CharcoalInk
                ),
                modifier = Modifier.testTag("rename_confirm_button")
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shape = CircleShape) {
                Text(stringResource(R.string.action_cancel), color = SlateMuted)
            }
        }
    )
}
