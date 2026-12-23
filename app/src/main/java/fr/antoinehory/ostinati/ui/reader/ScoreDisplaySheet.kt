package fr.antoinehory.ostinati.ui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.antoinehory.ostinati.R
import fr.antoinehory.ostinati.domain.model.StaffLabelsMode
import fr.antoinehory.ostinati.ui.components.DestructiveConfirmDialog
import kotlin.math.roundToInt

/**
 * Feuille modale compacte d'affichage du lecteur (Lot 9.4) :
 * - Zoom vectoriel `60 %..180 %` (slider appliqué au relâchement `onValueChangeFinished`
 *   pour éviter tout relayout Verovio en rafale)
 * - Mode d'affichage des noms d'instruments en tête de portée (global ou surcharge partition)
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScoreDisplaySheet(
    zoomScale: Float,
    staffLabelsModeOverride: StaffLabelsMode?,
    defaultStaffLabelsMode: StaffLabelsMode,
    onZoomCommitted: (Float) -> Unit,
    onStaffLabelsModeSelected: (StaffLabelsMode?) -> Unit,
    onDismiss: () -> Unit,
    scoreTitle: String = "",
    onResetScoreSettings: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draftZoom by remember(zoomScale) { mutableFloatStateOf(zoomScale) }
    var showResetConfirm by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.display_sheet_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            // Section Zoom
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.display_zoom_label),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "${(draftZoom * 100f).roundToInt()} %",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Slider(
                value = draftZoom,
                onValueChange = { draftZoom = it },
                onValueChangeFinished = {
                    val snapped = ((draftZoom * 20f).roundToInt() / 20f)
                        .coerceIn(ScoreReaderViewModel.MIN_ZOOM_SCALE, ScoreReaderViewModel.MAX_ZOOM_SCALE)
                    draftZoom = snapped
                    onZoomCommitted(snapped)
                },
                valueRange = ScoreReaderViewModel.MIN_ZOOM_SCALE..ScoreReaderViewModel.MAX_ZOOM_SCALE,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalIconButton(
                    onClick = {
                        val next = (draftZoom - ScoreReaderViewModel.ZOOM_STEP)
                            .coerceIn(ScoreReaderViewModel.MIN_ZOOM_SCALE, ScoreReaderViewModel.MAX_ZOOM_SCALE)
                        draftZoom = next
                        onZoomCommitted(next)
                    }
                ) {
                    Icon(Icons.Rounded.Remove, contentDescription = stringResource(R.string.zoom_out))
                }
                TextButton(
                    onClick = {
                        draftZoom = 1.0f
                        onZoomCommitted(1.0f)
                    }
                ) {
                    Text(stringResource(R.string.display_zoom_reset))
                }
                FilledTonalIconButton(
                    onClick = {
                        val next = (draftZoom + ScoreReaderViewModel.ZOOM_STEP)
                            .coerceIn(ScoreReaderViewModel.MIN_ZOOM_SCALE, ScoreReaderViewModel.MAX_ZOOM_SCALE)
                        draftZoom = next
                        onZoomCommitted(next)
                    }
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.zoom_in))
                }
            }

            Spacer(Modifier.height(4.dp))

            // Section Noms d'instruments en tête de portée
            Text(
                text = stringResource(R.string.staff_labels_section_title),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val defaultLabel = when (defaultStaffLabelsMode) {
                    StaffLabelsMode.ALL_SYSTEMS -> stringResource(R.string.staff_labels_all)
                    StaffLabelsMode.FIRST_SYSTEM_ONLY -> stringResource(R.string.staff_labels_first_only)
                    StaffLabelsMode.HIDDEN -> stringResource(R.string.staff_labels_hidden)
                }
                FilterChip(
                    selected = staffLabelsModeOverride == null,
                    onClick = { onStaffLabelsModeSelected(null) },
                    label = { Text(stringResource(R.string.staff_labels_global_fmt, defaultLabel)) }
                )
                FilterChip(
                    selected = staffLabelsModeOverride == StaffLabelsMode.ALL_SYSTEMS,
                    onClick = { onStaffLabelsModeSelected(StaffLabelsMode.ALL_SYSTEMS) },
                    label = { Text(stringResource(R.string.staff_labels_all)) }
                )
                FilterChip(
                    selected = staffLabelsModeOverride == StaffLabelsMode.FIRST_SYSTEM_ONLY,
                    onClick = { onStaffLabelsModeSelected(StaffLabelsMode.FIRST_SYSTEM_ONLY) },
                    label = { Text(stringResource(R.string.staff_labels_first_only)) }
                )
                FilterChip(
                    selected = staffLabelsModeOverride == StaffLabelsMode.HIDDEN,
                    onClick = { onStaffLabelsModeSelected(StaffLabelsMode.HIDDEN) },
                    label = { Text(stringResource(R.string.staff_labels_hidden)) }
                )
            }

            if (onResetScoreSettings != null) {
                HorizontalDivider(modifier = Modifier.padding(top = 4.dp))
                OutlinedButton(
                    onClick = { showResetConfirm = true },
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.score_reset_settings_action))
                }
            }
        }
    }

    if (showResetConfirm && onResetScoreSettings != null) {
        DestructiveConfirmDialog(
            title = stringResource(R.string.score_reset_settings_confirm_title),
            message = stringResource(R.string.score_reset_settings_confirm_msg, scoreTitle),
            confirmLabel = stringResource(R.string.score_reset_settings_confirm_btn),
            onConfirm = {
                showResetConfirm = false
                onResetScoreSettings()
            },
            onDismiss = { showResetConfirm = false }
        )
    }
}
