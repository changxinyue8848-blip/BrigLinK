package com.bubblelens.api.engine

/**
 * 配置项类型。宿主按类型选择输入控件与校验方式。
 */
enum class FieldType {
    /** 普通单行文本，如模型名。 */
    TEXT,

    /** 敏感文本，使用 Android Keystore AES-GCM 加密存储，界面掩码显示。 */
    SECRET,

    /** HTTPS 地址，宿主校验 scheme 必须为 https。 */
    URL,

    /** 整数，宿主拒绝非数字输入。 */
    NUMBER,

    /** 开关。 */
    BOOLEAN,

    /** 单选，取值来自 [EngineField.choices]。 */
    CHOICE,
}

/** [FieldType.CHOICE] 的候选项。 */
data class FieldChoice(
    val value: String,
    val label: String,
)

/**
 * 一个可由用户配置的引擎参数。
 *
 * 引擎把需要用户填写的字段全部声明在这里，宿主负责渲染、校验、
 * 加密存储和读取，扩展无需自己写界面，也不会碰到明文密钥的存储细节。
 */
data class EngineField(
    /** 配置键名，在单个引擎内唯一。 */
    val key: String,

    /** 界面标签。 */
    val label: String,

    val type: FieldType,

    /** 默认值；[FieldType.BOOLEAN] 用 "true"/"false"。 */
    val defaultValue: String = "",

    /** 输入框提示语。 */
    val hint: String = "",

    /** 为 true 时留空视为配置不完整，宿主阻止启用该引擎。 */
    val required: Boolean = false,

    /** [FieldType.CHOICE] 的候选项，其他类型忽略。 */
    val choices: List<FieldChoice> = emptyList(),
)

/** 引擎大类，影响设置界面的分组与提示文案。 */
enum class EngineCategory {
    /** 完全离线，不联网。 */
    OFFLINE,

    /** 云端 HTTP 服务。 */
    CLOUD,

    /** 其他（本地进程、局域网服务等）。 */
    CUSTOM,
}

/**
 * 引擎的能力与界面描述。
 *
 * 宿主完全依赖它来生成设置界面，因此新增引擎不需要修改宿主任何界面代码。
 */
data class EngineDescriptor(
    /** 显示名。 */
    val label: String,

    val category: EngineCategory,

    /** 需要用户填写的参数，可为空。 */
    val fields: List<EngineField> = emptyList(),

    /**
     * 支持的翻译目标语言列表（BCP-47 或 ML Kit 语言码）。
     * 为 null 表示不限制，宿主展示全部语言。
     */
    val supportedTargets: List<String>? = null,

    /** 是否支持「思考强度」这类推理参数，不支持的引擎宿主会隐藏该设置。 */
    val supportsReasoningEffort: Boolean = false,

    /** 是否会把识别文本上传到网络。宿主据此在启用前提示用户。 */
    val sendsTextToNetwork: Boolean = false,
)
