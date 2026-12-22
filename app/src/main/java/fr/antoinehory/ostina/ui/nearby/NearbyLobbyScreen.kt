package fr.antoinehory.ostina.ui.nearby

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.sp
import fr.antoinehory.ostina.R
import fr.antoinehory.ostina.data.nearby.ConnectedPeer
import fr.antoinehory.ostina.data.nearby.DiscoveredHost
import fr.antoinehory.ostina.data.nearby.NearbyPermissions
import fr.antoinehory.ostina.data.nearby.NearbyRole
import fr.antoinehory.ostina.data.nearby.NearbyRoomMode
import fr.antoinehory.ostina.data.nearby.NearbySessionMode
import fr.antoinehory.ostina.data.nearby.NearbySessionState
import fr.antoinehory.ostina.domain.model.LibraryScore
import fr.antoinehory.ostina.domain.model.Setlist
import androidx.compose.ui.text.TextStyle
import fr.antoinehory.ostina.ui.theme.OstinaColors
import fr.antoinehory.ostina.ui.theme.PlusJakartaSansFontFamily

private val TabularTextStyle = TextStyle(
    fontFamily = PlusJakartaSansFontFamily,
    fontFeatureSettings = "tnum"
)

@Composable
fun NearbyLobbyScreen(
    state: NearbySessionState,
    scores: List<LibraryScore>,
    setlists: List<Setlist>,
    groupTags: List<String>,
    onCreateRoom: () -> Unit,
    onStartDiscovery: () -> Unit,
    onConnectToHost: (endpointId: String, pin: String) -> Unit,
    onLeaveRoom: () -> Unit,
    onUpdateProfile: (name: String, instrument: String) -> Unit,
    onUpdateRoomMode: (NearbyRoomMode) -> Unit,
    onUpdateRole: (NearbyRole) -> Unit,
    onRegeneratePin: () -> Unit,
    onToggleSyncEnabled: (Boolean) -> Unit,
    onToggleTrustedPeer: (ConnectedPeer) -> Unit,
    onShareScoreP2p: (LibraryScore) -> Unit,
    onShareSetlistP2p: (Setlist) -> Unit,
    onShareGroupP2p: (String) -> Unit,
    onShareFullBackupP2p: () -> Unit,
    onExportScoreFile: (LibraryScore) -> Unit,
    onExportSetlistFile: (Setlist) -> Unit,
    onExportGroupFile: (String) -> Unit,
    onExportFullBackupFile: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var permissionsGranted by remember { mutableStateOf(NearbyPermissions.hasAllPermissions(context)) }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        permissionsGranted = results.values.all { it }
    }

    var selectedTab by remember { mutableIntStateOf(if (state.mode == NearbySessionMode.DISCOVERING || state.mode == NearbySessionMode.CONNECTED_CLIENT) 1 else 0) }
    var hostToJoin by remember { mutableStateOf<DiscoveredHost?>(null) }
    var showShareDialog by remember { mutableStateOf(false) }

    var profileName by remember(state.localProfile.displayName) { mutableStateOf(state.localProfile.displayName) }
    var profileInstrument by remember(state.localProfile.instrumentLabel) { mutableStateOf(state.localProfile.instrumentLabel) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // En-tête *Pupitre Local* + badge Limetine
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WifiTethering,
                    contentDescription = null,
                    tint = OstinaColors.Limetine,
                    modifier = Modifier.size(28.dp)
                )
                Text(
                    text = stringResource(R.string.nearby_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Surface(
                shape = CircleShape,
                color = OstinaColors.Limetine.copy(alpha = 0.14f),
                contentColor = OstinaColors.Limetine
            ) {
                Text(
                    text = stringResource(R.string.nearby_badge),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        }

        if (!permissionsGranted) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WifiTethering,
                            contentDescription = null,
                            tint = OstinaColors.Limetine,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = stringResource(R.string.nearby_perm_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(R.string.nearby_perm_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = { permissionLauncher.launch(NearbyPermissions.requiredPermissions()) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = OstinaColors.Limetine,
                                contentColor = OstinaColors.Obsidian
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.nearby_perm_grant), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            return
        }

        // Switch segmenté Créer un pupitre | Rejoindre
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            SegmentedButton(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                label = { Text(stringResource(R.string.nearby_tab_create), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            )
            SegmentedButton(
                selected = selectedTab == 1,
                onClick = {
                    selectedTab = 1
                    if (state.mode == NearbySessionMode.IDLE) onStartDiscovery()
                },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                label = { Text(stringResource(R.string.nearby_tab_join), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Barre de statut / transfert / erreur
            state.transferProgress?.let { progress ->
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, OstinaColors.Limetine.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = progress.title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            LinearProgressIndicator(
                                progress = { progress.fraction },
                                color = OstinaColors.Limetine,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            if (state.reconnecting) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = OstinaColors.WarningAmber.copy(alpha = 0.14f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = OstinaColors.WarningAmber
                            )
                            Text(
                                text = stringResource(R.string.nearby_reconnecting),
                                style = MaterialTheme.typography.bodySmall,
                                color = OstinaColors.WarningAmber,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            state.errorMessage?.let { err ->
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = err,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                        )
                    }
                }
            }

            state.statusMessage?.let { msg ->
                item {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }

            if (selectedTab == 0) {
                // Carte PIN géant Limetine tabulaire + bascule Privé/Ouvert
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, OstinaColors.Limetine.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FilterToggleChip(
                                        selected = state.roomMode == NearbyRoomMode.PRIVATE_PIN,
                                        icon = Icons.Rounded.Lock,
                                        label = stringResource(R.string.nearby_room_private),
                                        onClick = { onUpdateRoomMode(NearbyRoomMode.PRIVATE_PIN) }
                                    )
                                    FilterToggleChip(
                                        selected = state.roomMode == NearbyRoomMode.OPEN,
                                        icon = Icons.Rounded.LockOpen,
                                        label = stringResource(R.string.nearby_room_open),
                                        onClick = { onUpdateRoomMode(NearbyRoomMode.OPEN) }
                                    )
                                }
                                IconButton(onClick = onRegeneratePin) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = stringResource(R.string.nearby_regen_pin),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (state.roomMode == NearbyRoomMode.PRIVATE_PIN) {
                                Text(
                                    text = state.pin.toCharArray().joinToString(" "),
                                    style = TabularTextStyle.copy(
                                        fontSize = 36.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = OstinaColors.Limetine,
                                        letterSpacing = 4.sp
                                    ),
                                    textAlign = TextAlign.Center
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.nearby_room_open),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = OstinaColors.Limetine
                                )
                            }

                            // Droits Chef / Collaboratif
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                RoleButton(
                                    selected = state.role == NearbyRole.LEADER_READ_ONLY,
                                    label = stringResource(R.string.nearby_role_leader),
                                    onClick = { onUpdateRole(NearbyRole.LEADER_READ_ONLY) },
                                    modifier = Modifier.weight(1f)
                                )
                                RoleButton(
                                    selected = state.role == NearbyRole.COLLABORATIVE,
                                    label = stringResource(R.string.nearby_role_collab),
                                    onClick = { onUpdateRole(NearbyRole.COLLABORATIVE) },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            if (state.mode == NearbySessionMode.HOSTING) {
                                OutlinedButton(
                                    onClick = onLeaveRoom,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(stringResource(R.string.nearby_leave_room))
                                }
                            } else {
                                Button(
                                    onClick = onCreateRoom,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = OstinaColors.Limetine,
                                        contentColor = OstinaColors.Obsidian
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(stringResource(R.string.nearby_start_room), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            } else {
                // Onglet Rejoindre
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (state.mode == NearbySessionMode.CONNECTED_CLIENT) {
                                        state.roomName
                                    } else {
                                        stringResource(R.string.nearby_discover_empty)
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (state.mode == NearbySessionMode.DISCOVERING) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = OstinaColors.Limetine
                                    )
                                }
                            }

                            if (state.mode == NearbySessionMode.CONNECTED_CLIENT) {
                                OutlinedButton(
                                    onClick = onLeaveRoom,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(stringResource(R.string.nearby_leave_room))
                                }
                            } else {
                                state.discoveredHosts.forEach { host ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                if (host.isPinProtected) {
                                                    hostToJoin = host
                                                } else {
                                                    onConnectToHost(host.endpointId, "")
                                                }
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (host.isPinProtected) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                                    contentDescription = null,
                                                    tint = OstinaColors.Limetine
                                                )
                                                Text(host.roomName, fontWeight = FontWeight.SemiBold)
                                            }
                                            Text(
                                                text = stringResource(R.string.nearby_join_action),
                                                color = OstinaColors.Limetine,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Switch Synchro Pupitre
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.nearby_sync_switch),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.nearby_sync_switch_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = state.syncEnabled,
                            onCheckedChange = onToggleSyncEnabled,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = OstinaColors.Obsidian,
                                checkedTrackColor = OstinaColors.Limetine
                            )
                        )
                    }
                }
            }

            // Profil musicien local (Nom • Instrument)
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.nearby_profile_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = profileName,
                                onValueChange = {
                                    profileName = it
                                    onUpdateProfile(it, profileInstrument)
                                },
                                label = { Text(stringResource(R.string.nearby_profile_name)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = profileInstrument,
                                onValueChange = {
                                    profileInstrument = it
                                    onUpdateProfile(profileName, it)
                                },
                                label = { Text(stringResource(R.string.nearby_profile_instrument)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Liste des musiciens connectés + Ami de confiance ✓
            item {
                Text(
                    text = stringResource(R.string.nearby_peers_title, state.connectedPeers.size),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (state.connectedPeers.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.nearby_peers_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(state.connectedPeers, key = { it.endpointId }) { peer ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = null,
                                    tint = if (peer.isHost) OstinaColors.Limetine else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Column {
                                    Text(
                                        text = peer.profile.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (peer.profile.instrumentLabel.isNotBlank()) {
                                        Text(
                                            text = peer.profile.instrumentLabel,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = if (peer.isTrusted) OstinaColors.Limetine.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (peer.isTrusted) OstinaColors.Limetine else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.clickable { onToggleTrustedPeer(peer) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (peer.isTrusted) {
                                        Icon(Icons.Rounded.CheckCircle, null, modifier = Modifier.size(14.dp))
                                    }
                                    Text(
                                        text = stringResource(
                                            if (peer.isTrusted) R.string.nearby_trusted_badge else R.string.nearby_trust_action
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // CTA bas pleine largeur : Partager… (Partition / Setlist / Groupe / Bibliothèque)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Button(
                onClick = { showShareDialog = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = OstinaColors.Limetine,
                    contentColor = OstinaColors.Obsidian
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.nearby_share_cta), fontWeight = FontWeight.Bold)
            }
        }
    }

    hostToJoin?.let { host ->
        JoinPinDialog(
            roomName = host.roomName,
            onDismiss = { hostToJoin = null },
            onConfirm = { pin ->
                hostToJoin = null
                onConnectToHost(host.endpointId, pin)
            }
        )
    }

    if (showShareDialog) {
        ShareOrBackupDialog(
            hasPeers = state.connectedPeers.isNotEmpty(),
            scores = scores,
            setlists = setlists,
            groupTags = groupTags,
            onDismiss = { showShareDialog = false },
            onShareScoreP2p = { showShareDialog = false; onShareScoreP2p(it) },
            onShareSetlistP2p = { showShareDialog = false; onShareSetlistP2p(it) },
            onShareGroupP2p = { showShareDialog = false; onShareGroupP2p(it) },
            onShareBackupP2p = { showShareDialog = false; onShareFullBackupP2p() },
            onExportScoreFile = { showShareDialog = false; onExportScoreFile(it) },
            onExportSetlistFile = { showShareDialog = false; onExportSetlistFile(it) },
            onExportGroupFile = { showShareDialog = false; onExportGroupFile(it) },
            onExportBackupFile = { showShareDialog = false; onExportFullBackupFile() }
        )
    }
}

@Composable
private fun FilterToggleChip(
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = if (selected) OstinaColors.Limetine else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (selected) OstinaColors.Obsidian else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun RoleButton(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) OstinaColors.Limetine.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, if (selected) OstinaColors.Limetine else MaterialTheme.colorScheme.outline),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) OstinaColors.Limetine else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp)
        )
    }
}

@Composable
private fun JoinPinDialog(
    roomName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var pin by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.nearby_join_pin_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(roomName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = pin,
                    onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) pin = it },
                    label = { Text(stringResource(R.string.nearby_join_pin_hint)) },
                    singleLine = true,
                    textStyle = TabularTextStyle.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(pin) },
                enabled = pin.length == 4,
                colors = ButtonDefaults.buttonColors(
                    containerColor = OstinaColors.Limetine,
                    contentColor = OstinaColors.Obsidian
                )
            ) {
                Text(stringResource(R.string.nearby_join_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
private fun ShareOrBackupDialog(
    hasPeers: Boolean,
    scores: List<LibraryScore>,
    setlists: List<Setlist>,
    groupTags: List<String>,
    onDismiss: () -> Unit,
    onShareScoreP2p: (LibraryScore) -> Unit,
    onShareSetlistP2p: (Setlist) -> Unit,
    onShareGroupP2p: (String) -> Unit,
    onShareBackupP2p: () -> Unit,
    onExportScoreFile: (LibraryScore) -> Unit,
    onExportSetlistFile: (Setlist) -> Unit,
    onExportGroupFile: (String) -> Unit,
    onExportBackupFile: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.nearby_share_sheet_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                scores.firstOrNull()?.let { firstScore ->
                    ShareRowItem(
                        icon = Icons.Rounded.LibraryMusic,
                        title = "${stringResource(R.string.nearby_share_score)}: ${firstScore.title}",
                        hasPeers = hasPeers,
                        onP2p = { onShareScoreP2p(firstScore) },
                        onExport = { onExportScoreFile(firstScore) }
                    )
                }
                setlists.firstOrNull()?.let { firstSetlist ->
                    ShareRowItem(
                        icon = Icons.AutoMirrored.Rounded.QueueMusic,
                        title = "${stringResource(R.string.nearby_share_setlist)}: ${firstSetlist.name}",
                        hasPeers = hasPeers,
                        onP2p = { onShareSetlistP2p(firstSetlist) },
                        onExport = { onExportSetlistFile(firstSetlist) }
                    )
                }
                groupTags.firstOrNull()?.let { firstGroup ->
                    ShareRowItem(
                        icon = Icons.Rounded.Group,
                        title = "${stringResource(R.string.nearby_share_group)}: $firstGroup",
                        hasPeers = hasPeers,
                        onP2p = { onShareGroupP2p(firstGroup) },
                        onExport = { onExportGroupFile(firstGroup) }
                    )
                }
                HorizontalDivider()
                ShareRowItem(
                    icon = Icons.Rounded.FolderZip,
                    title = stringResource(R.string.nearby_share_backup),
                    hasPeers = hasPeers,
                    onP2p = onShareBackupP2p,
                    onExport = onExportBackupFile
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        }
    )
}

@Composable
private fun ShareRowItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    hasPeers: Boolean,
    onP2p: () -> Unit,
    onExport: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, contentDescription = null, tint = OstinaColors.Limetine, modifier = Modifier.size(18.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (hasPeers) {
                Button(
                    onClick = onP2p,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = OstinaColors.Limetine,
                        contentColor = OstinaColors.Obsidian
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.nearby_send_p2p), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }
            OutlinedButton(
                onClick = onExport,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(stringResource(R.string.nearby_export_file), style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
}
