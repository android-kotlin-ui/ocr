package net.ankio.ocr

import androidx.annotation.StringRes

/** 识别引擎。枚举名会被持久化，不能改。 */
enum class OcrEngine(@StringRes val label: Int, @StringRes val summary: Int) {
    /** 设备本地识别（Ncnn PP-OCRv5），不联网。 */
    LOCAL(R.string.ankio_ocr_engine_local, R.string.ankio_ocr_engine_local_summary),

    /** 百度智能云「通用文字识别（标准版）」，图片会上传，需要用户自己的密钥。 */
    BAIDU(R.string.ankio_ocr_engine_baidu, R.string.ankio_ocr_engine_baidu_summary),
}
