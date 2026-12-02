package com.bubblelens.app.extension

import android.content.Context
import com.bubblelens.api.engine.EngineCategory
import com.bubblelens.api.engine.EngineDescriptor
import com.bubblelens.api.engine.EngineField
import com.bubblelens.api.engine.EngineSession
import com.bubblelens.api.engine.FieldType
import com.bubblelens.api.engine.TranslationEngineProvider
import com.bubblelens.app.network.NetworkRoute
import com.bubblelens.app.R
import com.bubblelens.app.settings.AppPreferences
import com.bubblelens.app.translate.AnthropicTranslator
import com.bubblelens.app.translate.DeepLTranslator
import com.bubblelens.app.translate.DeepSeekTranslator
import com.bubblelens.app.translate.GoogleCloudTranslator
import com.bubblelens.app.translate.MlKitTranslator
import com.bubblelens.app.translate.OpenAiCompatibleTranslator
import com.bubblelens.app.translate.TranslationEngine
import com.bubblelens.app.translate.TranslationLanguages
import com.bubblelens.app.translate.Translator
import com.bubblelens.app.translate.offline.OfflineModelCatalog
import com.bubblelens.app.translate.offline.OfflineModelRepository
import com.bubblelens.app.translate.offline.OnnxTranslatorCache

/** 内置引擎的稳定 id。持久化用它，改名不会让用户选择丢失。 */
object EngineIds {
    const val LOCAL = "builtin.local"
    const val GOOGLE = "builtin.google"
    const val DEEPL = "builtin.deepl"
    const val DEEPSEEK = "builtin.deepseek"
    const val OPENAI = "builtin.openai"
    const val ANTHROPIC = "builtin.anthropic"

    /** 内置枚举 → 稳定 id。 */
    fun fromBuiltin(engine: TranslationEngine): String = when (engine) {
        TranslationEngine.LOCAL -> LOCAL
        TranslationEngine.GOOGLE -> GOOGLE
        TranslationEngine.DEEPL -> DEEPL
        TranslationEngine.DEEPSEEK -> DEEPSEEK
        TranslationEngine.OPENAI_COMPATIBLE -> OPENAI
        TranslationEngine.ANTHROPIC -> ANTHROPIC
    }

    /** 稳定 id → 内置枚举。非内置 id 返回 null。 */
    fun toBuiltin(id: String): TranslationEngine? = when (id) {
        LOCAL -> TranslationEngine.LOCAL
        GOOGLE -> TranslationEngine.GOOGLE
        DEEPL -> TranslationEngine.DEEPL
        DEEPSEEK -> TranslationEngine.DEEPSEEK
        OPENAI -> TranslationEngine.OPENAI_COMPATIBLE
        ANTHROPIC -> TranslationEngine.ANTHROPIC
        else -> null
    }
}

/** 注册表里的一项引擎。内置与第三方在此被抹平成同一形态。 */
class RegisteredEngine(
    val id: String,
    val displayName: String,
    val descriptor: EngineDescriptor,
    val isBuiltin: Boolean,
    private val factory: (sourceCode: String, targetCode: String) -> Translator,
) {
    fun create(sourceCode: String, targetCode: String): Translator =
        factory(sourceCode, targetCode)
}

/**
 * 翻译引擎注册表。
 *
 * 这是取代 `TranslatorFactory` 里那个 `when(engine) { ... }` 硬分支的地方。
 * 内置引擎与第三方扩展引擎以同样的方式登记，调用方只按 id 取用。
 */
object EngineRegistry {

    private val engines = LinkedHashMap<String, RegisteredEngine>()
    private var builtinsRegistered = false
    private var appContext: Context? = null

    /** 注册内置引擎。幂等。 */
    fun ensureBuiltins(context: Context) {
        appContext = context.applicationContext
        if (builtinsRegistered) return
        builtinsRegistered = true
        registerBuiltins(context.applicationContext)
    }

    /**
     * 注册一个已加载的第三方扩展。没有实现引擎接口则忽略。
     *
     * 构造时会为每个引擎建立独立的 [EngineSessionImpl]，
     * 因此不同扩展的配置键互不干扰。
     */
    fun registerExternal(loaded: LoadedExtension) {
        val provider = loaded.extension as? TranslationEngineProvider ?: return
        if (engines.containsKey(provider.id)) return
        val context = appContext ?: return

        register(
            RegisteredEngine(
                id = provider.id,
                displayName = provider.displayName.ifBlank { provider.id },
                descriptor = provider.descriptor,
                isBuiltin = false,
                factory = { source, target ->
                    EngineTranslatorAdapter(
                        provider.create(
                            EngineSessionImpl(context, provider.id),
                            source,
                            target,
                        ),
                    )
                },
            ),
        )
    }

