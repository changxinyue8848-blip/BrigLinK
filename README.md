# BrigLinK

> Connect in the blink of an eye———A bridge that supports translation across multiple
> languages; a floating button provides instant access to a translation pop-up, with support
> for various translation models and full customizability.

**Author:** Lioth

BrigLinK 是一个 Android 悬浮窗截屏翻译应用。用户开启一次截图会话后，可以点击心形悬浮球，反复识别并翻译当前屏幕。截图只存在于内存中，不写入相册、应用缓存或日志。

## 当前能力

- 可拖动心形悬浮按钮，点击后截取当前屏幕；尺寸由 62dp 缩小为 50dp。
- 悬浮按钮直接使用用户提供的透明心形线稿，默认白底黑线，按下切换为黑底。
- 应用图标直接采用用户提供的 1:1 白色底黑色手写图案，通过启动器安全区缩放，不重绘、不裁切图案本身。
- 主界面采用经典白底黑字；主要操作和按下状态使用纯黑底白字，轻选中状态使用浅灰透黑底并保留黑字。翻译结果浮窗使用深黑底和浅色文字。
- 一次 MediaProjection 会话内重复截图，符合 Android 14 及以上的一次授权规则。
- 支持拉丁字母、中文、日文、韩文、天城文 OCR。
- 默认使用 ML Kit 端侧翻译，支持常用语言和按需下载语言模型。
- “本地离线模型”可切换为按需安装的 Opus-MT、M2M-100，或用户自行导入的 NLLB-200。
- 离线模型列表中，当前生效的模型卡会变色并标记“当前使用”；自动模式和 ML Kit 也有明确的选中态。
- 应用界面可跟随系统，也可手动选择简体中文、English、日本語、한국어、Español、Français、Русский、العربية、Português、Deutsch，与翻译语言互不影响。
- 界面文案使用 Android 资源文件本地化，不包含模型权重；增加一种显示语言只会增加少量文本资源。未内置的系统语言会以 English 作为默认回退。
- 语言包下载会显示进度条和百分比，并说明 ML Kit 由 Google Play 服务下载、无法读取真实字节；进度综合耗时与本机存储增长估算。完成后会记录持久数据增长，和 Google 官方约 30 MB 并列比较。
- 思考强度提供低、中、高三档，默认低档；点击后按钮填充并显示勾选，设置会立即保存。DeepSeek 和本地 ONNX 模型应用对应参数，不支持推理参数的接口会明确忽略。
- 长文本会按模型上下文安全分块；Opus-MT 增量解码只向 KV Cache 提交最新 token，避免长句在缓存累积后触发位置维度错误。
- 同一段落整体翻译以保留上下文，再按目标语言标点逐句换行。
- 译文卡片可拖动、折叠和关闭，默认位于屏幕顶部，避开聊天输入框。
- 会话模式不绑定单一应用：QQ、X、Discord 等页面均按同一套几何规则分组。
- 先按横向位置、行距和边缘对齐合并消息块，再保留块内段落并按标点逐句翻译。
- 每段、每句译文独立换行，可对照原文检查。

## 可扩展性

BrigLinK 的所有可替换部分都通过公开契约暴露在独立模块 `:api` 中。第三方无需修改宿主源码，打包一个独立 APK 即可提供：

| 扩展类型 | 接口 | 说明 |
| --- | --- | --- |
| AI 模型引擎 | `TranslationEngineProvider` | 接入任意翻译服务；配置界面由宿主按声明自动生成，密钥自动走 Keystore 加密 |
| 主题 | `ThemeProvider` | 实验性运行时悬浮 UI 主题；完整主界面主题通过源码资源修改 |
| 图标 | `IconPackProvider` | 悬浮球常态/按压态；其他图标槽位为后续预留 |
| DLC 附加功能 | `DlcModule` | 当前支持 OCR 原始行、翻译前和翻译后处理 |

扩展以独立 APK 分发，宿主启动时自动发现并挂载，安装即生效。

