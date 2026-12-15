package com.lockedin.morning.ui.main

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.lockedin.morning.App
import com.lockedin.morning.core.ReminderWorker
import com.lockedin.morning.data.Genres
import com.lockedin.morning.learn.Lessons
import com.lockedin.morning.learn.YouTube
import com.lockedin.morning.ui.onboarding.Onboarding
import com.lockedin.morning.ui.theme.LockedInTheme
import com.lockedin.morning.ui.theme.watch
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    companion object {
        /** Intent extra: a screen to open, for example "report" from the weekly notification or the widget. */
        const val EXTRA_OPEN = "open"
        val openRoute = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        handleShare(intent)
        // Chores that are not needed for the first frame: run them after it, off the main thread.
        window.decorView.post {
            App.scope.launch {
                ReminderWorker.schedule(this@MainActivity)
                Genres.refreshAsync()
                YouTube.warmUpAsync()
                Lessons.prefetchAsync()
                try { com.lockedin.morning.core.Social.syncNow() } catch (_: Exception) {}
            }
        }
        setContent {
            LockedInTheme {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    val onboarded = watch { App.settings.onboarded }
                    if (onboarded) MainScaffold() else Onboarding()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    override fun onResume() {
        super.onResume()
        // Locked In itself is not a way around the morning lock.
        if (com.lockedin.morning.guard.Morning.holding() && com.lockedin.morning.guard.GuardService.isRunning())
            com.lockedin.morning.guard.Guard.open(this, com.lockedin.morning.guard.Guard.SCREEN_MORNING)
        App.scope.launch { Genres.refreshAsync() }
        // Renews the Pro licence once a day, and picks up a purchase made in Stripe checkout.
        App.scope.launch { com.lockedin.morning.core.Pro.refresh() }
    }

    /** A YouTube link shared from another app: add it to the lesson queue. */
    private fun handleShare(i: Intent?) {
        i?.getStringExtra(EXTRA_OPEN)?.let { r ->
            i.removeExtra(EXTRA_OPEN)
            when (r) {
                // App shortcuts that do something instead of opening a screen.
                "@lesson" -> com.lockedin.morning.guard.Guard.startLesson(this, locking = false)
                "@focus" -> {
                    val g = com.lockedin.morning.guard.Guard
                    if (!g.focusActive()) g.startFocus(App.settings.tileFocusMin)
                    Toast.makeText(this, "Focus on for ${App.settings.tileFocusMin} min", Toast.LENGTH_SHORT).show()
                    openRoute.value = "today"
                }
                else -> openRoute.value = r
            }
        }
        if (i?.action != Intent.ACTION_SEND) return
        val text = i.getStringExtra(Intent.EXTRA_TEXT) ?: return
        i.action = null
        lifecycleScope.launch {
            val n = Lessons.enqueue(text)
            Toast.makeText(this@MainActivity,
                if (n > 0) "Added to your lesson queue" else "No new YouTube video found in that link", Toast.LENGTH_SHORT).show()
        }
    }
}
