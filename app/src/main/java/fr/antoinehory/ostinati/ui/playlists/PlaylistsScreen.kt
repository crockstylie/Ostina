package fr.antoinehory.ostinati.ui.playlists

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.antoinehory.ostinati.R
import fr.antoinehory.ostinati.domain.model.LibraryScore
import fr.antoinehory.ostinati.domain.model.ScoreSummaryCalculator
import fr.antoinehory.ostinati.domain.model.Setlist
import fr.antoinehory.ostinati.ui.components.DestructiveConfirmDialog
import fr.antoinehory.ostinati.ui.library.LibraryUiState
import fr.antoinehory.ostinati.ui.theme.OstinatiColors

/**
 * Écran Setlists / Playlists aligné sur `UI_UX_SPEC.md` §2.3.
 * Permet la création, réorganisation, duplication, export `.ostinati` et lancement sur pupitre.
 */
@Composable
fun PlaylistsScreen(
    uiState: LibraryUiState,
    onGroupSelected: (String?) -> Unit,
    onCreatePlaylist: (name: String, groupTag: String, scoreIds: List<String>) -> Unit,
    onRenamePlaylist: (playlistId: String, name: String, groupTag: String) -> Unit,
    onDuplicatePlaylist: (String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onUpdatePlaylistOrder: (playlistId: String, orderedScoreIds: List<String>) -> Unit,
    onExportPlaylist: (Setlist) -> Unit,
    onLaunchSetlist: (Setlist) -> Unit,
    modifier: Modifier = Modifier,
    onLaunchSetlistAtIndex: (Setlist, Int) -> Unit = { s, _ -> onLaunchSetlist(s) },
    listState: LazyListState = rememberLazyListState()
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var managingSetlist by remember { mutableStateOf<Setlist?>(null) }
    var renamingSetlist by remember { mutableStateOf<Setlist?>(null) }
    var detailSetlist by remember { mutableStateOf<Setlist?>(null) }
    var setlistPendingDelete by remember { mutableStateOf<Setlist?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.playlists_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Surface(
                onClick = { showCreateDialog = true },
                shape = CircleShape,
                color = OstinatiColors.Limetine,
                contentColor = OstinatiColors.Obsidian
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(
                        text = stringResource(R.string.playlists_new),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (uiState.groupTags.isNotEmpty()) {
            val chipTags = listOf<String?>(null) + uiState.groupTags
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                chipTags.forEach { tag ->
                    val selected = uiState.selectedPlaylistGroupTag == tag
                    FilterChip(
                        selected = selected,
                        onClick = { onGroupSelected(tag) },
                        label = {
                            Text(
                                text = tag ?: stringResource(R.string.library_filter_all),
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            )
                        },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = OstinatiColors.Limetine,
                            selectedLabelColor = OstinatiColors.Obsidian
                        )
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }

        if (uiState.filteredSetlists.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = null,
                        tint = OstinatiColors.Limetine,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = stringResource(R.string.playlists_empty_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = stringResource(R.string.playlists_empty_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(items = uiState.filteredSetlists, key = { it.id }) { setlist ->
                    SetlistCard(
                        setlist = setlist,
                        onCardClick = { detailSetlist = setlist },
                        onLaunch = { onLaunchSetlist(setlist) },
                        onManage = { managingSetlist = setlist },
                        onRename = { renamingSetlist = setlist },
                        onDuplicate = { onDuplicatePlaylist(setlist.id) },
                        onExport = { onExportPlaylist(setlist) },
                        onDelete = { setlistPendingDelete = setlist }
                    )
                }
            }
        }
    }

    detailSetlist?.let { current ->
        val fresh = uiState.setlists.firstOrNull { it.id == current.id } ?: current
        SetlistDetailSheet(
            setlist = fresh,
            onDismiss = { detailSetlist = null },
            onManage = {
                detailSetlist = null
                managingSetlist = fresh
            },
            onLaunchAll = {
                detailSetlist = null
                onLaunchSetlist(fresh)
            },
            onLaunchAtIndex = { idx ->
                detailSetlist = null
                onLaunchSetlistAtIndex(fresh, idx)
            }
        )
    }

    if (showCreateDialog) {
        CreateSetlistDialog(
            availableScores = uiState.allScores,
            existingTags = uiState.groupTags,
            initialGroupTag = uiState.selectedPlaylistGroupTag.orEmpty(),
            onDismiss = { showCreateDialog = false },
            onCreate = { name, group, ids ->
                onCreatePlaylist(name, group, ids)
                showCreateDialog = false
            }
        )
    }

    managingSetlist?.let { current ->
        val fresh = uiState.setlists.firstOrNull { it.id == current.id } ?: current
        ManageSetlistDialog(
            setlist = fresh,
            allScores = uiState.allScores,
            onDismiss = { managingSetlist = null },
            onSaveOrder = { orderedIds ->
                onUpdatePlaylistOrder(fresh.id, orderedIds)
                managingSetlist = null
            }
        )
    }

    renamingSetlist?.let { target ->
        var nameText by remember(target.id) { mutableStateOf(target.name) }
        var groupText by remember(target.id) { mutableStateOf(target.groupTag) }
        AlertDialog(
            onDismissRequest = { renamingSetlist = null },
            title = { Text(stringResource(R.string.playlists_rename_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = nameText,
                        onValueChange = { nameText = it },
                        label = { Text(stringResource(R.string.playlists_name_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = groupText,
                        onValueChange = { groupText = it },
                        label = { Text(stringResource(R.string.library_group_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = nameText.isNotBlank(),
                    onClick = {
                        onRenamePlaylist(target.id, nameText.trim(), groupText.trim())
                        renamingSetlist = null
                    }
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingSetlist = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    setlistPendingDelete?.let { pl ->
        DestructiveConfirmDialog(
            title = stringResource(R.string.confirm_delete_setlist_title),
            message = stringResource(R.string.confirm_delete_setlist_msg, pl.name),
            onConfirm = { onDeletePlaylist(pl.id) },
            onDismiss = { setlistPendingDelete = null }
        )
    }
}

@Composable
private fun SetlistCard(
    setlist: Setlist,
    onCardClick: () -> Unit,
    onLaunch: () -> Unit,
    onManage: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onCardClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    if (setlist.groupTag.isNotBlank()) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = setlist.groupTag,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    Text(
                        text = setlist.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(
                            R.string.playlists_meta,
                            setlist.scoreCount,
                            ScoreSummaryCalculator.formatEstimatedDuration(setlist.totalDurationSec)
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.playlists_manage)) },
                            leadingIcon = { Icon(Icons.Rounded.Tune, null) },
                            onClick = {
                                menuExpanded = false
                                onManage()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.playlists_rename)) },
                            leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                            onClick = {
                                menuExpanded = false
                                onRename()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.playlists_duplicate)) },
                            leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) },
                            onClick = {
                                menuExpanded = false
                                onDuplicate()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.library_export_ostinati)) },
                            leadingIcon = { Icon(Icons.Rounded.Share, null) },
                            onClick = {
                                menuExpanded = false
                                onExport()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.playlists_delete)) },
                            leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                }
            }

            // Aperçu numéroté des 3 premiers titres
            if (setlist.items.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    setlist.items.take(3).forEachIndexed { idx, item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${idx + 1}.",
                                style = MaterialTheme.typography.labelSmall,
                                color = OstinatiColors.Limetine,
                                modifier = Modifier.width(18.dp)
                            )
                            Text(
                                text = item.score.title,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    if (setlist.items.size > 3) {
                        Text(
                            text = "+ ${setlist.items.size - 3}…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 26.dp)
                        )
                    }
                }
            }

            Button(
                onClick = onLaunch,
                enabled = setlist.items.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = OstinatiColors.Limetine,
                    contentColor = OstinatiColors.Obsidian
                )
            ) {
                Text(
                    text = stringResource(R.string.playlists_launch_stand),
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateSetlistDialog(
    availableScores: List<LibraryScore>,
    existingTags: List<String>,
    initialGroupTag: String,
    onDismiss: () -> Unit,
    onCreate: (name: String, groupTag: String, scoreIds: List<String>) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var groupTag by remember(initialGroupTag) { mutableStateOf(initialGroupTag) }
    val selectedIds = remember { mutableStateListOf<String>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.playlists_new)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.playlists_name_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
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
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (availableScores.isNotEmpty()) {
                    HorizontalDivider()
                    availableScores.forEach { score ->
                        val checked = score.id in selectedIds
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    if (it) selectedIds.add(score.id) else selectedIds.remove(score.id)
                                }
                            )
                            Text(
                                text = score.title,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(name, groupTag, selectedIds.toList()) },
                enabled = name.isNotBlank()
            ) {
                Text(stringResource(R.string.create))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
private fun ManageSetlistDialog(
    setlist: Setlist,
    allScores: List<LibraryScore>,
    onDismiss: () -> Unit,
    onSaveOrder: (List<String>) -> Unit
) {
    val orderedIds = remember(setlist.id) {
        mutableStateListOf<String>().apply {
            addAll(setlist.items.map { it.scoreId })
        }
    }
    val scoreById = remember(allScores) { allScores.associateBy { it.id } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(setlist.name) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                orderedIds.forEachIndexed { idx, scoreId ->
                    val title = scoreById[scoreId]?.title ?: scoreId
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${idx + 1}. $title",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                enabled = idx > 0,
                                onClick = {
                                    val moved = orderedIds.removeAt(idx)
                                    orderedIds.add(idx - 1, moved)
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, stringResource(R.string.playlists_move_up), modifier = Modifier.size(16.dp))
                            }
                            IconButton(
                                enabled = idx < orderedIds.lastIndex,
                                onClick = {
                                    val moved = orderedIds.removeAt(idx)
                                    orderedIds.add(idx + 1, moved)
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.ArrowDownward, stringResource(R.string.playlists_move_down), modifier = Modifier.size(16.dp))
                            }
                            IconButton(
                                onClick = { orderedIds.removeAt(idx) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.Delete, stringResource(R.string.playlists_remove_item), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                val missing = allScores.filter { it.id !in orderedIds }
                if (missing.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        text = stringResource(R.string.playlists_add_scores),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    missing.forEach { score ->
                        TextButton(
                            onClick = { orderedIds.add(score.id) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(score.title, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSaveOrder(orderedIds.toList()) }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SetlistDetailSheet(
    setlist: Setlist,
    onDismiss: () -> Unit,
    onManage: () -> Unit,
    onLaunchAll: () -> Unit,
    onLaunchAtIndex: (Int) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            // En-tête de la setlist
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (setlist.groupTag.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = OstinatiColors.Limetine.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = setlist.groupTag,
                                style = MaterialTheme.typography.labelSmall,
                                color = OstinatiColors.Limetine,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = setlist.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(
                            R.string.playlists_tracks_count,
                            setlist.items.size
                        ),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onManage) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = stringResource(R.string.playlists_manage),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            // Liste scrollable des morceaux
            if (setlist.items.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.playlists_empty_title),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    itemsIndexed(items = setlist.items, key = { idx, item -> "${item.score.id}_$idx" }) { index, item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onLaunchAtIndex(index) }
                                .padding(horizontal = 8.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "${index + 1}",
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                color = OstinatiColors.Limetine,
                                modifier = Modifier.width(24.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.score.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (item.score.composer.isNotBlank()) {
                                    Text(
                                        text = item.score.composer,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bouton CTA fixe en bas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                Button(
                    onClick = onLaunchAll,
                    enabled = setlist.items.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = OstinatiColors.Limetine,
                        contentColor = OstinatiColors.Obsidian
                    )
                ) {
                    Text(
                        text = stringResource(R.string.playlists_launch_stand),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
