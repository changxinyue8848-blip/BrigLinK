package com.bubblelens.app.settings

import android.content.Context
import com.google.mlkit.nl.translate.TranslateLanguage
import com.bubblelens.app.extension.EngineIds
import com.bubblelens.app.security.SecureSecretStore
import com.bubblelens.app.translate.DeepLEndpoint
import com.bubblelens.app.translate.GoogleTranslationModel
import com.bubblelens.app.translate.TranslationEngine
import com.bubblelens.app.translate.TranslationEffort

class AppPreferences(context: Context) {
    private val preferences = context.getSharedPreferences("bubble_lens", Context.MODE_PRIVATE)
    private val secrets = SecureSecretStore(context)

    var sourceLanguage: String
        get() = preferences.getString(KEY_SOURCE, TranslateLanguage.ENGLISH) ?: TranslateLanguage.ENGLISH
        set(value) = preferences.edit().putString(KEY_SOURCE, value).apply()

    var targetLanguage: String
        get() = preferences.getString(KEY_TARGET, TranslateLanguage.CHINESE) ?: TranslateLanguage.CHINESE
        set(value) = preferences.edit().putString(KEY_TARGET, value).apply()

    /**
     * 当前选中的引擎 id。
     *
     * 这是唯一权威的引擎选择来源：内置引擎用 `builtin.*`，
     * 第三方扩展用扩展自报的 id。旧版本存的是枚举名，首次读取时自动迁移。
     */
    var engineId: String
        get() = preferences.getString(KEY_ENGINE_ID, null) ?: migrateLegacyEngineId()
        set(value) = preferences.edit().putString(KEY_ENGINE_ID, value).apply()

    /**
     * 兼容旧代码：把内置引擎 id 映射回枚举。
     * 第三方引擎没有对应枚举，返回 LOCAL，调用方应改用 [engineId] 判断。
     */
    var engine: TranslationEngine
        get() = EngineIds.toBuiltin(engineId) ?: TranslationEngine.LOCAL
        set(value) = run { engineId = EngineIds.fromBuiltin(value) }

    /** 把 0.7.0 及更早版本存的枚举名迁到新键位，只执行一次。 */
    private fun migrateLegacyEngineId(): String {
        val legacy = preferences.getString(KEY_TRANSLATION_ENGINE, null)
        val migrated = legacy
            ?.let { runCatching { TranslationEngine.valueOf(it) }.getOrNull() }
            ?.let { EngineIds.fromBuiltin(it) }
            ?: EngineIds.LOCAL
        preferences.edit().putString(KEY_ENGINE_ID, migrated).apply()
        return migrated
    }

    var appLanguageTag: String
        get() = preferences.getString(KEY_APP_LANGUAGE, "") ?: ""
        set(value) = preferences.edit().putString(KEY_APP_LANGUAGE, value).apply()

    var allowUntrustedExtensions: Boolean
        get() = preferences.getBoolean(KEY_ALLOW_UNTRUSTED_EXTENSIONS, false)
        set(value) = preferences.edit().putBoolean(KEY_ALLOW_UNTRUSTED_EXTENSIONS, value).apply()

    var selectedThemeProviderId: String
        get() = preferences.getString(KEY_SELECTED_THEME_PROVIDER, "") ?: ""
        set(value) = preferences.edit().putString(KEY_SELECTED_THEME_PROVIDER, value).apply()

    var selectedIconProviderId: String
        get() = preferences.getString(KEY_SELECTED_ICON_PROVIDER, "") ?: ""
        set(value) = preferences.edit().putString(KEY_SELECTED_ICON_PROVIDER, value).apply()

    var googleModel: GoogleTranslationModel
        get() = runCatching {
            GoogleTranslationModel.valueOf(
                preferences.getString(KEY_GOOGLE_MODEL, GoogleTranslationModel.STANDARD.name)
                    ?: GoogleTranslationModel.STANDARD.name,
            )
        }.getOrDefault(GoogleTranslationModel.STANDARD)
        set(value) = preferences.edit().putString(KEY_GOOGLE_MODEL, value.name).apply()

    var deepLEndpoint: DeepLEndpoint
        get() = runCatching {
            DeepLEndpoint.valueOf(
                preferences.getString(KEY_DEEPL_ENDPOINT, DeepLEndpoint.FREE.name)
                    ?: DeepLEndpoint.FREE.name,
            )
        }.getOrDefault(DeepLEndpoint.FREE)
        set(value) = preferences.edit().putString(KEY_DEEPL_ENDPOINT, value.name).apply()

    var deepSeekModel: String
        get() = preferences.getString(KEY_DEEPSEEK_MODEL, "deepseek-v4-flash") ?: ""
        set(value) = preferences.edit().putString(KEY_DEEPSEEK_MODEL, value.trim()).apply()

