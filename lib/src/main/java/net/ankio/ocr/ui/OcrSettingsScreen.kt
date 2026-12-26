package net.ankio.ocr.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import kotlinx.coroutines.launch
import net.ankio.ocr.BaiduOcr
import net.ankio.ocr.OcrEngine
import net.ankio.ocr.OcrException
import net.ankio.ocr.OcrProcessor
import net.ankio.ocr.OcrSettings
import net.ankio.ocr.R
import net.ankio.theme.AnkioTheme
import net.ankio.theme.compat.ThemeCard
import net.ankio.theme.compat.ThemeIcon
import net.ankio.theme.compat.ThemePrimaryButton
import net.ankio.theme.compat.ThemeSecondaryButton
import net.ankio.theme.compat.ThemeText
import net.ankio.theme.settings.SettingCard
import net.ankio.theme.settings.SettingCardPosition
import net.ankio.theme.settings.SettingInputMode
import net.ankio.theme.settings.ThemeSectionHeader
import net.ankio.theme.settings.ThemeSettingTextField
import net.ankio.theme.toast.ThemeToast

private const val CONSOLE_URL = "https://console.bce.baidu.com/ai/#/ai/ocr/overview/index"

/**
 * OCR 设置页：选择识别引擎；选中百度 OCR 时，在下方填写并测试密钥。
 *
 * 所有修改立即写入 [OcrSettings]，下一次 [OcrProcessor.recognize] 即生效。
 * 滚动/内边距由宿主在外层 [modifier] 提供。
 */
@Composable
fun OcrSettingsScreen(modifier: Modifier = Modifier) = OcrSettingsScreen(OcrProcessor.baidu, modifier)

@Composable
internal fun OcrSettingsScreen(baidu: BaiduOcr, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val settings = remember { OcrSettings(context) }
    var selected by remember { mutableStateOf(settings.engine) }

    Column(modifier) {
        ThemeSectionHeader(stringResource(R.string.ankio_ocr_section_engine))
        OcrEngine.entries.forEachIndexed { index, engine ->
            SettingCard(
                icon = { EngineIcon(engine.icon, selected = selected == engine) },
                title = stringResource(engine.label),
                subtitle = stringResource(engine.summary),
                modifier = Modifier.testTag("engine_${engine.name}"),
                onClick = {
                    selected = engine
                    settings.engine = engine
                },
                trailing = {
                    if (selected == engine) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = stringResource(R.string.ankio_ocr_selected),
                            tint = AnkioTheme.design.colors.accent,
                        )
                    }
                },
                position = if (index == 0) SettingCardPosition.First else SettingCardPosition.Last,
            )
        }
        if (selected == OcrEngine.BAIDU) BaiduKeys(settings, baidu)
    }
}

private val OcrEngine.icon: ImageVector
    get() = when (this) {
        OcrEngine.LOCAL -> Icons.Filled.PhoneAndroid
        OcrEngine.BAIDU -> Icons.Filled.Cloud
    }

