package com.bubblelens.app

import android.content.Context
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.bubblelens.app.network.NetworkRoute
import com.bubblelens.app.settings.AppPreferences
import com.bubblelens.app.translate.ApiKeyValidation
import com.bubblelens.app.translate.DeepSeekTranslator
import com.bubblelens.app.translate.TranslationLanguages
import com.bubblelens.app.translate.offline.OfflineModelCatalog
import com.bubblelens.app.translate.offline.OfflineModelRepository
import com.bubblelens.app.translate.offline.OnnxOfflineTranslator
import com.bubblelens.app.translate.TranslationEffort
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LongTranslationDeviceTest {
    @Test
    fun deepSeekTranslatesLongParagraphWithoutBlankResult() {
        ActivityScenario.launch(MainActivity::class.java).use {
            runBlocking {
                val context = ApplicationProvider.getApplicationContext<Context>()
                val preferences = AppPreferences(context)
                assumeTrue(
                    "A valid ASCII DeepSeek key is required for the online integration test",
                    ApiKeyValidation.isValid(preferences.deepSeekApiKey),
                )

                val source = buildLongParagraph()
                DeepSeekTranslator(
                    apiKey = preferences.deepSeekApiKey,
                    model = preferences.deepSeekModel,
                    sourceLabel = TranslationLanguages.sourceName(context, "en"),
                    targetLabel = TranslationLanguages.sourceName(context, "zh"),
                    networkRoute = NetworkRoute(context),
                    effort = TranslationEffort.LOW,
                ).use { translator ->
                    translator.prepare()
                    val result = translator.translateAll(listOf(source)).single()
                    assertTrue("DeepSeek returned a blank result", result.isNotBlank())
                    assertTrue("DeepSeek result is unexpectedly short", result.length > 100)
                }
            }
        }
    }

    @Test
    fun opusTranslatesLongParagraphWithoutBlankResult() {
        ActivityScenario.launch(MainActivity::class.java).use {
            runBlocking {
                val context = ApplicationProvider.getApplicationContext<Context>()
                val repository = OfflineModelRepository(context)
                val pack = OfflineModelCatalog.byId("opus_en_zh") ?: error("Opus pack missing")
                assertTrue(
                    "Opus English to Chinese model is not installed",
                    repository.isInstalled(pack),
                )

                OnnxOfflineTranslator(
                    pack = pack,
                    modelDirectory = repository.modelDirectory(pack),
                    sourceCode = "en",
                    targetCode = "zh",
                    effort = TranslationEffort.LOW,
                ).use { translator ->
                    translator.prepare()
                    val result = translator.translateAll(listOf(buildLongParagraph())).single()
                    assertTrue("Opus returned a blank result", result.isNotBlank())
                    assertTrue("Opus result is unexpectedly short", result.length > 100)
                }
            }
        }
    }

    private fun buildLongParagraph(): String =
        "This is one continuous message with a deliberately long paragraph, and it should " +
            "remain one paragraph even though it wraps across many visual lines on the phone. " +
            "The first sentence explains the situation in enough detail that the text cannot fit " +
            "on a single line. The second sentence continues the same thought without a visible " +
            "blank line between them. A third sentence checks whether the translator keeps the " +
            "surrounding context instead of treating every visual row as an unrelated message. " +
            "The fourth sentence is intentionally longer so that the bubble wraps again near the " +
            "right edge and creates several ordinary line breaks. Finally, this paragraph ends " +
            "with a complete sentence so the boundary detector has a punctuation mark to " +
            "evaluate."
}
