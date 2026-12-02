# 浮译后续开发提示词

你正在维护 Android 应用“浮译”（包名 `com.bubblelens.app`）。这是一个开源悬浮窗截屏翻译工具，最低支持 Android 8.0（API 26），当前目标版本 Android 15（API 35）。

## 目标

用户点击屏幕上的悬浮球后，应用截取当前屏幕，识别文字，按对话结构分段，再逐句翻译并显示在可移动的译文卡片中。用户应能一边看译文，一边回复消息。截图不得进入本地存储。

## 核心流程

1. 用户授予悬浮窗权限和系统屏幕共享权限。
2. 应用启动带 `mediaProjection` 类型的前台服务。
3. 每个授权会话只调用一次 `MediaProjectionManager.getMediaProjection()` 和一次 `MediaProjection.createVirtualDisplay()`。
4. 会话保持一个 `ImageReader` 和一个虚拟显示，每次点击悬浮球读取最新画面。
5. `ImageReader` 图像直接转换为 `Bitmap`，OCR 和翻译结束后立即关闭 Image、回收 Bitmap。
6. OCR 行按横向位置、边缘对齐和纵向间距组成消息块。
7. 消息块内较大的行距必须保留为段落边界。
8. 每个段落按中英文句末标点继续拆句，但不得错误拆开小数、URL、常见缩写和收尾引号。
9. 每句独立调用 `Translator.translate()`。
10. 卡片中每个消息块单独显示，原文可折叠；每个段落、每个句子单独换行。
11. 一个段落应整体送入翻译引擎以保留上下文，再将译文按句末标点拆成显示行。

## 会话页面适配

不要针对某个应用写死选择器或界面规则。算法必须适用于 QQ、X、Discord、普通短信、论坛回复和评论区。

- 左右气泡：消息块按文本横向中心和边缘对齐区分。
- 连续帖子：正文通常左对齐，靠垂直间距和消息头部分隔。
- Discord：正文常在头像右侧形成固定文本列，可能会混入频道栏、成员栏、作者名、时间、引用、嵌入卡片和代码块。
- X：一条帖子内部可能采用空行分段；回复可能缩进。

后续应增加用户可拖动的内容选区，只对选区做 OCR。面积选择必须用遮罩层完成，不能通过截整屏后保存文件再编辑。选区应排除聊天软件的两侧栏、顶部导航和输入框。

## 隐私要求

- 不得把截图写入相册、缓存目录、临时文件、数据库或日志。
- 不得记录 OCR 原文、聊天译文、图片像素或屏幕共享 Intent。
- 悬浮球和译文卡片使用 `FLAG_SECURE`，避免被再次截图。
- 关闭 Android 自动备份和设备迁移中的敏感数据。
- 默认使用端侧 OCR 和端侧翻译；使用云端翻译前必须明确告知用户文字会发送到第三方服务器，并取得单独同意。
- 云端 API Key 不得写入源码或仓库。

## 翻译层

定义统一接口：

```kotlin
interface Translator : AutoCloseable {
    val engineLabel: String
    suspend fun prepare()
    suspend fun translate(text: String): String
}
```

本地离线层必须提供统一模型选择：

- ML Kit
- Opus-MT 固定语对（CC-BY 4.0）
- M2M-100 多语种兜底（MIT）
- 用户确认 CC-BY-NC 后下载或导入的 NLLB-200
- 自动模式：匹配 Opus-MT 优先，M2M-100 其次，ML Kit 兜底

ONNX 权重不得打包进 APK。下载任务必须显示进度、支持取消并校验 SHA-256；NLLB 不得由项目服务器托管。当前已实现：

每次模型下载前应并行探测所有配置源（当前为 Hugging Face 官方和 `hf-mirror.com`），按短时间实际吞吐选出主源，失败时按速度顺序回退。ML Kit 语言包由 Google Play 服务管理，只有官方来源，不应伪装成可自由换源。

- Google Cloud Translation Basic v2（API Key；标准 NMT 或 Translation LLM）
- DeepL Free / Pro
- DeepSeek 官方 OpenAI 兼容接口
- OpenAI Chat Completions 兼容服务
- Anthropic Messages API（Claude）

必须在卡片上标出当前实际使用的引擎。不要因为追求大模型译文而取消离线可用能力。云端失败时不得静默切换供应商。

所有 API Key 必须通过 Android Keystore 加密，不得写入源码、日志、仓库或自动备份。自定义 Base URL 必须使用 HTTPS。

应用默认把云端 API 请求和模型下载绑定到物理 Wi-Fi、蜂窝或以太网 `Network`，并使用 `Proxy.NO_PROXY`。设置中允许关闭该行为以跟随全局 VPN/代理。ML Kit 模型下载由 Google Play 服务执行，应用不能保证控制该独立进程的网络出口。

## 软件界面语言

应用界面语言与截图翻译语言互相独立。至少支持跟随系统、简体中文和 English，并通过 Android 13+ 的 per-app language API 与 AppCompat locale 在旧系统上保持一致。

## 语言包体积

Google 官方说明每个 ML Kit 翻译模型约 30 MB。设置页应同时显示：

- 官方约数。
- 本机模型下载前后的持久数据增长。
- 当前下载的模型数量和估算总大小。
- Wi-Fi-only 下载开关。

Google 的模型管理 API 只公开模型 Language 和下载状态，不公开精确远端文件大小，因此应用必须明确标注“官方约数”和“本机实测”，不能把估算值冒充服务端精确值。

## Android 约束

- Android 14 及以上每次重新开启屏幕共享会话都需要用户确认。
- 同一会话内可多次截图，但不能对同一 token 重复调用 `createVirtualDisplay()`。
- Android 15 开始限制屏幕共享会话重复使用 token；应用必须注册 `MediaProjection.Callback`，处理用户从快捷设置中停止共享的情况。
- 前台服务必须在获取 MediaProjection 前启动。
- 国产 ROM 可能要求额外允许后台运行、自启动和悬浮窗；文档需列出这些系统差异，但不得申请与功能无关的权限。

## 验收标准

- 安装后可从主界面完成权限引导。
- Android 14/15 上确认一次屏幕共享后，连续点击悬浮球可多次截图。
- 在任何截屏路径中搜索结果，都不存在图片写盘 API。
- QQ 左右气泡不会被拼成同一段。
- X 帖子内的空行段落不会被粘连。
- Discord 正文按纵向间距分组，同一消息内多段和多句逐行显示。
- 译文卡片可拖动、折叠、关闭，不默认遮挡输入框。
- 语言模型未下载时给出明确状态，失败时可重试。
- 单元测试覆盖中英文分句、缩写、小数、空行段落、左右对齐和消息头分隔。

## 当前已知局限

- OCR 看不到应用内部控件树，无法保证 100% 识别消息边界。
- 多栏布局和嵌入卡片仍可能混入正文。
- 当前一次会话只处理一个指定原文语言，混合语言消息会受影响。
- Debug APK 捆绑多种 OCR 模型和 ONNX Runtime，包体约 181 MB；离线翻译权重按需下载，正式发布可通过 ABI 拆分和 release 压缩降低安装体积。
