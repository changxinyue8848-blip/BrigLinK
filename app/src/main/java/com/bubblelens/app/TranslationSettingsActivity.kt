package com.bubblelens.app

import android.os.Bundle
import android.content.res.ColorStateList
import android.graphics.Color
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.bubblelens.api.engine.EngineField
import com.bubblelens.api.engine.FieldType
import com.bubblelens.app.extension.EngineIds
import com.bubblelens.app.extension.EngineRegistry
import com.bubblelens.app.extension.EngineSessionImpl
import com.bubblelens.app.extension.ExtensionLoader
import com.bubblelens.app.extension.RegisteredEngine
import com.bubblelens.app.network.NetworkRoute
import com.bubblelens.app.settings.AppPreferences
import com.bubblelens.app.translate.ApiKeyValidation
import com.bubblelens.app.translate.DeepLEndpoint
import com.bubblelens.app.translate.GoogleTranslationModel
import com.bubblelens.app.translate.TranslationEngine
import com.bubblelens.app.translate.TranslationEffort
import com.bubblelens.app.translate.TranslatorFactory
import com.bubblelens.app.translate.offline.OnnxTranslatorCache
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.launch

class TranslationSettingsActivity : AppCompatActivity() {
    private lateinit var preferences: AppPreferences
    private lateinit var engineSpinner: Spinner
    private lateinit var googleModelSpinner: Spinner
    private lateinit var deepLEndpointSpinner: Spinner
    private lateinit var googleSection: View
    private lateinit var deepLSection: View
    private lateinit var deepSeekSection: View
    private lateinit var aiSection: View
    private lateinit var anthropicSection: View
    private lateinit var googleKeyInput: TextInputEditText
    private lateinit var deepLKeyInput: TextInputEditText
    private lateinit var deepSeekKeyInput: TextInputEditText
    private lateinit var deepSeekModelInput: TextInputEditText
    private lateinit var aiKeyInput: TextInputEditText
    private lateinit var aiBaseUrlInput: TextInputEditText
    private lateinit var aiModelInput: TextInputEditText
    private lateinit var anthropicKeyInput: TextInputEditText
    private lateinit var anthropicModelInput: TextInputEditText
    private lateinit var status: TextView
    private lateinit var testButton: MaterialButton

    /**
     * 引擎列表不再写死，改为从 [EngineRegistry] 读取：
     * 内置引擎在前，已安装的第三方扩展引擎在后。
     */
    private var engines: List<RegisteredEngine> = emptyList()

    /** 第三方引擎的动态配置区。 */
    private lateinit var dynamicSection: LinearLayout

    /** 当前渲染出来的第三方字段，保存时逐个取值。 */
    private val boundFields = mutableListOf<BoundField>()

    /** 一个动态渲染出来的配置项与其取值方式。 */
    private class BoundField(
        val field: EngineField,
        val read: () -> String,
    )

