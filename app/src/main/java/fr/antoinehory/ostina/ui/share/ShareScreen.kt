package fr.antoinehory.ostina.ui.share

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.antoinehory.ostina.R
import fr.antoinehory.ostina.domain.model.LibraryScore
import fr.antoinehory.ostina.domain.model.Setlist
import fr.antoinehory.ostina.ui.theme.OstinaColors

/**
 * Écran dédié au partage et à l'export `.ostina` (extrait de `NearbyLobbyScreen` au Lot 6).
 * 4 onglets : Partitions / Setlists / Groupes / Sauvegarde complète.
 * L'export `.ostina` est toujours disponible ; l'envoi Nearby P2P s'active si des pairs sont connectés.
 */
@Composable
fun ShareScreen(
    hasPeers: Boolean,
    scores: List<LibraryScore>,
    setlists: List<Setlist>,
    groupTags: List<String>,
    onShareScoreP2p: (LibraryScore) -> Unit,
    onShareSetlistP2p: (Setlist) -> Unit,
    onShareGroupP2p: (String) -> Unit,
    onShareBackupP2p: () -> Unit,
    onExportScoreFile: (LibraryScore) -> Unit,
    onExportSetlistFile: (Setlist) -> Unit,
    onExportGroupFile: (String) -> Unit,
    onExportBackupFile: () -> Unit,
    modifier: Modifier = Modifier
) {
    var tabIndex by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }

    val tabLabels = listOf(
        stringResource(R.string.nearby_share_tab_scores),
        stringResource(R.string.nearby_share_tab_setlists),
        stringResource(R.string.nearby_share_tab_groups),
        stringResource(R.string.nearby_share_tab_backup)
    )

    val filteredScores = remember(scores, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) scores else scores.filter {
            it.title.lowercase().contains(q) ||
                it.composer.lowercase().contains(q) ||
                it.groupTag.lowercase().contains(q)
        }
    }
    val filteredSetlists = remember(setlists, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) setlists else setlists.filter {
            it.name.lowercase().contains(q) || it.groupTag.lowercase().contains(q)
        }
    }
    val filteredGroups = remember(groupTags, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) groupTags else groupTags.filter { it.lowercase().contains(q) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // En-tête
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.share_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(
                        if (hasPeers) R.string.share_subtitle_connected else R.string.share_subtitle_offline
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (hasPeers) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (hasPeers) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = OstinaColors.Limetine.copy(alpha = 0.16f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WifiTethering,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.nav_nearby),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Onglets
        PrimaryTabRow(selectedTabIndex = tabIndex) {
            tabLabels.forEachIndexed { idx, label ->
                Tab(
                    selected = tabIndex == idx,
                    onClick = { tabIndex = idx },
                    text = {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }

        // Barre de recherche (onglets Partitions / Setlists / Groupes)
        if (tabIndex < 3) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(stringResource(R.string.share_search_hint)) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }

        when (tabIndex) {
            0 -> {
                if (filteredScores.isEmpty()) {
                    ShareEmptyState(stringResource(R.string.nearby_share_empty_scores))
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filteredScores, key = { it.id }) { score ->
                            ShareCardItem(
                                icon = Icons.Rounded.LibraryMusic,
                                title = score.title,
                                subtitle = score.composer.ifBlank { score.groupTag },
                                hasPeers = hasPeers,
                                onP2p = { onShareScoreP2p(score) },
                                onExport = { onExportScoreFile(score) }
                            )
                        }
                    }
                }
            }

            1 -> {
                if (filteredSetlists.isEmpty()) {
                    ShareEmptyState(stringResource(R.string.nearby_share_empty_setlists))
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filteredSetlists, key = { it.id }) { setlist ->
                            ShareCardItem(
                                icon = Icons.AutoMirrored.Rounded.QueueMusic,
                                title = setlist.name,
                                subtitle = stringResource(R.string.library_count_scores, setlist.scoreCount),
                                hasPeers = hasPeers,
                                onP2p = { onShareSetlistP2p(setlist) },
                                onExport = { onExportSetlistFile(setlist) }
                            )
                        }
                    }
                }
            }

            2 -> {
                if (filteredGroups.isEmpty()) {
                    ShareEmptyState(stringResource(R.string.nearby_share_empty_groups))
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filteredGroups, key = { it }) { group ->
                            val count = scores.count { it.groupTag.equals(group, ignoreCase = true) }
                            ShareCardItem(
                                icon = Icons.Rounded.Group,
                                title = group,
                                subtitle = stringResource(R.string.library_count_scores, count),
                                hasPeers = hasPeers,
                                onP2p = { onShareGroupP2p(group) },
                                onExport = { onExportGroupFile(group) }
                            )
                        }
                    }
                }
            }

            3 -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FolderZip,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(32.dp)
                                )
                                Column {
                                    Text(
                                        text = stringResource(R.string.nearby_share_backup),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = stringResource(R.string.library_count_scores, scores.size),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text(
                                text = stringResource(R.string.nearby_share_backup_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = onExportBackupFile,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = OstinaColors.Limetine,
                                    contentColor = OstinaColors.Obsidian
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.nearby_export_file), fontWeight = FontWeight.Bold)
                            }
                            if (hasPeers) {
                                OutlinedButton(
                                    onClick = onShareBackupP2p,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.WifiTethering, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.nearby_send_p2p), fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShareEmptyState(text: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ShareCardItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    hasPeers: Boolean,
    onP2p: () -> Unit,
    onExport: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onExport,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.nearby_export_file),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (hasPeers) {
                    Button(
                        onClick = onP2p,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = OstinaColors.Limetine,
                            contentColor = OstinaColors.Obsidian
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Rounded.WifiTethering, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.nearby_send_p2p),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
