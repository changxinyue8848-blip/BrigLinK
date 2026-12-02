# BrigLinK 扩展开发指南

BrigLinK 把内部所有可替换的部分都抽成了公开契约，放在独立模块 `:api` 里。
第三方不需要 fork 宿主、不需要改宿主一行代码，就能提供：

| 扩展类型 | 接口 | 能做什么 |
| --- | --- | --- |
| AI 模型引擎 | `TranslationEngineProvider` | 接入任意翻译服务，配置界面由宿主自动生成 |
| 主题 | `ThemeProvider` | 整套配色、字号、圆角、深色模式 |
| 图标 | `IconPackProvider` | 悬浮球、通知图标、桌面图标 |
| DLC 附加功能 | `DlcModule` | 往翻译管线里挂逻辑：分段、术语、译后处理 |

一个扩展 APK 可以同时提供多种类型。

> **安全边界：**运行时扩展不是沙箱。扩展代码在 BrigLinK 进程内运行，拥有宿主的
> Android UID、网络权限、文件访问和内存数据。默认只加载与宿主同签名的扩展，或证书
> SHA-256 已加入 `app/src/main/res/values/extension_trust.xml` 的扩展。不要安装来源
> 不可信的扩展 APK。

用户可以在应用内“扩展与个性化”页面明确开启未验证第三方扩展。开启后扩展代码会获得
宿主进程权限，因此界面会显示高风险警告；关闭后建议重启进程以彻底卸载已加载代码。

### 当前实现状态

| 能力 | 状态 |
| --- | --- |
| 第三方翻译引擎 | 已接入设置页、动态配置、Keystore 密钥和翻译管线 |
| 悬浮球图标 | 已接入，支持常态与按压态 |
| 运行时主题 | 实验性；当前覆盖悬浮球、译文卡片和运行时文本 |
| 通知图标、桌面图标、卡片关闭/折叠图标 | 接口已预留，当前仍使用内置资源 |
| DLC `OCR_RAW`、`TRANSLATION_BEFORE`、`TRANSLATION_AFTER` | 已接入 |
| 其余 DLC 挂载点 | 接口已预留，尚未接入主流程 |

---

## 一、快速开始

### 1. 建一个 Android Application 模块

```kotlin
// build.gradle.kts
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.example.myextension"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.example.myextension"
        minSdk = 26
        targetSdk = 35
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    // 关键：compileOnly，不要把宿主实现打进扩展
    compileOnly(project(":api"))
    // 或者从发布出来的 maven 仓库依赖
    // compileOnly("com.bubblelens:api:1.0.0")
}
```

### 2. 声明扩展清单

```xml
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <application android:label="我的扩展">

        <!-- 入口类：实现 BrigLinkEntryPoint 或 BrigLinkExtension -->
        <meta-data
            android:name="briglink.extension.entry"
            android:value="com.example.myextension.MyEntry" />
        <!-- 编译时对照的契约版本 -->
        <meta-data
            android:name="briglink.extension.apiVersion"
            android:value="1" />

        <!-- 宿主靠这个 action 发现扩展（Android 11 包可见性要求） -->
        <service
            android:name=".DiscoveryService"
            android:exported="true">
            <intent-filter>
                <action android:name="com.bubblelens.app.action.EXTENSION" />
            </intent-filter>
        </service>
    </application>
</manifest>
```

`DiscoveryService` 是个空壳：

```kotlin
class DiscoveryService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
}
```

### 3. 写入口

```kotlin
class MyEntry : BrigLinkEntryPoint {
    override fun extensions() = listOf(
        MyEngineProvider(),
        MyThemeProvider(),
        MyDlcModule(),
    )
}
```

### 4. 装上就能用

```
./gradlew :myextension:assembleDebug
adb install -r myextension/build/outputs/apk/debug/myextension-debug.apk
```

重开 BrigLinK，设置页的引擎下拉里会多出你的引擎。主题、图标与 DLC 按其当前已接入
的范围生效。

发布第三方扩展时，可以选择与 BrigLinK 同签名、提交证书指纹审核，或要求用户在
“扩展与个性化”中手动开启未验证扩展。未授权的扩展不会执行。

---

## 二、AI 模型引擎

### 接口

```kotlin
interface TranslationEngineProvider : BrigLinkExtension {
    val descriptor: EngineDescriptor
    fun create(
        session: EngineSession,
        sourceCode: String,
        targetCode: String,
    ): TranslationEngine
}
```

### 声明配置项，宿主自动生成界面

你不需要写任何设置界面代码。把需要的参数声明出来，宿主会渲染输入框、
密钥框、开关，并负责持久化与加密。

