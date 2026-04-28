package com.xergioalex.kmpaivoicechat

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xergioalex.kmpaivoicechat.chat.ChatViewModel
import com.xergioalex.kmpaivoicechat.realtime.RealtimeVoiceViewModel
import com.xergioalex.kmpaivoicechat.ui.ChatScreen
import com.xergioalex.kmpaivoicechat.ui.RealtimeVoiceScreen
import com.xergioalex.kmpaivoicechat.ui.theme.AppTheme

@Composable
fun App(container: AppContainer) {
    AppTheme {
        Surface(
            modifier = Modifier.fillMaxSize().safeContentPadding(),
            color = MaterialTheme.colorScheme.background,
        ) {
            var screen by rememberSaveable { mutableStateOf(AppScreen.Chat) }
            val canOpenRealtime = remember(container) {
                container.pcmAudioStream.isAvailable || container.pcmAudioPlayer.isAvailable
            }

            when (screen) {
                AppScreen.Chat -> {
                    val chatViewModel: ChatViewModel = viewModel {
                        ChatViewModel(
                            chatService = container.chatService,
                            transcriptionService = container.transcriptionService,
                            audioRecorder = container.audioRecorder,
                            microphonePermission = container.microphonePermission,
                        )
                    }
                    ChatScreen(
                        viewModel = chatViewModel,
                        canOpenRealtime = canOpenRealtime,
                        onOpenRealtime = { screen = AppScreen.Realtime },
                    )
                }
                AppScreen.Realtime -> {
                    val realtimeViewModel: RealtimeVoiceViewModel = viewModel {
                        RealtimeVoiceViewModel(
                            client = container.realtimeClient,
                            microphone = container.pcmAudioStream,
                            player = container.pcmAudioPlayer,
                            permission = container.microphonePermission,
                        )
                    }
                    RealtimeVoiceScreen(
                        viewModel = realtimeViewModel,
                        onClose = { screen = AppScreen.Chat },
                    )
                }
            }
        }
    }
}

private enum class AppScreen { Chat, Realtime }
