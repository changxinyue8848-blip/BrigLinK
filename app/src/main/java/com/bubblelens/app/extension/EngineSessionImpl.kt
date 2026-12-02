package com.bubblelens.app.extension

import android.content.Context
import com.bubblelens.api.engine.EngineSession
import com.bubblelens.app.security.SecureSecretStore
import com.bubblelens.app.settings.AppPreferences

/**
 * [EngineSession] 的宿主实现。
 *
 * 配置隔离规则：
 * - 普通字段存在宿主 SharedPreferences，键名前缀 `engine.<引擎id>.`
 * - 密钥字段走 [SecureSecretStore]（Keystore AES-GCM），与内置引擎同级保护
 *
 * 内置引擎有自己的固定键位，因此内置引擎的适配器直接读 [AppPreferences]，
 * 只有第三方引擎才会真正用到这里以 id 为前缀的动态键位。
 */
class EngineSessionImpl(
    override val context: Context,
    private val engineId: String,
) : EngineSession {

    private val preferences =
        context.getSharedPreferences("bubble_lens", Context.MODE_PRIVATE)
    private val secrets = SecureSecretStore(context)

    override fun config(key: String): String? =
        preferences.getString(fieldKey(key), null)

    override fun secret(key: String): String? =
        secrets.get(secretKey(key))

    override val directPhysicalNetwork: Boolean
        get() = AppPreferences(context).directPhysicalNetwork

    override fun log(message: String) {
        android.util.Log.d("BrigLinkEngine[$engineId]", message)
    }

    private fun fieldKey(key: String) = "engine.$engineId.$key"

    private fun secretKey(key: String) = "engine.$engineId.secret.$key"

    /** 写入普通配置，供设置界面调用。 */
    fun putConfig(key: String, value: String) {
        preferences.edit().putString(fieldKey(key), value).apply()
    }

    /** 写入密钥配置，供设置界面调用。加密在 [SecureSecretStore] 内部完成。 */
    fun putSecret(key: String, value: String) {
        secrets.put(secretKey(key), value)
    }
}
