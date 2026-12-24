package fr.antoinehory.ostinati.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import fr.antoinehory.ostinati.R
import fr.antoinehory.ostinati.ui.theme.OstinatiTheme
import java.text.Normalizer

/**
 * Helper pur Kotlin pour le filtrage prédictif des groupes/tags existants (Lot 10.7).
 * Insensible à la casse et aux accents ; priorité aux correspondances par préfixe puis sous-chaîne.
 */
object GroupTagFilter {

    fun normalize(raw: String): String {
        val decomposed = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .lowercase()
    }

    fun filter(
        existingTags: List<String>,
        query: String,
        maxSuggestions: Int = 8
    ): List<String> {
        val cleanDistinct = existingTags
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { normalize(it) }
        val normQuery = normalize(query)
        if (normQuery.isEmpty()) {
            return cleanDistinct.take(maxSuggestions)
        }
        val prefixMatches = mutableListOf<String>()
        val containsMatches = mutableListOf<String>()
        for (tag in cleanDistinct) {
            val normTag = normalize(tag)
            when {
                normTag.startsWith(normQuery) -> prefixMatches += tag
                normTag.contains(normQuery) -> containsMatches += tag
            }
        }
        return (prefixMatches + containsMatches).take(maxSuggestions)
    }

    fun hasExactNormalizedMatch(existingTags: List<String>, query: String): Boolean {
        val normQuery = normalize(query)
        if (normQuery.isEmpty()) return true
        return existingTags.any { normalize(it) == normQuery }
    }
}

/**
 * Champ unifié de saisie prédictive pour les groupes / tags (Lot 10.7).
 *
 * Fonctionnalités :
 * - Filtrage insensible à la casse et aux accents (priorité préfixe puis sous-chaîne)
 * - Suggestions cliquables instantanées + puces rapides lorsque le champ est vide
 * - Action explicite « Créer « … » » si la saisie ne correspond à aucun groupe existant
 * - Bouton effacer `×` et `ImeAction.Done`
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupTagAutocompleteField(
    value: String,
    onValueChange: (String) -> Unit,
    existingTags: List<String>,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: (() -> Unit)? = null
) {
    val accent = OstinatiTheme.accent
    val onAccent = OstinatiTheme.onAccent
    val accentText = OstinatiTheme.accentTextOnLight

    val suggestions = remember(existingTags, value) {
        GroupTagFilter.filter(existingTags, value, maxSuggestions = 6)
    }
    val hasExactMatch = remember(existingTags, value) {
        GroupTagFilter.hasExactNormalizedMatch(existingTags, value)
    }
    val trimmed = value.trim()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            placeholder = placeholder?.let { p -> { Text(p) } },
            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Label, contentDescription = null, modifier = Modifier.size(18.dp)) },
            trailingIcon = if (value.isNotEmpty()) {
                {
                    IconButton(onClick = { onValueChange("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cancel))
                    }
                }
            } else null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = imeAction
            ),
            keyboardActions = KeyboardActions(
                onDone = { onImeAction?.invoke() },
                onNext = { onImeAction?.invoke() }
            ),
            modifier = Modifier.fillMaxWidth()
        )

        if (trimmed.isEmpty() && suggestions.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                suggestions.forEach { tag ->
                    FilterChip(
                        selected = false,
                        onClick = { onValueChange(tag) },
                        label = { Text(tag, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent,
                            selectedLabelColor = onAccent
                        )
                    )
                }
            }
        } else if (trimmed.isNotEmpty() && (suggestions.isNotEmpty() || !hasExactMatch)) {
            val showDropdown = suggestions.any { !it.equals(trimmed, ignoreCase = false) } || !hasExactMatch
            if (showDropdown) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    tonalElevation = 3.dp,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        suggestions.forEachIndexed { idx, tag ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onValueChange(tag) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.Label,
                                    contentDescription = null,
                                    tint = accentText,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = tag,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (idx < suggestions.lastIndex || !hasExactMatch) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            }
                        }
                        if (!hasExactMatch) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onValueChange(trimmed) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Add,
                                    contentDescription = null,
                                    tint = accentText,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.group_create_option, trimmed),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = accentText,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
