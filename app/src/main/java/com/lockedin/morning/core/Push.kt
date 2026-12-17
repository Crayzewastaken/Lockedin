package com.lockedin.morning.core

import android.content.Context
import android.os.PowerManager
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.installations.FirebaseInstallations
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.lockedin.morning.App
import com.lockedin.morning.guard.Together
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/**
 * Instant notices with Firebase Cloud Messaging. It is off until Friends is on.
 * A message has only one word, for example "study". The phone then asks our server for the news (supabase/lockedin_push.sql).
 * Without Google Play services, the app works as before: it looks for news each minute while the screen is on.
 */
object Push {
    // From google-services.json. These values are not secret: they are in every app that uses Firebase.
    private val options get() = FirebaseOptions.Builder().setProjectId("locked-in-1b311").setGcmSenderId("862640669193")
        .setApplicationId("1:862640669193:android:bdb88c44c40b73b1bf6ed8").setApiKey("AIzaSyAEz1VNhzztQlm1CE9OfK1ra6QpIaSBdR8").build()

    /** A message can start the app, so this runs at each start. */
    fun init(ctx: Context) {
        if (!Social.on) return
        try { if (FirebaseApp.getApps(ctx).isEmpty()) FirebaseApp.initializeApp(ctx, options) } catch (e: Exception) { Log.w("Push", "init", e) }
    }

    @Volatile private var asked = false
    /** Asks Google for the ID of this app. It arrives in [PushService.onRegistered]. */
    fun register(ctx: Context) {
        if (!Social.on) return
        sendSoon()
        if (asked) return
        asked = true
        try {
            init(ctx)
            FirebaseMessaging.getInstance().register().addOnFailureListener { Log.w("Push", "register", it); asked = false }
        } catch (e: Exception) { Log.w("Push", "register", e); asked = false }
    }

    fun got(id: String) { App.settings.pushId = id; sendSoon() }
    fun sendSoon() { App.scope.launch(Dispatchers.IO) { try { send() } catch (_: Exception) {} } }

    /** Tells our server how to reach this phone: after a change, and once a day. */
    @Synchronized fun send() {
        val s = App.settings
        if (!Social.on || s.pushId.isEmpty()) return
        val now = "${s.socialId}:${s.pushId}:${s.studyInvites}:${Time.today()}"
        if (s.pushSent == now) return
        Social.pushSet(s.pushId, s.studyInvites)
        s.pushSent = now
    }

    /** Friends is off. Our server deleted the ID with the profile. */
    fun off(ctx: Context) {
        App.settings.pushId = ""; App.settings.pushSent = ""
        asked = false
        try {
            if (FirebaseApp.getApps(ctx).isEmpty()) return
            // Stop the messages, then delete the ID at Google too.
            FirebaseMessaging.getInstance().unregister().addOnCompleteListener { a ->
                FirebaseInstallations.getInstance().delete().addOnCompleteListener { b -> Log.i("Push", "off: ${a.exception ?: "ok"}, ${b.exception ?: "ok"}") }
            }
        } catch (e: Exception) { Log.w("Push", "off", e) }
    }

    /** From 22:00 to 07:00, a phone that is not in use stays quiet. The news comes when the screen is on again. */
    fun quiet(hour: Int, screenOn: Boolean) = !screenOn && (hour >= 22 || hour < 7)

    suspend fun handle(ctx: Context, kind: String) {
        if (!Social.on || quiet(Time.hour(), ctx.getSystemService(PowerManager::class.java)?.isInteractive != false)) return
        when (kind) {
            "study" -> Together.check(ctx)
            "cheer" -> if (App.settings.cheerNotify) ReminderWorker.inbox(ctx)
            "alert" -> ReminderWorker.inbox(ctx)
            "challenge" -> ReminderWorker.challenge(ctx)
        }
    }
}

class PushService : FirebaseMessagingService() {
    override fun onRegistered(installationId: String) = Push.got(installationId)

    /** Android gives about 10 seconds here. With a bad connection, a job does it again. */
    override fun onMessageReceived(message: RemoteMessage) {
        val kind = message.data["k"] ?: return
        try { runBlocking { withTimeout(8_000) { Push.handle(applicationContext, kind) } } } catch (_: Exception) { PushWorker.later(applicationContext, kind) }
    }
}

class PushWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = try {
        Push.handle(applicationContext, inputData.getString("k") ?: "")
        Result.success()
    } catch (e: kotlinx.coroutines.CancellationException) { throw e
    } catch (_: Exception) { if (runAttemptCount < 4) Result.retry() else Result.failure() }

    companion object {
        fun later(ctx: Context, kind: String) {
            WorkManager.getInstance(ctx).enqueueUniqueWork("push-$kind", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<PushWorker>()
                .setInputData(androidx.work.workDataOf("k" to kind))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
        }
    }
}
