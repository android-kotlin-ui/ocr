package net.ankio.ocr.demo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.ankio.ocr.OcrException
import net.ankio.ocr.OcrProcessor
import net.ankio.ocr.ui.OcrSettingsScreen
import net.ankio.theme.AnkioTheme
import net.ankio.theme.BaseComposeActivity
import net.ankio.theme.compat.ThemeCard
import net.ankio.theme.compat.ThemeNavigationBar
import net.ankio.theme.compat.ThemeNavigationBarItem
import net.ankio.theme.compat.ThemePrimaryButton
import net.ankio.theme.compat.ThemeText

/** OCR 库 demo：「识别」页选图并显示结果，「设置」页为库自带的 [OcrSettingsScreen]。 */
class MainActivity : BaseComposeActivity() {
    @Composable
    override fun Content() {
        DemoMainScreen()
    }
}

private enum class DemoTab(val title: String, val icon: ImageVector) {
    Settings("设置", Icons.Filled.Settings),
    Recognize("识别", Icons.Filled.DocumentScanner),
}

@Composable
fun DemoMainScreen() {
    var selectedTab by rememberSaveable { mutableStateOf(DemoTab.Settings) }
    Column(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.systemBars),
    ) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (selectedTab) {
                DemoTab.Settings -> OcrSettingsScreen()
                DemoTab.Recognize -> RecognizeScreen()
            }
        }
        ThemeNavigationBar {
            DemoTab.entries.forEach { tab ->
                ThemeNavigationBarItem(
                    selected = selectedTab == tab,
                    onClick = { selectedTab = tab },
                    icon = tab.icon,
                    label = tab.title,
                )
            }
        }
    }
}

@Composable
private fun RecognizeScreen() {
    val d = AnkioTheme.design
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var output by remember { mutableStateOf("还没有识别") }

    val picker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        running = true
        scope.launch {
            output = recognize(context, uri)
            running = false
        }
    }
    ThemePrimaryButton(
        onClick = { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
        text = if (running) "识别中…" else "选择图片",
        modifier = Modifier.fillMaxWidth(),
        enabled = !running,
    )
    ThemeCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ThemeText("结果", d.type.rowTitle, d.colors.text)
            ThemeText(output, d.type.body, d.colors.text)
        }
    }
}

private suspend fun recognize(context: Context, uri: Uri): String = try {
    val bitmap = withContext(Dispatchers.IO) { decode(context, uri) }
    val start = SystemClock.elapsedRealtime()
    val text = OcrProcessor.recognize(context, bitmap)
    "耗时 ${SystemClock.elapsedRealtime() - start} ms\n\n${text.ifEmpty { "（没有文字）" }}"
} catch (e: CancellationException) {
    throw e
} catch (e: OcrException) {
    e.userMessage(context)
} catch (e: Exception) {
    "${e.javaClass.simpleName}: ${e.message}"
}

/** 识别只接受软件位图，ImageDecoder 默认给的是硬件位图。 */
private fun decode(context: Context, uri: Uri): Bitmap =
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, _, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
