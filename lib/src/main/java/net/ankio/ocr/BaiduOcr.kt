package net.ankio.ocr

import android.graphics.Bitmap
import android.util.Base64
import androidx.core.graphics.scale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * 百度智能云[通用文字识别（标准版）](https://cloud.baidu.com/doc/OCR/s/zk3h7xz52)。
 *
 * 网络、服务端、密钥的问题都抛 [OcrException]。
 */
internal class BaiduOcr(
    private val baseUrl: HttpUrl = "https://aip.baidubce.com/".toHttpUrl(),
    private val client: OkHttpClient = OkHttpClient.Builder()
        .callTimeout(30, TimeUnit.SECONDS)
        .build(),
) {
    private class Token(val apiKey: String, val secretKey: String, val value: String)

    /** 有效期 30 天，不记过期时间：服务端报失效时重新获取。 */
    @Volatile
    private var token: Token? = null

    /** @return 按行用换行符拼接的文本；无文字时返回空字符串。 */
    suspend fun recognize(bitmap: Bitmap, apiKey: String, secretKey: String): String {
        if (apiKey.isEmpty() || secretKey.isEmpty()) {
            throw OcrException(R.string.ankio_ocr_error_not_configured, "Baidu OCR keys not set")
        }
        return withContext(Dispatchers.IO) {
            try {
                recognize(encode(bitmap), apiKey, secretKey)
            } catch (e: IOException) {
                throw OcrException(R.string.ankio_ocr_error_network, "Baidu OCR request failed", e)
            } catch (e: JSONException) {
                // 网关错误页、需要登录的公共 Wi-Fi 等，返回的不是百度的数据
                throw OcrException(R.string.ankio_ocr_error_other, "unexpected response", e)
            }
        }
    }

    private fun recognize(image: String, apiKey: String, secretKey: String): String {
        var result = request(token(apiKey, secretKey), image)
        if (result.optInt("error_code") in TOKEN_INVALID) {
            token = null
            result = request(token(apiKey, secretKey), image)
        }
        if (result.has("error_code")) throw failure(result)
        val lines = result.getJSONArray("words_result")
        return (0 until lines.length()).joinToString("\n") { lines.getJSONObject(it).getString("words") }
    }

    private fun token(apiKey: String, secretKey: String): String {
        token?.let { if (it.apiKey == apiKey && it.secretKey == secretKey) return it.value }

        // 参数放在请求体里，避免密钥出现在 URL 中
        val form = FormBody.Builder()
            .add("grant_type", "client_credentials")
            .add("client_id", apiKey)
            .add("client_secret", secretKey)
            .build()
        val result = post(baseUrl.newBuilder("oauth/2.0/token")!!.build(), form)
        if (result.has("error")) {
            throw OcrException(
                R.string.ankio_ocr_error_credentials,
                "${result.getString("error")}: ${result.optString("error_description")}",
            )
        }
        return result.getString("access_token").also { token = Token(apiKey, secretKey, it) }
    }

    private fun request(accessToken: String, image: String): JSONObject = post(
        baseUrl.newBuilder("rest/2.0/ocr/v1/general_basic")!!
            .addQueryParameter("access_token", accessToken)
            .build(),
        FormBody.Builder().add("image", image).build(),
    )

    /** 百度的业务错误也在 JSON 里返回，HTTP 状态码不作为判断依据。 */
    private fun post(url: HttpUrl, form: FormBody): JSONObject {
        val request = Request.Builder().url(url).post(form).build()
        return client.newCall(request).execute().use { JSONObject(it.body!!.string()) }
    }

    /** 错误码见 https://cloud.baidu.com/doc/OCR/s/dk3h7y5vr */
    private fun failure(result: JSONObject): OcrException {
        val code = result.optInt("error_code")
        val reason = when (code) {
            6 -> R.string.ankio_ocr_error_permission
            14 -> R.string.ankio_ocr_error_credentials
            17, 19, 216604 -> R.string.ankio_ocr_error_quota
            4, 18 -> R.string.ankio_ocr_error_busy
            else -> R.string.ankio_ocr_error_other
        }
        return OcrException(reason, "$code ${result.optString("error_msg")}")
    }

    /** 接口要求最长边不超过 4096 像素，JPEG 编码后远小于 8 MB 的上限。 */
    private fun encode(bitmap: Bitmap): String {
        val ratio = MAX_EDGE / maxOf(bitmap.width, bitmap.height)
        val image = if (ratio < 1) {
            bitmap.scale((bitmap.width * ratio).toInt(), (bitmap.height * ratio).toInt())
        } else {
            bitmap
        }
        val jpeg = ByteArrayOutputStream()
        image.compress(Bitmap.CompressFormat.JPEG, 90, jpeg)
        if (image !== bitmap) image.recycle()
        return Base64.encodeToString(jpeg.toByteArray(), Base64.NO_WRAP)
    }

    private companion object {
        const val MAX_EDGE = 4096f

        /** token 无效、已过期等，重新获取即可恢复。 */
        val TOKEN_INVALID = setOf(100, 110, 111)
    }
}
