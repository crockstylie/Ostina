package fr.antoinehory.ostinati.ui.nearby

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import fr.antoinehory.ostinati.ui.components.resolveInstrumentIconRes
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.antoinehory.ostinati.R
import fr.antoinehory.ostinati.data.local.entity.TrustedPeerEntity
import fr.antoinehory.ostinati.data.nearby.ConnectedPeer
import fr.antoinehory.ostinati.data.nearby.DiscoveredHost
import fr.antoinehory.ostinati.data.nearby.NearbyPermissions
import fr.antoinehory.ostinati.data.nearby.NearbyRole
import fr.antoinehory.ostinati.data.nearby.NearbyRoomMode
import fr.antoinehory.ostinati.data.nearby.NearbySessionMode
import fr.antoinehory.ostinati.data.nearby.NearbySessionState
import fr.antoinehory.ostinati.ui.components.DestructiveConfirmDialog
import fr.antoinehory.ostinati.ui.theme.OstinatiColors
import fr.antoinehory.ostinati.ui.theme.OstinatiTheme
import fr.antoinehory.ostinati.ui.theme.PlusJakartaSansFontFamily

private val TabularTextStyle = TextStyle(
    fontFamily = PlusJakartaSansFontFamily,
    fontFeatureSettings = "tnum"
)

/**
 * Écran Pupitre Local (Nearby P2P 100 % hors-ligne), allégé au Lot 6 :
 * - Focalisé à 100 % sur la session P2P (Créer / Rejoindre, nom du salon, PIN, mode, rôle, Synchro Pupitre)
 * - Liste des musiciens connectés + carnet Amis de confiance
 * - Rappel discret / lien vers `SettingsScreen` pour modifier le profil musicien
 * - L'interface de partage / export `.ostinati` vit désormais dans l'onglet dédié `ShareScreen`.
 */