> 运行时扩展不是沙箱。默认只加载与宿主同签名，或证书 SHA-256 已加入
> [extension_trust.xml](app/src/main/res/values/extension_trust.xml) 的扩展。
> 用户可在“扩展与个性化”中明确开启未验证第三方扩展，但开启后会继承 BrigLinK
> 进程权限；不要安装来源不可信的 APK。

- 开发指南：[EXTENSIONS.md](EXTENSIONS.md)
- 可编译示例：[`sample-extension/`](sample-extension/)
- 安全边界与漏洞报告：[SECURITY.md](SECURITY.md)
- 应用内“扩展与个性化”可选择主题包和图标包。

```bash
# 编译示例扩展并安装，宿主设置页会立刻出现它
./gradlew :sample-extension:assembleDebug
adb install -r sample-extension/build/outputs/apk/debug/sample-extension-debug.apk
```

## 隐私边界

截屏数据从 `ImageReader` 直接转成 `Bitmap`，识别完成后立即回收，不调用任何文件保存 API。应用关闭了 Android 自动备份，悬浮窗和译文窗口设置了 `FLAG_SECURE`，不会出现在系统截图或录屏中。

默认的端侧 OCR 和端侧翻译不会上传截图或识别文字。`INTERNET` 权限用于下载 ML Kit、Opus-MT、M2M-100 模型，以及用户主动启用的云端翻译。

用户可以在“翻译引擎与 API 配置”中选择：

- ML Kit 端侧翻译：免费、离线、默认引擎。
- 本地 ONNX 模型：Opus-MT 固定语对、M2M-100 多语种兜底、NLLB-200 用户自装。
- Google Cloud Translation Basic（v2）：API Key；标准 NMT 或 Translation LLM。
- DeepL：Free 或 Pro 接口。
- DeepSeek：官方 OpenAI 兼容接口，默认 `deepseek-v4-flash`，模型名可修改。
- OpenAI 兼容服务：自定义 HTTPS Base URL、模型名和 API Key。
- Claude API（Anthropic Messages API）：自定义模型名和 API Key。

API Key 使用 Android Keystore 的 AES-GCM 密钥加密，不会写入源码、日志或自动备份。保存和测试前会检查 Key 是否为不含空格的 ASCII 文本，避免把中文说明误粘贴成密钥后才在请求阶段失败。云端引擎只会收到 OCR 后的文字，截图不会上传。启用云端前界面会明确提示。

云端 AI 引擎会把普通长度的段落合并为批量请求，减少网络往返；长段落会自动按字符数保序分块，返回数量不匹配或内容为空时会降级为逐块重试，避免整屏因输出上限而空白。每段译文仍按原顺序重组。Opus-MT、M2M-100 和 NLLB 由用户主动确认后从 Hugging Face 按需下载，官方地址不可达时会尝试 `hf-mirror.com`。NLLB 也支持用户从官方页面自行取得兼容 ONNX 包后导入 ZIP。

DeepSeek 默认使用“快速翻译（关闭思考）”，请求中显式发送 `thinking.type = disabled`，适合普通聊天。设置中可切换“质量优先（开启思考）”，才会设置 `thinking.type = enabled` 和 `reasoning_effort = high`；不建议在短句聊天中开启。

每次下载 ONNX 模型前，应用会并行从 Hugging Face 官方源和 `hf-mirror.com` 读取 256 KB 探测块，按实际读取速度自动选源；下载过程中如果首选源失败，会按测速排名自动换下一个源。ML Kit 语言包由 Google Play 服务管理，无法由本应用替换为第三方镜像。

翻译配置页默认开启“API 与模型下载直连物理网络”。本应用发出的云端翻译请求和模型文件下载会绑定 Wi-Fi、蜂窝或以太网接口，并明确禁用系统 HTTP 代理，适合代理软件处于非全局/规则模式时让本应用使用手机物理 IP。希望本应用跟随全局 VPN/代理时可以关闭。ML Kit 自身模型下载由 Google Play 服务执行，应用无法强制该独立进程绑定网络。

