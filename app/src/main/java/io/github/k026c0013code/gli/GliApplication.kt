package io.github.k026c0013code.gli

import android.app.Application

class GliApplication : Application() {

    /** Manual DI container (ADR-004). Holds only the application context. */
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
