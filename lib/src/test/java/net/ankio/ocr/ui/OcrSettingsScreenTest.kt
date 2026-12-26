package net.ankio.ocr.ui

import android.app.Application
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import net.ankio.ocr.FakeBaidu
import net.ankio.ocr.OcrEngine
import net.ankio.ocr.OcrSettings
import net.ankio.ocr.R
import net.ankio.theme.AppSettings
import net.ankio.theme.AutoTheme
import net.ankio.theme.ColorMode
import net.ankio.theme.ThemeSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class OcrSettingsScreenTest {

    @get:Rule(order = 0)
    val baidu = FakeBaidu()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val settings = OcrSettings(app)

    private fun string(@StringRes id: Int) = app.getString(id)

    private fun show() {
        ThemeSettings.init(app)
        compose.setContent {
            AutoTheme(appSettings = AppSettings(ColorMode.LIGHT, keyColor = 0)) {
                Column(Modifier.verticalScroll(rememberScrollState())) { OcrSettingsScreen(baidu.client) }
            }
        }
    }

    private fun showBaidu(apiKey: String = "ak", secretKey: String = "sk") {
        settings.engine = OcrEngine.BAIDU
        settings.baiduApiKey = apiKey
        settings.baiduSecretKey = secretKey
        show()
    }

    private fun field(tag: String) = compose.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag(tag)))

    private fun testKeys() = compose.onNodeWithTag("baidu_test").performScrollTo().performClick()

    private fun waitForText(text: String) = compose.waitUntil(5_000) {
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    private fun assertChecked(engine: OcrEngine) {
        compose.onAllNodesWithContentDescription(string(R.string.ankio_ocr_selected)).assertCountEquals(1)
        compose.onNode(
            hasContentDescription(string(R.string.ankio_ocr_selected)) and
                hasAnyAncestor(hasTestTag("engine_${engine.name}")),
        ).assertExists()
    }

    @Test
    fun localIsSelectedByDefaultAndHidesKeys() {
        show()
        assertChecked(OcrEngine.LOCAL)
        compose.onAllNodesWithTag("baidu_api_key").assertCountEquals(0)
        compose.onAllNodesWithTag("baidu_test").assertCountEquals(0)
    }

    @Test
    fun selectingEngineIsSavedImmediately() {
        show()
        compose.onNodeWithTag("engine_BAIDU").performClick()
        assertChecked(OcrEngine.BAIDU)
        assertEquals(OcrEngine.BAIDU, settings.engine)
        field("baidu_api_key").assertExists()

        compose.onNodeWithTag("engine_LOCAL").performClick()
        assertChecked(OcrEngine.LOCAL)
        assertEquals(OcrEngine.LOCAL, settings.engine)
        compose.onAllNodesWithTag("baidu_api_key").assertCountEquals(0)
    }

    @Test
    fun keysAreSavedWhileTyping() {
        showBaidu("", "")
        field("baidu_api_key").performTextInput("my-ak")
        field("baidu_secret_key").performTextInput(" my-sk ")
        compose.waitForIdle()
        assertEquals("my-ak", settings.baiduApiKey)
        assertEquals("my-sk", settings.baiduSecretKey)
    }

    @Test
    fun savedKeysAreShownAndSecretIsMasked() {
        showBaidu("my-ak", "my-sk")
        field("baidu_api_key").assertTextContains("my-ak")
        field("baidu_secret_key").assertTextContains("•••••")
    }

    @Test
    fun keyTestPasses() {
        showBaidu()
        testKeys()
        waitForText(string(R.string.ankio_ocr_baidu_test_ok))
        assertEquals("ak", baidu.tokenRequests.single()["client_id"])
        assertEquals(1, baidu.ocrRequests.size)
    }

    @Test
    fun keyTestShowsReason() {
        baidu.ocr = { FakeBaidu.error(6, "No permission to access data") }
        showBaidu()
        testKeys()
        waitForText(string(R.string.ankio_ocr_error_permission))
        compose.onNodeWithTag("baidu_test").assertIsEnabled()
    }

    @Test
    fun keyTestWithoutKeysTellsUserToFillThem() {
        showBaidu("", "")
        testKeys()
        waitForText(string(R.string.ankio_ocr_error_not_configured))
        assertTrue(baidu.urls.isEmpty())
    }

    @Test
    fun buttonIsDisabledWhileTesting() {
        val release = CountDownLatch(1)
        baidu.ocr = { release.await(); FakeBaidu.words("OCR") }
        showBaidu()
        testKeys()
        compose.onNodeWithTag("baidu_test").assertIsNotEnabled()
        compose.onNodeWithText(string(R.string.ankio_ocr_baidu_testing)).assertExists()
        release.countDown()
        waitForText(string(R.string.ankio_ocr_baidu_test_ok))
        compose.onNodeWithTag("baidu_test").assertIsEnabled()
    }

    @Test
    fun editingKeysClearsOldResult() {
        showBaidu()
        testKeys()
        waitForText(string(R.string.ankio_ocr_baidu_test_ok))
        field("baidu_api_key").performTextInput("x")
        compose.onAllNodesWithText(string(R.string.ankio_ocr_baidu_test_ok)).assertCountEquals(0)
    }

    @Test
    fun consoleButtonOpensBrowser() {
        showBaidu()
        compose.onNodeWithText(string(R.string.ankio_ocr_baidu_open_console)).performScrollTo().performClick()
        compose.waitForIdle()
        val intent = shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("console.bce.baidu.com", intent.data?.host)
    }

    /** 与主应用资源一致：中英文都要有完整文案。 */
    @Test
    @Config(qualifiers = "zh")
    fun chineseTexts() {
        show()
        compose.onNodeWithText("识别引擎").assertExists()
        compose.onNodeWithText("百度 OCR").assertExists()
    }
}
