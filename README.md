# ocr

Android 文字识别库。本地识别和百度 OCR 两种引擎，由用户在自带的设置页里选择，调用方只管传图片、拿文字。

```kotlin
val text = OcrProcessor.recognize(context, bitmap)   // 挂起函数，可在主线程的协程里调用
```

从 [AutoAccounting](https://github.com/AutoAccountingOrg/AutoAccounting) 拆分而来。

## 选哪种引擎

| | 本地识别 `LOCAL`（默认） | 百度 OCR `BAIDU` |
| --- | --- | --- |
| 网络 | 不需要 | 需要 |
| 图片 | 不离开手机 | **上传到百度** |
| 费用 | 免费 | 有免费额度，超出后由百度收费 |
| 用户要做的 | 无 | 在百度智能云开通服务，填写自己的密钥 |
| 设备 | 仅 arm64-v8a | 不限 |
| 实现 | [paddleocr4android](https://github.com/equationl/paddleocr4android)，Ncnn PP-OCRv5 | [通用文字识别（标准版）](https://cloud.baidu.com/doc/OCR/s/zk3h7xz52) |

本地识别每次加载引擎、用完立即释放，不会长期占用内存。

## 接入

要求 `minSdk` 29、Java 17。

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io")
    }
}

// build.gradle.kts
dependencies {
    implementation("com.github.android-kotlin-ui:ocr:<tag>")
}
```

`<tag>` 换成仓库里的 [tag](https://github.com/android-kotlin-ui/ocr/tags)，或者用某次提交的短哈希。

`INTERNET` 权限和混淆规则都随 AAR 合并，不用自己声明。识别模型也在 AAR 里，约 8 MB。
库自带设置页，因此会带上 Compose、Material 图标扩展包和 [theme](https://github.com/android-kotlin-ui/theme)。

## 使用

### 识别图片

```kotlin
scope.launch {
    try {
        val text = OcrProcessor.recognize(context, bitmap)
        // 每行文字用换行符分隔；图里没有文字时是空字符串
    } catch (e: CancellationException) {
        throw e
    } catch (e: OcrException) {
        // 百度 OCR 的问题：密钥不对、额度用完、没有网络……可以直接显示给用户
        showMessage(e.userMessage(context))
    } catch (e: Exception) {
        // 本地引擎失败
    }
}
```

使用前要知道：

- **只接受软件位图**（`ARGB_8888` 或 `RGB_565`）。`ImageDecoder` 和截图接口默认给的是硬件位图，要先转换。
- **位图由调用方回收**，库不会回收它。
- **百度 OCR 失败时直接报错，不会悄悄改用本地识别。**
- 本地识别逐个排队执行，并发调用是安全的。
- 发给百度的图片最长边超过 4096 像素时会等比缩小。

排查问题时可以打开诊断：

```kotlin
OcrProcessor.recognize(context, bitmap, debug = true) { Log.d("OCR", it) }
```

`debug = true` 会把带检测框的图片存到应用缓存目录的 `images_ocr/`，保留最近 100 张，仅本地识别支持。日志里不含密钥和识别出的文字。

### 设置页

现成的 Compose 页面：选择引擎，填写并测试百度密钥。所有修改立即保存，下一次识别就生效。

先初始化主题库：

```kotlin
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        ThemeSettings.init(this)
        ThemeToast.init(this)
    }
}
```

再放进页面，滚动和边距由外层提供：

```kotlin
class OcrSettingsActivity : BaseComposeActivity() {   // net.ankio.theme
    @Composable
    override fun Content() {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .systemBarsPadding()
                .padding(16.dp),
        ) {
            OcrSettingsScreen()
        }
    }
}
```

页面有中文和英文两种语言。

### 不用设置页

引擎和密钥也可以直接读写：

```kotlin
OcrSettings(context).apply {
    engine = OcrEngine.BAIDU
    baiduApiKey = "..."
    baiduSecretKey = "..."
}
```

## 获取百度密钥

1. 登录[百度智能云控制台](https://console.bce.baidu.com/ai/#/ai/ocr/overview/index)，按提示完成实名认证。
2. 开通「通用文字识别（标准版）」。
3. 创建应用，勾选文字识别。
4. 把应用的 API Key 和 Secret Key 填进设置页，点「测试密钥」。

测试会真实识别一张小图，用掉一次额度。只有这样才能查出服务没开通、额度用完这类问题。

## 常见问题

**提示「没有开通通用文字识别（标准版）」**：密钥是对的，但应用没有这个接口的权限。到控制台开通，或者在应用里勾选它。

**提示「请求太频繁」**：超过了账号的每秒请求数限制，稍等再试。

**密钥存在哪里**：应用私有目录的 SharedPreferences `ankio_ocr`，没有加密。请求时密钥只放在 HTTPS 请求体里，不出现在网址中。应用开启了系统备份的话，可以在备份规则里排除这个文件。

**x86 模拟器上不能用本地识别**：本地引擎只有 arm64-v8a 的库，请用 arm64 设备或模拟器。

## 开发

- `lib/`：库
- `app/`：示例应用，可以选图识别，也可以试用设置页

```bash
./gradlew :lib:testDebugUnitTest          # 单元测试，不需要设备和密钥
./gradlew :lib:connectedDebugAndroidTest  # 用真实的本地引擎识别，需要 arm64 设备
./gradlew :app:installDebug               # 安装示例应用
```

需要 JDK 17 或更高版本，以及 `ANDROID_HOME` 或 `local.properties` 指向的 Android SDK。
