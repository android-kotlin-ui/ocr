package net.ankio.ocr

import android.content.Context
import androidx.annotation.StringRes

/**
 * 用户能够处理的识别失败，例如密钥不正确、额度用完、没有网络。
 *
 * [message] 用于日志，不含密钥；给用户看的文字用 [userMessage]。
 */
class OcrException internal constructor(
    @StringRes internal val reason: Int,
    detail: String,
    cause: Throwable? = null,
) : Exception(detail, cause) {

    /** 可以直接显示给用户的失败原因。 */
    fun userMessage(context: Context): String = context.getString(reason, message)
}
