package fr.antoinehory.ostinati.ui.settings

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import fr.antoinehory.ostinati.R
import fr.antoinehory.ostinati.data.preferences.AppSettings
import fr.antoinehory.ostinati.data.preferences.AppThemeMode
import fr.antoinehory.ostinati.data.storage.SoundFontEntry
import fr.antoinehory.ostinati.domain.model.SheetThemeMode
import fr.antoinehory.ostinati.domain.model.StaffLabelsMode
import fr.antoinehory.ostinati.domain.music.EnharmonicPreference
import fr.antoinehory.ostinati.domain.music.InstrumentCatalog
import fr.antoinehory.ostinati.domain.music.InstrumentFamily
import fr.antoinehory.ostinati.domain.theme.AccentContrast
import fr.antoinehory.ostinati.ui.components.DestructiveConfirmDialog
import fr.antoinehory.ostinati.ui.components.iconRes
import fr.antoinehory.ostinati.ui.components.labelRes
import fr.antoinehory.ostinati.ui.reader.PedalAction
import fr.antoinehory.ostinati.ui.theme.OstinatiColors
import fr.antoinehory.ostinati.ui.theme.OstinatiTheme
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private const val THIRTY_DAYS_MS = 30L * 24L * 60L * 60L * 1000L
private const val URL_SOUNDFONT_GENERALUSER = "https://schristiancollins.com/generaluser.php"
private const val URL_SOUNDFONT_FLUIDR3 = "https://member.keymusician.com/Member/FluidR3_GM/index.html"
private const val URL_SOUNDFONT_MUSESCORE = "https://musescore.org/en/handbook/3/soundfonts-and-sfz-files"

