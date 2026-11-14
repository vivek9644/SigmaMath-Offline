package com.sigmamath.solver

import android.app.Application
import com.sigmamath.solver.core.util.Logger
import com.sigmamath.solver.di.AppContainer
import com.sigmamath.solver.di.DefaultAppContainer

/**
 * Root Application class with clean DI initialization and centralized logging
 */
class SigmaMathApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        Logger.init(this)
        container = DefaultAppContainer(this)
        Logger.i("SigmaMathApplication started successfully with DI Container (Ad-Free)")
    }
}
