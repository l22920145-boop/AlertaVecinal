package com.alertavecinal.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.alertavecinal.app.domain.AuthRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private data class Session(val uid: String, val access: String, val refresh: String, val expires: Long) {
    fun encode() = JSONObject().put("uid", uid).put("access", access).put("refresh", refresh).put("expires", expires)
    companion object {
        fun fromAuth(j: JSONObject): Session = Session(
            j.getJSONObject("user").getString("id"), j.getString("access_token"), j.getString("refresh_token"),
            j.optLong("expires_at", System.currentTimeMillis()/1000 + j.optLong("expires_in", 3600)))
        fun decode(j: JSONObject) = Session(j.getString("uid"),j.getString("access"),j.getString("refresh"),j.getLong("expires"))
    }
}

// Los tokens se guardan cifrados con una clave no exportable de Android Keystore.
private class SessionStore(context: Context) {
    private val prefs = context.getSharedPreferences("supabase_session", Context.MODE_PRIVATE)
    private val alias = "alertavecinal_supabase_session"
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    fun read(): Session? {
        val raw = prefs.getString("session", null) ?: return null
        return runCatching {
            val parts = raw.split(":", limit=2)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)))
            Session.decode(JSONObject(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)).toString(Charsets.UTF_8)))
        }.getOrElse { clear(); null }
    }
    fun save(session: Session) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encrypted = cipher.doFinal(session.encode().toString().toByteArray(Charsets.UTF_8))
        val raw = Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(encrypted, Base64.NO_WRAP)
        check(prefs.edit().putString("session",raw).commit()) { "No se pudo guardar la sesión" }
    }
    fun clear() { prefs.edit().remove("session").commit() }
}

class SupabaseAuthRepository(context: Context, private val api: SupabaseApi): AuthRepository {
    private val store = SessionStore(context)
    private val mutex = Mutex()
    private val guard = Any()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var session = store.read()
    @Volatile private var generation = 0L
    private val _user = MutableStateFlow(session?.uid)
    override val user = _user.asStateFlow()
    private fun install(next: Session, expected: Long) = synchronized(guard) {
        check(generation == expected) { "La sesión cambió" }
        store.save(next)
        session = next
        _user.value = next.uid
    }
    override suspend fun signIn(email: String, password: String) = mutex.withLock {
        val expected = generation
        val data = JSONObject().put("email",email).put("password",password)
        val result = JSONObject(api.json("POST", "/auth/v1/token?grant_type=password", body=data))
        install(Session.fromAuth(result), expected)
    }
    override suspend fun signUp(email: String, password: String) = mutex.withLock {
        val expected = generation
        val result = JSONObject(api.json("POST", "/auth/v1/signup", body=JSONObject().put("email",email).put("password",password)))
        if (result.optString("access_token").isBlank()) {
            throw IllegalStateException("Revisa tu correo para confirmar la cuenta y después inicia sesión.")
        }
        install(Session.fromAuth(result), expected)
    }
    override fun signOut() {
        val previous = synchronized(guard) {
            val old = session
            generation++
            session = null
            _user.value = null
            store.clear()
            old
        }
        if (previous != null) scope.launch {
            try { api.json("POST", "/auth/v1/logout?scope=local", previous.access, JSONObject()) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { /* La sesión local ya fue eliminada. */ }
        }
    }
    suspend fun token(uid: String, force: Boolean = false): String = mutex.withLock {
        val current = requireNotNull(session) { "Inicia sesión" }
        check(current.uid == uid) { "La sesión cambió" }
        val expected = generation
        if (!force && current.expires > System.currentTimeMillis()/1000 + 60) return@withLock current.access
        val result = try {
            JSONObject(api.json("POST", "/auth/v1/token?grant_type=refresh_token", body=JSONObject().put("refresh_token", current.refresh)))
        } catch (e: ApiException) {
            if (e.status == 400 || e.status == 401) synchronized(guard) {
                if (generation == expected) { generation++; session=null; _user.value=null; store.clear() }
            }
            throw e
        }
        val next = Session.fromAuth(result)
        check(next.uid == uid) { "La sesión cambió" }
        install(next, expected)
        next.access
    }
    suspend fun <T> authorized(uid: String, action: suspend (String) -> T): T {
        val initial = token(uid)
        val result = try { action(initial) } catch (e: ApiException) {
            if (e.status != 401) throw e
            action(token(uid, force=true))
        }
        check(user.value == uid) { "La sesión cambió" }
        return result
    }
}