```kotlin
override val descriptor = EngineDescriptor(
    label = "我的引擎",
    category = EngineCategory.CLOUD,
    fields = listOf(
        EngineField(
            key = "apiKey",
            label = "API Key",
            type = FieldType.SECRET,      // 宿主用 Keystore 加密存
            required = true,
        ),
        EngineField(
            key = "model",
            label = "模型名",
            type = FieldType.TEXT,
            defaultValue = "my-model-v1",
        ),
        EngineField(
            key = "endpoint",
            label = "服务地址",
            type = FieldType.URL,
        ),
        EngineField(
            key = "stream",
            label = "流式输出",
            type = FieldType.BOOLEAN,
            defaultValue = "false",
        ),
        EngineField(
            key = "mode",
            label = "模式",
            type = FieldType.CHOICE,
            choices = listOf(
                FieldChoice("fast", "快速"),
                FieldChoice("quality", "质量优先"),
            ),
        ),
    ),
    sendsTextToNetwork = true,   // 宿主据此在启用前提示用户
    supportsReasoningEffort = false,
)
```

### 字段类型

| 类型 | 宿主控件 | 存储 |
| --- | --- | --- |
| `TEXT` | 单行输入 | SharedPreferences |
| `SECRET` | 密码框，掩码显示 | Keystore AES-GCM |
| `URL` | URI 输入 | SharedPreferences |
| `NUMBER` | 数字键盘 | SharedPreferences |
| `BOOLEAN` | 开关 | SharedPreferences |
| `CHOICE` | 提示候选项的输入框 | SharedPreferences |

### 读配置

```kotlin
class MyEngine(private val session: EngineSession) : TranslationEngine {

    override val engineLabel = "我的引擎"

    private val apiKey = session.secret("apiKey") ?: error("缺少 API Key")
    private val model = session.config("model", "my-model-v1")

    override suspend fun prepare() {
        // 校验 key、拉模型列表、预热连接
    }

    override suspend fun translate(text: String): String {
        // 发请求，返回译文
    }

    // 能合并请求的引擎覆写它，长文本会快很多
    override suspend fun translateAll(texts: List<String>) =
        batchTranslate(texts)
}
```

### 规则

- `translate` 可能被并发调用，实现里自己加锁
- 输入已经是切好句的文本，**不要再次切句**
- 失败直接抛异常，宿主会展示错误并保持界面可用
- `prepare` 只会调用一次，适合放模型加载
- 需要直连物理网络时读 `session.directPhysicalNetwork`

---

## 三、主题

```kotlin
class MyTheme : ThemeProvider {
    override val id = "com.example.mytheme.night"
    override val displayName = "我的夜间主题"
    override val version = "1.0.0"

    override val tokens = ThemeTokens(
        paper = 0xFF0D1117.toInt(),
        ink = 0xFFE6EDF3.toInt(),
        overlaySurface = 0xFF0D1117.toInt(),
        overlayInk = 0xFFE6EDF3.toInt(),
        bubbleSizeDp = 52,
        translationTextSizeSp = 17f,
        cornerRadiusDp = 18f,
        isDark = true,
    )
}
```

`ThemeTokens` 全部字段都有默认值，只写你想改的，其余继承默认浅色主题。

颜色一律 `0xAARRGGBB`。完整字段见 `api/theme/ThemeTokens.kt`，分三组：

- **主界面**：`ink` `inkMuted` `paper` `surface` `accent` `outline` `sourceBg` `selectedPanel` `bubble` `bubblePressed`
- **译文卡片**：`overlaySurface` `overlayInk` `overlayMuted` `overlayOutline` `overlaySource` `overlayTranslation`
- **版式**：`bubbleSizeDp` `translationTextSizeSp` `sourceTextSizeSp` `cornerRadiusDp` `fontFamily` `isDark`

当前生效范围：悬浮球尺寸、悬浮卡片正文颜色等运行时绘制部分。
XML 布局里 `@color/xxx` 写死的颜色是编译期资源，不受运行时 `ThemeProvider` 影响。
如果需要完整主题，可直接提交 `colors.xml`、`themes.xml` 和 drawable 的源码修改。

---

## 四、图标

```kotlin
class MyIcons : IconPackProvider {
    override val id = "com.example.myicons"
    override val displayName = "我的图标包"
    override val version = "1.0.0"

    override fun icon(slot: IconSlot): IconAsset? = when (slot) {
        IconSlot.BUBBLE -> IconAsset.ResourceAsset(R.drawable.my_bubble)
        // 返回 null 的槽位回退内置图标
        else -> null
    }
}
```

槽位：`BUBBLE` `BUBBLE_PRESSED` `NOTIFICATION` `APP_LAUNCHER` `CARD_CLOSE` `CARD_COLLAPSE`

当前已接入 `BUBBLE` 与 `BUBBLE_PRESSED`。其余槽位为 API 预留；动态修改已安装桌面图标
还需要 Activity Alias，当前未接入。

三种资源形态：
- `BitmapAsset(Bitmap)` — 最直接
- `DrawableAsset(Drawable)` — 支持自适应/动画
- `ResourceAsset(resId)` — 图标在扩展 APK 内部时用，宿主用扩展的 Resources 解析

同一个槽位可能被多次询问，**务必缓存**，别每次解码。

---

## 五、DLC 附加功能

