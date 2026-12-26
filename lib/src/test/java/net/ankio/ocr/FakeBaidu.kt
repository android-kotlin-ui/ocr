package net.ankio.ocr

import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.rules.ExternalResource
import java.net.URLDecoder

/** 本机的假百度服务：默认密钥正确、识别成功，用例改 [token] / [ocr] 模拟各种失败。 */
class FakeBaidu : ExternalResource() {
    private val server = MockWebServer()

    /** 收到的请求的表单参数。 */
    val tokenRequests = mutableListOf<Map<String, String>>()
    val ocrRequests = mutableListOf<Map<String, String>>()
    val urls = mutableListOf<String>()

    var token: (count: Int) -> String = { """{"access_token":"token-$it","expires_in":2592000}""" }
    var ocr: (accessToken: String) -> String = { words("支付成功", "128.50") }

    internal val client by lazy { BaiduOcr(server.url("/")) }

    override fun before() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val url = request.requestUrl!!
                urls += url.toString()
                val form = parseForm(request.body.readUtf8())
                return when (url.encodedPath) {
                    "/oauth/2.0/token" -> {
                        tokenRequests += form
                        json(token(tokenRequests.size))
                    }
                    "/rest/2.0/ocr/v1/general_basic" -> {
                        ocrRequests += form
                        json(ocr(url.queryParameter("access_token")!!))
                    }
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()
    }

    override fun after() = server.shutdown()

    /** 之后的请求都连接失败。 */
    fun goOffline() = server.shutdown()

    private fun json(body: String) = MockResponse().setBody(body)

    private fun parseForm(body: String) = body.split("&").associate {
        URLDecoder.decode(it.substringBefore("="), "UTF-8") to URLDecoder.decode(it.substringAfter("="), "UTF-8")
    }

    companion object {
        fun words(vararg lines: String) =
            """{"log_id":1,"words_result_num":${lines.size},"words_result":[${lines.joinToString { """{"words":"$it"}""" }}]}"""

        fun error(code: Any, message: String = "failed") = """{"error_code":$code,"error_msg":"$message"}"""
    }
}
