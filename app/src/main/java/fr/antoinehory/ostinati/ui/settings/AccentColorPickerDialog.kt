package fr.antoinehory.ostinati.ui.settings

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.antoinehory.ostinati.R
import fr.antoinehory.ostinati.domain.theme.AccentContrast
import fr.antoinehory.ostinati.ui.theme.OstinatiColors

private val ACCENT_PRESETS: List<Int> = listOf(
    AccentContrast.DEFAULT_LIMETINE_ARGB, // Limetine
    0xFF00D4FF.toInt(), // Cyan
    0xFFFF6B4A.toInt(), // Corail
    0xFFF5A623.toInt(), // Ambre
    0xFFA78BFA.toInt(), // Violet
    0xFF10B981.toInt(), // Émeraude
    0xFFEC4899.toInt(), // Rose
    0xFF3B82F6.toInt()  // Bleu
)

private enum class ColorPickerTab { HSV, RGB, HEX }

/**
 * Sélecteur de couleur d'accent / highlight 100 % Compose Canvas pur (Lot 9.5) :
 * - Presets rapides
 * - Onglets Teinte/Saturation (HSV), RGB (3 sliders), Hex (`#RRGGBB`)
 * - Aperçu live (bouton avec contraste WCAG auto + curseur Papier / Nuit)
 * - Bouton 1 clic « Réinitialiser Limetine »
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccentColorPickerDialog(
    initialArgb: Int,
    onColorSelected: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var currentArgb by remember { mutableIntStateOf(initialArgb or (0xFF shl 24)) }
    var activeTab by remember { mutableStateOf(ColorPickerTab.HSV) }
    var hexInput by remember(currentArgb) { mutableStateOf(AccentContrast.hexOf(currentArgb)) }

    val hsv = remember(currentArgb) {
        FloatArray(3).also { AndroidColor.colorToHSV(currentArgb, it) }
    }
    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var sat by remember { mutableFloatStateOf(hsv[1]) }
    var value by remember { mutableFloatStateOf(hsv[2]) }

    fun setArgb(argb: Int) {
        val opaque = argb or (0xFF shl 24)
        currentArgb = opaque
        val out = FloatArray(3)
        AndroidColor.colorToHSV(opaque, out)
        hue = out[0]
        sat = out[1]
        value = out[2]
        hexInput = AccentContrast.hexOf(opaque)
    }

    fun applyHsv(h: Float, s: Float, v: Float) {
        hue = h.coerceIn(0f, 360f)
        sat = s.coerceIn(0f, 1f)
        value = v.coerceIn(0f, 1f)
        val opaque = AndroidColor.HSVToColor(floatArrayOf(hue, sat, value)) or (0xFF shl 24)
        currentArgb = opaque
        hexInput = AccentContrast.hexOf(opaque)
    }

    val previewColor = Color(currentArgb)
    val previewOnColor = Color(AccentContrast.bestOnAccentArgb(currentArgb))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.accent_picker_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Aperçu live (bouton + curseur Papier/Nuit)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {},
                        colors = ButtonDefaults.buttonColors(
                            containerColor = previewColor,
                            contentColor = previewOnColor
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(AccentContrast.hexOf(currentArgb), fontWeight = FontWeight.Bold)
                    }
                    // Mini aperçu curseur Papier / Nuit
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 36.dp, height = 38.dp)
                                .background(OstinatiColors.SheetPaper),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(26.dp)
                                    .background(previewColor)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(width = 36.dp, height = 38.dp)
                                .background(OstinatiColors.SheetNight),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(26.dp)
                                    .background(previewColor)
                            )
                        }
                    }
                }

                // Presets rapides
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ACCENT_PRESETS.forEach { preset ->
                        val selected = (preset and 0xFFFFFF) == (currentArgb and 0xFFFFFF)
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(preset))
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable { setArgb(preset) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = Color(AccentContrast.bestOnAccentArgb(preset)),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Onglets HSV / RGB / Hex
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = activeTab == ColorPickerTab.HSV,
                        onClick = { activeTab = ColorPickerTab.HSV },
                        label = { Text("HSV") }
                    )
                    FilterChip(
                        selected = activeTab == ColorPickerTab.RGB,
                        onClick = { activeTab = ColorPickerTab.RGB },
                        label = { Text("RGB") }
                    )
                    FilterChip(
                        selected = activeTab == ColorPickerTab.HEX,
                        onClick = { activeTab = ColorPickerTab.HEX },
                        label = { Text("Hex") }
                    )
                }

                when (activeTab) {
                    ColorPickerTab.HSV -> {
                        val pureHueColor = Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f)))
                        // Carré Saturation / Valeur
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .pointerInput(hue) {
                                    detectTapGestures { pos ->
                                        applyHsv(
                                            hue,
                                            (pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f),
                                            (1f - pos.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        )
                                    }
                                }
                                .pointerInput(hue) {
                                    detectDragGestures { change, _ ->
                                        change.consume()
                                        val pos = change.position
                                        applyHsv(
                                            hue,
                                            (pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f),
                                            (1f - pos.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        )
                                    }
                                }
                        ) {
                            drawRect(brush = Brush.horizontalGradient(listOf(Color.White, pureHueColor)))
                            drawRect(brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                            val cx = sat * size.width
                            val cy = (1f - value) * size.height
                            drawCircle(
                                color = Color.White,
                                radius = 9.dp.toPx(),
                                center = Offset(cx, cy),
                                style = Stroke(width = 2.5.dp.toPx())
                            )
                            drawCircle(
                                color = Color.Black.copy(alpha = 0.45f),
                                radius = 11.dp.toPx(),
                                center = Offset(cx, cy),
                                style = Stroke(width = 1.dp.toPx())
                            )
                        }

                        // Slider Teinte (0..360)
                        val hueColors = remember {
                            listOf(
                                Color.Red, Color.Yellow, Color.Green, Color.Cyan,
                                Color.Blue, Color.Magenta, Color.Red
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(28.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Brush.horizontalGradient(hueColors)),
                            contentAlignment = Alignment.Center
                        ) {
                            Slider(
                                value = hue,
                                onValueChange = { applyHsv(it, sat, value) },
                                valueRange = 0f..360f,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    ColorPickerTab.RGB -> {
                        val r = (currentArgb ushr 16) and 0xFF
                        val g = (currentArgb ushr 8) and 0xFF
                        val b = currentArgb and 0xFF
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("R : $r", style = MaterialTheme.typography.labelMedium)
                            Slider(
                                value = r.toFloat(),
                                onValueChange = { setArgb((0xFF shl 24) or (it.toInt() shl 16) or (g shl 8) or b) },
                                valueRange = 0f..255f
                            )
                            Text("G : $g", style = MaterialTheme.typography.labelMedium)
                            Slider(
                                value = g.toFloat(),
                                onValueChange = { setArgb((0xFF shl 24) or (r shl 16) or (it.toInt() shl 8) or b) },
                                valueRange = 0f..255f
                            )
                            Text("B : $b", style = MaterialTheme.typography.labelMedium)
                            Slider(
                                value = b.toFloat(),
                                onValueChange = { setArgb((0xFF shl 24) or (r shl 16) or (g shl 8) or it.toInt()) },
                                valueRange = 0f..255f
                            )
                        }
                    }

                    ColorPickerTab.HEX -> {
                        OutlinedTextField(
                            value = hexInput,
                            onValueChange = { raw ->
                                hexInput = raw.take(7)
                                AccentContrast.parseHex(raw)?.let { parsed ->
                                    currentArgb = parsed
                                    val out = FloatArray(3)
                                    AndroidColor.colorToHSV(parsed, out)
                                    hue = out[0]; sat = out[1]; value = out[2]
                                }
                            },
                            label = { Text("#RRGGBB") },
                            singleLine = true,
                            isError = AccentContrast.parseHex(hexInput) == null,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Spacer(Modifier.height(2.dp))
                TextButton(
                    onClick = { setArgb(AccentContrast.DEFAULT_LIMETINE_ARGB) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.accent_picker_reset_limetine))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onColorSelected(currentArgb)
                onDismiss()
            }) {
                Text(stringResource(R.string.action_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
