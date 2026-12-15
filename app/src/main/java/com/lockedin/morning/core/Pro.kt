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
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.long
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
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
 * Locked In Pro. Works like the Video Replay licence server:
 *  - Buy: a Stripe Payment Link opened with ?client_reference_id=<this phone's id>.
 *  - Stripe tells the li-license edge function, which makes a key for this phone.
 *  - The app asks li-license (/check, /validate, /trial) and gets a licence token signed with
 *    Ed25519. The app checks the signature with [PUBLIC_KEY], so editing the settings file
 *    cannot turn Pro on. A token works offline for 21 days; the app renews it once a day.
 * Server: supabase/lockedin_licence.sql and supabase/functions/li-license.
 */
object Pro {
    const val FREE_SCHEDULES = 2
    const val AI_URL = "https://hxoxivbfxzrkszwevjin.supabase.co/functions/v1/li-ai"
    const val LIC_URL = "https://hxoxivbfxzrkszwevjin.supabase.co/functions/v1/li-license"
    /** Ed25519 public key of the licence server (raw 32 bytes, base64). */
    private const val PUBLIC_KEY = "Whb5TwpM7ZZi23Vmqd46rAJarTiu+sDCxStwacq1dnM="

    private val s get() = App.settings
    private val json = Json { ignoreUnknownKeys = true }

    /** A checked licence token. [until] null = lifetime. */
    data class Licence(val kind: String, val plan: String, val device: String, val until: Long?, val exp: Long)

    private var cache: Pair<String, Licence?>? = null

    /** The licence in the saved token, or null if there is none or its signature is wrong. */
    fun licence(): Licence? {
        val t = s.proToken
        cache?.let { if (it.first == t) return it.second }
        val l = parse(t)
        cache = t to l
        return l
    }

    private fun parse(t: String): Licence? = try {
        val parts = t.split(".")
        if (parts.size != 3 || parts[0] != "LIP1") null else {
            val dec = Base64.getUrlDecoder()
            val body = dec.decode(parts[1])
            if (!Ed25519.verify(Base64.getDecoder().decode(PUBLIC_KEY), body, dec.decode(parts[2]))) null else {
                val o = json.parseToJsonElement(String(body)).jsonObject
                if (o["p"]?.jsonPrimitive?.content != "lockedin-pro") null
                else Licence(
                    kind = o["kind"]!!.jsonPrimitive.content,
                    plan = o["plan"]?.jsonPrimitive?.content ?: "",
                    device = o["dev"]!!.jsonPrimitive.content,
                    until = o["until"]?.jsonPrimitive?.longOrNull,
                    exp = o["exp"]!!.jsonPrimitive.long,
                )
            }
        }
    } catch (_: Exception) { null }

    val active: Boolean get() {
        val l = licence() ?: return false
        val now = Time.now()
        return l.device == deviceId() && now < l.exp && (l.until == null || now < l.until)
    }
    val trial: Boolean get() = licence()?.kind == "trial"
    val lifetime: Boolean get() = active && licence()?.until == null
    /** monthly, yearly, lifetime, manual or trial. */
    val plan: String get() = licence()?.plan ?: ""
    /** True for a Stripe subscription (it renews by itself). */
    val subscription: Boolean get() = plan == "monthly" || plan == "yearly"

    /** Days left, or null for lifetime / no Pro. */
    fun daysLeft(): Int? {
        val u = licence()?.until ?: return null
        if (!active) return null
        return ((u - Time.now() + 43_200_000L) / 86_400_000L).toInt().coerceAtLeast(1)
    }

    fun status(): String = when {
        !active && s.proKey.isNotEmpty() -> "Your Pro ended"
        !active -> "Not active"
        lifetime -> "Pro · lifetime"
        trial -> "Free trial · ${daysLeft()} days left"
        subscription -> "Pro · ${if (plan == "yearly") "yearly" else "monthly"} · renews by itself"
        else -> "Pro · ${daysLeft()} days left"
    }

    // ------------------------------------------------------------------ licence server

    class LicenceError(message: String) : Exception(message)

    /** POST (or GET with body = null) to li-license. Server refusals throw LicenceError; network problems throw IOException. */
    private fun http(path: String, body: JsonObject?): JsonObject {
        val c = (java.net.URL(LIC_URL + path).openConnection() as java.net.HttpURLConnection).apply {
            connectTimeout = 15_000; readTimeout = 20_000
            setRequestProperty("Content-Type", "application/json")
            if (body != null) { requestMethod = "POST"; doOutput = true }
        }
        try {
            if (body != null) c.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            val o = try { json.parseToJsonElement(text).jsonObject } catch (_: Exception) { null }
            if (code !in 200..299) {
                val m = o?.get("error")?.jsonPrimitive?.content ?: "Server error ($code)"
                if (code >= 500) throw java.io.IOException(m) else throw LicenceError(m)
            }
            return o ?: throw java.io.IOException("Bad answer from the server")
        } finally { c.disconnect() }
    }

    /** Saves a /validate, /trial or /check answer. Throws if the token is not good for this phone. */
    private fun save(r: JsonObject) {
        val token = r["token"]!!.jsonPrimitive.content
        val l = parse(token) ?: throw LicenceError("The licence could not be checked. Update Locked In.")
        if (l.device != deviceId()) throw LicenceError("This licence is for another phone")
        s.proKey = r["key"]!!.jsonPrimitive.content
        s.proKind = l.kind
        s.proUntil = l.until ?: Long.MAX_VALUE
        s.proChecked = Time.now()
        s.proToken = token
    }

