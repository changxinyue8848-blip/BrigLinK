package com.bubblelens.app.extension

import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import com.bubblelens.app.R
import com.bubblelens.app.settings.AppPreferences
import java.security.MessageDigest
import java.util.Locale

/**
 * Runtime extensions execute inside the host process and therefore belong to the
 * same trust boundary as BrigLinK itself.
 *
 * An extension is accepted when it is signed by the same certificate as the host,
 * its certificate SHA-256 fingerprint is listed in `trusted_extension_signatures`,
 * or the user explicitly enables unverified third-party extensions.
 */
object ExtensionTrustPolicy {
    fun isTrusted(context: Context, extensionPackage: String): Boolean {
        val extensionSigners = signerFingerprints(context, extensionPackage)
        if (extensionSigners.isEmpty()) return false
        if (AppPreferences(context).allowUntrustedExtensions) return true
        val hostSigners = signerFingerprints(context, context.packageName)
        if (extensionSigners.any(hostSigners::contains)) return true

        val allowlist = context.resources
            .getStringArray(R.array.trusted_extension_signatures)
            .map(::normalizeFingerprint)
            .filter(String::isNotBlank)
            .toSet()
        return extensionSigners.any(allowlist::contains)
    }

    private fun signerFingerprints(context: Context, packageName: String): Set<String> {
        val packageManager = context.packageManager
        val signatures: List<Signature> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = packageManager.getPackageInfo(
                packageName,
                PackageManager.GET_SIGNING_CERTIFICATES,
            )
            info.signingInfo?.apkContentsSigners?.toList().orEmpty()
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
                .signatures
                ?.toList()
                .orEmpty()
        }
        return signatures.mapTo(linkedSetOf()) { signature ->
            MessageDigest.getInstance("SHA-256")
                .digest(signature.toByteArray())
                .joinToString("") { byte -> "%02x".format(Locale.ROOT, byte) }
        }
    }

    private fun normalizeFingerprint(value: String): String =
        value.replace(":", "").trim().lowercase(Locale.ROOT)
}