    private val googleModels = listOf(
        GoogleTranslationModel.STANDARD,
        GoogleTranslationModel.LLM,
    )
    private val deepLEndpoints = listOf(DeepLEndpoint.FREE, DeepLEndpoint.PRO)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_translation_settings)
        preferences = AppPreferences(this)

        // 内置引擎 + 已安装的第三方扩展引擎。加载失败不影响内置引擎可用。
        EngineRegistry.ensureBuiltins(this)
        val (loadedExtensions, _) = ExtensionLoader(this).scan()
        loadedExtensions.forEach { EngineRegistry.registerExternal(it) }
        engines = EngineRegistry.all()

        engineSpinner = findViewById(R.id.engineSpinner)
        googleModelSpinner = findViewById(R.id.googleModelSpinner)
        deepLEndpointSpinner = findViewById(R.id.deeplEndpointSpinner)
        googleSection = findViewById(R.id.googleSection)
        deepLSection = findViewById(R.id.deeplSection)
        deepSeekSection = findViewById(R.id.deepseekSection)
        aiSection = findViewById(R.id.aiSection)
        anthropicSection = findViewById(R.id.anthropicSection)
        dynamicSection = findViewById(R.id.dynamicEngineSection)
        googleKeyInput = findViewById(R.id.googleKeyInput)
        deepLKeyInput = findViewById(R.id.deeplKeyInput)
        deepSeekKeyInput = findViewById(R.id.deepseekKeyInput)
        deepSeekModelInput = findViewById(R.id.deepseekModelInput)
        aiKeyInput = findViewById(R.id.aiKeyInput)
        aiBaseUrlInput = findViewById(R.id.aiBaseUrlInput)
        aiModelInput = findViewById(R.id.aiModelInput)
        anthropicKeyInput = findViewById(R.id.anthropicKeyInput)
        anthropicModelInput = findViewById(R.id.anthropicModelInput)
        status = findViewById(R.id.settingsStatus)
        testButton = findViewById(R.id.testEngineButton)
        val directNetworkSwitch = findViewById<MaterialSwitch>(
            R.id.directPhysicalNetworkSwitch,
        )
        val directNetworkStatus = findViewById<TextView>(R.id.directPhysicalNetworkStatus)
        directNetworkSwitch.isChecked = preferences.directPhysicalNetwork
        fun renderNetworkStatus() {
            directNetworkStatus.text = if (preferences.directPhysicalNetwork) {
                val name = NetworkRoute(this).physicalNetworkName()
                if (name == "system") {
                    getString(R.string.direct_physical_network_unavailable)
                } else {
                    getString(R.string.direct_physical_network_active, name)
                }
            } else {
                getString(R.string.direct_physical_network_help)
            }
        }
        renderNetworkStatus()
        directNetworkSwitch.setOnCheckedChangeListener { _, checked ->
            preferences.directPhysicalNetwork = checked
            NetworkRoute(this).applyPolicy()
            renderNetworkStatus()
        }

        setupEffortButtons()
        setupSpinners()
        bindValues()
        findViewById<View>(R.id.saveConfigurationButton).setOnClickListener {
            saveConfiguration()
        }
        findViewById<View>(R.id.clearKeyButton).setOnClickListener {
            clearCurrentKey()
        }
        testButton.setOnClickListener { testEngine() }
    }

    private fun setupSpinners() {
        // 引擎名称与数量完全来自注册表，新增扩展不需要改这里。
        engineSpinner.adapter = simpleAdapter(engines.map { it.displayName })
        googleModelSpinner.adapter = simpleAdapter(
            listOf(
                getString(R.string.google_model_standard),
                getString(R.string.google_model_llm),
            ),
        )
        deepLEndpointSpinner.adapter = simpleAdapter(
            listOf(
                getString(R.string.deepl_free),
                getString(R.string.deepl_pro),
            ),
        )
        engineSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>?,
                view: View?,
                position: Int,
                id: Long,
            ) {
                val engine = engines.getOrNull(position) ?: return
                googleSection.visibility = visibleFor(engine, EngineIds.GOOGLE)
                deepLSection.visibility = visibleFor(engine, EngineIds.DEEPL)
                deepSeekSection.visibility = visibleFor(engine, EngineIds.DEEPSEEK)
                aiSection.visibility = visibleFor(engine, EngineIds.OPENAI)
                anthropicSection.visibility = visibleFor(engine, EngineIds.ANTHROPIC)
                renderDynamicSection(engine)
                testButton.text = getString(R.string.test_engine)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
    }

    private fun bindValues() {
        engineSpinner.setSelection(
            engines.indexOfFirst { it.id == preferences.engineId }.coerceAtLeast(0),
            false,
        )
        googleModelSpinner.setSelection(
            googleModels.indexOf(preferences.googleModel).coerceAtLeast(0),
            false,
        )
        deepLEndpointSpinner.setSelection(
            deepLEndpoints.indexOf(preferences.deepLEndpoint).coerceAtLeast(0),
            false,
        )
        aiBaseUrlInput.setText(preferences.aiBaseUrl)
        aiModelInput.setText(preferences.aiModel)
        deepSeekModelInput.setText(preferences.deepSeekModel)
        anthropicModelInput.setText(preferences.anthropicModel)
        googleKeyInput.setHint(
            if (preferences.googleApiKey.isNotBlank()) "••••••••" else "",
        )
        deepLKeyInput.setHint(
            if (preferences.deeplApiKey.isNotBlank()) "••••••••" else "",
        )
        deepSeekKeyInput.setHint(
            if (preferences.deepSeekApiKey.isNotBlank()) "••••••••" else "",
        )
        aiKeyInput.setHint(
            if (preferences.aiApiKey.isNotBlank()) "••••••••" else "",
        )
        anthropicKeyInput.setHint(
            if (preferences.anthropicApiKey.isNotBlank()) "••••••••" else "",
        )
    }

    private fun setupEffortButtons() {
        val buttons = linkedMapOf(
            TranslationEffort.LOW to findViewById<MaterialButton>(R.id.effortLowButton),
            TranslationEffort.MEDIUM to findViewById(R.id.effortMediumButton),
            TranslationEffort.HIGH to findViewById(R.id.effortHighButton),
        )
        buttons.forEach { (effort, button) ->
            button.setOnClickListener {
                preferences.translationEffort = effort
                renderEffortButtons(buttons)
            }
        }
        renderEffortButtons(buttons)
    }

    private fun renderEffortButtons(buttons: Map<TranslationEffort, MaterialButton>) {
        val labels = mapOf(
            TranslationEffort.LOW to R.string.translation_effort_low,
            TranslationEffort.MEDIUM to R.string.translation_effort_medium,
            TranslationEffort.HIGH to R.string.translation_effort_high,
        )
        val selected = preferences.translationEffort
        buttons.forEach { (effort, button) ->
            val isSelected = effort == selected
            val label = getString(labels.getValue(effort))
            button.text = if (isSelected) {
                getString(R.string.translation_effort_selected, label)
            } else {
                label
            }
            button.backgroundTintList = ColorStateList.valueOf(
                if (isSelected) {
                    ContextCompat.getColor(this, R.color.accent)
                } else {
                    Color.TRANSPARENT
                },
            )
            button.setTextColor(
                ContextCompat.getColor(
                    this,
                    if (isSelected) R.color.white else R.color.ink,
                ),
            )
            button.strokeWidth = if (isSelected) {
                0
            } else {
                (resources.displayMetrics.density * 1).toInt()
            }
        }
    }

    private fun saveConfiguration(): Boolean {
        val selectedEngine = engines.getOrNull(engineSpinner.selectedItemPosition)
            ?: EngineRegistry.default()
        preferences.googleModel = googleModels[googleModelSpinner.selectedItemPosition]
        preferences.deepLEndpoint = deepLEndpoints[deepLEndpointSpinner.selectedItemPosition]
        if (!saveValidKey(googleKeyInput) { preferences.googleApiKey = it }) return false
        if (!saveValidKey(deepLKeyInput) { preferences.deeplApiKey = it }) return false
        if (!saveValidKey(deepSeekKeyInput) { preferences.deepSeekApiKey = it }) return false
        if (!saveValidKey(aiKeyInput) { preferences.aiApiKey = it }) return false
        if (!saveValidKey(anthropicKeyInput) { preferences.anthropicApiKey = it }) return false
        preferences.aiBaseUrl = aiBaseUrlInput.text?.toString().orEmpty()
        preferences.aiModel = aiModelInput.text?.toString().orEmpty()
        preferences.deepSeekModel = deepSeekModelInput.text?.toString().orEmpty()
        preferences.anthropicModel = anthropicModelInput.text?.toString().orEmpty()

        // 第三方引擎：把动态渲染出来的字段写进该引擎专属的配置命名空间。
        if (!selectedEngine.isBuiltin) {
            val session = EngineSessionImpl(this, selectedEngine.id)
            boundFields.forEach { bound ->
                val value = bound.read().trim()
                if (bound.field.type == FieldType.SECRET) {
                    if (value.isNotEmpty()) session.putSecret(bound.field.key, value)
                } else {
                    session.putConfig(bound.field.key, value)
                }
            }
            val missing = selectedEngine.descriptor.fields.firstOrNull { field ->
                if (!field.required) return@firstOrNull false
                val value = if (field.type == FieldType.SECRET) {
                    session.secret(field.key)
                } else {
                    session.config(field.key)
                }
                value.isNullOrBlank()
            }
            if (missing != null) {
                status.text = getString(R.string.engine_field_required, missing.label)
                return false
            }
            val invalid = selectedEngine.descriptor.fields.firstOrNull { field ->
                val value = if (field.type == FieldType.SECRET) {
                    session.secret(field.key)
                } else {
                    session.config(field.key)
                }.orEmpty()
                if (value.isBlank()) return@firstOrNull false
                when (field.type) {
                    FieldType.URL -> !value.startsWith("https://")
                    FieldType.NUMBER -> value.toIntOrNull() == null
                    FieldType.CHOICE ->
                        field.choices.isNotEmpty() && field.choices.none { it.value == value }
                    else -> false
                }
            }
            if (invalid != null) {
                status.text = getString(R.string.engine_field_invalid, invalid.label)
                return false
            }
        }

        val selectedKey = currentKey(selectedEngine)
        val keyRequired = selectedEngine.isBuiltin && selectedEngine.id != EngineIds.LOCAL
        if (keyRequired && selectedKey.isNotBlank() && !ApiKeyValidation.isValid(selectedKey)) {
            status.text = getString(R.string.api_key_invalid)
            return false
        }
        preferences.engineId = selectedEngine.id
        bindValues()
        status.text = getString(R.string.configuration_saved)
        return true
    }

    private fun saveValidKey(
        input: TextInputEditText,
        store: (String) -> Unit,
    ): Boolean {
        val value = input.text?.toString()?.trim().orEmpty()
        if (value.isEmpty()) return true
        if (!ApiKeyValidation.isValid(value)) {
            status.text = getString(R.string.api_key_invalid)
            return false
        }
        store(value)
        input.setText("")
        return true
    }

    private fun clearCurrentKey() {
        val engine = engines.getOrNull(engineSpinner.selectedItemPosition) ?: return
        when (engine.id) {
            EngineIds.LOCAL -> Unit
            EngineIds.GOOGLE -> preferences.googleApiKey = ""
            EngineIds.DEEPL -> preferences.deeplApiKey = ""
            EngineIds.DEEPSEEK -> preferences.deepSeekApiKey = ""
            EngineIds.OPENAI -> preferences.aiApiKey = ""
            EngineIds.ANTHROPIC -> preferences.anthropicApiKey = ""
            else -> {
                // 第三方引擎：清空它声明过的全部密钥字段
                val session = EngineSessionImpl(this, engine.id)
                engine.descriptor.fields
                    .filter { it.type == FieldType.SECRET }
                    .forEach { session.putSecret(it.key, "") }
            }
        }
        bindValues()
        status.text = getString(R.string.configuration_saved)
    }

    private fun testEngine() {
        if (!saveConfiguration()) return
        val engine = engines.getOrNull(engineSpinner.selectedItemPosition) ?: return
        // 只有内置的云端引擎强制要求 API Key；第三方引擎由它自己决定字段是否必填。
        if (engine.isBuiltin && engine.id != EngineIds.LOCAL) {
            val key = currentKey(engine)
            if (key.isBlank()) {
                status.text = getString(R.string.engine_key_missing)
                return
            }
            if (!ApiKeyValidation.isValid(key)) {
                status.text = getString(R.string.api_key_invalid)
                return
            }
        }
        val source = preferences.sourceLanguage
        val target = preferences.targetLanguage
        if (source == target) {
            status.text = getString(R.string.engine_test_failed, "source = target")
            return
        }

        testButton.isEnabled = false
        status.text = getString(R.string.engine_testing)
        lifecycleScope.launch {
            try {
                TranslatorFactory.create(this@TranslationSettingsActivity, source, target)
                    .use { translator ->
                        translator.prepare()
                        val sample = sampleFor(source)
                        val result = translator.translateAll(
                            listOf(
                                sample.substringBefore('\n'),
                                sample.substringAfter('\n', sample.substringBefore('\n')),
                            ),
                        ).joinToString("\n")
                        status.text = getString(
                            R.string.engine_test_ok,
                            result.take(180),
                        )
                    }
            } catch (error: Exception) {
                status.text = getString(
                    R.string.engine_test_failed,
                    error.message ?: "unknown",
                )
            } finally {
                OnnxTranslatorCache.clear()
                testButton.isEnabled = true
            }
        }
    }

    private fun currentKey(engine: RegisteredEngine): String = when (engine.id) {
        EngineIds.LOCAL -> ""
        EngineIds.GOOGLE -> preferences.googleApiKey
        EngineIds.DEEPL -> preferences.deeplApiKey
        EngineIds.DEEPSEEK -> preferences.deepSeekApiKey
        EngineIds.OPENAI -> preferences.aiApiKey
        EngineIds.ANTHROPIC -> preferences.anthropicApiKey
        else -> {
            // 第三方引擎取它声明的第一个密钥字段
            val session = EngineSessionImpl(this, engine.id)
            engine.descriptor.fields
                .firstOrNull { it.type == FieldType.SECRET }
                ?.let { session.secret(it.key) }
                .orEmpty()
        }
    }

    private fun sampleFor(sourceCode: String): String = when (sourceCode) {
        "zh" -> "你好，这是一次翻译测试。它应该保留上下文。"
        "ja" -> "こんにちは。これは翻訳のテストです。文脈を保つ必要があります。"
        "ko" -> "안녕하세요. 번역 테스트입니다. 문맥을 유지해야 합니다."
        "fr" -> "Bonjour. Ceci est un test de traduction."
        "de" -> "Hallo. Dies ist ein Übersetzungstest."
        "es" -> "Hola. Esta es una prueba de traducción."
        else -> "Hello, this is a translation test. It should keep context."
    }

    private fun visibleFor(engine: RegisteredEngine, id: String): Int =
        if (engine.id == id) View.VISIBLE else View.GONE

    /**
     * 渲染第三方引擎的配置区。
     *
     * 字段完全来自扩展自己声明的 [com.bubblelens.api.engine.EngineDescriptor.fields]，
     * 宿主不知道也不关心对方是什么服务，因此新增引擎无需改动这段代码。
     *
     * 内置引擎有各自专属的控件与文案，这里直接隐藏。
     */
    private fun renderDynamicSection(engine: RegisteredEngine) {
        boundFields.clear()
        dynamicSection.removeAllViews()

        if (engine.isBuiltin || engine.descriptor.fields.isEmpty()) {
            dynamicSection.visibility = View.GONE
            return
        }
        dynamicSection.visibility = View.VISIBLE

        val session = EngineSessionImpl(this, engine.id)

        engine.descriptor.fields.forEach { field ->
            val row = layoutInflater.inflate(R.layout.item_engine_field, dynamicSection, false)
            val label = row.findViewById<TextView>(R.id.fieldLabel)
            val inputLayout =
                row.findViewById<com.google.android.material.textfield.TextInputLayout>(R.id.fieldLayout)
            val input = row.findViewById<TextInputEditText>(R.id.fieldInput)
            val toggle = row.findViewById<MaterialSwitch>(R.id.fieldSwitch)
            val hint = row.findViewById<TextView>(R.id.fieldHint)

            label.text = if (field.required) "${field.label} *" else field.label

            when (field.type) {
                FieldType.BOOLEAN -> {
                    inputLayout.visibility = View.GONE
                    toggle.visibility = View.VISIBLE
                    toggle.text = field.label
                    toggle.isChecked =
                        session.configBoolean(field.key, field.defaultValue.toBoolean())
                    boundFields += BoundField(field) { toggle.isChecked.toString() }
                }

                FieldType.SECRET -> {
                    val saved = session.secret(field.key)
                    if (!saved.isNullOrBlank()) {
                        input.hint = "••••••••"
                    } else {
                        input.hint = field.hint
                    }
                    input.inputType = android.text.InputType.TYPE_CLASS_TEXT or
                        android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                    boundFields += BoundField(field) { input.text?.toString().orEmpty() }
                }

                else -> {
                    input.setText(session.config(field.key) ?: field.defaultValue)
                    input.hint = field.hint
                    when (field.type) {
                        FieldType.NUMBER ->
                            input.inputType = android.text.InputType.TYPE_CLASS_NUMBER

                        FieldType.URL ->
                            input.inputType =
                                android.text.InputType.TYPE_TEXT_VARIATION_URI

                        else -> Unit
                    }
                    // 单选项目前以提示文案列出候选项，用户输入 value 即可。
                    if (field.type == FieldType.CHOICE && field.choices.isNotEmpty()) {
                        hint.visibility = View.VISIBLE
                        hint.text = field.choices.joinToString("  |  ") {
                            "${it.value} = ${it.label}"
                        }
                    } else if (field.hint.isNotBlank()) {
                        hint.visibility = View.VISIBLE
                        hint.text = field.hint
                    }
                    boundFields += BoundField(field) { input.text?.toString().orEmpty() }
                }
            }

            dynamicSection.addView(row)
        }
    }

    private fun simpleAdapter(labels: List<String>) = ArrayAdapter(
        this,
        android.R.layout.simple_spinner_item,
        labels,
    ).apply {
        setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
    }
}