@Composable
fun NearbyLobbyScreen(
    state: NearbySessionState,
    trustedPeers: List<TrustedPeerEntity>,
    onCreateRoom: () -> Unit,
    onStartDiscovery: () -> Unit,
    onConnectToHost: (endpointId: String, pin: String) -> Unit,
    onLeaveRoom: () -> Unit,
    onUpdateRoomName: (String) -> Unit,
    onUpdateRoomMode: (NearbyRoomMode) -> Unit,
    onUpdateRole: (NearbyRole) -> Unit,
    onRegeneratePin: () -> Unit,
    onToggleSyncEnabled: (Boolean) -> Unit,
    onToggleTrustedPeer: (ConnectedPeer) -> Unit,
    onRemoveTrustedPeer: (TrustedPeerEntity) -> Unit,
    onOpenSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var permissionsGranted by remember {
        mutableStateOf(NearbyPermissions.hasAllPermissions(context))
    }
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Create, 1 = Join
    // Lot 9.6 : ne pas réinitialiser pendant la saisie (keyed sur Unit)
    var roomNameText by remember { mutableStateOf(state.roomName) }
    var hostToJoin by remember { mutableStateOf<DiscoveredHost?>(null) }
    var peerPendingRemove by remember { mutableStateOf<TrustedPeerEntity?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        permissionsGranted = result.values.all { it }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // En-tête
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.nav_nearby),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = OstinatiColors.Limetine.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = stringResource(R.string.nearby_offline_badge),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // Discret rappel / lien vers SettingsScreen pour éditer le profil musicien
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenSettingsClick)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.localProfile.summary(),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.nearby_edit_profile_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.settings_title),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Switch segmenté Créer / Rejoindre
        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                ) {
                    Text(stringResource(R.string.nearby_tab_create))
                }
                SegmentedButton(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                ) {
                    Text(stringResource(R.string.nearby_tab_join))
                }
            }
        }

        // Bannière de permissions Nearby (uniquement si non accordées)
        if (!permissionsGranted) {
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
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WifiTethering,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = stringResource(R.string.nearby_perm_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = stringResource(R.string.nearby_perm_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { permissionLauncher.launch(NearbyPermissions.requiredPermissions()) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = OstinatiColors.Limetine,
                                contentColor = OstinatiColors.Obsidian
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text(stringResource(R.string.nearby_perm_grant), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Statut / erreur / reconnexion douce
        if (state.reconnecting || state.statusMessage != null || state.errorMessage != null) {
            item {
                val isError = state.errorMessage != null
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isError) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (state.reconnecting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = state.errorMessage
                                ?: state.statusMessage
                                ?: stringResource(R.string.nearby_reconnecting),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isError) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }

        // Progression transfert P2P
        state.transferProgress?.let { prog ->
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = prog.title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        LinearProgressIndicator(
                            progress = { prog.fraction },
                            color = OstinatiColors.Limetine,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "${(prog.fraction * 100).toInt()} %",
                            style = TabularTextStyle.copy(fontSize = 12.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (selectedTab == 0) {
            // Carte Création de salon
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = roomNameText,
                            onValueChange = {
                                roomNameText = it
                                onUpdateRoomName(it)
                            },
                            label = { Text(stringResource(R.string.nearby_room_name)) },
                            placeholder = { Text("Ostinati Pupitre") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TogglePill(
                                selected = state.roomMode == NearbyRoomMode.PRIVATE_PIN,
                                icon = Icons.Rounded.Lock,
                                label = stringResource(R.string.nearby_room_private),
                                onClick = { onUpdateRoomMode(NearbyRoomMode.PRIVATE_PIN) },
                                modifier = Modifier.weight(1f)
                            )
                            TogglePill(
                                selected = state.roomMode == NearbyRoomMode.OPEN,
                                icon = Icons.Rounded.LockOpen,
                                label = stringResource(R.string.nearby_room_open),
                                onClick = { onUpdateRoomMode(NearbyRoomMode.OPEN) },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (state.roomMode == NearbyRoomMode.PRIVATE_PIN) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = state.pin.toCharArray().joinToString(" "),
                                    style = TabularTextStyle.copy(
                                        fontSize = 36.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 6.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                IconButton(onClick = onRegeneratePin) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = stringResource(R.string.nearby_regen_pin)
                                    )
                                }
                            }
                        }

                        // Rôle Chef / Collaboratif
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = state.role == NearbyRole.LEADER_READ_ONLY,
                                onClick = { onUpdateRole(NearbyRole.LEADER_READ_ONLY) },
                                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                            ) {
                                Text(
                                    text = stringResource(R.string.nearby_role_leader),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            SegmentedButton(
                                selected = state.role == NearbyRole.COLLABORATIVE,
                                onClick = { onUpdateRole(NearbyRole.COLLABORATIVE) },
                                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                            ) {
                                Text(
                                    text = stringResource(R.string.nearby_role_collab),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (state.mode == NearbySessionMode.HOSTING) {
                            OutlinedButton(
                                onClick = onLeaveRoom,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Text(stringResource(R.string.nearby_leave_room))
                            }
                        } else {
                            Button(
                                onClick = {
                                    if (permissionsGranted) onCreateRoom()
                                    else permissionLauncher.launch(NearbyPermissions.requiredPermissions())
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = OstinatiColors.Limetine,
                                    contentColor = OstinatiColors.Obsidian
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Text(stringResource(R.string.nearby_start_room), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        } else {
            // Carte Rejoindre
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
                        if (state.mode == NearbySessionMode.CONNECTED_CLIENT) {
                            OutlinedButton(
                                onClick = onLeaveRoom,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Text(stringResource(R.string.nearby_leave_room))
                            }
                        } else {
                            Button(
                                onClick = {
                                    if (permissionsGranted) onStartDiscovery()
                                    else permissionLauncher.launch(NearbyPermissions.requiredPermissions())
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = OstinatiColors.Limetine,
                                    contentColor = OstinatiColors.Obsidian
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Text(stringResource(R.string.nearby_tab_join), fontWeight = FontWeight.Bold)
                            }

                            if (state.discoveredHosts.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.nearby_discover_empty),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                state.discoveredHosts.forEach { host ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                if (host.isPinProtected) hostToJoin = host
                                                else onConnectToHost(host.endpointId, "")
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
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                                Text(host.roomName, fontWeight = FontWeight.SemiBold)
                                            }
                                            Text(
                                                text = stringResource(R.string.nearby_join_action),
                                                color = MaterialTheme.colorScheme.primary,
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
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = stringResource(R.string.nearby_sync_switch_sub),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = state.syncEnabled,
                        onCheckedChange = onToggleSyncEnabled,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = OstinatiColors.Obsidian,
                            checkedTrackColor = OstinatiColors.Limetine
                        )
                    )
                }
            }
        }

        // Participants connectés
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
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                painter = painterResource(peer.profile.instrumentLabel.resolveInstrumentIconRes()),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = peer.profile.summary(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (peer.isHost) {
                                    Text(
                                        text = stringResource(R.string.nearby_role_leader),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = if (peer.isTrusted) {
                                OstinatiColors.Limetine.copy(alpha = 0.16f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            contentColor = if (peer.isTrusted) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.clickable { onToggleTrustedPeer(peer) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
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

        // Carnet des Amis de confiance
        item {
            Text(
                text = stringResource(R.string.nearby_trusted_peers_title, trustedPeers.size),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        if (trustedPeers.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.nearby_trusted_peers_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(trustedPeers, key = { "trusted_${it.peerId}" }) { peer ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                painter = painterResource(peer.instrumentLabel.resolveInstrumentIconRes()),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = peer.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (peer.instrumentLabel.isNotBlank()) {
                                    Text(
                                        text = peer.instrumentLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        IconButton(onClick = { peerPendingRemove = peer }) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.nearby_remove_trusted),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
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

    peerPendingRemove?.let { peer ->
        DestructiveConfirmDialog(
            title = stringResource(R.string.confirm_remove_trusted_title),
            message = stringResource(R.string.confirm_remove_trusted_msg, peer.displayName),
            onConfirm = { onRemoveTrustedPeer(peer) },
            onDismiss = { peerPendingRemove = null }
        )
    }
}

@Composable
private fun TogglePill(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) OstinatiColors.Limetine.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) OstinatiColors.Limetine else MaterialTheme.colorScheme.outline
        ),
        modifier = modifier
            .height(48.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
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
                    onValueChange = { value -> pin = value.filter(Char::isDigit).take(4) },
                    label = { Text(stringResource(R.string.nearby_join_pin_hint)) },
                    singleLine = true,
                    textStyle = TabularTextStyle.copy(fontSize = 20.sp, letterSpacing = 4.sp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(pin) },
                enabled = pin.length == 4,
                colors = ButtonDefaults.buttonColors(
                    containerColor = OstinatiColors.Limetine,
                    contentColor = OstinatiColors.Obsidian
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
