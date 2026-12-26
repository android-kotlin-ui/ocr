/*
 * Copyright (C) 2025 ankio(ankio@ankio.net)
 * Licensed under the Apache License, Version 3.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-3.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 *   limitations under the License.
 */

package net.ankio.ocr

import android.content.Context
import android.graphics.Bitmap

/** 识别入口：按用户在 [OcrSettings] 里选择的引擎执行。 */
object OcrProcessor {

    /** 持有 access token 缓存，设置页的密钥测试与识别共用。 */
    internal val baidu by lazy { BaiduOcr() }

    /**
     * 对整张图像执行 OCR。
     *
     * 所选引擎失败时直接抛异常，不会换另一个引擎重试。
     *
     * @param bitmap 软件位图（ARGB_8888 或 RGB_565），由调用方回收。
     * @param debug 为 `true` 时把带检测框的识别图保存到应用缓存目录的 `images_ocr/`，仅本地引擎支持。
     * @param log 诊断日志出口。
     * @return 合并后的纯文本；无文字时返回空字符串。
     * @throws OcrException 百度 OCR 失败，原因可以直接显示给用户。
     */
    suspend fun recognize(
        context: Context,
        bitmap: Bitmap,
        debug: Boolean = false,
        log: (String) -> Unit = {},
    ): String {
        val settings = OcrSettings(context)
        return when (settings.engine) {
            OcrEngine.LOCAL -> LocalOcr.recognize(context, bitmap, debug, log)
            OcrEngine.BAIDU -> {
                val start = System.currentTimeMillis()
                val text = baidu.recognize(bitmap, settings.baiduApiKey, settings.baiduSecretKey)
                log(
                    "Baidu OCR done, input=${bitmap.width}x${bitmap.height}, " +
                            "time=${System.currentTimeMillis() - start}ms"
                )
                text
            }
        }
    }
}
