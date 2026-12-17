package com.lockedin.morning

import android.app.Application
import android.content.Context
import com.lockedin.morning.data.AppDb
import com.lockedin.morning.data.LockState
import com.lockedin.morning.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** App-wide singletons: database, settings, lock state, and a background scope. */
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        com.lockedin.morning.core.Crash.install(this)
        com.lockedin.morning.core.Push.init(this)
    }

    companion object {
        lateinit var instance: App
            private set

        val db: AppDb by lazy { AppDb.build(instance) }
        val settings: Settings by lazy { Settings(instance) }
        val lock: LockState by lazy { LockState(instance) }
        val ctx: Context get() = instance

        /** Background work that should outlive a screen (database writes, AI calls). */
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
