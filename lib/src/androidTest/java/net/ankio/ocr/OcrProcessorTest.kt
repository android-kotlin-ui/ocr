package net.ankio.ocr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** 用真实 native 引擎验证识别流程，需要 arm64 设备。 */
@RunWith(AndroidJUnit4::class)
class OcrProcessorTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun useLocalEngine() {
        OcrSettings(context).engine = OcrEngine.LOCAL
    }

    @Test
    fun recognizesTextRepeatedly() = runBlocking {
        repeat(3) {
            val text = OcrProcessor.recognize(context, bill())
            // 行分隔符与百度 OCR 一致，规则匹配才不受引擎影响
            assertEquals("支付成功\n128.50", text)
        }
    }

    @Test
    fun concurrentRecognitionDoesNotReleaseEachOthersEngine() = runBlocking {
        List(4) { async { OcrProcessor.recognize(context, bill()) } }
            .awaitAll()
            .forEach { assertTrue(it, "128.50" in it) }
    }

    @Test
    fun recoversAfterRejectedBitmap() = runBlocking {
        val alphaOnly = Bitmap.createBitmap(720, 1514, Bitmap.Config.ALPHA_8)
        assertTrue(runCatching { OcrProcessor.recognize(context, alphaOnly) }.isFailure)
        assertTrue("128.50" in OcrProcessor.recognize(context, bill()))
    }

    @Test
    fun debugModeSavesImage() = runBlocking {
        val dir = File(context.cacheDir, "images_ocr").apply { deleteRecursively() }
        OcrProcessor.recognize(context, bill(), debug = true)
        assertEquals(1, dir.listFiles()?.size)
    }

    @Test
    fun blankImageReturnsEmptyText() = runBlocking {
        val blank = Bitmap.createBitmap(720, 1514, Bitmap.Config.ARGB_8888)
        blank.eraseColor(Color.WHITE)
        assertEquals("", OcrProcessor.recognize(context, blank))
    }

    private fun bill(): Bitmap {
        val bitmap = Bitmap.createBitmap(720, 1514, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 48f }
        Canvas(bitmap).apply {
            drawColor(Color.WHITE)
            drawText("支付成功", 60f, 200f, paint)
            drawText("128.50", 60f, 320f, paint)
        }
        return bitmap
    }
}
