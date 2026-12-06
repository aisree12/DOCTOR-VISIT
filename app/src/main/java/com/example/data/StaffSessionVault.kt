package com.example.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.domain.model.StaffSession
import com.example.domain.model.UserRole
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Persists only the authenticated session token and staff metadata.
 * The payload is encrypted with a non-exportable Android Keystore AES key.
 * Passwords are never stored.
 */
class StaffSessionVault(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "doctor_appointment_staff_session", Context.MODE_PRIVATE
    )

    fun save(session: StaffSession) {
        val payload = JSONObject().apply {
            put("token", session.token)
            put("staffId", session.staffId)
            put("hospitalId", session.hospitalId)
            put("username", session.username)
            put("fullName", session.fullName)
            put("role", session.role.name)
            put("expiresAtMs", session.expiresAtMs)
            put("canUpdateDoctorStatus", session.canUpdateDoctorStatus)
            put("canVerifyUpi", session.canVerifyUpi)
            put("canCloseRegister", session.canCloseRegister)
            put("canManageStaff", session.canManageStaff)
            put("canManageDrive", session.canManageDrive)
        }.toString().toByteArray(StandardCharsets.UTF_8)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(payload)
        val packed = cipher.iv + encrypted
        prefs.edit().putString(KEY_SESSION, Base64.encodeToString(packed, Base64.NO_WRAP)).apply()
    }

    fun load(): StaffSession? = loadSession(enforceLocalExpiry = true)

    /**
     * Background reminder work may run after the foreground UI session timeout.
     * The encrypted token is still checked by the server, which can reject expired
     * or revoked sessions. This method does not grant app access or bypass the API.
     */
    fun loadForBackground(): StaffSession? = loadSession(enforceLocalExpiry = false)

    private fun loadSession(enforceLocalExpiry: Boolean): StaffSession? {
        val encoded = prefs.getString(KEY_SESSION, null) ?: return null
        return try {
            val packed = Base64.decode(encoded, Base64.NO_WRAP)
            require(packed.size > IV_LENGTH)
            val iv = packed.copyOfRange(0, IV_LENGTH)
            val ciphertext = packed.copyOfRange(IV_LENGTH, packed.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            val json = JSONObject(String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8))
            val session = StaffSession(
                token = json.getString("token"),
                staffId = json.getString("staffId"),
                hospitalId = json.getString("hospitalId"),
                username = json.getString("username"),
                fullName = json.getString("fullName"),
                role = UserRole.valueOf(json.getString("role")),
                expiresAtMs = json.getLong("expiresAtMs"),
                canUpdateDoctorStatus = json.optBoolean("canUpdateDoctorStatus"),
                canVerifyUpi = json.optBoolean("canVerifyUpi"),
                canCloseRegister = json.optBoolean("canCloseRegister"),
                canManageStaff = json.optBoolean("canManageStaff"),
                canManageDrive = json.optBoolean("canManageDrive")
            )
            // Expiry hides the foreground session, but retain the encrypted token
            // for the separately scoped background worker. The server still validates
            // its real expiry and revocation on every reminder request.
            if (enforceLocalExpiry && System.currentTimeMillis() >= session.expiresAtMs) {
                null
            } else session
        } catch (_: Exception) {
            clear()
            null
        }
    }

    fun clear() {
        prefs.edit().remove(KEY_SESSION).apply()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val KEY_ALIAS = "doctor_appointment_staff_session_v1"
        const val KEY_SESSION = "encrypted_session"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_LENGTH = 12
    }
}
