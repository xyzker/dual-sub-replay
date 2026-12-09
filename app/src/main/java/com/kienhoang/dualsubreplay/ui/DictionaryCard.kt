package com.kienhoang.dualsubreplay.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.kienhoang.dualsubreplay.R
import com.kienhoang.dualsubreplay.translation.DictionaryEntry
import com.kienhoang.dualsubreplay.translation.DictionaryExample

/**
 * The English → Chinese word card's dictionary block (owner pick 2026-12-08): the IPA pill,
 * meanings grouped by part of speech, bilingual examples and the source line. The word title and
 * close X stay in the card header. The caller wraps the whole card in the dictionary color scheme;
 * this block only uses Material roles, so the card stays dark on every app theme.
 */
@Composable
internal fun DictionaryCard(
    entry: DictionaryEntry?,
    ipa: String?,
    loading: Boolean,
    onSpeak: () -> Unit,
    onSpeakExample: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** Tighter for the tap bar over the video: smaller type and gaps, and no source line. */
    compact: Boolean = false,
    /** The English → Chinese tap bar shows the word and IPA in its own header, so it hides this pill. */
    showIpaPill: Boolean = true,
) {
    Column(
        modifier.fillMaxWidth().testTag("dictionary_card"),
        verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp),
    ) {
        if (ipa != null && showIpaPill) IpaPill(ipa, onSpeak, compact)
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().testTag("dictionary_loading"))
        if (entry == null) return@Column
        if (entry.meanings.isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            entry.meanings.forEachIndexed { index, group ->
                Row(
                    Modifier.fillMaxWidth().testTag("dictionary_meaning_$index"),
                    horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    if (group.partOfSpeech.isNotBlank()) PartOfSpeechChip(group.partOfSpeech, compact)
                    Text(
                        group.meanings.joinToString("；"),
                        style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        if (entry.examples.isNotEmpty()) {
            DashedDivider(Modifier.padding(top = if (compact) 0.dp else 2.dp))
            Text(
                stringResource(R.string.practice_dictionary_examples),
                style = if (compact) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("dictionary_examples"),
            )
            entry.examples.forEachIndexed { index, example -> ExampleCard(example, index, onSpeakExample, compact) }
        }
        if (!compact) {
            Text(
                stringResource(R.string.practice_dictionary_source_youdao),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                textAlign = TextAlign.End,
            )
        }
    }
}

@Composable
private fun IpaPill(
    ipa: String,
    onSpeak: () -> Unit,
    compact: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(if (compact) 12.dp else 14.dp),
        color = colors.surfaceVariant,
        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.45f)),
        modifier = Modifier.testTag("dictionary_ipa"),
    ) {
        Row(
            Modifier.padding(start = 2.dp, end = if (compact) 10.dp else 14.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onSpeak,
                modifier = Modifier.size(if (compact) 32.dp else 36.dp).testTag("dictionary_pronounce"),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = stringResource(R.string.practice_pronounce),
                    tint = colors.primary,
                    modifier = Modifier.size(if (compact) 18.dp else 20.dp),
                )
            }
            Text(
                stringResource(R.string.practice_dictionary_accent_us),
                style = MaterialTheme.typography.labelMedium,
                color = colors.primary,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.width(if (compact) 6.dp else 8.dp))
            Text(
                ipa,
                style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
                color = colors.primary,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun PartOfSpeechChip(
    text: String,
    compact: Boolean = false,
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.testTag("dictionary_pos"),
    ) {
        Text(
            text,
            style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = if (compact) 6.dp else 8.dp, vertical = if (compact) 2.dp else 3.dp),
        )
    }
}

@Composable
private fun ExampleCard(
    example: DictionaryExample,
    index: Int,
    onSpeak: (String) -> Unit,
    compact: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(if (compact) 10.dp else 12.dp),
        color = colors.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, colors.outlineVariant),
        modifier = Modifier.fillMaxWidth().testTag("dictionary_example_$index"),
    ) {
        Row(
            Modifier.padding(
                start = 2.dp,
                end = if (compact) 8.dp else 12.dp,
                top = if (compact) 2.dp else 4.dp,
                bottom = if (compact) 6.dp else 8.dp,
            ),
            verticalAlignment = Alignment.Top,
        ) {
            IconButton(
                onClick = { onSpeak(example.english) },
                modifier = Modifier.size(if (compact) 30.dp else 36.dp).testTag("dictionary_example_pronounce_$index"),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = stringResource(R.string.practice_dictionary_read_example),
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(if (compact) 17.dp else 20.dp),
                )
            }
            Column(
                Modifier.weight(1f).padding(top = if (compact) 3.dp else 4.dp),
                verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 4.dp),
            ) {
                Text(
                    highlightedSentence(example.english, example.highlight, colors.primary),
                    style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
                    color = colors.onSurface,
                )
                Text(
                    example.chinese,
                    style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DashedDivider(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier.fillMaxWidth().height(1.dp)) {
        drawLine(
            color = color,
            start = Offset(0f, size.height / 2f),
            end = Offset(size.width, size.height / 2f),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
        )
    }
}

/** [text] with [highlight] in the accent color, matching case; the whole text when it is not found. */
internal fun highlightedSentence(
    text: String,
    highlight: String?,
    color: Color,
): AnnotatedString {
    val target = highlight?.trim()?.takeIf { it.isNotEmpty() } ?: return AnnotatedString(text)
    val start = text.indexOf(target, ignoreCase = true)
    if (start < 0) return AnnotatedString(text)
    val end = start + target.length
    return buildAnnotatedString {
        append(text.substring(0, start))
        withStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold)) {
            append(text.substring(start, end))
        }
        append(text.substring(end))
    }
}
