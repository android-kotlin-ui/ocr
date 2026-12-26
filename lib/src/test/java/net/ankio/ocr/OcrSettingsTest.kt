package net.ankio.ocr

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class OcrSettingsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun defaultsToLocalWithoutKeys() {
        val settings = OcrSettings(context)
        assertEquals(OcrEngine.LOCAL, settings.engine)
        assertEquals("", settings.baiduApiKey)
        assertEquals("", settings.baiduSecretKey)
    }

    @Test
    fun valuesArePersisted() {
        OcrSettings(context).apply {
            engine = OcrEngine.BAIDU
            baiduApiKey = "ak"
            baiduSecretKey = "sk"
        }
        val restored = OcrSettings(context)
        assertEquals(OcrEngine.BAIDU, restored.engine)
        assertEquals("ak", restored.baiduApiKey)
        assertEquals("sk", restored.baiduSecretKey)
    }

    @Test
    fun pastedWhitespaceIsTrimmed() {
        val settings = OcrSettings(context)
        settings.baiduApiKey = " ak\n"
        settings.baiduSecretKey = "\tsk "
        assertEquals("ak", settings.baiduApiKey)
        assertEquals("sk", settings.baiduSecretKey)
    }

    @Test
    fun unknownEngineFallsBackToLocal() {
        context.getSharedPreferences("ankio_ocr", Context.MODE_PRIVATE).edit { putString("engine", "REMOVED") }
        assertEquals(OcrEngine.LOCAL, OcrSettings(context).engine)
    }

    /** 枚举名已经存进用户的设备，改名会让用户的选择丢失。 */
    @Test
    fun engineNamesAreStable() {
        assertEquals(listOf("LOCAL", "BAIDU"), OcrEngine.entries.map { it.name })
    }
}
