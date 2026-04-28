package com.xergioalex.kmpaivoicechat.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xergioalex.kmpaivoicechat.realtime.RealtimeStatus
import com.xergioalex.kmpaivoicechat.realtime.RealtimeVoiceViewModel
import kmpaivoicechat.composeapp.generated.resources.Res
import kmpaivoicechat.composeapp.generated.resources.chat_close_realtime
import kmpaivoicechat.composeapp.generated.resources.realtime_action_start
import kmpaivoicechat.composeapp.generated.resources.realtime_action_stop
import kmpaivoicechat.composeapp.generated.resources.realtime_status_connecting
import kmpaivoicechat.composeapp.generated.resources.realtime_status_error
import kmpaivoicechat.composeapp.generated.resources.realtime_status_idle
import kmpaivoicechat.composeapp.generated.resources.realtime_status_listening
import kmpaivoicechat.composeapp.generated.resources.realtime_status_speaking
import kmpaivoicechat.composeapp.generated.resources.realtime_title
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RealtimeVoiceScreen(
    viewModel: RealtimeVoiceViewModel,
    onClose: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    DisposableEffect(viewModel) {
        onDispose { viewModel.stopSession() }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(stringResource(Res.string.realtime_title)) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        IconGlyph(
                            glyph = "←",
                            contentDescription = stringResource(Res.string.chat_close_realtime),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            VoiceOrb(status = state.status, onTap = viewModel::toggleSession)

            Spacer(Modifier.height(32.dp))
            Text(
                text = statusLabel(state.status),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = when (state.status) {
                    RealtimeStatus.Idle -> stringResource(Res.string.realtime_action_start)
                    else -> stringResource(Res.string.realtime_action_stop)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (state.lastUserUtterance.isNotBlank()) {
                Spacer(Modifier.height(24.dp))
                TranscriptCard(
                    label = "You",
                    text = state.lastUserUtterance,
                )
            }
            if (state.transcript.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                TranscriptCard(
                    label = "Assistant",
                    text = state.transcript,
                )
            }
            state.errorMessage?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(16.dp))
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = it,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun statusLabel(status: RealtimeStatus): String = when (status) {
    RealtimeStatus.Idle -> stringResource(Res.string.realtime_status_idle)
    RealtimeStatus.Connecting -> stringResource(Res.string.realtime_status_connecting)
    RealtimeStatus.Listening -> stringResource(Res.string.realtime_status_listening)
    RealtimeStatus.AssistantSpeaking -> stringResource(Res.string.realtime_status_speaking)
    RealtimeStatus.Error -> stringResource(Res.string.realtime_status_error)
}

@Composable
private fun VoiceOrb(status: RealtimeStatus, onTap: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "voice-orb")
    val scale = transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(tween(900), repeatMode = RepeatMode.Reverse),
        label = "scale",
    )

    val color = when (status) {
        RealtimeStatus.Idle -> MaterialTheme.colorScheme.primary
        RealtimeStatus.Connecting -> MaterialTheme.colorScheme.tertiary
        RealtimeStatus.Listening -> MaterialTheme.colorScheme.primary
        RealtimeStatus.AssistantSpeaking -> MaterialTheme.colorScheme.secondary
        RealtimeStatus.Error -> MaterialTheme.colorScheme.error
    }

    val animated = status != RealtimeStatus.Idle && status != RealtimeStatus.Error
    val scaleValue = if (animated) scale.value else 1.0f
    val haloAlpha = if (animated) 0.35f else 0.15f

    Box(
        modifier = Modifier
            .size(220.dp)
            .clickable(onClick = onTap),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = color,
            shape = RoundedCornerShape(50),
            modifier = Modifier
                .size(220.dp)
                .alpha(haloAlpha)
                .scale(scaleValue * 1.05f),
        ) {}
        Surface(
            color = color,
            shape = RoundedCornerShape(50),
            modifier = Modifier
                .size(160.dp)
                .scale(scaleValue),
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = if (status == RealtimeStatus.Idle || status == RealtimeStatus.Error) "🎙" else "●",
                    color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.headlineLarge,
                )
            }
        }
    }
}

@Composable
private fun TranscriptCard(label: String, text: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
