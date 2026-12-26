package net.ankio.ocr

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 本地引擎需要 arm64 设备，由 androidTest 里的 OcrProcessorTest 覆盖。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class OcrProcessorDispatchTest {

    @Test
    fun baiduFailureIsReportedInsteadOfFallingBackToLocal() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        OcrSettings(context).engine = OcrEngine.BAIDU
        val bitmap = Bitmap.createBitmap(100, 50, Bitmap.Config.ARGB_8888)
        val e = assertThrows(OcrException::class.java) {
            runBlocking { OcrProcessor.recognize(context, bitmap) }
        }
        assertEquals(R.string.ankio_ocr_error_not_configured, e.reason)
    }
}
