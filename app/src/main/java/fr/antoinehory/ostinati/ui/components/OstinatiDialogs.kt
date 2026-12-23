package fr.antoinehory.ostinati.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import fr.antoinehory.ostinati.R
import fr.antoinehory.ostinati.data.update.InAppUpdateUiState
import fr.antoinehory.ostinati.ui.theme.OstinatiTheme

/**
 * Dialogue générique de confirmation pour toute action destructive irréversible (Lot 9.8).
 */
@Composable
fun DestructiveConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String = stringResource(R.string.action_delete),
    cancelLabel: String = stringResource(R.string.action_cancel),
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title) },
        text = { Text(text = message) },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm()
                    onDismiss()
                },
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) {
                Text(text = confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = cancelLabel)
            }
        }
    )
}

/**
 * Modale Google Play In-App Update (mode Flexible).
 */
@Composable
fun InAppUpdateDialog(
    state: InAppUpdateUiState,
    onStartUpdate: () -> Unit,
    onCompleteUpdate: () -> Unit,
    onDismiss: () -> Unit
) {
    val isDownloaded = state is InAppUpdateUiState.Downloaded
    if (state is InAppUpdateUiState.None) return
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = null,
                tint = OstinatiTheme.accent
            )
        },
        title = {
            Text(
                text = stringResource(
                    if (isDownloaded) R.string.in_app_update_ready_title
                    else R.string.in_app_update_available_title
                )
            )
        },
        text = {
            Text(
                text = stringResource(
                    if (isDownloaded) R.string.in_app_update_ready_msg
                    else R.string.in_app_update_available_msg
                )
            )
        },
        confirmButton = {
            Button(
                onClick = { if (isDownloaded) onCompleteUpdate() else onStartUpdate() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = OstinatiTheme.accent,
                    contentColor = OstinatiTheme.onAccent
                )
            ) {
                Text(
                    text = stringResource(
                        if (isDownloaded) R.string.in_app_update_action_restart
                        else R.string.in_app_update_action_update
                    )
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.in_app_update_action_later))
            }
        }
    )
}

/**
 * Dialogue d'édition des métadonnées d'une partition (Lot 9.7) :
 * Titre, Compositeur/Arrangeur, Groupe/Tag (puces existantes) et Instruments/Sous-titre.
 */
@Composable
fun EditScoreMetadataDialog(
    initialTitle: String,
    initialComposer: String,
    initialGroupTag: String,
    initialInstruments: String,
    existingTags: List<String>,
    onSave: (title: String, composer: String, groupTag: String, instrumentsSummary: String) -> Unit,
    onDismiss: () -> Unit,
    onResetStatsRequested: (() -> Unit)? = null
) {
    var title by remember { mutableStateOf(initialTitle) }
    var composer by remember { mutableStateOf(initialComposer) }
    var groupTag by remember { mutableStateOf(initialGroupTag) }
    var instruments by remember { mutableStateOf(initialInstruments) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.metadata_edit_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.metadata_field_title)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = composer,
                    onValueChange = { composer = it },
                    label = { Text(stringResource(R.string.metadata_field_composer)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = groupTag,
                    onValueChange = { groupTag = it },
                    label = { Text(stringResource(R.string.metadata_field_group)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth()
                )
                if (existingTags.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        existingTags.forEach { tag ->
                            FilterChip(
                                selected = groupTag.equals(tag, ignoreCase = true),
                                onClick = { groupTag = if (groupTag.equals(tag, ignoreCase = true)) "" else tag },
                                label = { Text(tag) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = instruments,
                    onValueChange = { instruments = it },
                    label = { Text(stringResource(R.string.metadata_field_instruments)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (onResetStatsRequested != null) {
                    Spacer(Modifier.height(4.dp))
                    TextButton(
                        onClick = onResetStatsRequested,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text(stringResource(R.string.stats_reset_action))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val clean = title.trim()
                    if (clean.isNotEmpty()) {
                        onSave(clean, composer.trim(), groupTag.trim(), instruments.trim())
                        onDismiss()
                    }
                },
                enabled = title.isNotBlank()
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
