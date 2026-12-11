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
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.example.data.model.StarterPersonas
import com.example.ui.components.CharacterSpecContent
import com.example.ui.components.SuggestChipTray
import com.example.ui.components.SuggestTogglePill
import com.example.ui.components.SuggestableOutlinedTextField
import com.example.ui.theme.LunaTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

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
}
