package dev.betterrail.mobile

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.util.Date

private const val LEGACY_KEY = "betterrail-device-v2"
private const val TLS_KEY = "betterrail-device-v3"

// A successful enrollment binds the public certificate to the host. Existing
// profiles must keep their key. An aborted v2 invitation has no such binding.
internal fun identityAlias(create: Boolean, storedVersion: Int): String =
    if (create || storedVersion == 3) TLS_KEY else LEGACY_KEY

internal class Device(context: Context) {
    private val prefs = context.getSharedPreferences("paired-v2", Context.MODE_PRIVATE)

    init {
        val old = context.getSharedPreferences("paired", Context.MODE_PRIVATE)
        val ks = store()
        if (ks.containsAlias("betterrail-device-v1")) ks.deleteEntry("betterrail-device-v1")
        if (old.contains("relay")) {
            context.getSharedPreferences("groups", Context.MODE_PRIVATE).edit().clear().commit()
            old.edit().clear().commit()
        }
    }

    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    @Synchronized
    fun identity(create: Boolean): Identity {
        val ks = store()
        val alias = identityAlias(create, prefs.getInt("keyVersion", 2))
        if (!ks.containsAlias(alias)) {
            check(create)
            val spec =
                KeyGenParameterSpec.Builder(
                        alias,
                        KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY,
                    )
                    .setUserAuthenticationRequired(true)
                    .apply {
                        if (android.os.Build.VERSION.SDK_INT >= 30)
                            setUserAuthenticationParameters(
                                300,
                                KeyProperties.AUTH_BIOMETRIC_STRONG or
                                    KeyProperties.AUTH_DEVICE_CREDENTIAL,
                            )
                        else {
                            @Suppress("DEPRECATION")
                            setUserAuthenticationValidityDurationSeconds(300)
                        }
                    }
                    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    .setDigests(
                        // Android TLS may sign a digest computed by the TLS provider.
                        KeyProperties.DIGEST_NONE,
                        KeyProperties.DIGEST_SHA256,
                        KeyProperties.DIGEST_SHA384,
                        KeyProperties.DIGEST_SHA512,
                    )
                    .setCertificateNotBefore(Date(System.currentTimeMillis() - 86400000L))
                    .setCertificateNotAfter(Date(System.currentTimeMillis() + 315360000000L))
                    .build()
            KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore").apply {
                initialize(spec)
                generateKeyPair()
            }
        }
        return Identity(
            ks.getKey(alias, null) as PrivateKey,
            ks.getCertificate(alias) as X509Certificate,
        )
    }

    fun profile(): Profile? =
        prefs.getString("relay", null)?.let {
            Profile(it, prefs.getString("pin", null)!!, prefs.getString("route", null)!!)
        }

    fun save(p: Profile) {
        check(
            prefs
                .edit()
                .putInt("keyVersion", 3)
                .putString("relay", p.relay)
                .putString("pin", p.pin)
                .putString("route", p.route)
                .commit()
        )
    }

    @Synchronized
    fun clear() {
        val ks = store()
        for (alias in listOf(TLS_KEY, LEGACY_KEY)) {
            if (ks.containsAlias(alias)) ks.deleteEntry(alias)
        }
        check(prefs.edit().clear().commit())
    }
}
