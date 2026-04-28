package com.xergioalex.kmpaivoicechat.chat

import io.ktor.client.HttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun teardown() {
        Dispatchers.resetMain()
    }

    @Test
    fun input_change_updates_state() = runTest {
        val vm = ChatViewModel(blankKeyService())
        vm.onInputChange("hello")
        assertEquals("hello", vm.state.value.input)
    }

    @Test
    fun send_with_blank_input_is_ignored() = runTest {
        val vm = ChatViewModel(blankKeyService())
        vm.onInputChange("   ")
        vm.send()
        assertTrue(vm.state.value.messages.isEmpty())
        assertEquals("   ", vm.state.value.input)
    }

    @Test
    fun missing_api_key_surfaces_friendly_error() = runTest {
        val vm = ChatViewModel(blankKeyService())
        vm.onInputChange("hello")
        vm.send()

        val state = vm.state.value
        assertEquals(1, state.messages.size, "user message should still be added")
        assertEquals(ChatRole.User, state.messages.first().role)
        assertEquals(false, state.isLoading)
        assertNotNull(state.error)
    }

    private fun blankKeyService() =
        OpenAIChatService(apiKey = "", httpClient = HttpClient())
}