    private fun dev() = buildJsonObject { put("device", deviceId()) }

    /** Use a key. Throws with a message for the user. */
    suspend fun redeem(raw: String) = withContext(Dispatchers.IO) {
        val key = raw.trim().uppercase()
        save(http("/validate", buildJsonObject { put("key", key); put("device", deviceId()) }))
    }

    suspend fun startTrial() = withContext(Dispatchers.IO) { save(http("/trial", dev())) }

    /** Did this phone buy Pro? True if Pro is now on. */
    suspend fun checkPurchase(): Boolean = withContext(Dispatchers.IO) {
        val r = http("/check", dev())
        if (r["pending"]?.jsonPrimitive?.booleanOrNull == true) false else { save(r); s.proBuyAt = 0L; true }
    }

    /** True while the app should look for a purchase made from this phone. */
    val waitingForPurchase: Boolean get() = !active && Time.now() - s.proBuyAt < 3 * 86_400_000L

    /** Shop plans from the server (prices and Payment Links can change without an app update). */
    data class Plan(val plan: String, val label: String, val price: String, val note: String?, val url: String)

    suspend fun plans(): List<Plan> = withContext(Dispatchers.IO) {
        val c = (java.net.URL("$LIC_URL/config").openConnection() as java.net.HttpURLConnection).apply { connectTimeout = 15_000; readTimeout = 20_000 }
        try {
            val o = json.parseToJsonElement(c.inputStream.bufferedReader().use { it.readText() }).jsonObject
            o["plans"]!!.jsonArray.map { e ->
                val p = e.jsonObject
                Plan(p["plan"]!!.jsonPrimitive.content, p["label"]!!.jsonPrimitive.content, p["price"]!!.jsonPrimitive.content,
                    p["note"]?.jsonPrimitive?.contentOrNull, p["url"]!!.jsonPrimitive.content)
            }
        } finally { c.disconnect() }
    }

    /** The checkout link for this phone. Stripe sends the phone id back to the licence server. */
    fun buyUrl(p: Plan): String {
        s.proBuyAt = Time.now()
        return p.url + (if ('?' in p.url) "&" else "?") + "client_reference_id=" + deviceId()
    }

    /** Emails the paid keys for this address (if any). */
    suspend fun recover(email: String) = withContext(Dispatchers.IO) { http("/recover", buildJsonObject { put("email", email.trim()) }); Unit }

    /** Remove the key from this phone and free one of its 3 places. */
    suspend fun release() = withContext(Dispatchers.IO) {
        val key = s.proKey
        if (key.isNotEmpty()) try { http("/release", buildJsonObject { put("key", key); put("device", deviceId()) }) } catch (_: Exception) {}
        forget()
    }

    /**
     * Once a day (and on app start): renew the token, or pick up a purchase from this phone.
     * A refusal from the server (expired, cancelled, refunded) ends Pro; network problems keep the token.
     */
    suspend fun refresh(force: Boolean = false) = withContext(Dispatchers.IO) {
        try {
            if (waitingForPurchase && s.proKey.isEmpty()) { checkPurchase(); return@withContext }
            if (s.proKey.isEmpty()) return@withContext
            val fresh = s.proToken.isNotEmpty() && Time.now() - s.proChecked < 20 * 3_600_000L
            if (!force && fresh) return@withContext
            redeem(s.proKey)
        } catch (e: LicenceError) {
            if (s.proKey.isNotEmpty()) { s.proToken = ""; s.proUntil = 0L; s.proChecked = Time.now() }
        } catch (_: Exception) { /* offline: keep what we have */ }
    }

    fun forget() { s.proKey = ""; s.proKind = ""; s.proUntil = 0L; s.proChecked = 0L; s.proToken = "" }

    /** Stable for this phone and app, so a reinstall does not give a new trial. */
    fun deviceId(): String = devId

    @get:SuppressLint("HardwareIds")
    private val devId: String by lazy {
        sha256("lockedin:" + (Secure.getString(App.ctx.contentResolver, Secure.ANDROID_ID) ?: "unknown"))
    }

    private fun sha256(t: String) = MessageDigest.getInstance("SHA-256").digest(t.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun call(fn: String, args: JsonObject): String = Social.call(fn, args)

    // ------------------------------------------------------------------ cloud backup

    /** Encrypts the normal backup zip with the Pro key and uploads it. Returns the size in KB. */
    suspend fun cloudBackup(): Int = withContext(Dispatchers.IO) {
        check(active) { "Pro is not active" }
        val zip = ByteArrayOutputStream().also { Backup.export(App.ctx, it) }.toByteArray()
        val blob = Base64.getEncoder().encodeToString(encrypt(zip, s.proKey))
        call("li_backup_put", buildJsonObject { put("p_key", s.proKey); put("p_blob", blob) })
        s.cloudBackupAt = Time.now()
        s.cloudBackupOn = true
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

    /** Deletes the cloud backup and stops the daily one, until you back up by hand again. */
    suspend fun deleteCloudBackup() = withContext(Dispatchers.IO) {
        if (s.proKey.isNotEmpty()) Social.call("li_backup_delete", buildJsonObject { put("p_key", s.proKey) })
        s.cloudBackupOn = false
        s.cloudBackupAt = 0L
    }

    /** Daily from the reminder worker. Never throws. */
    suspend fun autoBackup() {
        if (!active || !s.cloudBackupOn || Time.now() - s.cloudBackupAt < 20 * 3_600_000L) return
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
