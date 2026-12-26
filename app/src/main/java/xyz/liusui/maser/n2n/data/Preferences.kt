package xyz.liusui.maser.n2n.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import xyz.liusui.maser.n2n.network.Tokens
import xyz.liusui.maser.n2n.network.User
import xyz.liusui.maser.n2n.network.wire
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.maserPrefs by preferencesDataStore("maser_v2")

enum class ThemeMode { SYSTEM, DARK, LIGHT }
data class Appearance(val mode: ThemeMode = ThemeMode.SYSTEM, val skinPref: String = "auto")
@Serializable data class Session(val accessToken: String, val refreshToken: String, val expiresAt: Long, val user: User, val generation: String = UUID.randomUUID().toString())

interface SessionStore {
    val session: Flow<Session?>
    suspend fun getSession(): Session?
    suspend fun putSession(session: Session?)
}

class Preferences(context: Context) : SessionStore {
    private val data = context.applicationContext.maserPrefs
    private val cipher = SessionCipher()
    private val sessionKey = stringPreferencesKey("encrypted_session")
    private val deviceKey = stringPreferencesKey("device_id")
    private val themeKey = stringPreferencesKey("theme_mode")
    private val skinPrefKey = stringPreferencesKey("skin_pref")
    private val configKey = longPreferencesKey("last_config_version")
    private val configEtagKey = stringPreferencesKey("last_config_etag")
    override val session = data.data.map { prefs -> prefs[sessionKey]?.let { runCatching { wire.decodeFromString<Session>(cipher.decrypt(it)) }.getOrNull() } }
    override suspend fun getSession() = session.first()
    override suspend fun putSession(session: Session?) {
        val encrypted = session?.let { cipher.encrypt(wire.encodeToString(it)) }
        data.edit { if (encrypted == null) it.remove(sessionKey) else it[sessionKey] = encrypted }
    }
    suspend fun deviceId(): String = data.edit { if (it[deviceKey] == null) it[deviceKey] = UUID.randomUUID().toString() }[deviceKey]!!
    val appearance = data.data.map {
        Appearance(
            mode = it[themeKey]?.let { name -> runCatching { ThemeMode.valueOf(name) }.getOrNull() } ?: ThemeMode.SYSTEM,
            skinPref = it[skinPrefKey] ?: "auto",
        )
    }
    suspend fun setTheme(mode: ThemeMode) { data.edit { it[themeKey] = mode.name } }
    suspend fun setSkinPref(value: String) { data.edit { it[skinPrefKey] = value } }
    suspend fun configEtag(): String? = data.data.first()[configEtagKey]
    suspend fun saveConfigEtag(etag: String?) {
        data.edit { if (etag.isNullOrBlank()) it.remove(configEtagKey) else it[configEtagKey] = etag }
    }
    suspend fun rememberConfig(version: Long) { data.edit { it[configKey] = maxOf(version, it[configKey] ?: 0) } }
}

fun Tokens.session() = Session(accessToken, refreshToken, System.currentTimeMillis() + expiresIn * 1000, user)

private class SessionCipher {
    @Synchronized private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val alias = "maser.session.v1"
        return (store.getKey(alias, null) as? SecretKey) ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build()); generateKey()
        }
    }
    fun encrypt(text: String): String = Cipher.getInstance("AES/GCM/NoPadding").run {
        init(Cipher.ENCRYPT_MODE, key()); check(iv.size == 12)
        Base64.encodeToString(iv + doFinal(text.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }
    fun decrypt(text: String): String = Cipher.getInstance("AES/GCM/NoPadding").run {
        val bytes = Base64.decode(text, Base64.NO_WRAP); require(bytes.size >= 28)
        init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, 12))
        doFinal(bytes, 12, bytes.size - 12).toString(Charsets.UTF_8)
    }
}