DLC 是往翻译管线里插入逻辑的机制。

### 挂载点

```
SESSION_START
  → OCR_RAW            OCR 原始行（去水印、纠错）
  → TEXT_SEGMENTED     已分块切句
  → TRANSLATION_BEFORE 即将送引擎的文本（术语表替换）
  → TRANSLATION_AFTER  引擎返回的译文（译后处理）
  → RESULT_PRESENTED   卡片已展示（只读）
  → BUBBLE_TAPPED      点击悬浮球（可拦截）
SESSION_END
```

当前实际分发 `OCR_RAW`、`TRANSLATION_BEFORE` 与 `TRANSLATION_AFTER`。其他挂载点
为契约预留，尚未接入主流程。

### 实现

```kotlin
class MyDlc : DlcModule {

    override val id = "com.example.mydlc"
    override val displayName = "我的 DLC"
    override val version = "1.0.0"

    override val manifest = DlcManifest(
        hooks = setOf(HookPoint.TRANSLATION_BEFORE, HookPoint.TRANSLATION_AFTER),
        summary = "把「牛逼」统一译成 awesome，并在译文末尾加标记。",
    )

    override fun onAttach(context: DlcContext) {
        context.register(HookPoint.TRANSLATION_BEFORE, priority = 0) { event ->
            event.copy(
                texts = event.texts.map { it.replace("牛逼", "awesome") },
            )
        }

        context.register(HookPoint.TRANSLATION_AFTER, priority = 0) { event ->
            event.copy(texts = event.texts.map { "$it ✓" })
        }
    }

    override fun onDetach() = Unit
}
```

### 要点

- `handle` 返回修改后的 `HookEvent`；返回 `null` 表示不改
- `priority` 越大越先执行，同优先级按注册顺序
- 单个处理器抛异常会被捕获，不影响其他处理器和主流程
- 处理器要快，耗时任务自己切协程，别阻塞返回
- 用 `context.preferences()` 存自己的状态，与宿主设置隔离
- 别在日志里打印 API Key

---

## 六、发现与加载机制

宿主启动时（`BubbleLensApplication.onCreate`）：

1. `PackageManager` 查声明了 `com.bubblelens.app.action.EXTENSION` 的应用
2. 校验 APK 证书与宿主相同，或 SHA-256 在受信任指纹列表中
3. 读 `briglink.extension.entry` 拿到入口类全限定名
4. 校验 `briglink.extension.apiVersion` 不大于宿主的 `BrigLinkApi.API_VERSION`
5. 用 `PathClassLoader(apkPath, 宿主classLoader)` 加载入口类并实例化
6. 是 `BrigLinkEntryPoint` 就展开成多个扩展，否则当作单个 `BrigLinkExtension`
7. 按类型注册到引擎注册表 / 主题 / 图标 / DLC 挂载器

版本协商：扩展的 `apiVersion` 大于宿主支持的版本时**拒绝加载**，
不会出现调用不存在方法导致的崩溃。

包可见性：宿主 manifest 里必须有

```xml
<queries>
    <intent>
        <action android:name="com.bubblelens.app.action.EXTENSION" />
    </intent>
</queries>
```

少了这段，Android 11+ 上扫描结果恒为空，扩展装了也不出现。

---

## 七、调试

```bash
# 看扩展是否被发现
adb logcat -s BrigLinkExtension BrigLinkDlc BrigLinkEngine

# 期望看到
# 扩展已挂载: 引擎=7 DLC=1 主题=com.example.mytheme.night 图标=内置
```

扩展加载失败时会打 `加载扩展失败: <包名>` 并带上异常原因，常见原因：

| 现象 | 原因 |
| --- | --- |
| 列表里没有 | 没声明 `<queries>`，或 APK 少了 intent-filter |
| `ClassNotFoundException` | `briglink.extension.entry` 写的类名不对 |
| `IllegalStateException: 契约版本` | 扩展用了比宿主新的 API |
| `NoSuchMethodError` | 扩展被自己的混淆裁掉了接口方法 |
| 设置页没有配置项 | `descriptor.fields` 返回了空列表 |

打包扩展时记得保留契约相关签名：

```proguard
-keep interface com.bubblelens.api.** { *; }
-keep class * implements com.bubblelens.api.BrigLinkExtension { *; }
```

---

## 八、完整示例

`sample-extension/` 是一个可直接编译运行的示例，同时提供了：

- `DemoEngineProvider` — 回显引擎，覆盖 TEXT / SECRET / BOOLEAN 三类配置项
- `DemoThemeProvider` — 深色主题
- `DemoDlcModule` — 译后加 ✓

```bash
./gradlew :sample-extension:assembleDebug
adb install -r sample-extension/build/outputs/apk/debug/sample-extension-debug.apk
```

打开 BrigLinK → 引擎设置，下拉里会出现「示例：回显引擎」，
选它并翻译任意内容，译文会被加上 `[demo] ` 前缀和 ` ✓` 后缀。