    private fun registerBuiltins(context: Context) {
        val preferences = AppPreferences(context)
        val networkRoute = NetworkRoute(context)

        register(
            RegisteredEngine(
                id = EngineIds.LOCAL,
                displayName = context.getString(R.string.engine_local),
                isBuiltin = true,
                descriptor = EngineDescriptor(
                    label = context.getString(R.string.engine_local),
                    category = EngineCategory.OFFLINE,
                    fields = emptyList(),
                    sendsTextToNetwork = false,
                ),
                factory = { source, target -> createLocal(context, preferences, source, target) },
            ),
        )

        register(
            RegisteredEngine(
                id = EngineIds.GOOGLE,
                displayName = context.getString(R.string.engine_google),
                isBuiltin = true,
                descriptor = EngineDescriptor(
                    label = context.getString(R.string.engine_google),
                    category = EngineCategory.CLOUD,
                    fields = listOf(
                        EngineField("apiKey", "API Key", FieldType.SECRET, required = true),
                    ),
                    sendsTextToNetwork = true,
                ),
                factory = { source, target ->
                    GoogleCloudTranslator(
                        apiKey = preferences.googleApiKey,
                        sourceCode = source,
                        targetCode = target,
                        model = preferences.googleModel,
                        networkRoute = networkRoute,
                    )
                },
            ),
        )

        register(
            RegisteredEngine(
                id = EngineIds.DEEPL,
                displayName = context.getString(R.string.engine_deepl),
                isBuiltin = true,
                descriptor = EngineDescriptor(
                    label = context.getString(R.string.engine_deepl),
                    category = EngineCategory.CLOUD,
                    fields = listOf(
                        EngineField("apiKey", "API Key", FieldType.SECRET, required = true),
                    ),
                    sendsTextToNetwork = true,
                ),
                factory = { source, target ->
                    DeepLTranslator(
                        apiKey = preferences.deeplApiKey,
                        sourceCode = source,
                        targetCode = target,
                        endpoint = preferences.deepLEndpoint,
                        networkRoute = networkRoute,
                    )
                },
            ),
        )

        register(
            RegisteredEngine(
                id = EngineIds.DEEPSEEK,
                displayName = context.getString(R.string.engine_deepseek),
                isBuiltin = true,
                descriptor = EngineDescriptor(
                    label = context.getString(R.string.engine_deepseek),
                    category = EngineCategory.CLOUD,
                    fields = listOf(
                        EngineField("apiKey", "API Key", FieldType.SECRET, required = true),
                        EngineField("model", "模型名", FieldType.TEXT, defaultValue = "deepseek-v4-flash"),
                    ),
                    supportsReasoningEffort = true,
                    sendsTextToNetwork = true,
                ),
                factory = { source, target ->
                    DeepSeekTranslator(
                        apiKey = preferences.deepSeekApiKey,
                        model = preferences.deepSeekModel,
                        sourceLabel = TranslationLanguages.sourceName(context, source),
                        targetLabel = TranslationLanguages.sourceName(context, target),
                        networkRoute = networkRoute,
                        effort = preferences.translationEffort,
                    )
                },
            ),
        )

        register(
            RegisteredEngine(
                id = EngineIds.OPENAI,
                displayName = context.getString(R.string.engine_openai),
                isBuiltin = true,
                descriptor = EngineDescriptor(
                    label = context.getString(R.string.engine_openai),
                    category = EngineCategory.CLOUD,
                    fields = listOf(
                        EngineField("baseUrl", "Base URL", FieldType.URL, required = true),
                        EngineField("apiKey", "API Key", FieldType.SECRET, required = true),
                        EngineField("model", "模型名", FieldType.TEXT, required = true),
                    ),
                    sendsTextToNetwork = true,
                ),
                factory = { source, target ->
                    OpenAiCompatibleTranslator(
                        apiKey = preferences.aiApiKey,
                        baseUrl = preferences.aiBaseUrl,
                        model = preferences.aiModel,
                        sourceLabel = TranslationLanguages.sourceName(context, source),
                        targetLabel = TranslationLanguages.sourceName(context, target),
                        networkRoute = networkRoute,
                    )
                },
            ),
        )

        register(
            RegisteredEngine(
                id = EngineIds.ANTHROPIC,
                displayName = context.getString(R.string.engine_anthropic),
                isBuiltin = true,
                descriptor = EngineDescriptor(
                    label = context.getString(R.string.engine_anthropic),
                    category = EngineCategory.CLOUD,
                    fields = listOf(
                        EngineField("apiKey", "API Key", FieldType.SECRET, required = true),
                        EngineField("model", "模型名", FieldType.TEXT, required = true),
                    ),
                    sendsTextToNetwork = true,
                ),
                factory = { source, target ->
                    AnthropicTranslator(
                        apiKey = preferences.anthropicApiKey,
                        model = preferences.anthropicModel,
                        sourceLabel = TranslationLanguages.sourceName(context, source),
                        targetLabel = TranslationLanguages.sourceName(context, target),
                        networkRoute = networkRoute,
                    )
                },
            ),
        )
    }

    /** 端侧/离线的构造逻辑，从原 TranslatorFactory 拆出。 */
    private fun createLocal(
        context: Context,
        preferences: AppPreferences,
        sourceCode: String,
        targetCode: String,
    ): Translator {
        val activeId = preferences.offlineModelId
        val repository = OfflineModelRepository(context)
        val resolvedPack = if (activeId == OfflineModelCatalog.AUTO_ID) {
            repository.resolveForLanguagePair(sourceCode, targetCode)
        } else {
            OfflineModelCatalog.byId(activeId)
        }
        if (activeId == OfflineModelCatalog.ML_KIT_ID || resolvedPack == null) {
            return MlKitTranslator(context, sourceCode, targetCode)
        }
        if (!repository.isInstalled(resolvedPack)) {
            error("Offline model ${resolvedPack.id} is not installed")
        }
        return OnnxTranslatorCache.get(
            pack = resolvedPack,
            directory = repository.modelDirectory(resolvedPack),
            sourceCode = sourceCode,
            targetCode = targetCode,
            effort = preferences.translationEffort,
        )
    }

    private fun register(engine: RegisteredEngine) {
        engines[engine.id] = engine
    }

    /** 全部引擎，内置在前，第三方在后。 */
    fun all(): List<RegisteredEngine> = engines.values.toList()

    fun findById(id: String?): RegisteredEngine? = id?.let { engines[it] }

    fun default(): RegisteredEngine =
        engines[EngineIds.LOCAL] ?: engines.values.first()
}
