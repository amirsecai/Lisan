package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.BuiltInVocabulary
import com.example.domain.CustomSignModel
import com.example.domain.SignWord
import com.example.ui.theme.ActiveRowBg
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.BorderLine
import com.example.ui.theme.EthiopicLargeStyle
import com.example.ui.theme.EthiopicSmallStyle
import com.example.ui.theme.MonoStatusStyle
import com.example.ui.theme.PanelSurface
import com.example.ui.theme.TealAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.WellSurface

@Composable
fun DetectedSignPanel(
    state: LisanUiState,
    onToggleAutoSpeak: () -> Unit,
    onSpeakWord: (SignWord) -> Unit,
    modifier: Modifier = Modifier
) {
    val confirmed = state.confirmedSign

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = PanelSurface,
        shape = RoundedCornerShape(3.dp),
        border = BorderStroke(1.dp, BorderLine)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.section_detected),
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = onToggleAutoSpeak,
                        shape = RoundedCornerShape(3.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        border = BorderStroke(1.dp, if (state.autoSpeak) TealAccent else BorderLine),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = WellSurface,
                            contentColor = if (state.autoSpeak) TealAccent else TextPrimary
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("auto_speak_toggle")
                    ) {
                        Text(stringResource(R.string.action_auto_speak), maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = { if (confirmed != null) onSpeakWord(confirmed) },
                        enabled = confirmed != null,
                        shape = RoundedCornerShape(3.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        border = BorderStroke(1.dp, BorderLine),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = WellSurface,
                            contentColor = TextPrimary
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("speak_word_button")
                    ) {
                        Text(stringResource(R.string.action_speak), maxLines = 1)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 76.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(WellSurface)
                    .border(1.dp, BorderLine, RoundedCornerShape(3.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.Center
            ) {
                if (confirmed != null) {
                    Text(
                        text = confirmed.english,
                        style = MaterialTheme.typography.displaySmall,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (confirmed.amharic.isNotBlank()) {
                        Text(
                            text = confirmed.amharic,
                            style = EthiopicLargeStyle,
                            color = AmberAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.label_no_sign),
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextMuted
                    )
                }
            }
        }
    }
}

@Composable
fun SentenceBuilderPanel(
    words: List<SignWord>,
    autoAdd: Boolean,
    onAutoAddChange: (Boolean) -> Unit,
    onSpeakSentence: () -> Unit,
    onUndo: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    LaunchedEffect(words.size) {
        scrollState.scrollTo(scrollState.maxValue)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = PanelSurface,
        shape = RoundedCornerShape(3.dp),
        border = BorderStroke(1.dp, BorderLine)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.section_sentence),
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Checkbox(
                        checked = autoAdd,
                        onCheckedChange = onAutoAddChange,
                        colors = CheckboxDefaults.colors(
                            checkedColor = TealAccent,
                            uncheckedColor = BorderLine,
                            checkmarkColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("auto_add_checkbox")
                    )
                    Text(
                        text = stringResource(R.string.action_auto_add),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 46.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(WellSurface)
                    .border(1.dp, BorderLine, RoundedCornerShape(3.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (words.isEmpty()) {
                    Text(
                        text = stringResource(R.string.label_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                } else {
                    Row(
                        modifier = Modifier.horizontalScroll(scrollState),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        words.forEach { word ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(PanelSurface)
                                    .border(1.dp, BorderLine, RoundedCornerShape(3.dp))
                                    .padding(horizontal = 7.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = word.english,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary,
                                    maxLines = 1
                                )
                                if (word.amharic.isNotBlank()) {
                                    Text(
                                        text = word.amharic,
                                        style = EthiopicSmallStyle,
                                        color = AmberAccent,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = onSpeakSentence,
                    enabled = words.isNotEmpty(),
                    shape = RoundedCornerShape(3.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TealAccent,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("speak_sentence_button")
                ) {
                    Text(stringResource(R.string.action_speak), maxLines = 1)
                }

                OutlinedButton(
                    onClick = onUndo,
                    enabled = words.isNotEmpty(),
                    shape = RoundedCornerShape(3.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    border = BorderStroke(1.dp, BorderLine),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = WellSurface,
                        contentColor = TextPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("undo_word_button")
                ) {
                    Text(stringResource(R.string.action_undo), maxLines = 1)
                }

                OutlinedButton(
                    onClick = onClear,
                    enabled = words.isNotEmpty(),
                    shape = RoundedCornerShape(3.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    border = BorderStroke(1.dp, BorderLine),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = WellSurface,
                        contentColor = TextPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("clear_sentence_button")
                ) {
                    Text(stringResource(R.string.action_clear), maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun CustomTrainerPanel(
    state: LisanUiState,
    onEnglishChange: (String) -> Unit,
    onAmharicChange: (String) -> Unit,
    onRecord: () -> Unit,
    onSaveSign: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onSpeakSign: (SignWord) -> Unit,
    onDeleteSign: (String) -> Unit,
    onTextFieldFocusChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = TealAccent,
        unfocusedBorderColor = BorderLine,
        focusedContainerColor = WellSurface,
        unfocusedContainerColor = WellSurface,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        cursorColor = TealAccent
    )

    val statusText = when {
        state.countdownSeconds > 0 -> "Starting in ${state.countdownSeconds}"
        state.isCapturingFrames -> "Recording ${state.recordedSamples.size} / ${LisanUiState.TARGET_RECORD_FRAMES}"
        else -> {
            val h = state.recordedHandCount?.let { " · $it ${if (it == 1) "hand" else "hands"}" }.orEmpty()
            "${state.recordedSamples.size} / ${LisanUiState.TARGET_RECORD_FRAMES}$h"
        }
    }

    val recordButtonText = when {
        state.countdownSeconds > 0 -> "Wait ${state.countdownSeconds}"
        state.isCapturingFrames -> stringResource(R.string.action_recording)
        else -> stringResource(R.string.action_record)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = PanelSurface,
        shape = RoundedCornerShape(3.dp),
        border = BorderStroke(1.dp, BorderLine)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.section_custom),
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )
                Text(
                    text = statusText,
                    style = MonoStatusStyle,
                    color = if (state.countdownSeconds > 0 || state.isCapturingFrames) AmberAccent else TextMuted
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = state.trainEnglish,
                    onValueChange = onEnglishChange,
                    placeholder = { Text(stringResource(R.string.label_english_word), color = TextMuted) },
                    singleLine = true,
                    colors = fieldColors,
                    shape = RoundedCornerShape(3.dp),
                    modifier = Modifier
                        .weight(1f)
                        .onFocusChanged { onTextFieldFocusChange(it.isFocused) }
                        .testTag("english_word_input")
                )

                OutlinedTextField(
                    value = state.trainAmharic,
                    onValueChange = onAmharicChange,
                    placeholder = { Text(stringResource(R.string.label_amharic_word), color = TextMuted) },
                    singleLine = true,
                    textStyle = EthiopicSmallStyle.copy(color = TextPrimary),
                    colors = fieldColors,
                    shape = RoundedCornerShape(3.dp),
                    modifier = Modifier
                        .weight(1f)
                        .onFocusChanged { onTextFieldFocusChange(it.isFocused) }
                        .testTag("amharic_word_input")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = onRecord,
                    enabled = state.countdownSeconds == 0 && !state.isCapturingFrames,
                    shape = RoundedCornerShape(3.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    border = BorderStroke(1.dp, AmberAccent),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = WellSurface,
                        contentColor = AmberAccent
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("record_sample_button")
                ) {
                    Text(recordButtonText, maxLines = 1)
                }

                Button(
                    onClick = onSaveSign,
                    enabled = state.canSaveCustomSign,
                    shape = RoundedCornerShape(3.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TealAccent,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("save_sign_button")
                ) {
                    Text(stringResource(R.string.action_save), maxLines = 1)
                }

                OutlinedButton(
                    onClick = onExport,
                    enabled = state.customSigns.isNotEmpty(),
                    shape = RoundedCornerShape(3.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    border = BorderStroke(1.dp, BorderLine),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = WellSurface,
                        contentColor = TextPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("export_signs_button")
                ) {
                    Text(stringResource(R.string.action_export), maxLines = 1)
                }

                OutlinedButton(
                    onClick = onImport,
                    shape = RoundedCornerShape(3.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    border = BorderStroke(1.dp, BorderLine),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = WellSurface,
                        contentColor = TextPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("import_signs_button")
                ) {
                    Text(stringResource(R.string.action_import), maxLines = 1)
                }
            }

            if (state.customSigns.isNotEmpty()) {
                HorizontalDivider(color = BorderLine)
                state.customSigns.forEachIndexed { index, sign ->
                    CustomSignItemRow(
                        sign = sign,
                        onSpeak = { onSpeakSign(sign.toSignWord()) },
                        onDelete = { onDeleteSign(sign.id) }
                    )
                    if (index < state.customSigns.lastIndex) {
                        HorizontalDivider(color = BorderLine)
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomSignItemRow(
    sign: CustomSignModel,
    onSpeak: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = sign.english,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (sign.amharic.isNotBlank()) {
                Text(
                    text = sign.amharic,
                    style = EthiopicSmallStyle,
                    color = AmberAccent,
                    maxLines = 1
                )
            }
            Text(
                text = "${sign.handCount}H · ${sign.samples.size}f",
                style = MonoStatusStyle,
                color = TextMuted
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = onSpeak,
                shape = RoundedCornerShape(3.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                border = BorderStroke(1.dp, BorderLine),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = WellSurface,
                    contentColor = TextPrimary
                ),
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .testTag("custom_speak_${sign.id}")
            ) {
                Text(stringResource(R.string.action_speak), style = MaterialTheme.typography.labelMedium)
            }

            OutlinedButton(
                onClick = onDelete,
                shape = RoundedCornerShape(3.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                border = BorderStroke(1.dp, BorderLine),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = WellSurface,
                    contentColor = TextPrimary
                ),
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .testTag("custom_delete_${sign.id}")
            ) {
                Text(stringResource(R.string.action_delete), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
fun StarterSignsTablePanel(
    activeSignId: String?,
    onSpeakSign: (SignWord) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = PanelSurface,
        shape = RoundedCornerShape(3.dp),
        border = BorderStroke(1.dp, BorderLine)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.section_starter),
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )
                Text(
                    text = "10 signs",
                    style = MonoStatusStyle,
                    color = TextMuted
                )
            }
            HorizontalDivider(color = BorderLine)

            // Table header row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(WellSurface)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.label_col_sign),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMuted,
                    modifier = Modifier.weight(0.24f)
                )
                Text(
                    text = stringResource(R.string.label_col_amharic),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMuted,
                    modifier = Modifier.weight(0.22f)
                )
                Text(
                    text = stringResource(R.string.label_col_guide),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMuted,
                    modifier = Modifier.weight(0.38f)
                )
                Text(
                    text = stringResource(R.string.label_col_audio),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMuted,
                    modifier = Modifier.weight(0.16f)
                )
            }
            HorizontalDivider(color = BorderLine)

            BuiltInVocabulary.signs.forEachIndexed { index, sign ->
                val isActive = sign.id == activeSignId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (isActive) ActiveRowBg else PanelSurface)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = sign.english,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        modifier = Modifier.weight(0.24f)
                    )
                    Text(
                        text = sign.amharic,
                        style = EthiopicSmallStyle,
                        color = AmberAccent,
                        modifier = Modifier.weight(0.22f)
                    )
                    Text(
                        text = sign.cue,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        modifier = Modifier.weight(0.38f)
                    )
                    OutlinedButton(
                        onClick = { onSpeakSign(sign) },
                        shape = RoundedCornerShape(3.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        border = BorderStroke(1.dp, BorderLine),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = WellSurface,
                            contentColor = TextPrimary
                        ),
                        modifier = Modifier
                            .weight(0.16f)
                            .heightIn(min = 36.dp)
                            .testTag("vocab_speak_${sign.id}")
                    ) {
                        Text(
                            text = stringResource(R.string.action_speak),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    }
                }
                if (index < BuiltInVocabulary.signs.lastIndex) {
                    HorizontalDivider(color = BorderLine)
                }
            }
        }
    }
}
