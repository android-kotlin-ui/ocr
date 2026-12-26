package net.ankio.ocr

import android.content.Context
import androidx.core.content.edit

/**
 * 引擎选择和百度密钥的持久化（`ankio_ocr` SharedPreferences）。
 *
 * [OcrProcessor.recognize] 每次识别都会读取，修改后立即生效。
 */
class OcrSettings(context: Context) {
    private val prefs = context.getSharedPreferences("ankio_ocr", Context.MODE_PRIVATE)

    /** 没存过，或存了已删除的枚举名，都回落到 [OcrEngine.LOCAL]。 */
    var engine: OcrEngine
        get() = OcrEngine.entries.firstOrNull { it.name == prefs.getString("engine", null) }
            ?: OcrEngine.LOCAL
        set(value) = prefs.edit { putString("engine", value.name) }

    /** 百度应用的 API Key，未填写时为空字符串。 */
    var baiduApiKey: String
        get() = prefs.getString("baidu_api_key", null).orEmpty()
        set(value) = prefs.edit { putString("baidu_api_key", value.trim()) }

    /** 百度应用的 Secret Key，未填写时为空字符串。 */
    var baiduSecretKey: String
        get() = prefs.getString("baidu_secret_key", null).orEmpty()
        set(value) = prefs.edit { putString("baidu_secret_key", value.trim()) }
}