    var translationEffort: TranslationEffort
        get() = runCatching {
            TranslationEffort.valueOf(
                preferences.getString(KEY_TRANSLATION_EFFORT, TranslationEffort.LOW.name)
                    ?: TranslationEffort.LOW.name,
            )
        }.getOrDefault(TranslationEffort.LOW)
        set(value) = preferences.edit().putString(KEY_TRANSLATION_EFFORT, value.name).apply()

    var googleApiKey: String
        get() = secrets.get(SECRET_GOOGLE)
        set(value) = secrets.put(SECRET_GOOGLE, value)

    var deeplApiKey: String
        get() = secrets.get(SECRET_DEEPL)
        set(value) = secrets.put(SECRET_DEEPL, value)

    var deepSeekApiKey: String
        get() = secrets.get(SECRET_DEEPSEEK)
        set(value) = secrets.put(SECRET_DEEPSEEK, value)

    var aiApiKey: String
        get() = secrets.get(SECRET_AI)
        set(value) = secrets.put(SECRET_AI, value)

    var aiBaseUrl: String
        get() = preferences.getString(KEY_AI_BASE_URL, "https://api.openai.com/v1") ?: ""
        set(value) = preferences.edit().putString(KEY_AI_BASE_URL, value.trim()).apply()

    var aiModel: String
        get() = preferences.getString(KEY_AI_MODEL, "gpt-4.1-mini") ?: ""
        set(value) = preferences.edit().putString(KEY_AI_MODEL, value.trim()).apply()

    var anthropicApiKey: String
        get() = secrets.get(SECRET_ANTHROPIC)
        set(value) = secrets.put(SECRET_ANTHROPIC, value)

    var anthropicModel: String
        get() = preferences.getString(KEY_ANTHROPIC_MODEL, "") ?: ""
        set(value) = preferences.edit().putString(KEY_ANTHROPIC_MODEL, value.trim()).apply()

    var wifiOnlyDownloads: Boolean
        get() = preferences.getBoolean(KEY_WIFI_ONLY, true)
        set(value) = preferences.edit().putBoolean(KEY_WIFI_ONLY, value).apply()

    var offlineModelId: String
        get() = preferences.getString(KEY_OFFLINE_MODEL, "auto") ?: "auto"
        set(value) = preferences.edit().putString(KEY_OFFLINE_MODEL, value).apply()

    var nllbLicenseAccepted: Boolean
        get() = preferences.getBoolean(KEY_NLLB_LICENSE, false)
        set(value) = preferences.edit().putBoolean(KEY_NLLB_LICENSE, value).apply()

    var directPhysicalNetwork: Boolean
        get() = preferences.getBoolean(KEY_DIRECT_PHYSICAL_NETWORK, true)
        set(value) = preferences.edit()
            .putBoolean(KEY_DIRECT_PHYSICAL_NETWORK, value)
            .apply()

    fun measuredPackBytes(languageCode: String): Long =
        preferences.getLong("$KEY_PACK_BYTES$languageCode", 0L)

    fun setMeasuredPackBytes(languageCode: String, bytes: Long) {
        preferences.edit().putLong("$KEY_PACK_BYTES$languageCode", bytes).apply()
    }

    private companion object {
        const val KEY_SOURCE = "source_language"
        const val KEY_TARGET = "target_language"
        const val KEY_TRANSLATION_ENGINE = "translation_engine"
        const val KEY_ENGINE_ID = "engine_id"
        const val KEY_APP_LANGUAGE = "app_language"
        const val KEY_ALLOW_UNTRUSTED_EXTENSIONS = "allow_untrusted_extensions"
        const val KEY_SELECTED_THEME_PROVIDER = "selected_theme_provider"
        const val KEY_SELECTED_ICON_PROVIDER = "selected_icon_provider"
        const val KEY_GOOGLE_MODEL = "google_model"
        const val KEY_DEEPL_ENDPOINT = "deepl_endpoint"
        const val KEY_DEEPSEEK_MODEL = "deepseek_model"
        const val KEY_TRANSLATION_EFFORT = "translation_effort"
        const val KEY_AI_BASE_URL = "ai_base_url"
        const val KEY_AI_MODEL = "ai_model"
        const val KEY_ANTHROPIC_MODEL = "anthropic_model"
        const val KEY_WIFI_ONLY = "wifi_only_downloads"
        const val KEY_OFFLINE_MODEL = "offline_model_id"
        const val KEY_NLLB_LICENSE = "nllb_license_accepted"
        const val KEY_DIRECT_PHYSICAL_NETWORK = "direct_physical_network"
        const val KEY_PACK_BYTES = "pack_bytes_"
        const val SECRET_GOOGLE = "google_api_key"
        const val SECRET_DEEPL = "deepl_api_key"
        const val SECRET_DEEPSEEK = "deepseek_api_key"
        const val SECRET_AI = "ai_api_key"
        const val SECRET_ANTHROPIC = "anthropic_api_key"
    }
}