## 使用

1. 安装 APK，打开“BrigLinK”。
2. 允许“显示在其他应用上层”和通知权限。
3. 选择软件界面语言、原文语言和目标语言。需要更强离线模型时，打开“离线模型引擎”下载或导入模型。
4. 点击“开始翻译会话”，在系统提示中确认共享屏幕。
5. 打开 QQ、X、Discord 等会话页面，点击“译”悬浮球。
6. 在顶部卡片中查看分段、逐句译文。卡片可拖动、折叠或关闭。

Android 14 及以上每次重新开启翻译会话时都需要确认一次屏幕共享；同一会话内可连续截图。

## 关于 Google 免费离线翻译

目前 Google 面向 Android 应用提供的免费离线方案是 ML Kit 端侧翻译。Google 官方说明它使用的模型与 Google 翻译应用的离线模式同源，支持 50 多种语言，单个模型约 30 MB，并按需下载。它没有额外 API Key，但有模型下载、包体和质量限制。Google Cloud Translation 的质量更高，同时需要联网、API Key 和计费配置；其中 Basic（v2）支持 API Key，Advanced（v3）不支持 API Key。

## 已知限制

- OCR 不读取应用内部控件树，只能根据画面位置推断消息边界，因此无法百分之百区分所有 UI 元素。
- Discord 的频道栏、成员栏、回复引用、嵌入卡片和代码块可能被识别；截图前应尽量把正文放在屏幕中央，后续应增加可视化内容选区。
- 一条消息中可以混用多种语言，但当前翻译模型要求用户先指定一个原文语言。
- 纯本地 ML Kit 翻译追求离线可用，质量和语种覆盖不如高质量云端模型。云端失败后目前会显示错误，不会静默上传或切换到另一个第三方。
- 语言包“本机实测”记录下载前后的持久数据增长，是模型在具体设备上的落地大小；Google 官方的 30 MB 是约数，两者不会完全一致。
- Opus-MT、M2M-100 和 NLLB-200 权重不进入 APK。第一次启用会下载大文件并需要较多内存，低端手机建议优先使用 Opus-MT 固定语对。
- NLLB-200 常见权重使用 CC-BY-NC 4.0，只在用户确认非商业用途后下载或导入并启用。
- 目前生成的是 debug APK，适合测试安装；正式发布前应创建独立 release keystore，并公布 APK 的 SHA-256。

## 构建

要求 JDK 17、Android SDK 35。

```powershell
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

生成的测试 APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。

## 开源与贡献

- 许可证：[MIT](LICENSE)
- 贡献指南：[CONTRIBUTING.md](CONTRIBUTING.md)
- 隐私说明：[PRIVACY.md](PRIVACY.md)
- 安全策略：[SECURITY.md](SECURITY.md)
- 资源授权：[ASSETS.md](ASSETS.md)
- 正式签名与发布：[RELEASING.md](RELEASING.md)
- 第三方组件与代码来源：[THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md)

提交代码前请运行：

```powershell
python scripts/check_localizations.py
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
./gradlew :api:assembleDebug :sample-extension:assembleDebug
```

## 权限说明

| 权限 | 用途 |
| --- | --- |
| `SYSTEM_ALERT_WINDOW` | 显示悬浮球和译文卡片 |
| `FOREGROUND_SERVICE` | 保持截图翻译会话运行 |
| `FOREGROUND_SERVICE_MEDIA_PROJECTION` | 声明屏幕录制类型的前台服务 |
| `POST_NOTIFICATIONS` | 显示会话状态和“结束”操作 |
| `INTERNET` | 下载 ML Kit、Opus-MT、M2M-100 模型 |
| `ACCESS_NETWORK_STATE` | 选择可用物理网络，支持直连本机 IP |
| `FOREGROUND_SERVICE_DATA_SYNC` | 保持大模型下载任务运行 |

屏幕截图授权由系统 `MediaProjection` 对话框单独授予，不是 Manifest 权限。
