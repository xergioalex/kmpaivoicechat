package com.xergioalex.kmpaivoicechat.ui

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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xergioalex.kmpaivoicechat.chat.ChatViewModel
import kmpaivoicechat.composeapp.generated.resources.Res
import kmpaivoicechat.composeapp.generated.resources.app_title
import kmpaivoicechat.composeapp.generated.resources.chat_demo_warning
import kmpaivoicechat.composeapp.generated.resources.chat_empty_state
import kmpaivoicechat.composeapp.generated.resources.chat_input_hint
import kmpaivoicechat.composeapp.generated.resources.chat_open_realtime
import kmpaivoicechat.composeapp.generated.resources.chat_record_cancel
import kmpaivoicechat.composeapp.generated.resources.chat_record_start
import kmpaivoicechat.composeapp.generated.resources.chat_record_stop
import kmpaivoicechat.composeapp.generated.resources.chat_recording_label
import kmpaivoicechat.composeapp.generated.resources.chat_send
import kmpaivoicechat.composeapp.generated.resources.chat_transcribing
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    canOpenRealtime: Boolean,
    onOpenRealtime: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    LaunchedEffect(state.messages.size, state.isLoading, state.isTranscribing) {
        val total = state.messages.size + if (state.isLoading || state.isTranscribing) 1 else 0
        if (total > 0) listState.animateScrollToItem(total - 1)
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(stringResource(Res.string.app_title)) },
                actions = {
                    if (canOpenRealtime) {
                        IconButton(onClick = onOpenRealtime) {
                            IconGlyph(
                                glyph = "🎙",
                                contentDescription = stringResource(Res.string.chat_open_realtime),
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
        bottomBar = {
            ChatComposer(
                value = state.input,
                isLoading = state.isLoading,
                isRecording = state.isRecording,
                isTranscribing = state.isTranscribing,
                recordingMillis = state.recordingMillis,
                voiceEnabled = viewModel.voiceMessagesAvailable,
                onValueChange = viewModel::onInputChange,
                onSend = viewModel::send,
                onStartRecording = viewModel::startRecording,
                onStopRecording = viewModel::stopRecordingAndSend,
                onCancelRecording = viewModel::cancelRecording,
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            Text(
                text = stringResource(Res.string.chat_demo_warning),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )

            state.error?.let { errorText ->
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = errorText,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            if (state.messages.isEmpty() && !state.isLoading && !state.isTranscribing) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(Res.string.chat_empty_state),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(32.dp),
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = listState,
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(items = state.messages, key = { it.id }) { message ->
                        ChatBubble(message = message)
                    }
                    if (state.isLoading || state.isTranscribing) {
                        item(key = "loading") {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                horizontalArrangement = Arrangement.Start,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.height(20.dp).width(20.dp),
                                    strokeWidth = 2.dp,
                                )
                                if (state.isTranscribing) {
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = stringResource(Res.string.chat_transcribing),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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

@Composable
private fun ChatComposer(
    value: String,
    isLoading: Boolean,
    isRecording: Boolean,
    isTranscribing: Boolean,
    recordingMillis: Long,
    voiceEnabled: Boolean,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onCancelRecording: () -> Unit,
) {
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
        if (isRecording) {
            RecordingBar(
                recordingMillis = recordingMillis,
                onStop = onStopRecording,
                onCancel = onCancelRecording,
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = value,
                    onValueChange = onValueChange,
                    placeholder = { Text(stringResource(Res.string.chat_input_hint)) },
                    enabled = !isLoading && !isTranscribing,
                    singleLine = false,
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(
                        autoCorrectEnabled = false,
                        capitalization = KeyboardCapitalization.None,
                    ),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                if (value.isBlank() && voiceEnabled) {
                    FilledIconButton(
                        onClick = onStartRecording,
                        enabled = !isLoading && !isTranscribing,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        IconGlyph(
                            glyph = "🎤",
                            contentDescription = stringResource(Res.string.chat_record_start),
                        )
                    }
                } else {
                    FilledIconButton(
                        onClick = onSend,
                        enabled = value.isNotBlank() && !isLoading && !isTranscribing,
                    ) {
                        IconGlyph(
                            glyph = "↑",
                            contentDescription = stringResource(Res.string.chat_send),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordingBar(
    recordingMillis: Long,
    onStop: () -> Unit,
    onCancel: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onCancel) {
                IconGlyph(
                    glyph = "✕",
                    contentDescription = stringResource(Res.string.chat_record_cancel),
                )
            }
            Spacer(Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .semantics { contentDescription = "recording indicator" },
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxSize(),
                ) {}
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = formatRecordingTime(recordingMillis),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(Res.string.chat_recording_label),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            FilledIconButton(
                onClick = onStop,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                IconGlyph(
                    glyph = "↑",
                    contentDescription = stringResource(Res.string.chat_record_stop),
                )
            }
        }
    }
}

@Composable
internal fun IconGlyph(
    glyph: String,
    contentDescription: String,
) {
    Text(
        text = glyph,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.semantics { this.contentDescription = contentDescription },
    )
}

private fun formatRecordingTime(millis: Long): String {
    val totalSeconds = (millis / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    val secondsStr = if (seconds < 10) "0$seconds" else seconds.toString()
    return "$minutes:$secondsStr"
}
