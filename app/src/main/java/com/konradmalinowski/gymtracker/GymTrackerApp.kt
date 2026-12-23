package com.konradmalinowski.gymtracker

import android.app.Application
import com.konradmalinowski.gymtracker.data.settings.LanguageChoice
import com.konradmalinowski.gymtracker.notifications.Channels
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class GymTrackerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        LanguageChoice.apply(this)
        Channels.create(this)
    }
}
