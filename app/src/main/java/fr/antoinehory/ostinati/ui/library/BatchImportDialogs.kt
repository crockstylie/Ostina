package fr.antoinehory.ostinati.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import fr.antoinehory.ostinati.R
import fr.antoinehory.ostinati.domain.storage.BatchImportOptions
import fr.antoinehory.ostinati.domain.storage.BatchImportProgress
import fr.antoinehory.ostinati.domain.storage.BatchImportReport
import fr.antoinehory.ostinati.ui.theme.OstinatiColors

/** Choix rapide entre sélection multiple de fichiers ou import d'un dossier complet SAF. */
@Composable
fun ImportSourceChooserDialog(
    onPickFiles: () -> Unit,
    onPickFolder: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.import_chooser_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    onClick = onPickFiles,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Description, null, tint = OstinatiColors.Limetine)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.import_chooser_files),
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = stringResource(R.string.import_chooser_files_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Surface(
                    onClick = onPickFolder,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.FolderOpen, null, tint = OstinatiColors.Limetine)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.import_chooser_folder),
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = stringResource(R.string.import_chooser_folder_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

/** Options avant le lancement d'un import en lot : tag commun et création d'une Setlist. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BatchImportOptionsDialog(
    fileCount: Int,
    existingTags: List<String>,
    initialGroupTag: String,
    defaultSetlistName: String,
    onConfirm: (BatchImportOptions) -> Unit,
    onDismiss: () -> Unit
) {
    var groupTag by remember(initialGroupTag) { mutableStateOf(initialGroupTag) }
    var createSetlist by remember { mutableStateOf(defaultSetlistName.isNotBlank()) }
    var setlistName by remember(defaultSetlistName) {
        mutableStateOf(defaultSetlistName.ifBlank { initialGroupTag })
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.batch_options_title, fileCount)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.batch_options_group_section),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = OstinatiColors.Limetine
                )
                if (existingTags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        existingTags.take(8).forEach { tag ->
                            FilterChip(
                                selected = groupTag.equals(tag, ignoreCase = true),
                                onClick = {
                                    groupTag = if (groupTag.equals(tag, ignoreCase = true)) "" else tag
                                },
                                label = { Text(tag, maxLines = 1) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = groupTag,
                    onValueChange = { groupTag = it },
                    label = { Text(stringResource(R.string.batch_options_group_new_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            createSetlist = !createSetlist
                            if (createSetlist && setlistName.isBlank()) {
                                setlistName = defaultSetlistName.ifBlank { groupTag }
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = createSetlist,
                        onCheckedChange = {
                            createSetlist = it
                            if (it && setlistName.isBlank()) {
                                setlistName = defaultSetlistName.ifBlank { groupTag }
                            }
                        }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.batch_options_create_setlist),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = stringResource(R.string.batch_options_setlist_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (createSetlist) {
                    OutlinedTextField(
                        value = setlistName,
                        onValueChange = { setlistName = it },
                        label = { Text(stringResource(R.string.batch_options_setlist_name_hint)) },
                        leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        BatchImportOptions(
                            groupTag = groupTag.trim(),
                            createSetlist = createSetlist,
                            setlistName = setlistName.trim()
                        )
                    )
                }
            ) {
                Text(stringResource(R.string.batch_options_start))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

/** Barre de progression `Import X / N…` (non fermable par tap extérieur, bouton Annuler explicite). */
@Composable
fun BatchImportProgressDialog(
    progress: BatchImportProgress,
    onCancel: () -> Unit = {}
) {
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        ),
        title = {
            Text(
                text = if (progress.totalCount <= 0) {
                    stringResource(R.string.batch_scanning_folder)
                } else {
                    stringResource(
                        R.string.batch_progress_title,
                        progress.currentIndex.coerceAtLeast(1),
                        progress.totalCount.coerceAtLeast(1)
                    )
                },
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum")
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (progress.totalCount <= 0) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = OstinatiColors.Limetine
                    )
                } else {
                    LinearProgressIndicator(
                        progress = { progress.fraction },
                        modifier = Modifier.fillMaxWidth(),
                        color = OstinatiColors.Limetine
                    )
                }
                if (progress.currentFileName.isNotBlank()) {
                    Text(
                        text = progress.currentFileName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onCancel) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

/** Rapport récapitulatif consultable en fin d'import en lot. */
@Composable
fun BatchImportReportDialog(
    report: BatchImportReport,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = if (report.errorCount > 0) Icons.Rounded.WarningAmber else Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = if (report.errorCount > 0) MaterialTheme.colorScheme.error else OstinatiColors.Limetine,
                modifier = Modifier.size(28.dp)
            )
        },
        title = { Text(stringResource(R.string.batch_report_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(
                        R.string.batch_report_stats,
                        report.importedCount,
                        report.duplicateCount,
                        report.errorCount
                    ),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    )
                )
                if (report.ignoredCount > 0) {
                    Text(
                        text = stringResource(R.string.batch_report_ignored, report.ignoredCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!report.createdSetlistName.isNullOrBlank()) {
                    Text(
                        text = stringResource(R.string.batch_report_setlist_created, report.createdSetlistName),
                        style = MaterialTheme.typography.bodySmall,
                        color = OstinatiColors.Limetine,
                        fontWeight = FontWeight.Medium
                    )
                }
                if (report.duplicates.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.batch_report_duplicates_header),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    report.duplicates.forEach { d ->
                        Text(
                            text = "• ${d.fileName} (${d.reason})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (report.errors.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.batch_report_errors_header),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold
                    )
                    report.errors.forEach { err ->
                        Text(
                            text = "• ${err.fileName}: ${err.reason}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        }
    )
}
