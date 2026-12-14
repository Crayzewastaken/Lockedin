package com.lockedin.morning.core

import android.annotation.SuppressLint
import android.provider.Settings.Secure
import com.lockedin.morning.App
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Locked In Pro. A license key (LI-XXXX-XXXX-XXXX) or a 7-day trial unlocks it.
 * The server keeps only a hash of the key (see supabase/lockedin_pro.sql).
 * Pro works offline until the cached end date; it is checked again once a day.
 */
object Pro {
    const val FREE_SCHEDULES = 2
    const val AI_URL = "https://hxoxivbfxzrkszwevjin.supabase.co/functions/v1/li-ai"
    /** Where people can buy a key. Empty = no shop yet (the button is hidden). */
    const val SHOP_URL = ""

    private val s get() = App.settings
    private val json = Json { ignoreUnknownKeys = true }

    val active: Boolean get() = s.proUntil > Time.now()
    val trial: Boolean get() = s.proKind == "trial"
    val lifetime: Boolean get() = s.proUntil == Long.MAX_VALUE

    /** Days left, or null for lifetime / no Pro. */
    fun daysLeft(): Int? = if (!active || lifetime) null else ((s.proUntil - Time.now() + 43_200_000L) / 86_400_000L).toInt().coerceAtLeast(1)

    fun status(): String = when {
        !active && s.proKey.isNotEmpty() -> "Your Pro ended"
        !active -> "Not active"
        lifetime -> "Pro · lifetime"
        trial -> "Free trial · ${daysLeft()} days left"
        else -> "Pro · ${daysLeft()} days left"
    }

    private fun call(fn: String, args: JsonObject): String = Social.call(fn, args)

    private fun save(key: String, kind: String, expires: String?) {
        s.proKey = key
        s.proKind = kind
        s.proUntil = if (expires.isNullOrEmpty() || expires == "null") Long.MAX_VALUE
        else java.time.OffsetDateTime.parse(expires).toInstant().toEpochMilli()
        s.proChecked = Time.now()
    }

    /** Use a key. Throws Social.SocialError with a readable message. */
    suspend fun redeem(raw: String) = withContext(Dispatchers.IO) {
        val key = raw.trim().uppercase()
        val r = json.parseToJsonElement(call("li_license", buildJsonObject { put("p_key", key) })).jsonObject
        save(key, r["kind"]!!.jsonPrimitive.content, r["expires_at"]?.jsonPrimitive?.content)
    }

    suspend fun startTrial() = withContext(Dispatchers.IO) {
        val r = json.parseToJsonElement(call("li_trial", buildJsonObject { put("p_device", deviceId()) })).jsonObject
        save(r["key"]!!.jsonPrimitive.content, "trial", r["expires_at"]?.jsonPrimitive?.content)
    }

    /** Once a day: is the key still good? Network errors keep the cached state. */
    suspend fun refresh(force: Boolean = false) = withContext(Dispatchers.IO) {
        if (s.proKey.isEmpty()) return@withContext
        if (!force && Time.now() - s.proChecked < 20 * 3_600_000L) return@withContext
        try { redeem(s.proKey) } catch (e: Social.SocialError) {
            val m = e.message ?: ""
            if (m.contains("expired") || m.contains("not valid")) { s.proUntil = 0L; s.proChecked = Time.now() }
        }
    }

    fun forget() { s.proKey = ""; s.proKind = ""; s.proUntil = 0L; s.proChecked = 0L }

    /** Stable for this phone and app, so a reinstall does not give a new trial. */
    @SuppressLint("HardwareIds")
    private fun deviceId(): String {
        val id = Secure.getString(App.ctx.contentResolver, Secure.ANDROID_ID) ?: "unknown"
        return sha256("lockedin:$id")
    }

    private fun sha256(t: String) = MessageDigest.getInstance("SHA-256").digest(t.toByteArray()).joinToString("") { "%02x".format(it) }

    // ------------------------------------------------------------------ cloud backup

    /** Encrypts the normal backup zip with the Pro key and uploads it. Returns the size in KB. */
    suspend fun cloudBackup(): Int = withContext(Dispatchers.IO) {
        check(active) { "Pro is not active" }
        val zip = ByteArrayOutputStream().also { Backup.export(App.ctx, it) }.toByteArray()
        val blob = Base64.getEncoder().encodeToString(encrypt(zip, s.proKey))
        call("li_backup_put", buildJsonObject { put("p_key", s.proKey); put("p_blob", blob) })
        s.cloudBackupAt = Time.now()
        blob.length / 1024
    }

    /** Last cloud backup time (epoch ms), or null. */
    suspend fun cloudInfo(): Long? = withContext(Dispatchers.IO) {
        val raw = call("li_backup_info", buildJsonObject { put("p_key", s.proKey) })
        if (raw.isBlank() || raw.trim() == "null") null
        else java.time.OffsetDateTime.parse(json.parseToJsonElement(raw).jsonObject["updated_at"]!!.jsonPrimitive.content).toInstant().toEpochMilli()
    }

    /** Downloads, decrypts and restores. The app restarts. */
    suspend fun cloudRestore() = withContext(Dispatchers.IO) {
        val r = json.parseToJsonElement(call("li_backup_get", buildJsonObject { put("p_key", s.proKey) })).jsonObject
        val zip = decrypt(Base64.getDecoder().decode(r["blob"]!!.jsonPrimitive.content), s.proKey)
        Backup.restore(App.ctx, ByteArrayInputStream(zip))
    }

    /** Daily from the reminder worker. Never throws. */
    suspend fun autoBackup() {
        if (!active || Time.now() - s.cloudBackupAt < 20 * 3_600_000L) return
        try { cloudBackup() } catch (_: Exception) {}
    }

    private const val MAGIC = "LIB1"

    private fun aes(key: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(key.toCharArray(), salt, 120_000, 256)
        return SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
    }

    private fun encrypt(data: ByteArray, key: String): ByteArray {
        val rnd = SecureRandom()
        val salt = ByteArray(16).also(rnd::nextBytes)
        val iv = ByteArray(12).also(rnd::nextBytes)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, aes(key, salt), GCMParameterSpec(128, iv)) }
        return MAGIC.toByteArray() + salt + iv + c.doFinal(data)
    }

    private fun decrypt(data: ByteArray, key: String): ByteArray {
        if (data.size < 33 || String(data, 0, 4) != MAGIC) throw Exception("This is not a Locked In cloud backup")
        val salt = data.copyOfRange(4, 20)
        val iv = data.copyOfRange(20, 32)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, aes(key, salt), GCMParameterSpec(128, iv)) }
        return try { c.doFinal(data, 32, data.size - 32) } catch (_: Exception) { throw Exception("Couldn't unlock the backup with this key") }
    }
}
