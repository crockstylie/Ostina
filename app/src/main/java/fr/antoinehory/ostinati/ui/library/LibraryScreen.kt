package fr.antoinehory.ostinati.ui.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.antoinehory.ostinati.R
import fr.antoinehory.ostinati.domain.model.LibraryScore
import fr.antoinehory.ostinati.domain.model.LibrarySortMode
import fr.antoinehory.ostinati.domain.model.ScoreSummaryCalculator
import fr.antoinehory.ostinati.domain.model.Setlist
import fr.antoinehory.ostinati.ui.components.DestructiveConfirmDialog
import fr.antoinehory.ostinati.ui.components.EditScoreMetadataDialog
import fr.antoinehory.ostinati.ui.theme.OstinatiColors
import fr.antoinehory.ostinati.ui.theme.OstinatiTheme

/**
 * Écran d'accueil Bibliothèque aligné sur `UI_UX_SPEC.md` §2.2.
 * - En-tête avec logo vectoriel + compteur tabulaire + accès Settings/Info
 * - Recherche instantanée + puces de filtres par Groupes/Tags
 * - Carte Hero « Reprendre la répétition » (`Mes. X / Y` + barre Limetine)
 * - Liste des partitions avec pastilles de presets mémorisés et menu `.ostinati`
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryScreen(
    uiState: LibraryUiState,
    onSearchQueryChanged: (String) -> Unit,
    onGroupSelected: (String?) -> Unit,
    onFavoritesFilterToggled: () -> Unit,
    onToggleFavorite: (LibraryScore) -> Unit,
    onToggleScoreSelection: (String) -> Unit,
    onSelectAllFiltered: () -> Unit,
    onClearSelection: () -> Unit,
    onBatchToggleFavorites: () -> Unit,
    onBatchAssignGroup: (String) -> Unit,
    onBatchAddToPlaylist: (String) -> Unit,
    onBatchCreatePlaylist: (name: String, groupTag: String) -> Unit,
    onBatchDeleteSelected: () -> Unit,
    onOpenScore: (LibraryScore) -> Unit,
    onExportScore: (LibraryScore) -> Unit,
    onUpdateScoreGroup: (String, String) -> Unit,
    onRenameGroup: (oldTag: String, newTag: String) -> Unit,
    onDeleteScore: (String) -> Unit,
    onAddScoreToPlaylist: (String, String) -> Unit,
    onImportClick: () -> Unit,
    onSettingsPlaceholderClick: () -> Unit,
    onInfoPlaceholderClick: () -> Unit,
    modifier: Modifier = Modifier,
    onMetronomeClick: () -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
    searchExpanded: Boolean? = null,
    onSearchExpandedChange: ((Boolean) -> Unit)? = null,
    onSortModeSelected: (LibrarySortMode) -> Unit = {},
    onUpdateScoreMetadata: (scoreId: String, title: String, composer: String, groupTag: String, instruments: String) -> Unit = { _, _, _, _, _ -> },
    onResetScoreStats: (scoreId: String) -> Unit = {},
    onResetScorePreset: (scoreId: String) -> Unit = {},
    onImportSampleScores: () -> Unit = {}
) {
    var editingGroupScore by remember { mutableStateOf<LibraryScore?>(null) }
    var editingMetadataScore by remember { mutableStateOf<LibraryScore?>(null) }
    var scorePendingDelete by remember { mutableStateOf<LibraryScore?>(null) }
    var scorePendingResetStats by remember { mutableStateOf<LibraryScore?>(null) }
    var scorePendingResetPreset by remember { mutableStateOf<LibraryScore?>(null) }
    var renamingGroupTag by remember { mutableStateOf<String?>(null) }
    var addingToSetlistScore by remember { mutableStateOf<LibraryScore?>(null) }
    var showBatchGroupDialog by remember { mutableStateOf(false) }
    var showBatchSetlistDialog by remember { mutableStateOf(false) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }
    var localSearchExpanded by remember { mutableStateOf(uiState.searchQuery.isNotEmpty()) }
    val isSearchExpanded = searchExpanded ?: localSearchExpanded
    val setSearchExpanded: (Boolean) -> Unit = { next ->
        localSearchExpanded = next
        onSearchExpandedChange?.invoke(next)
    }
    val searchFocusRequester = remember { FocusRequester() }

    LaunchedEffect(isSearchExpanded) {
        if (isSearchExpanded) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // En-tête minimaliste ou barre contextuelle de sélection multiple
        if (uiState.isSelectionMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = onClearSelection) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close))
                }
                Text(
                    text = stringResource(R.string.library_selected_count, uiState.selectedScoreIds.size),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = OstinatiColors.Limetine,
                    modifier = Modifier.weight(1f)
                )
                val allVisibleSelected = uiState.filteredScores.isNotEmpty() &&
                    uiState.filteredScores.all { it.id in uiState.selectedScoreIds }
                TextButton(onClick = onSelectAllFiltered) {
                    Icon(Icons.Rounded.SelectAll, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(4.dp))
                    Text(
                        stringResource(
                            if (allVisibleSelected) R.string.library_deselect_all else R.string.library_select_all
                        )
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 6.dp, top = 12.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(OstinatiColors.SurfaceVariantDark),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_launcher_monochrome),
                        contentDescription = null,
                        tint = OstinatiColors.Limetine,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.library_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val isFilterActive = uiState.searchQuery.isNotBlank() ||
                        uiState.selectedGroupTag != null ||
                        uiState.favoritesOnly
                    if (isFilterActive) {
                        Text(
                            text = "${uiState.filteredScores.size} / ${uiState.allScores.size}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.Bold
                            ),
                            color = OstinatiTheme.accent,
                            maxLines = 1
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.library_count_scores, uiState.allScores.size),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    IconButton(
                        onClick = {
                            if (isSearchExpanded && uiState.searchQuery.isEmpty()) {
                                setSearchExpanded(false)
                            } else {
                                setSearchExpanded(true)
                            }
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.library_search_hint),
                            tint = if (isSearchExpanded || uiState.searchQuery.isNotEmpty()) {
                                OstinatiTheme.accent
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    IconButton(
                        onClick = onMetronomeClick,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = stringResource(R.string.metronome_title),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    IconButton(
                        onClick = onSettingsPlaceholderClick,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = stringResource(R.string.library_settings_soon),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    IconButton(
                        onClick = onInfoPlaceholderClick,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = stringResource(R.string.library_info_soon),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }
        }

        // Recherche dépliable sur bouton Loupe (Lot 8.8)
        AnimatedVisibility(
            visible = isSearchExpanded || uiState.searchQuery.isNotEmpty(),
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchQueryChanged,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .focusRequester(searchFocusRequester),
                placeholder = {
                    Text(
                        text = stringResource(R.string.library_search_hint),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    IconButton(
                        onClick = {
                            onSearchQueryChanged("")
                            setSearchExpanded(false)
                        }
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close))
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Puces de filtres : Tous • ★ Favoris • Groupes partagés
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val allSelected = uiState.selectedGroupTag == null && !uiState.favoritesOnly
            FilterChip(
                selected = allSelected,
                onClick = {
                    if (uiState.favoritesOnly) onFavoritesFilterToggled()
                    onGroupSelected(null)
                },
                label = {
                    Text(
                        text = stringResource(R.string.library_filter_all),
                        fontWeight = if (allSelected) FontWeight.SemiBold else FontWeight.Medium
                    )
                },
                shape = CircleShape,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = OstinatiColors.Limetine,
                    selectedLabelColor = OstinatiColors.Obsidian
                )
            )
            FilterChip(
                selected = uiState.favoritesOnly,
                onClick = onFavoritesFilterToggled,
                leadingIcon = {
                    Icon(
                        imageVector = if (uiState.favoritesOnly) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = {
                    Text(
                        text = stringResource(R.string.library_filter_favorites),
                        fontWeight = if (uiState.favoritesOnly) FontWeight.SemiBold else FontWeight.Medium
                    )
                },
                shape = CircleShape,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = OstinatiColors.Limetine,
                    selectedLabelColor = OstinatiColors.Obsidian,
                    selectedLeadingIconColor = OstinatiColors.Obsidian
                )
            )
            uiState.groupTags.forEach { tag ->
                val selected = uiState.selectedGroupTag == tag
                FilterChip(
                    selected = selected,
                    onClick = { onGroupSelected(if (selected) null else tag) },
                    label = {
                        Text(
                            text = tag,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                        )
                    },
                    trailingIcon = if (selected) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = stringResource(R.string.library_rename_group),
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { renamingGroupTag = tag }
                            )
                        }
                    } else null,
                    shape = CircleShape,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = OstinatiColors.Limetine,
                        selectedLabelColor = OstinatiColors.Obsidian,
                        selectedTrailingIconColor = OstinatiColors.Obsidian
                    )
                )
            }
        }

        // Tri compact (Lot 9.7 : Récents / Plus travaillés / Titre A→Z)
        if (uiState.allScores.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    LibrarySortMode.RECENT to R.string.library_sort_recent,
                    LibrarySortMode.MOST_PLAYED to R.string.library_sort_most_played,
                    LibrarySortMode.TITLE_ASC to R.string.library_sort_title
                ).forEach { (mode, labelRes) ->
                    val active = uiState.sortMode == mode
                    FilterChip(
                        selected = active,
                        onClick = { onSortModeSelected(mode) },
                        label = {
                            Text(
                                text = stringResource(labelRes),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                            )
                        },
                        shape = RoundedCornerShape(8.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (uiState.allScores.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        tint = OstinatiTheme.accent,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = stringResource(R.string.library_empty_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = stringResource(R.string.library_empty_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Surface(
                        onClick = onImportClick,
                        shape = CircleShape,
                        color = OstinatiTheme.accent,
                        contentColor = OstinatiTheme.onAccent
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Text(
                                text = stringResource(R.string.library_import_fab),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onImportSampleScores,
                        enabled = !uiState.isImporting,
                        shape = CircleShape
                    ) {
                        Icon(Icons.Rounded.LibraryMusic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(text = stringResource(R.string.library_import_samples))
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 4.dp,
                    bottom = if (uiState.isSelectionMode) 24.dp else 96.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Carte Hero « Reprendre la répétition »
                if (!uiState.isSelectionMode &&
                    uiState.searchQuery.isBlank() &&
                    uiState.selectedGroupTag == null &&
                    !uiState.favoritesOnly
                ) {
                    uiState.resumeScore?.let { hero ->
                        item(key = "hero_resume") {
                            ResumeHeroCard(
                                score = hero,
                                onClick = { onOpenScore(hero) }
                            )
                        }
                    }
                }

                items(items = uiState.filteredScores, key = { it.id }) { score ->
                    val isSelected = score.id in uiState.selectedScoreIds
                    ScoreLibraryCard(
                        score = score,
                        isSelectionMode = uiState.isSelectionMode,
                        isSelected = isSelected,
                        onOpen = {
                            if (uiState.isSelectionMode) {
                                onToggleScoreSelection(score.id)
                            } else {
                                onOpenScore(score)
                            }
                        },
                        onLongClick = { onToggleScoreSelection(score.id) },
                        onToggleFavorite = { onToggleFavorite(score) },
                        onExport = { onExportScore(score) },
                        onEditGroup = { editingGroupScore = score },
                        onEditMetadata = { editingMetadataScore = score },
                        onResetPreset = { scorePendingResetPreset = score },
                        onAddToSetlist = { addingToSetlistScore = score },
                        onDelete = { scorePendingDelete = score }
                    )
                }
            }
        }

        // Barre d'actions contextuelle en bas pendant la sélection multiple
        if (uiState.isSelectionMode) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onBatchToggleFavorites) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.Star, null, tint = OstinatiColors.Limetine)
                            Text(
                                stringResource(R.string.library_action_favorites),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                    TextButton(onClick = { showBatchGroupDialog = true }) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.AutoMirrored.Rounded.Label, null)
                            Text(
                                stringResource(R.string.library_action_group),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                    TextButton(onClick = { showBatchSetlistDialog = true }) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null)
                            Text(
                                stringResource(R.string.library_action_setlist),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                    TextButton(onClick = { showBatchDeleteConfirm = true }) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Rounded.Delete,
                                null,
                                tint = MaterialTheme.colorScheme.error
                            )
                            Text(
                                stringResource(R.string.library_action_delete),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }

    if (showBatchGroupDialog) {
        var groupText by remember { mutableStateOf(uiState.selectedGroupTag.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showBatchGroupDialog = false },
            title = { Text(stringResource(R.string.library_edit_group)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (uiState.groupTags.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            uiState.groupTags.take(8).forEach { tag ->
                                FilterChip(
                                    selected = groupText.equals(tag, ignoreCase = true),
                                    onClick = { groupText = tag },
                                    label = { Text(tag, maxLines = 1) }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = groupText,
                        onValueChange = { groupText = it },
                        placeholder = { Text(stringResource(R.string.library_group_hint)) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onBatchAssignGroup(groupText)
                        showBatchGroupDialog = false
                    }
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { showBatchGroupDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showBatchSetlistDialog) {
        var creatingNew by remember { mutableStateOf(uiState.setlists.isEmpty()) }
        var newName by remember { mutableStateOf("") }
        var newGroup by remember { mutableStateOf(uiState.selectedGroupTag.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showBatchSetlistDialog = false },
            title = { Text(stringResource(R.string.library_add_to_setlist)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!creatingNew) {
                        uiState.setlists.forEach { pl ->
                            Surface(
                                onClick = {
                                    onBatchAddToPlaylist(pl.id)
                                    showBatchSetlistDialog = false
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(pl.name, fontWeight = FontWeight.Medium)
                                    Text(
                                        text = "${pl.scoreCount}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        TextButton(onClick = { creatingNew = true }) {
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(4.dp))
                            Text(stringResource(R.string.library_new_setlist_from_selection))
                        }
                    } else {
                        OutlinedTextField(
                            value = newName,
                            onValueChange = { newName = it },
                            label = { Text(stringResource(R.string.playlists_name_hint)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (uiState.groupTags.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                uiState.groupTags.take(8).forEach { tag ->
                                    FilterChip(
                                        selected = newGroup.equals(tag, ignoreCase = true),
                                        onClick = { newGroup = tag },
                                        label = { Text(tag, maxLines = 1) }
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = newGroup,
                            onValueChange = { newGroup = it },
                            label = { Text(stringResource(R.string.batch_options_group_new_hint)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                if (creatingNew) {
                    Button(
                        onClick = {
                            onBatchCreatePlaylist(newName, newGroup)
                            showBatchSetlistDialog = false
                        }
                    ) { Text(stringResource(R.string.create)) }
                } else {
                    TextButton(onClick = { showBatchSetlistDialog = false }) {
                        Text(stringResource(R.string.close))
                    }
                }
            },
            dismissButton = {
                if (creatingNew) {
                    TextButton(onClick = { showBatchSetlistDialog = false }) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            }
        )
    }

    if (showBatchDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showBatchDeleteConfirm = false },
            title = {
                Text(stringResource(R.string.library_delete_selected_title, uiState.selectedScoreIds.size))
            },
            text = { Text(stringResource(R.string.library_delete_selected_msg)) },
            confirmButton = {
                Button(
                    onClick = {
                        onBatchDeleteSelected()
                        showBatchDeleteConfirm = false
                    }
                ) { Text(stringResource(R.string.library_action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    editingGroupScore?.let { score ->
        var text by remember(score.id) { mutableStateOf(score.groupTag) }
        AlertDialog(
            onDismissRequest = { editingGroupScore = null },
            title = { Text(stringResource(R.string.library_edit_group)) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text(stringResource(R.string.library_group_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdateScoreGroup(score.id, text)
                        editingGroupScore = null
                    }
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { editingGroupScore = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    renamingGroupTag?.let { oldTag ->
        var newName by remember(oldTag) { mutableStateOf(oldTag) }
        AlertDialog(
            onDismissRequest = { renamingGroupTag = null },
            title = { Text(stringResource(R.string.library_rename_group)) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(stringResource(R.string.library_rename_group_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = newName.isNotBlank() && newName.trim() != oldTag,
                    onClick = {
                        onRenameGroup(oldTag, newName.trim())
                        renamingGroupTag = null
                    }
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingGroupTag = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    addingToSetlistScore?.let { score ->
        AddScoreToSetlistDialog(
            setlists = uiState.setlists,
            onDismiss = { addingToSetlistScore = null },
            onSelectPlaylist = { pl ->
                onAddScoreToPlaylist(pl.id, score.id)
                addingToSetlistScore = null
            }
        )
    }

    editingMetadataScore?.let { score ->
        EditScoreMetadataDialog(
            initialTitle = score.title,
            initialComposer = score.composer,
            initialGroupTag = score.groupTag,
            initialInstruments = score.instrumentsSummary,
            existingTags = uiState.groupTags,
            onSave = { title, composer, groupTag, instruments ->
                onUpdateScoreMetadata(score.id, title, composer, groupTag, instruments)
            },
            onDismiss = { editingMetadataScore = null },
            onResetStatsRequested = if (score.playCount > 0 || score.totalPracticeSec > 0L) {
                {
                    scorePendingResetStats = score
                    editingMetadataScore = null
                }
            } else null
        )
    }

    scorePendingDelete?.let { score ->
        DestructiveConfirmDialog(
            title = stringResource(R.string.confirm_delete_score_title),
            message = stringResource(R.string.confirm_delete_score_msg, score.title),
            onConfirm = { onDeleteScore(score.id) },
            onDismiss = { scorePendingDelete = null }
        )
    }

    scorePendingResetStats?.let { score ->
        DestructiveConfirmDialog(
            title = stringResource(R.string.stats_reset_confirm_title),
            message = stringResource(R.string.stats_reset_confirm_msg, score.title),
            confirmLabel = stringResource(R.string.stats_reset_action),
            onConfirm = { onResetScoreStats(score.id) },
            onDismiss = { scorePendingResetStats = null }
        )
    }

    scorePendingResetPreset?.let { score ->
        DestructiveConfirmDialog(
            title = stringResource(R.string.score_reset_settings_confirm_title),
            message = stringResource(R.string.score_reset_settings_confirm_msg, score.title),
            confirmLabel = stringResource(R.string.score_reset_settings_confirm_btn),
            onConfirm = { onResetScorePreset(score.id) },
            onDismiss = { scorePendingResetPreset = null }
        )
    }
}

@Composable
private fun ResumeHeroCard(
    score: LibraryScore,
    onClick: () -> Unit
) {
    val totalM = score.measureCount.coerceAtLeast(1)
    val currentM = (score.lastMeasureIndex + 1).coerceIn(1, totalM)
    val progress = currentM.toFloat() / totalM.toFloat()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, OstinatiColors.Limetine.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.library_resume_title),
                    style = MaterialTheme.typography.labelSmall,
                    color = OstinatiColors.Limetine,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(R.string.library_resume_measure, currentM, totalM),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = score.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (score.instrumentsSummary.isNotBlank()) {
                        Text(
                            text = score.instrumentsSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(OstinatiColors.Limetine),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.play),
                        tint = OstinatiColors.Obsidian
                    )
                }
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape),
                color = OstinatiColors.Limetine,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun ScoreLibraryCard(
    score: LibraryScore,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onOpen: () -> Unit,
    onLongClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onExport: () -> Unit,
    onEditGroup: () -> Unit,
    onEditMetadata: () -> Unit = {},
    onResetPreset: () -> Unit = {},
    onAddToSetlist: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onOpen,
                onLongClick = onLongClick
            ),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                OstinatiColors.Limetine.copy(alpha = 0.08f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) OstinatiColors.Limetine else MaterialTheme.colorScheme.outline
        )
    ) {
        Column(
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isSelectionMode) {
                    Icon(
                        imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = if (isSelected) OstinatiColors.Limetine else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(end = 10.dp)
                            .size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = score.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = buildString {
                        if (score.composer.isNotBlank()) {
                            append(score.composer)
                            append(" • ")
                        }
                        append(
                            stringResource(
                                R.string.library_score_meta,
                                score.trackCount.coerceAtLeast(1),
                                score.measureCount,
                                ScoreSummaryCalculator.formatEstimatedDuration(score.estimatedDurationSec)
                            )
                        )
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!isSelectionMode) {
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            imageVector = if (score.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            contentDescription = stringResource(R.string.library_favorite_toggle),
                            tint = if (score.isFavorite) OstinatiColors.Limetine else MaterialTheme.colorScheme.onSurfaceVariant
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
                            text = { Text(stringResource(R.string.library_add_to_setlist)) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
                            onClick = {
                                menuExpanded = false
                                onAddToSetlist()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.metadata_edit_title)) },
                            leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                            onClick = {
                                menuExpanded = false
                                onEditMetadata()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.library_edit_group)) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Label, null) },
                            onClick = {
                                menuExpanded = false
                                onEditGroup()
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
                            text = { Text(stringResource(R.string.score_reset_settings_action)) },
                            leadingIcon = { Icon(Icons.Rounded.RestartAlt, null) },
                            onClick = {
                                menuExpanded = false
                                onResetPreset()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.library_delete_score)) },
                            leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                    }
                }
            }

            // Badges format, groupe & presets actifs
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SmallBadge(text = ".${score.format.extension}", accent = false)
                if (score.groupTag.isNotBlank()) {
                    SmallBadge(text = score.groupTag, accent = false)
                }
                if (score.preset.hasFocus) {
                    SmallBadge(
                        text = if (score.preset.focusModeType == "SOLO") "Solo" else "Focus",
                        accent = true
                    )
                }
                if (score.preset.hasTransposition) {
                    SmallBadge(text = "Transpo", accent = true)
                }
                if (score.preset.hasLoop) {
                    SmallBadge(
                        text = "Loop ${(score.preset.activeLoopStart ?: 0) + 1}-${(score.preset.activeLoopEnd ?: 0) + 1}",
                        accent = true
                    )
                }
                if (score.preset.hiddenTrackIndices.isNotEmpty()) {
                    SmallBadge(text = "${score.preset.hiddenTrackIndices.size} hidden", accent = false)
                }
                val statsBadge = ScoreSummaryCalculator.formatPracticeStats(
                    score.playCount,
                    score.totalPracticeSec
                )
                if (statsBadge.isNotEmpty()) {
                    SmallBadge(text = "▶ $statsBadge", accent = false)
                }
            }
        }
    }
}

@Composable
private fun SmallBadge(text: String, accent: Boolean) {
    val bg: Color
    val fg: Color
    if (accent) {
        bg = OstinatiColors.Limetine.copy(alpha = 0.16f)
        fg = OstinatiColors.Limetine
    } else {
        bg = MaterialTheme.colorScheme.surfaceVariant
        fg = MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = CircleShape,
        color = bg,
        contentColor = fg
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            maxLines = 1
        )
    }
}

@Composable
private fun AddScoreToSetlistDialog(
    setlists: List<Setlist>,
    onDismiss: () -> Unit,
    onSelectPlaylist: (Setlist) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.library_add_to_setlist)) },
        text = {
            if (setlists.isEmpty()) {
                Text(stringResource(R.string.playlists_empty_subtitle))
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    setlists.forEach { pl ->
                        Surface(
                            onClick = { onSelectPlaylist(pl) },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(pl.name, fontWeight = FontWeight.Medium)
                                Text(
                                    text = "${pl.scoreCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        }
    )
}
