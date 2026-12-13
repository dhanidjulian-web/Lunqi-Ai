package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.GUEST_USER_ID
import com.example.data.local.GuestUsageSnapshot
import com.example.data.local.LocalMessageEntity
import com.example.data.local.LocalPersonaEntity
import com.example.data.local.LunaRoomDatabase
import com.example.data.model.ExternalProviderConfig
import com.example.data.model.Persona
import com.example.data.model.StarterPersonas
import com.example.data.remote.DiscoveredModel
import com.example.data.remote.OpenAiCompatibleClient
import com.example.data.remote.ProviderTestResult
import com.example.data.repository.AppSession
import com.example.ui.components.CharacterSpecContent
import com.example.ui.components.SuggestChipTray
import com.example.ui.components.SuggestTogglePill
import com.example.ui.components.SuggestableOutlinedTextField
import com.example.ui.dashboard.DashboardContent
import com.example.ui.dashboard.DashboardUiSnapshot
import com.example.ui.providers.ByokEditorSheetContent
import com.example.ui.providers.ByokModelPickerSection
import com.example.ui.theme.LunaTheme
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetSocketAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LunaUiAndSuggestRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `suggest toggle expands suggestion tray and populates text field on chip tap`() {
        composeRule.setContent {
            LunaTheme {
                var value by remember { mutableStateOf("") }
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    SuggestableOutlinedTextField(
                        value = value,
                        onValueChange = { value = it },
                        label = "Nama Karakter *",
                        placeholder = "Contoh: Clarissa",
                        staticSuggestions = listOf("Clarissa", "Kirana", "Luna"),
                        suggestTag = "test_name_suggest",
                        inputTag = "test_name_input",
                        singleLine = true
                    )
                }
            }
        }

        // Suggest tray starts hidden until toggle is clicked
        composeRule.onNodeWithTag("test_name_suggest_tray").assertDoesNotExist()

        // Toggle Suggest ON
        composeRule.onNodeWithTag("test_name_suggest").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("test_name_suggest_tray").assertIsDisplayed()

        // Tap a suggestion chip -> field receives the suggestion
        composeRule.onNodeWithText("Kirana").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("test_name_input").assertTextContains("Kirana")

        // Toggle Suggest OFF -> tray collapses
        composeRule.onNodeWithTag("test_name_suggest").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("test_name_suggest_tray").assertDoesNotExist()
    }

    @Test
    fun `standalone chat suggest toggle pill reveals and applies reply chips`() {
        var appliedReply = ""
        composeRule.setContent {
            LunaTheme {
                var suggestOn by remember { mutableStateOf(false) }
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    SuggestTogglePill(
                        checked = suggestOn,
                        onCheckedChange = { suggestOn = it },
                        testTag = "chat_suggest_toggle"
                    )
                    SuggestChipTray(
                        visible = suggestOn,
                        suggestions = listOf(
                            "Hai sayang, bagaimana harimu hari ini?",
                            "Ayo kita mulai roleplay sekarang!"
                        ),
                        onSelectSuggestion = { appliedReply = it },
                        trayTestTag = "chat_suggest_tray"
                    )
                }
            }
        }

        composeRule.onNodeWithTag("chat_suggest_tray").assertDoesNotExist()
        composeRule.onNodeWithTag("chat_suggest_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_suggest_tray").assertIsDisplayed()

        composeRule.onNodeWithText("Ayo kita mulai roleplay sekarang!").performClick()
        composeRule.waitForIdle()
        assertTrue(appliedReply == "Ayo kita mulai roleplay sekarang!")
    }

    @Test
    fun `character spec sheet renders full Persona Character Spec and triggers actions`() {
        val luna = StarterPersonas.presetsFor("u1").first()
        var editClicked = false

        composeRule.setContent {
            LunaTheme {
                CharacterSpecContent(
                    persona = luna,
                    onEdit = { editClicked = true },
                    onStartChat = {},
                    onOpenStudio = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("character_spec_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Luna").assertIsDisplayed()
        composeRule.onNodeWithText("Visual & Penampilan (Appearance Spec)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Gaya Bicara & Kebiasaan (Speech Quirks)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Minat & Hobi").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Batasan & Aturan Karakter").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Contoh Dialog").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithText("Edit").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(editClicked)
    }

    @Test
    fun `dashboard in guest mode renders limited status and google sign in button`() {
        var googleSignInClicked = false
        val guestSnapshot = DashboardUiSnapshot(
            session = AppSession.Guest,
            usage = GuestUsageSnapshot(
                dayKey = "2026-12-13",
                messagesSentToday = 3,
                callsStartedToday = 1,
                studioImagesToday = 1
            ),
            customPersonaCount = 1,
            externalProviderCount = 0,
            localGuestCustomPersonaCount = 1
        )

        composeRule.setContent {
            LunaTheme {
                DashboardContent(
                    snapshot = guestSnapshot,
                    onGoogleSignIn = { googleSignInClicked = true },
                    onSignOut = {},
                    onSyncGuestToCloud = {},
                    onOpenCompanions = {},
                    onOpenCreator = {},
                    onOpenProviders = {},
                    onOpenMediaStudio = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Mode Tamu · Terbatas").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_google_sign_in_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_sign_out_button").assertDoesNotExist()

        composeRule.onNodeWithTag("dashboard_google_sign_in_button").performClick()
        composeRule.waitForIdle()
        assertTrue(googleSignInClicked)
    }

    @Test
    fun `dashboard in authenticated mode renders unlimited status sync and sign out`() {
        var syncClicked = false
        var signOutClicked = false
        val authedSnapshot = DashboardUiSnapshot(
            session = AppSession.Authenticated(
                uid = "uid_dhani",
                displayName = "Dhani Yuliawan",
                email = "dhani@example.com"
            ),
            usage = GuestUsageSnapshot(),
            customPersonaCount = 5,
            externalProviderCount = 3,
            localGuestCustomPersonaCount = 1
        )

        composeRule.setContent {
            LunaTheme {
                DashboardContent(
                    snapshot = authedSnapshot,
                    onGoogleSignIn = {},
                    onSignOut = { signOutClicked = true },
                    onSyncGuestToCloud = { syncClicked = true },
                    onOpenCompanions = {},
                    onOpenCreator = {},
                    onOpenProviders = {},
                    onOpenMediaStudio = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Tanpa Batasan").assertIsDisplayed()
        composeRule.onNodeWithText("Dhani Yuliawan").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_google_sign_in_button").assertDoesNotExist()
        composeRule.onNodeWithTag("dashboard_sync_guest_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(syncClicked)

        composeRule.onNodeWithTag("dashboard_sign_out_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(signOutClicked)
    }

    @Test
    fun `local room database stores guest personas and messages offline`() = runTest {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            LunaRoomDatabase::class.java
        ).allowMainThreadQueries().build()

        try {
            val starter = StarterPersonas.presetsFor(GUEST_USER_ID).first()
            db.personaDao().upsert(
                LocalPersonaEntity.fromPersona(starter, id = "starter_luna", nowMs = 1000L)
            )
            val custom = Persona(
                id = "local_custom_1",
                userId = GUEST_USER_ID,
                name = "Kirana",
                systemPrompt = "You are Kirana.",
                greetingMessage = "Halo!"
            )
            db.personaDao().upsert(
                LocalPersonaEntity.fromPersona(custom, id = "local_custom_1", nowMs = 2000L)
            )

            assertEquals(2, db.personaDao().countAll())
            assertEquals(1, db.personaDao().countCustomPersonas())

            db.messageDao().insert(
                LocalMessageEntity(
                    id = "m1",
                    userId = GUEST_USER_ID,
                    personaId = "local_custom_1",
                    role = "user",
                    text = "Halo Kirana",
                    hasAttachment = false,
                    attachmentSummary = null,
                    providerLabel = "Gemini 4 Hydrogen",
                    createdAtMs = 3000L
                )
            )
            val messages = db.messageDao().observeByPersona("local_custom_1").first()
            assertEquals(1, messages.size)
            assertEquals("Halo Kirana", messages.first().text)
        } finally {
            db.close()
        }
    }

    @Test
    fun `openAiClient parses OpenAI and Ollama model lists deduplicated and sorted`() {
        val client = OpenAiCompatibleClient()

        val openAiJson = """
            {
              "data": [
                {"id": "gpt-4o-mini", "owned_by": "openai", "context_length": 128000},
                {"id": "deepseek-chat", "owned_by": "deepseek", "context_window": 64000},
                {"id": "gpt-4o-mini", "owned_by": "openai"}
              ]
            }
        """.trimIndent()
        val parsedOpenAi = client.parseDiscoveredModels(openAiJson)
        assertEquals(2, parsedOpenAi.size)
        assertEquals("deepseek-chat", parsedOpenAi[0].id)
        assertEquals(64000, parsedOpenAi[0].contextLength)
        assertEquals("gpt-4o-mini", parsedOpenAi[1].id)
        assertEquals("openai", parsedOpenAi[1].ownedBy)
        assertEquals(128000, parsedOpenAi[1].contextLength)

        val ollamaJson = """{"models":[{"name":"llama3.3:70b"},{"name":"qwen2.5:14b"}]}"""
        val parsedOllama = client.parseDiscoveredModels(ollamaJson)
        assertEquals(listOf("llama3.3:70b", "qwen2.5:14b"), parsedOllama.map { it.id })
    }

    @Test
    fun `openAiClient verifies endpoint models and chat probe against local HttpServer`() = runTest {
        val expectedKey = "sk-test-luna-12345"
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/v1/models") { exchange ->
            val auth = exchange.requestHeaders.getFirst("Authorization")
            if (auth != "Bearer $expectedKey") {
                val err = """{"error":{"message":"Invalid API key"}}""".toByteArray()
                exchange.sendResponseHeaders(401, err.size.toLong())
                exchange.responseBody.use { it.write(err) }
            } else {
                val body = """
                    {"data":[
                      {"id":"gpt-4o-mini","owned_by":"openai","context_length":128000},
                      {"id":"llama-3.3-70b-versatile","owned_by":"groq","context_length":131072}
                    ]}
                """.trimIndent().toByteArray()
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
        }
        server.createContext("/v1/chat/completions") { exchange ->
            val auth = exchange.requestHeaders.getFirst("Authorization")
            if (auth != "Bearer $expectedKey") {
                val err = """{"error":{"message":"Unauthorized"}}""".toByteArray()
                exchange.sendResponseHeaders(401, err.size.toLong())
                exchange.responseBody.use { it.write(err) }
            } else {
                val body = """
                    {"choices":[{"message":{"role":"assistant","content":"OK"}}]}
                """.trimIndent().toByteArray()
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
        }
        server.start()

        try {
            val client = OpenAiCompatibleClient()
            val port = server.address.port
            val baseWithSuffix = "http://127.0.0.1:$port/v1/chat/completions"

            // Invalid key returns 401 diagnostic
            val rejected = client.fetchAndValidateEndpoint(
                baseUrl = baseWithSuffix,
                apiKey = "sk-wrong-key",
                preferredModelId = "gpt-4o-mini"
            )
            assertFalse(rejected.success)
            assertEquals(401, rejected.statusCode)
            assertTrue(rejected.message.contains("401"))

            // Valid key normalizes URL and returns full model list
            val discovered = client.fetchAndValidateEndpoint(
                baseUrl = baseWithSuffix,
                apiKey = expectedKey,
                preferredModelId = "llama-3.3-70b-versatile"
            )
            assertTrue(discovered.success)
            assertEquals(200, discovered.statusCode)
            assertEquals("http://127.0.0.1:$port/v1", discovered.normalizedBaseUrl)
            assertEquals(listOf("gpt-4o-mini", "llama-3.3-70b-versatile"), discovered.discoveredModels)

            // Live chat probe verifies model completion
            val probe = client.testModelCompletion(
                ExternalProviderConfig(
                    id = "probe_test",
                    name = "Local Gateway",
                    baseUrl = discovered.normalizedBaseUrl,
                    apiKey = expectedKey,
                    modelId = "llama-3.3-70b-versatile"
                )
            )
            assertTrue(probe.success)
            assertTrue(probe.chatProbePassed)
            assertTrue(probe.message.contains("llama-3.3-70b-versatile"))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `byok model picker searches filters by family chip and selects model`() {
        val sampleModels = listOf(
            DiscoveredModel("deepseek-chat", ownedBy = "deepseek", contextLength = 64000),
            DiscoveredModel("gpt-4o-mini", ownedBy = "openai", contextLength = 128000),
            DiscoveredModel("llama-3.3-70b-versatile", ownedBy = "groq", contextLength = 131072),
            DiscoveredModel("qwen-2.5-72b:free", ownedBy = "openrouter", contextLength = 32768)
        )
        var pickedModel = ""

        composeRule.setContent {
            LunaTheme {
                var query by remember { mutableStateOf("") }
                var family by remember { mutableStateOf("Semua") }
                var selected by remember { mutableStateOf("gpt-4o-mini") }
                ByokModelPickerSection(
                    models = sampleModels,
                    selectedModelId = selected,
                    searchQuery = query,
                    onSearchQueryChange = { query = it },
                    selectedFamily = family,
                    onSelectFamily = { family = it },
                    onSelectModel = {
                        selected = it
                        pickedModel = it
                    }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("byok_model_picker_section").assertIsDisplayed()
        composeRule.onNodeWithTag("byok_model_item_deepseek-chat").assertIsDisplayed()
        composeRule.onNodeWithTag("byok_model_item_gpt-4o-mini").assertIsDisplayed()

        // Filter via family chip "Free"
        composeRule.onNodeWithText("Free").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("byok_model_item_qwen-2.5-72b:free").assertIsDisplayed()
        composeRule.onNodeWithTag("byok_model_item_gpt-4o-mini").assertDoesNotExist()

        // Reset to Semua and search "llama"
        composeRule.onNodeWithText("Semua").performClick()
        composeRule.onNodeWithTag("byok_model_search_input").performTextInput("llama")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("byok_model_item_llama-3.3-70b-versatile").assertIsDisplayed()
        composeRule.onNodeWithTag("byok_model_item_deepseek-chat").assertDoesNotExist()

        // Tap filtered model
        composeRule.onNodeWithTag("byok_model_item_llama-3.3-70b-versatile").performClick()
        composeRule.waitForIdle()
        assertEquals("llama-3.3-70b-versatile", pickedModel)
    }

    @Test
    fun `byok editor sheet validates url and key discovers models picks one and probes chat`() {
        val discoveredCatalog = listOf(
            DiscoveredModel("deepseek-chat", ownedBy = "deepseek", contextLength = 64000),
            DiscoveredModel("gpt-4o-mini", ownedBy = "openai", contextLength = 128000)
        )
        var checkedUrl = ""
        var probedModel = ""
        var savedTuple: Triple<String, String, String>? = null

        composeRule.setContent {
            LunaTheme {
                var models by remember { mutableStateOf<List<DiscoveredModel>>(emptyList()) }
                var endpointRes by remember { mutableStateOf<ProviderTestResult?>(null) }
                var probeRes by remember { mutableStateOf<ProviderTestResult?>(null) }

                ByokEditorSheetContent(
                    initial = null,
                    isCheckingModels = false,
                    isProbingModel = false,
                    endpointResult = endpointRes,
                    modelProbeResult = probeRes,
                    discoveredModels = models,
                    onCheckAndFetchModels = { _, url, _, _ ->
                        checkedUrl = url
                        models = discoveredCatalog
                        endpointRes = ProviderTestResult(
                            success = true,
                            statusCode = 200,
                            latencyMs = 42,
                            discoveredModels = discoveredCatalog.map { it.id },
                            message = "Validasi OK · 2 model tersedia (42ms).",
                            normalizedBaseUrl = url,
                            discoveredModelInfos = discoveredCatalog
                        )
                    },
                    onTestSelectedModel = { _, _, _, model, _ ->
                        probedModel = model
                        probeRes = ProviderTestResult(
                            success = true,
                            statusCode = 200,
                            latencyMs = 55,
                            discoveredModels = listOf(model),
                            message = "Model '$model' terverifikasi aktif (55ms)",
                            chatProbePassed = true
                        )
                    },
                    onSave = { name, url, _, model, _, _ ->
                        savedTuple = Triple(name, url, model)
                    }
                )
            }
        }

        composeRule.waitForIdle()

        // Cloud URL without API key starts invalid -> check/test/save buttons disabled
        composeRule.onNodeWithTag("byok_url_validation_status").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("byok_apikey_validation_status").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("test_endpoint_button").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("save_endpoint_button").performScrollTo().assertIsNotEnabled()

        // Enter provider name, URL with suffix, and valid API key
        composeRule.onNodeWithTag("provider_name_input").performScrollTo().performTextReplacement("OpenRouter Custom")
        composeRule.onNodeWithTag("provider_baseurl_input").performScrollTo()
            .performTextReplacement("https://openrouter.ai/api/v1/chat/completions")
        composeRule.onNodeWithTag("provider_apikey_input").performScrollTo()
            .performTextReplacement("sk-or-v1-validkey123456")
        composeRule.waitForIdle()

        // Validation passes -> Check/Fetch button enabled; trigger discovery
        composeRule.onNodeWithTag("test_endpoint_button").performScrollTo().assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertEquals("https://openrouter.ai/api/v1", checkedUrl)
        composeRule.onNodeWithTag("byok_endpoint_result_banner").performScrollTo().assertIsDisplayed()

        // Search and pick "deepseek-chat" from discovered catalog
        composeRule.onNodeWithTag("byok_model_picker_section").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("byok_model_search_input").performScrollTo().performTextInput("deepseek")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("byok_model_item_deepseek-chat").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("provider_model_input").performScrollTo().assertTextContains("deepseek-chat")

        // Test live chat completion on chosen model
        composeRule.onNodeWithTag("byok_test_model_button").performScrollTo().assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertEquals("deepseek-chat", probedModel)
        composeRule.onNodeWithTag("byok_model_probe_banner").performScrollTo().assertIsDisplayed()

        // Save endpoint
        composeRule.onNodeWithTag("save_endpoint_button").performScrollTo().assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertEquals(
            Triple("OpenRouter Custom", "https://openrouter.ai/api/v1", "deepseek-chat"),
            savedTuple
        )
    }
}


