package com.flowpay.upi.offline.plugins.security

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.getcapacitor.JSObject
import com.getcapacitor.Plugin
import com.getcapacitor.PluginCall
import com.getcapacitor.annotation.CapacitorPlugin
import com.getcapacitor.annotation.PluginMethod
import java.nio.charset.Charset
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

@CapacitorPlugin(name = "SecurityPlugin")
class SecurityPlugin : Plugin() {

    private val ANDROID_KEY_STORE = "AndroidKeyStore"
    private val KEY_ALIAS = "FlowpayPINKey"
    private val TRANSFORMATION = "AES/GCM/NoPadding"

    @PluginMethod
    fun generateSecretKey(call: PluginCall) {
        try {
            ensureKeyExists()
            val ret = JSObject()
            ret.put("success", true)
            call.resolve(ret)
        } catch (e: Exception) {
            call.reject("Failed to generate key: ${e.message}")
        }
    }

    @PluginMethod
    fun encryptData(call: PluginCall) {
        val data = call.getString("data")
        if (data == null) {
            call.reject("'data' is required")
            return
        }
        try {
            val key = getSecretKey() ?: run {
                ensureKeyExists()
                getSecretKey()
            } ?: throw IllegalStateException("Secret key not available")

            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val ciphertext = cipher.doFinal(data.toByteArray(Charsets.UTF_8))

            // Encode as IV:ciphertext in base64
            val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val ctB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
            val combined = "$ivB64:$ctB64"

            val ret = JSObject()
            ret.put("encryptedData", combined)
            call.resolve(ret)
        } catch (e: Exception) {
            call.reject("Encryption failed: ${e.message}")
        }
    }

    @PluginMethod
    fun decryptData(call: PluginCall) {
        val encrypted = call.getString("encryptedData")
        if (encrypted == null) {
            call.reject("'encryptedData' is required")
            return
        }
        try {
            val parts = encrypted.split(":")
            if (parts.size != 2) throw IllegalArgumentException("Invalid encrypted payload")
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)

            val key = getSecretKey() ?: throw IllegalStateException("Secret key not available")
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val spec = GCMParameterSpec(128, iv)
            cipher.init(Cipher.DECRYPT_MODE, key, spec)
            val plaintext = cipher.doFinal(ciphertext)

            val ret = JSObject()
            ret.put("data", String(plaintext, Charsets.UTF_8))
            call.resolve(ret)
        } catch (e: Exception) {
            call.reject("Decryption failed: ${e.message}")
        }
    }

    @PluginMethod
    fun secureWipe(call: PluginCall) {
        // Best-effort: Java/Kotlin strings are immutable; real wiping isn't possible.
        val ret = JSObject()
        ret.put("success", true)
        call.resolve(ret)
    }

    private fun ensureKeyExists() {
        if (getSecretKey() != null) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
            val builder = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)

            keyGenerator.init(builder.build())
            keyGenerator.generateKey()
        } else {
            throw UnsupportedOperationException("Keystore requires API 23+")
        }
    }

    private fun getSecretKey(): SecretKey? {
        val ks = KeyStore.getInstance(ANDROID_KEY_STORE)
        ks.load(null)
        val entry = ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        return entry?.secretKey
    }
}

