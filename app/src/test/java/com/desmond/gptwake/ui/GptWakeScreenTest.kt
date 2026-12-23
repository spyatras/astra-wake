package com.desmond.gptwake.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.desmond.gptwake.WakeLanguage
import com.desmond.gptwake.WakeWordStore
import com.desmond.gptwake.WakeWordTokenizer
import com.desmond.gptwake.ui.theme.GptWakeTheme
import org.junit.Rule
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h740dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GptWakeScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun phoneLaunchCanReachEventLog() {
        showScreen()
        compose.onNodeWithText("Start").assertIsDisplayed()
        snapshot("phone")
        compose.onNodeWithText("Recent events").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en-rUS-w740dp-h360dp-land-mdpi")
    fun landscapeCanReachFooter() {
        showScreen()
        assertFooterReachable()
    }

    @Test
    @Config(qualifiers = "en-rUS-w400dp-h1000dp-mdpi")
    fun tallPhoneCanReachFooter() {
        showScreen()
        assertFooterReachable()
    }

    @Test
    @Config(qualifiers = "en-rUS-w1000dp-h1200dp-mdpi")
    fun tabletWithLargeTextCanReachFooter() {
        showScreen(fontScale = 2f)
        snapshot("tablet-large-text")
        assertFooterReachable()
    }

    @Test
    @Config(qualifiers = "en-rUS-w1000dp-h700dp-land-mdpi")
    fun wideShortWindowCanReachEventLog() {
        showScreen(events = List(40) { "Event $it: " + "long recording details ".repeat(10) })
        compose.onNodeWithText("Recent events").performScrollTo().assertIsDisplayed()
        assertFooterReachable()
    }

    @Test
    fun russianSensitivitySliderIsVisible() {
        showScreen()
        compose.onNodeWithTag("speechSensitivity").performScrollTo().assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(0.35f) }
        compose.runOnIdle {
            assertEquals(0.35f, WakeWordStore.russianThreshold(RuntimeEnvironment.getApplication()), 0.001f)
        }
    }

    @Test
    fun russianPhraseCanBeAppliedAndReset() {
        val context = RuntimeEnvironment.getApplication()
        showScreen()
        compose.onNodeWithText("Russian (offline)").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Apply").assertIsNotEnabled()
        compose.onNodeWithTag("wakePhraseInput").performScrollTo().performTextInput("Астра, красотка")
        compose.onNodeWithText("Apply").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(WakeLanguage.RUSSIAN, WakeWordStore.language(context))
            assertEquals("Астра, красотка", WakeWordStore.phrase(context))
        }
        compose.onNodeWithText("Reset to default").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(WakeLanguage.RUSSIAN, WakeWordStore.language(context))
            assertEquals("Астра", WakeWordStore.phrase(context))
        }
    }

    @Test
    @Config(qualifiers = "ru-rRU-w360dp-h740dp-mdpi")
    fun russianLayoutWithLargeTextCanReachTheFooter() {
        showScreen(fontScale = 2f)
        snapshot("russian-large-text")
        compose.onNodeWithText("Распознавание происходит на устройстве. Звук не отправляется в интернет.")
            .performScrollTo().assertIsDisplayed()
    }

    private fun assertFooterReachable() {
        compose.onNodeWithText("Wake word detection runs entirely on this device; no audio is uploaded")
            .performScrollTo().assertIsDisplayed()
    }

    private fun snapshot(name: String) {
        val directory = File("build/reports/ui-snapshots").apply { mkdirs() }
        File(directory, "$name.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap()
                .compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun showScreen(
        fontScale: Float = 1f,
        events: List<String> = emptyList(),
        tokenizer: WakeWordTokenizer? = null,
    ) {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
                GptWakeTheme(dynamicColor = false) {
                    GptWakeScreen(
                        ui = WakeUiState(null, false, false, "", events),
                        permissions = Permissions(false, false, false, false),
                        tokenizer = tokenizer,
                        snackbarHostState = SnackbarHostState(),
                        onRunStep = {},
                        onToggleService = {},
                        onRestartListening = {},
                        onWakeWordApplied = {},
                        onWakeWordReset = { WakeWordStore.reset(RuntimeEnvironment.getApplication()) },
                    )
                }
            }
        }
    }
}