@Composable
private fun EngineIcon(icon: ImageVector, selected: Boolean) {
    val d = AnkioTheme.design
    Box(
        Modifier
            .size(d.dimens.rowAvatar)
            .background(
                if (selected) d.colors.accentSoft else d.colors.line,
                RoundedCornerShape(d.dimens.rowAvatarRadius),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (selected) d.colors.accent else d.colors.muted,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun BaiduKeys(settings: OcrSettings, baidu: BaiduOcr) {
    var apiKey by remember { mutableStateOf(settings.baiduApiKey) }
    var secretKey by remember { mutableStateOf(settings.baiduSecretKey) }

    ThemeSectionHeader(stringResource(R.string.ankio_ocr_section_baidu))
    ThemeSettingTextField(
        value = apiKey,
        onValueChange = {
            apiKey = it
            settings.baiduApiKey = it
        },
        title = "API Key",
        startAction = { ThemeIcon(Icons.Filled.Key, contentDescription = null, tint = AnkioTheme.design.colors.muted) },
        modifier = Modifier.testTag("baidu_api_key"),
        position = SettingCardPosition.First,
    )
    ThemeSettingTextField(
        value = secretKey,
        onValueChange = {
            secretKey = it
            settings.baiduSecretKey = it
        },
        title = "Secret Key",
        startAction = { ThemeIcon(Icons.Filled.VpnKey, contentDescription = null, tint = AnkioTheme.design.colors.muted) },
        modifier = Modifier.testTag("baidu_secret_key"),
        inputMode = SettingInputMode.Password,
        position = SettingCardPosition.Last,
    )
    BaiduGuide(apiKey, secretKey, settings, baidu)
}

/** 密钥测试的状态。 */
private sealed interface KeyTest {
    data object Idle : KeyTest
    data object Running : KeyTest
    data object Passed : KeyTest
    class Failed(val message: String) : KeyTest
}

@Composable
private fun BaiduGuide(apiKey: String, secretKey: String, settings: OcrSettings, baidu: BaiduOcr) {
    val d = AnkioTheme.design
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // 以密钥为 key：改了密钥，旧密钥的测试结果随之作废
    var test by remember(apiKey, secretKey) { mutableStateOf<KeyTest>(KeyTest.Idle) }

    ThemeCard(
        Modifier
            .fillMaxWidth()
            .padding(top = d.dimens.itemGap),
    ) {
        Column(
            Modifier.padding(d.dimens.cardPadding),
            verticalArrangement = Arrangement.spacedBy(d.dimens.itemGap),
        ) {
            ThemeText(stringResource(R.string.ankio_ocr_baidu_guide_title), d.type.cardTitle, d.colors.text)
            ThemeText(stringResource(R.string.ankio_ocr_baidu_guide), d.type.body, d.colors.muted)
            ThemeSecondaryButton(
                onClick = { openConsole(context) },
                text = stringResource(R.string.ankio_ocr_baidu_open_console),
                modifier = Modifier.fillMaxWidth(),
            )
            ThemePrimaryButton(
                onClick = {
                    test = KeyTest.Running
                    scope.launch {
                        test = try {
                            baidu.recognize(sampleImage(), settings.baiduApiKey, settings.baiduSecretKey)
                            KeyTest.Passed
                        } catch (e: OcrException) {
                            KeyTest.Failed(e.userMessage(context))
                        }
                    }
                },
                text = stringResource(
                    if (test == KeyTest.Running) R.string.ankio_ocr_baidu_testing else R.string.ankio_ocr_baidu_test,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("baidu_test"),
                enabled = test != KeyTest.Running,
            )
            when (val result = test) {
                KeyTest.Idle, KeyTest.Running ->
                    ThemeText(stringResource(R.string.ankio_ocr_baidu_test_note), d.type.rowSub, d.colors.muted)

                KeyTest.Passed ->
                    ThemeText(stringResource(R.string.ankio_ocr_baidu_test_ok), d.type.rowSub, d.colors.accent)

                is KeyTest.Failed -> ThemeText(result.message, d.type.rowSub, d.colors.danger)
            }
        }
    }
}

private fun openConsole(context: Context) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, CONSOLE_URL.toUri()))
    } catch (_: ActivityNotFoundException) {
        // 没装浏览器时要说一声，别让用户以为按钮坏了
        ThemeToast.show(
            context.getString(R.string.ankio_ocr_open_url_failed, CONSOLE_URL),
            ThemeToast.Style.Warning,
        )
    }
}

/** 真实识别一次才能查出密钥、权限和额度问题，只换取 token 查不出后两种。 */
private fun sampleImage(): Bitmap {
    val bitmap = Bitmap.createBitmap(240, 96, Bitmap.Config.ARGB_8888)
    Canvas(bitmap).apply {
        drawColor(Color.WHITE)
        drawText("OCR", 40f, 66f, Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 56f })
    }
    return bitmap
}
