package com.mani.envelopex

import android.app.Application
import com.mani.envelopex.di.AppContainer

class EnvelopeXApp : Application() {

    val container: AppContainer by lazy { AppContainer(applicationContext) }

    override fun onCreate() {
        super.onCreate()
        // Returning connectivity triggers a durable WorkManager sync when signed in.
        container.startConnectivityObserver()
    }
}
