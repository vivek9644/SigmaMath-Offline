package com.sigmamath.solver.ui.components.solution

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Live word-level Audio Tutor control bar with guaranteed 48dp minimum touch targets.
 */
@Composable
fun AudioTutorControlBar(
    isSpeaking: Boolean,
    isAudioPaused: Boolean,
    currentAudioSentence: String,
    highlightedWordRange: IntRange,
    audioQueueProgress: Pair<Int, Int>,
    audioSpeechRate: Float,
    isHindi: Boolean,
    onPauseAudio: () -> Unit,
    onResumeAudio: () -> Unit,
    onStopAudio: () -> Unit,
    onChangeAudioSpeed: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = isSpeaking || isAudioPaused,
        enter = fadeIn() + expandVertically(),
        exit = shrinkVertically(),
        modifier = modifier
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("audio_tutor_player_bar")
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isAudioPaused) Icons.Default.PauseCircle else Icons.Default.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isAudioPaused) {
                                if (isHindi) "ऑडियो रुका (जारी करें)" else "Paused (Resume)"
                            } else {
                                if (isHindi) "ऑडियो ट्यूटर बोल रहा है" else "Audio Tutor Speaking"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (audioQueueProgress.second > 0) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "${audioQueueProgress.first}/${audioQueueProgress.second}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        // Speed Cycle Pill with 48dp accessible touch height
                        val speedLabel = when {
                            audioSpeechRate < 0.85f -> "0.75×"
                            audioSpeechRate < 1.10f -> "1×"
                            audioSpeechRate < 1.35f -> "1.25×"
                            else -> "1.5×"
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .widthIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    val nextRate = when {
                                        audioSpeechRate < 0.85f -> 0.95f
                                        audioSpeechRate < 1.10f -> 1.25f
                                        audioSpeechRate < 1.35f -> 1.5f
                                        else -> 0.75f
                                    }
                                    onChangeAudioSpeed(nextRate)
                                }
                                .testTag("audio_tutor_speed_btn")
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
                            ) {
                                Text(
                                    text = speedLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                )
                            }
                        }

                        // Pause / Word-Level Resume Toggle (48dp target, 20dp icon)
                        IconButton(
                            onClick = { if (isAudioPaused) onResumeAudio() else onPauseAudio() },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("audio_tutor_pause_resume_btn")
                        ) {
                            Icon(
                                imageVector = if (isAudioPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                contentDescription = if (isAudioPaused) {
                                    if (isHindi) "यहीं से जारी करें" else "Resume from current word"
                                } else {
                                    if (isHindi) "रोकें (पॉज़)" else "Pause"
                                },
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Stop Audio (48dp target, 18dp icon)
                        IconButton(
                            onClick = onStopAudio,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("audio_tutor_stop_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Stop,
                                contentDescription = if (isHindi) "बंद करें" else "Stop",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (currentAudioSentence.isNotBlank()) {
                    val highlightBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                    val highlightFg = MaterialTheme.colorScheme.primary
                    val annotatedCaption = remember(currentAudioSentence, highlightedWordRange, highlightBg, highlightFg) {
                        buildAnnotatedString {
                            append(currentAudioSentence)
                            if (!highlightedWordRange.isEmpty()) {
                                val s = highlightedWordRange.first.coerceIn(0, currentAudioSentence.length)
                                val e = (highlightedWordRange.last + 1).coerceIn(s, currentAudioSentence.length)
                                if (e > s) {
                                    addStyle(
                                        style = SpanStyle(
                                            background = highlightBg,
                                            color = highlightFg,
                                            fontWeight = FontWeight.ExtraBold
                                        ),
                                        start = s,
                                        end = e
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = annotatedCaption,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        lineHeight = 18.sp
                    )
                }
            }
        }
    }
}
