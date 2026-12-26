package net.ankio.ocr

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import net.ankio.ocr.FakeBaidu.Companion.error
import net.ankio.ocr.FakeBaidu.Companion.words
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BaiduOcrTest {

    @get:Rule
    val baidu = FakeBaidu()

    private fun recognize(
        width: Int = 100,
        height: Int = 50,
        apiKey: String = "ak",
        secretKey: String = "sk",
    ): String = runBlocking {
        baidu.client.recognize(Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888), apiKey, secretKey)
    }

    private fun failure(apiKey: String = "ak", secretKey: String = "sk"): OcrException =
        assertThrows(OcrException::class.java) { recognize(apiKey = apiKey, secretKey = secretKey) }

    @Test
    fun joinsLines() {
        assertEquals("支付成功\n128.50", recognize())
    }

    @Test
    fun noTextReturnsEmptyString() {
        baidu.ocr = { words() }
        assertEquals("", recognize())
    }

    @Test
    fun keysAreSentInBodyNotUrl() {
        recognize(apiKey = "my+key", secretKey = "my&secret")
        assertEquals(
            mapOf("grant_type" to "client_credentials", "client_id" to "my+key", "client_secret" to "my&secret"),
            baidu.tokenRequests.single(),
        )
        assertFalse(baidu.urls.any { "my" in it })
    }

    @Test
    fun imageIsUploadedAsJpeg() {
        assertEquals(100 to 50, uploadedSize { recognize(100, 50) })
    }

    @Test
    fun oversizedImageIsScaledToLimit() {
        assertEquals(1024 to 4096, uploadedSize { recognize(2000, 8000) })
    }

    @Test
    fun imageAtLimitIsNotScaled() {
        assertEquals(4096 to 20, uploadedSize { recognize(4096, 20) })
    }

    private fun uploadedSize(action: () -> Unit): Pair<Int, Int> {
        action()
        val bytes = Base64.decode(baidu.ocrRequests.single().getValue("image"), Base64.DEFAULT)
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        assertEquals("image/jpeg", options.outMimeType)
        return options.outWidth to options.outHeight
    }

    @Test
    fun tokenIsReused() {
        repeat(3) { recognize() }
        assertEquals(1, baidu.tokenRequests.size)
        assertEquals(3, baidu.ocrRequests.size)
    }

    @Test
    fun changedKeysFetchNewToken() {
        recognize()
        recognize(secretKey = "sk2")
        recognize(apiKey = "ak2", secretKey = "sk2")
        assertEquals(3, baidu.tokenRequests.size)
    }

    @Test
    fun expiredTokenIsRenewedOnce() {
        for (code in listOf(100, 110, 111)) {
            recognize()
            // 从现在起，只有新获取的 token 才有效
            val renewed = "token-${baidu.tokenRequests.size + 1}"
            baidu.ocr = { if (it == renewed) words("renewed") else error(code) }
            assertEquals("error_code=$code", "renewed", recognize())
        }
        assertEquals(4, baidu.tokenRequests.size)
    }

    @Test
    fun tokenStillInvalidAfterRenewalFails() {
        baidu.ocr = { error(110, "Access token invalid") }
        val e = failure()
        assertEquals(R.string.ankio_ocr_error_other, e.reason)
        assertEquals("110 Access token invalid", e.message)
        assertEquals(2, baidu.ocrRequests.size)
    }

    @Test
    fun errorCodesMapToReasons() {
        val expected = mapOf(
            6 to R.string.ankio_ocr_error_permission,
            14 to R.string.ankio_ocr_error_credentials,
            17 to R.string.ankio_ocr_error_quota,
            19 to R.string.ankio_ocr_error_quota,
            216604 to R.string.ankio_ocr_error_quota,
            4 to R.string.ankio_ocr_error_busy,
            18 to R.string.ankio_ocr_error_busy,
            282000 to R.string.ankio_ocr_error_other,
        )
        for ((code, reason) in expected) {
            baidu.ocr = { error(code) }
            assertEquals("error_code=$code", reason, failure().reason)
            // 文档里有的示例把错误码写成字符串
            baidu.ocr = { error("\"$code\"") }
            assertEquals("error_code=\"$code\"", reason, failure().reason)
        }
    }

    @Test
    fun wrongKeysReportCredentials() {
        baidu.token = { """{"error_description":"unknown client id","error":"invalid_client"}""" }
        val e = failure(apiKey = "secret-ak", secretKey = "secret-sk")
        assertEquals(R.string.ankio_ocr_error_credentials, e.reason)
        assertEquals("invalid_client: unknown client id", e.message)
        assertTrue(baidu.ocrRequests.isEmpty())
    }

    @Test
    fun missingKeysFailWithoutRequest() {
        assertEquals(R.string.ankio_ocr_error_not_configured, failure(apiKey = "").reason)
        assertEquals(R.string.ankio_ocr_error_not_configured, failure(secretKey = "").reason)
        assertTrue(baidu.urls.isEmpty())
    }

    @Test
    fun offlineReportsNetwork() {
        baidu.goOffline()
        assertEquals(R.string.ankio_ocr_error_network, failure().reason)
    }

    @Test
    fun unexpectedResponsesReportOther() {
        for (body in listOf("<html>login</html>", "", "{}")) {
            baidu.token = { body }
            assertEquals("token=$body", R.string.ankio_ocr_error_other, failure().reason)
        }
        baidu.token = { """{"access_token":"t"}""" }
        for (body in listOf("<html>502</html>", "", "{}")) {
            baidu.ocr = { body }
            assertEquals("ocr=$body", R.string.ankio_ocr_error_other, failure().reason)
        }
    }

    @Test
    fun userMessageIncludesServerDetail() {
        baidu.ocr = { error(282000, "internal error") }
        val message = failure().userMessage(ApplicationProvider.getApplicationContext())
        assertTrue(message, "282000 internal error" in message)
    }
}