@Composable
fun SettingsScreen(
    settings: AppSettings,
    soundFonts: List<SoundFontEntry>,
    scoreCount: Int,
    groupTags: List<String>,
    onBackClick: () -> Unit,
    onUpdateProfile: (name: String, instrumentLabel: String) -> Unit,
    onUpdateAppThemeMode: (AppThemeMode) -> Unit,
    onUpdateDefaultSheetTheme: (SheetThemeMode) -> Unit,
    onUpdateDefaultZoomScale: (Float) -> Unit,
    onUpdateAutoScrollAnticipated: (Boolean) -> Unit,
    onUpdateKeepScreenOn: (Boolean) -> Unit,
    onUpdateEcoModeEnabled: (Boolean) -> Unit,
    onUpdateDefaultTouchLock: (Boolean) -> Unit,
    onSelectSoundFont: (String) -> Unit,
    onImportSoundFontClick: () -> Unit,
    onDeleteSoundFont: (String) -> Unit,
    onTestSoundFontA440: (String) -> Unit,
    onUpdateFocusDuckDb: (Float) -> Unit,
    onUpdateCountInBars: (Int) -> Unit,
    onUpdateMetronomeVolume: (Float) -> Unit,
    onUpdateEnharmonic: (EnharmonicPreference) -> Unit,
    onUpdatePedalNextAction: (PedalAction) -> Unit,
    onUpdatePedalPrevAction: (PedalAction) -> Unit,
    onUpdatePedalCenterAction: (PedalAction) -> Unit,
    onExportFullBackup: () -> Unit,
    onExportGroup: (String) -> Unit,
    onRestoreBackupClick: () -> Unit,
    onUpdateLanguageTag: (String) -> Unit,
    onResetSettingsOnly: () -> Unit,
    modifier: Modifier = Modifier,
    estimatedOutputLatencyMs: Int = 0,
    onUpdateAudioSyncOffsetMs: (Int) -> Unit = {},
    onUpdateBluetoothMediaControls: (Boolean) -> Unit = {},
    onUpdateDefaultStaffLabelsMode: (StaffLabelsMode) -> Unit = {},
    onUpdateAccentColorArgb: (Int) -> Unit = {},
    onUpdateMidiArticulationsEnabled: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    // Lot 9.6 : ne pas réinitialiser pendant la saisie (keyed sur Unit, jamais sur settings.displayName)
    var nameText by remember { mutableStateOf(settings.displayName) }
    var showInstrumentPicker by remember { mutableStateOf(false) }
    var showGroupExportPicker by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showAccentPicker by remember { mutableStateOf(false) }
    var sf2PendingDelete by remember { mutableStateOf<SoundFontEntry?>(null) }

    val nowMs = System.currentTimeMillis()
    val backupReminderActive = remember(settings.lastBackupEpochMs, scoreCount) {
        (settings.lastBackupEpochMs == 0L && scoreCount >= 10) ||
            (settings.lastBackupEpochMs > 0L && nowMs - settings.lastBackupEpochMs > THIRTY_DAYS_MS)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Barre haute
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBackClick) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back)
                    )
                }
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Aperçu instantané des thèmes
            item {
                ThemePreviewCard(
                    appThemeMode = settings.appThemeMode,
                    sheetTheme = settings.defaultSheetTheme
                )
            }

            // 2. Profil musicien
            item {
                SettingsSectionCard(title = stringResource(R.string.settings_section_profile)) {
                    OutlinedTextField(
                        value = nameText,
                        onValueChange = {
                            nameText = it
                            onUpdateProfile(it, settings.instrumentLabel)
                        },
                        label = { Text(stringResource(R.string.nearby_profile_name)) },
                        placeholder = { Text(stringResource(R.string.nearby_default_musician_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showInstrumentPicker = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val matchedProfile = remember(settings.instrumentLabel) {
                                InstrumentCatalog.all.firstOrNull {
                                    it.displayName.equals(settings.instrumentLabel, ignoreCase = true) ||
                                        it.shortName.equals(settings.instrumentLabel, ignoreCase = true)
                                }
                            }
                            if (matchedProfile != null) {
                                Icon(
                                    painter = painterResource(matchedProfile.iconRes()),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.nearby_profile_instrument),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = settings.instrumentLabel.ifBlank { stringResource(R.string.settings_choose_instrument) },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = stringResource(R.string.settings_change),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // 3. Affichage & Thèmes
            item {
                SettingsSectionCard(title = stringResource(R.string.settings_section_display)) {
                    Text(
                        text = stringResource(R.string.settings_ui_theme),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val options = listOf(
                            AppThemeMode.DARK to R.string.settings_theme_obsidian,
                            AppThemeMode.LIGHT to R.string.settings_theme_light,
                            AppThemeMode.SYSTEM to R.string.settings_theme_system
                        )
                        options.forEachIndexed { idx, (mode, labelRes) ->
                            SegmentedButton(
                                selected = settings.appThemeMode == mode,
                                onClick = { onUpdateAppThemeMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(idx, options.size)
                            ) {
                                Text(stringResource(labelRes), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    Text(
                        text = stringResource(R.string.settings_default_sheet_theme),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val sheets = listOf(
                            SheetThemeMode.PAPER to R.string.theme_paper,
                            SheetThemeMode.NIGHT to R.string.theme_night
                        )
                        sheets.forEachIndexed { idx, (mode, labelRes) ->
                            SegmentedButton(
                                selected = settings.defaultSheetTheme == mode,
                                onClick = { onUpdateDefaultSheetTheme(mode) },
                                shape = SegmentedButtonDefaults.itemShape(idx, sheets.size)
                            ) {
                                Text(stringResource(labelRes))
                            }
                        }
                    }

                    SettingsSliderRow(
                        label = stringResource(R.string.settings_default_zoom),
                        valueLabel = "${(settings.defaultZoomScale * 100).roundToInt()} %",
                        value = settings.defaultZoomScale,
                        range = 0.6f..1.8f,
                        onValueChange = onUpdateDefaultZoomScale
                    )

                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_autoscroll),
                        subtitle = stringResource(R.string.settings_autoscroll_sub),
                        checked = settings.autoScrollAnticipated,
                        onCheckedChange = onUpdateAutoScrollAnticipated
                    )

                    // Lot 9.4 : Mode par défaut des noms d'instruments en tête de portée
                    Text(
                        text = stringResource(R.string.staff_labels_section_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val labelModes = listOf(
                            StaffLabelsMode.ALL_SYSTEMS to R.string.staff_labels_all,
                            StaffLabelsMode.FIRST_SYSTEM_ONLY to R.string.staff_labels_first_only,
                            StaffLabelsMode.HIDDEN to R.string.staff_labels_hidden
                        )
                        labelModes.forEachIndexed { idx, (mode, res) ->
                            SegmentedButton(
                                selected = settings.defaultStaffLabelsMode == mode,
                                onClick = { onUpdateDefaultStaffLabelsMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(idx, labelModes.size)
                            ) {
                                Text(stringResource(res), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    // Lot 9.5 : Couleur d'accent / highlight personnalisable
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAccentPicker = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(settings.accentColorArgb))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_accent_color_title),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = AccentContrast.hexOf(settings.accentColorArgb),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = stringResource(R.string.settings_change),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // 4. Pupitre & Batterie
            item {
                SettingsSectionCard(title = stringResource(R.string.settings_section_stand)) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_keep_screen_on),
                        subtitle = stringResource(R.string.settings_keep_screen_on_sub),
                        checked = settings.keepScreenOn,
                        onCheckedChange = onUpdateKeepScreenOn
                    )
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_eco_mode),
                        subtitle = stringResource(R.string.settings_eco_mode_sub),
                        checked = settings.ecoModeEnabled,
                        onCheckedChange = onUpdateEcoModeEnabled
                    )
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_default_touch_lock),
                        subtitle = stringResource(R.string.settings_default_touch_lock_sub),
                        checked = settings.defaultTouchLock,
                        onCheckedChange = onUpdateDefaultTouchLock
                    )
                }
            }

            // 5. Audio & Travail
            item {
                SettingsSectionCard(title = stringResource(R.string.settings_section_audio)) {
                    // Gestion SoundFonts .sf2 (titre + rangée de 2 boutons aérés pleine largeur)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.soundfonts_title),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onTestSoundFontA440(settings.activeSoundFontId) },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                            ) {
                                Icon(Icons.Rounded.GraphicEq, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.settings_test_a440),
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = onImportSoundFontClick,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = OstinatiColors.Limetine,
                                    contentColor = OstinatiColors.Obsidian
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                            ) {
                                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.import_sf2),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    soundFonts.forEach { sf2 ->
                        val selected = sf2.id == settings.activeSoundFontId
                        val sizeMb = remember(sf2.sizeBytes, sf2.isBuiltIn) {
                            if (sf2.isBuiltIn) "5.9 MB"
                            else String.format(Locale.US, "%.1f MB", sf2.sizeBytes / (1024.0 * 1024.0))
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) OstinatiColors.Limetine.copy(alpha = 0.14f)
                            else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                1.dp,
                                if (selected) OstinatiColors.Limetine else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectSoundFont(sf2.id) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = sf2.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (sf2.isBuiltIn) {
                                            "${stringResource(R.string.built_in_badge)} • $sizeMb"
                                        } else sizeMb,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (!sf2.isBuiltIn) {
                                    IconButton(onClick = { sf2PendingDelete = sf2 }) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = stringResource(R.string.delete_sf2),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Accès navigateur externe vers des SoundFonts open source supérieures (0 permission INTERNET)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.settings_sf2_external_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ExternalLinkPill("GeneralUser GS", Modifier.weight(1f)) {
                                openExternalUrl(context, URL_SOUNDFONT_GENERALUSER)
                            }
                            ExternalLinkPill("FluidR3 GM", Modifier.weight(1f)) {
                                openExternalUrl(context, URL_SOUNDFONT_FLUIDR3)
                            }
                            ExternalLinkPill("MuseScore", Modifier.weight(1f)) {
                                openExternalUrl(context, URL_SOUNDFONT_MUSESCORE)
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                    SettingsSliderRow(
                        label = stringResource(R.string.focus_duck_label),
                        valueLabel = "${settings.defaultFocusDuckDb.roundToInt()} dB",
                        value = settings.defaultFocusDuckDb,
                        range = -24f..-6f,
                        onValueChange = onUpdateFocusDuckDb
                    )

                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_midi_articulations_title),
                        subtitle = stringResource(R.string.settings_midi_articulations_sub),
                        checked = settings.midiArticulationsEnabled,
                        onCheckedChange = onUpdateMidiArticulationsEnabled
                    )

                    Text(
                        text = stringResource(R.string.count_in_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        listOf(0, 1, 2).forEachIndexed { idx, bars ->
                            SegmentedButton(
                                selected = settings.defaultCountInBars == bars,
                                onClick = { onUpdateCountInBars(bars) },
                                shape = SegmentedButtonDefaults.itemShape(idx, 3)
                            ) {
                                Text(stringResource(R.string.count_in_bars, bars))
                            }
                        }
                    }

                    SettingsSliderRow(
                        label = stringResource(R.string.metronome_label),
                        valueLabel = "${(settings.defaultMetronomeVolume * 100).roundToInt()} %",
                        value = settings.defaultMetronomeVolume,
                        range = 0f..1f,
                        onValueChange = onUpdateMetronomeVolume
                    )

                    // Lot 8.3 : Offset fin audio/curseur (latence Bluetooth A2DP)
                    SettingsSliderRow(
                        label = stringResource(R.string.settings_bt_sync_offset),
                        valueLabel = if (settings.audioSyncOffsetMs > 0) "+${settings.audioSyncOffsetMs} ms" else "${settings.audioSyncOffsetMs} ms",
                        value = settings.audioSyncOffsetMs.toFloat(),
                        range = -250f..250f,
                        onValueChange = { onUpdateAudioSyncOffsetMs(it.roundToInt()) }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(0 to "0 ms", -120 to "-120 ms", -180 to "-180 ms").forEach { (preset, label) ->
                            FilterChip(
                                selected = settings.audioSyncOffsetMs == preset,
                                onClick = { onUpdateAudioSyncOffsetMs(preset) },
                                label = {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
                                    )
                                }
                            )
                        }
                        if (estimatedOutputLatencyMs > 0) {
                            Spacer(modifier = Modifier.weight(1f))
                            Text(
                                text = "AAudio: ${estimatedOutputLatencyMs}ms",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Lot 8.6 : Contrôles écouteurs Bluetooth (MediaSession)
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_bt_media_controls),
                        subtitle = stringResource(R.string.settings_bt_media_controls_sub),
                        checked = settings.bluetoothMediaControlsEnabled,
                        onCheckedChange = onUpdateBluetoothMediaControls
                    )

                    Text(
                        text = stringResource(R.string.settings_default_enharmonic),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val prefs = listOf(
                            EnharmonicPreference.AUTO to R.string.transpose_enharmonic_auto,
                            EnharmonicPreference.SHARP to R.string.transpose_enharmonic_sharp,
                            EnharmonicPreference.FLAT to R.string.transpose_enharmonic_flat
                        )
                        prefs.forEachIndexed { idx, (pref, labelRes) ->
                            SegmentedButton(
                                selected = settings.defaultEnharmonic == pref,
                                onClick = { onUpdateEnharmonic(pref) },
                                shape = SegmentedButtonDefaults.itemShape(idx, prefs.size)
                            ) {
                                Text(stringResource(labelRes))
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                    // Mapping pédale Bluetooth HID : schéma visuel 3 touches avec icônes officielles
                    Text(
                        text = stringResource(R.string.settings_pedal_title),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PedalTileButton(
                            keyLabel = stringResource(R.string.settings_pedal_prev),
                            selected = settings.pedalPrevAction,
                            onSelect = onUpdatePedalPrevAction,
                            modifier = Modifier.weight(1f)
                        )
                        PedalTileButton(
                            keyLabel = stringResource(R.string.settings_pedal_center),
                            selected = settings.pedalCenterAction,
                            onSelect = onUpdatePedalCenterAction,
                            modifier = Modifier.weight(1f)
                        )
                        PedalTileButton(
                            keyLabel = stringResource(R.string.settings_pedal_next),
                            selected = settings.pedalNextAction,
                            onSelect = onUpdatePedalNextAction,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 6. Sauvegardes & Restauration
            item {
                SettingsSectionCard(title = stringResource(R.string.settings_section_backup)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val lastExportText = if (settings.lastBackupEpochMs > 0L) {
                            val fmt = DateFormat.getDateInstance(DateFormat.MEDIUM)
                            stringResource(R.string.settings_last_backup, fmt.format(Date(settings.lastBackupEpochMs)))
                        } else {
                            stringResource(R.string.settings_never_backed_up)
                        }
                        Text(
                            text = lastExportText,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        if (backupReminderActive) {
                            Surface(
                                shape = CircleShape,
                                color = OstinatiColors.Limetine
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_backup_reminder),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = OstinatiColors.Obsidian,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Button(
                        onClick = onExportFullBackup,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = OstinatiColors.Limetine,
                            contentColor = OstinatiColors.Obsidian
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Rounded.FolderZip, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.nearby_share_backup), fontWeight = FontWeight.Bold)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showGroupExportPicker = true },
                            enabled = groupTags.isNotEmpty(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.UploadFile, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(R.string.nearby_share_group),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = onRestoreBackupClick,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Restore, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(R.string.settings_restore_backup),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 7. Langue in-app (grille compacte avec drapeaux vectoriels XML officiels)
            item {
                SettingsSectionCard(title = stringResource(R.string.settings_section_language)) {
                    val langs = listOf(
                        Triple("", "SYS", null),
                        Triple("fr", "FR", R.drawable.ic_flag_fr),
                        Triple("en", "EN", R.drawable.ic_flag_gb),
                        Triple("de", "DE", R.drawable.ic_flag_de),
                        Triple("es", "ES", R.drawable.ic_flag_es),
                        Triple("pt", "PT", R.drawable.ic_flag_pt)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        langs.chunked(3).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowItems.forEach { (tag, code, flagRes) ->
                                    val isSelected = settings.languageTag.equals(tag, ignoreCase = true)
                                    Surface(
                                        onClick = { onUpdateLanguageTag(tag) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(
                                            alpha = if (isSelected) 0.7f else 0.35f
                                        ),
                                        border = BorderStroke(
                                            width = if (isSelected) 1.5.dp else 1.dp,
                                            color = if (isSelected) OstinatiColors.Limetine else MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (flagRes != null) {
                                                androidx.compose.foundation.Image(
                                                    painter = androidx.compose.ui.res.painterResource(flagRes),
                                                    contentDescription = code,
                                                    modifier = Modifier
                                                        .size(width = 22.dp, height = 15.dp)
                                                        .clip(RoundedCornerShape(2.dp))
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Rounded.Language,
                                                    contentDescription = code,
                                                    tint = if (isSelected) OstinatiColors.Limetine else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            Text(
                                                text = code,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSelected) OstinatiColors.Limetine else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 8. Réinitialisation propre (DataStore uniquement)
            item {
                TextButton(
                    onClick = { showResetConfirm = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.settings_reset_only),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showInstrumentPicker) {
        InstrumentPickerDialog(
            currentLabel = settings.instrumentLabel,
            onDismiss = { showInstrumentPicker = false },
            onSelect = { selected ->
                showInstrumentPicker = false
                onUpdateProfile(nameText, selected)
            }
        )
    }

    if (showAccentPicker) {
        AccentColorPickerDialog(
            initialArgb = settings.accentColorArgb,
            onColorSelected = onUpdateAccentColorArgb,
            onDismiss = { showAccentPicker = false }
        )
    }

    sf2PendingDelete?.let { sf2 ->
        DestructiveConfirmDialog(
            title = stringResource(R.string.confirm_delete_sf2_title),
            message = stringResource(R.string.confirm_delete_sf2_msg, sf2.displayName),
            onConfirm = { onDeleteSoundFont(sf2.id) },
            onDismiss = { sf2PendingDelete = null }
        )
    }

    if (showGroupExportPicker) {
        AlertDialog(
            onDismissRequest = { showGroupExportPicker = false },
            title = { Text(stringResource(R.string.nearby_share_group)) },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(groupTags) { tag ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showGroupExportPicker = false
                                    onExportGroup(tag)
                                }
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showGroupExportPicker = false }) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(stringResource(R.string.settings_reset_confirm_title)) },
            text = { Text(stringResource(R.string.settings_reset_confirm_msg)) },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirm = false
                        onResetSettingsOnly()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = OstinatiColors.Limetine,
                        contentColor = OstinatiColors.Obsidian
                    )
                ) {
                    Text(stringResource(R.string.settings_reset_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun ThemePreviewCard(
    appThemeMode: AppThemeMode,
    sheetTheme: SheetThemeMode
) {
    val isDarkUi = when (appThemeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
    }
    val uiBg = if (isDarkUi) OstinatiColors.Obsidian else OstinatiColors.PaperLight
    val uiSurface = if (isDarkUi) OstinatiColors.SurfaceDark else OstinatiColors.SurfaceLight
    val uiText = if (isDarkUi) Color(0xFFF0F2F5) else OstinatiColors.InkLight
    val sheetBg = if (sheetTheme == SheetThemeMode.NIGHT) OstinatiColors.SheetNight else OstinatiColors.SheetPaper
    val sheetLine = if (sheetTheme == SheetThemeMode.NIGHT) Color(0xFFECEFF4).copy(alpha = 0.35f) else OstinatiColors.InkLight.copy(alpha = 0.3f)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = uiSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .background(uiBg)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Mini partition preview
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(60.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(sheetBg)
                    .padding(horizontal = 8.dp, vertical = 10.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(5) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(sheetLine)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(42.dp)
                        .align(Alignment.Center)
                        .background(OstinatiColors.Limetine)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.settings_preview_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = uiText
                )
                Text(
                    text = "${if (isDarkUi) "Obsidienne" else "Clair"} • ${stringResource(if (sheetTheme == SheetThemeMode.NIGHT) R.string.theme_night else R.string.theme_paper)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = uiText.copy(alpha = 0.72f)
                )
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(OstinatiColors.Limetine),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = null,
                    tint = OstinatiColors.Obsidian,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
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
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = OstinatiColors.Obsidian,
                checkedTrackColor = OstinatiColors.Limetine
            )
        )
    }
}

@Composable
private fun SettingsSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = OstinatiColors.Limetine,
                activeTrackColor = OstinatiColors.Limetine
            )
        )
    }
}

@Composable
private fun ExternalLinkPill(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
            .height(36.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(2.dp))
            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(11.dp))
        }
    }
}

@Composable
private fun PedalTileButton(
    keyLabel: String,
    selected: PedalAction,
    onSelect: (PedalAction) -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val actions = listOf(
        PedalAction.PREVIOUS_PAGE_OR_SCORE to R.string.settings_pedal_action_prev,
        PedalAction.TOGGLE_PLAY_PAUSE to R.string.settings_pedal_action_play,
        PedalAction.NEXT_PAGE_OR_SCORE to R.string.settings_pedal_action_next
    )
    fun iconFor(action: PedalAction) = when (action) {
        PedalAction.PREVIOUS_PAGE_OR_SCORE -> Icons.Rounded.SkipPrevious
        PedalAction.TOGGLE_PLAY_PAUSE -> Icons.Rounded.PlayArrow
        PedalAction.NEXT_PAGE_OR_SCORE -> Icons.Rounded.SkipNext
    }
    val selectedLabelRes = actions.firstOrNull { it.first == selected }?.second ?: R.string.settings_pedal_action_play

    Box(modifier = modifier) {
        Surface(
            onClick = { menuExpanded = true },
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = iconFor(selected),
                    contentDescription = null,
                    tint = OstinatiColors.Limetine,
                    modifier = Modifier.size(26.dp)
                )
                Text(
                    text = keyLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(selectedLabelRes),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false }
        ) {
            actions.forEach { (action, res) ->
                val isCurrent = action == selected
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(res),
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                            color = if (isCurrent) OstinatiColors.Limetine else MaterialTheme.colorScheme.onSurface
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = iconFor(action),
                            contentDescription = null,
                            tint = if (isCurrent) OstinatiColors.Limetine else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    onClick = {
                        onSelect(action)
                        menuExpanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun InstrumentPickerDialog(
    currentLabel: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var customText by remember { mutableStateOf(currentLabel) }

    val grouped = remember(search) {
        val q = search.trim().lowercase()
        val matches = if (q.isEmpty()) InstrumentCatalog.all else InstrumentCatalog.all.filter { profile ->
            profile.displayName.lowercase().contains(q) ||
                profile.shortName.lowercase().contains(q) ||
                profile.keywords.any { it.lowercase().contains(q) }
        }
        InstrumentFamily.entries.mapNotNull { family ->
            val list = matches.filter { it.family == family }
            if (list.isEmpty()) null else family to list
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_choose_instrument)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text(stringResource(R.string.transpose_search_hint)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = {
                        if (search.isNotEmpty()) {
                            IconButton(onClick = { search = "" }) {
                                Icon(Icons.Rounded.Close, null)
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier.heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    grouped.forEach { (family, profiles) ->
                        item(key = "header_${family.name}") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                            ) {
                                Icon(
                                    painter = painterResource(family.iconRes()),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(family.labelRes()),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        items(profiles, key = { it.id }) { profile ->
                            val isSelected = profile.displayName.equals(currentLabel, ignoreCase = true)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) {
                                    OstinatiColors.Limetine.copy(alpha = 0.16f)
                                } else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelect(profile.displayName) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(profile.iconRes()),
                                        contentDescription = null,
                                        tint = if (isSelected) OstinatiColors.Limetine else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = profile.displayName,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = customText,
                    onValueChange = { customText = it },
                    label = { Text(stringResource(R.string.settings_custom_instrument)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSelect(customText.trim().ifEmpty { "Instrument" }) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = OstinatiColors.Limetine,
                    contentColor = OstinatiColors.Obsidian
                )
            ) {
                Text(stringResource(R.string.transpose_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

private fun openExternalUrl(context: android.content.Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, url.toUri()).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
