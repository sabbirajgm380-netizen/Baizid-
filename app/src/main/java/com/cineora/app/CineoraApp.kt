package com.cineora.app

import android.app.Application
import kotlinx.coroutines.launch

/** Starts Firebase (push notifications) before any screen or background message needs it. */
class CineoraApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Remember crashes so the details reach the admin's Feedback list on the next start.
        com.cineora.app.ui.components.CrashReporter.install(this)
        com.cineora.app.data.remote.Server2Client.cacheDir = filesDir
        com.cineora.app.ui.components.CineoraPush.start(this)
        com.cineora.app.ui.components.PremiumState.load(this)
        // Country / phone stats for the admin, and "your problem is fixed" notices.
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO).launch {
            runCatching { com.cineora.app.ui.components.CrashReporter.sendPending(this@CineoraApp) }
            com.cineora.app.ui.components.CineoraCloud.reportDevice(this@CineoraApp)
            runCatching { com.cineora.app.ui.components.CineoraCloud.checkFixed(this@CineoraApp) }
            runCatching { com.cineora.app.ui.components.CineoraCloud.refreshInboxBadge(this@CineoraApp) }
            runCatching { com.cineora.app.ui.components.CineoraCloud.refreshPremium(this@CineoraApp) }
        }
    }
}
