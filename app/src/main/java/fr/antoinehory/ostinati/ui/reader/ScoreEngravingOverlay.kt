package fr.antoinehory.ostinati.ui.reader

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fr.antoinehory.ostinati.R
import fr.antoinehory.ostinati.domain.model.SheetThemeMode
import fr.antoinehory.ostinati.domain.playback.ScoreLoadingStage
import fr.antoinehory.ostinati.ui.theme.OstinatiColors
import fr.antoinehory.ostinati.ui.theme.OstinatiTheme
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

/**
 * Overlay de chargement progressif thématisé pour la gravure Verovio (Lot 7.2, ADR-019).
 *
 * - Fond immédiatement assorti au [SheetThemeMode] (zéro flash blanc).
 * - Portées squelettes avec shimmer doux déclenché après ~150 ms (zéro clignotement sur petites partitions).
 * - Animation complètement coupée (0 FPS) dès que [visible] passe à `false` / `ScoreLoadingStage.READY`.
 * - Fondu sortant fluide via `graphicsLayer { alpha = ... }` sans recomposition coûteuse.
 * - Message rassurant affiché au-delà de 2,5 s pour les gros conducteurs multi-voix.
 */
@Composable
fun ScoreEngravingOverlay(
    visible: Boolean,
    stage: ScoreLoadingStage,
    sheetTheme: SheetThemeMode,
    modifier: Modifier = Modifier
) {
    val bgColor = if (sheetTheme == SheetThemeMode.NIGHT) {
        OstinatiColors.SheetNight
    } else {
        OstinatiColors.SheetPaper
    }
    val inkColor = if (sheetTheme == SheetThemeMode.NIGHT) {
        OstinatiColors.SheetPaper
    } else {
        OstinatiColors.InkLight
    }

    val overlayAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = if (visible) 90 else 240),
        label = "engravingOverlayAlpha"
    )

    // Ne monte pas la sous-hiérarchie (ni l'animation shimmer) dès que le fondu est terminé.
    if (!visible && overlayAlpha <= 0.01f) return

    var showDetails by remember { mutableStateOf(false) }
    var showSlowHint by remember { mutableStateOf(false) }

    LaunchedEffect(visible) {
        if (visible) {
            showDetails = false
            showSlowHint = false
            delay(150.milliseconds)
            showDetails = true
            delay(2350.milliseconds)
            showSlowHint = true
        } else {
            showDetails = false
            showSlowHint = false
        }
    }

    val targetProgress = when (stage) {
        ScoreLoadingStage.IDLE -> 0.08f
        ScoreLoadingStage.READING_FILE -> 0.22f
        ScoreLoadingStage.INITIALIZING_ENGINE -> 0.42f
        ScoreLoadingStage.ENGRAVING_PAGES -> 0.68f
        ScoreLoadingStage.PREPARING_AUDIO -> 0.88f
        ScoreLoadingStage.READY -> 1.0f
    }
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 220),
        label = "engravingProgress"
    )

    val stageLabel = when (stage) {
        ScoreLoadingStage.IDLE,
        ScoreLoadingStage.READING_FILE -> stringResource(R.string.loading_stage_reading)
        ScoreLoadingStage.INITIALIZING_ENGINE -> stringResource(R.string.loading_stage_engine)
        ScoreLoadingStage.ENGRAVING_PAGES -> stringResource(R.string.loading_stage_engraving)
        ScoreLoadingStage.PREPARING_AUDIO -> stringResource(R.string.loading_stage_audio)
        ScoreLoadingStage.READY -> stringResource(R.string.loading_stage_ready)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = overlayAlpha }
            .background(bgColor),
        contentAlignment = Alignment.Center
    ) {
        if (showDetails) {
            // Portées squelettes avec shimmer doux (0 FPS dès que l'overlay est masqué)
            val infiniteTransition = rememberInfiniteTransition(label = "staffShimmer")
            val shimmerPhase by infiniteTransition.animateFloat(
                initialValue = -0.3f,
                targetValue = 1.3f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1500, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "shimmerPhase"
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 32.dp),
                verticalArrangement = Arrangement.SpaceEvenly
            ) {
                repeat(4) {
                    SkeletonStaffSystem(
                        inkColor = inkColor,
                        shimmerProgressProvider = { shimmerPhase }
                    )
                }
            }

            // Carte centrale sobre : libellé d'étape + barre Limetine + message rassurant (> 2,5 s)
            Column(
                modifier = Modifier
                    .padding(horizontal = 32.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(bgColor.copy(alpha = 0.94f))
                    .padding(horizontal = 22.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stageLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = inkColor,
                    textAlign = TextAlign.Center
                )
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    color = OstinatiTheme.accent,
                    trackColor = inkColor.copy(alpha = 0.14f),
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .height(5.dp)
                        .clip(RoundedCornerShape(999.dp))
                )
                if (showSlowHint) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.loading_score_slow_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = inkColor.copy(alpha = 0.68f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun SkeletonStaffSystem(
    inkColor: Color,
    shimmerProgressProvider: () -> Float
) {
    val lineColor = inkColor.copy(alpha = 0.12f)
    val accentColor = OstinatiTheme.accent
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .drawBehind {
                val p = shimmerProgressProvider()
                val staffTop = 8.dp.toPx()
                val spacing = 8.dp.toPx()
                val w = size.width
                val brushX = w * p
                val shimmerBrush = Brush.linearGradient(
                    colors = listOf(
                        lineColor,
                        accentColor.copy(alpha = 0.28f),
                        lineColor
                    ),
                    start = Offset(brushX - w * 0.25f, 0f),
                    end = Offset(brushX + w * 0.25f, 0f)
                )
                // 5 lignes de portée
                for (i in 0..4) {
                    val y = staffTop + i * spacing
                    drawLine(
                        brush = shimmerBrush,
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.2.dp.toPx()
                    )
                }
                // Barres de mesure verticales légères
                val endY = staffTop + 4 * spacing
                for (m in 0..3) {
                    val x = (w / 3f) * m
                    drawLine(
                        color = lineColor,
                        start = Offset(x, staffTop),
                        end = Offset(x, endY),
                        strokeWidth = 1.2.dp.toPx()
                    )
                }
            }
    )
}
