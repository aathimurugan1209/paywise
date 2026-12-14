package com.mani.envelopex

import android.app.Application
import com.mani.envelopex.di.AppContainer

class EnvelopeXApp : Application() {

    val container: AppContainer by lazy { AppContainer(applicationContext) }
}
