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
import com.equationl.ncnnandroidppocr.OCR
import com.equationl.ncnnandroidppocr.bean.Device
import com.equationl.ncnnandroidppocr.bean.DrawModel
import com.equationl.ncnnandroidppocr.bean.ImageSize
import com.equationl.ncnnandroidppocr.bean.ModelType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * 对 [paddleocr4android](https://jitpack.io/#equationl/paddleocr4android)（Ncnn PP-OCRv5）的轻量封装。
 *
 * 引擎每次识别时加载、用完立即释放：重新加载约为识别耗时的两成，
 * 而识别过一次的引擎会一直占着 100 MB 以上内存，对常驻后台的应用不划算。
 *
 * 固定使用 CPU：GPU 依赖机型的 Vulkan 驱动，而上游 `loadModel` 不报告加载失败，无法可靠回退。
 */
object OcrProcessor {

    /** native 引擎是进程级单例，并发识别会互相释放对方的引擎，必须串行。 */
    private val mutex = Mutex()

    /**
     * 对整张图像执行 OCR。
     *
     * @param bitmap 软件位图（ARGB_8888 或 RGB_565），由调用方回收。
     * @param debug 为 `true` 时把带检测框的识别图保存到应用缓存目录的 `images_ocr/`。
     * @param log 诊断日志出口。
     * @return 合并后的纯文本；无文字时返回空字符串。
     */
    suspend fun recognize(
        context: Context,
        bitmap: Bitmap,
        debug: Boolean = false,
        log: (String) -> Unit = {},
    ): String = withContext(Dispatchers.Default) {
        mutex.withLock {
            val engine = OCR()
            try {
                val start = System.currentTimeMillis()
                // 检测前引擎会按长边把图像缩放到 Size720
                check(
                    engine.initModelFromAssert(
                        context.assets, ModelType.Mobile, ImageSize.Size720, Device.CPU
                    )
                ) { "OCR model init failed" }
                val loadTime = System.currentTimeMillis() - start

                val drawModel = if (debug) DrawModel.Box else DrawModel.None
                val result = checkNotNull(engine.detectBitmap(bitmap, drawModel)) {
                    "OCR engine rejected bitmap, config=${bitmap.config}"
                }
                log(
                    "OCR done, input=${bitmap.width}x${bitmap.height}, loadTime=${loadTime}ms, " +
                            "inferenceTime=${result.inferenceTime}ms, textLines=${result.textLines.size}"
                )

                result.drawBitmap?.let {
                    log("Debug image saved: ${saveDebugImage(context, it)}")
                    it.recycle()
                }
                result.text
            } finally {
                engine.release()
            }
        }
    }

    /** 保存调试图，只保留最近 [MAX_DEBUG_IMAGES] 张。 */
    private fun saveDebugImage(context: Context, bitmap: Bitmap): File {
        val dir = File(context.cacheDir, "images_ocr").apply { mkdirs() }
        val file = File(dir, "ocr_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }

        dir.listFiles().orEmpty()
            .sortedByDescending { it.lastModified() }
            .drop(MAX_DEBUG_IMAGES)
            .forEach { it.delete() }
        return file
    }

    private const val MAX_DEBUG_IMAGES = 100
}
