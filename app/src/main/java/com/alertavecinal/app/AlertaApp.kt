package com.alertavecinal.app

import android.app.Application
import com.alertavecinal.app.di.*
import org.koin.core.context.startKoin
import org.koin.android.ext.koin.androidContext
import org.osmdroid.config.Configuration
import java.io.File

class AlertaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Configuration.getInstance().apply {
            userAgentValue = packageName
            osmdroidBasePath = File(filesDir, "osmdroid")
            osmdroidTileCache = File(osmdroidBasePath, "tiles")
        }
        startKoin {
            androidContext(this@AlertaApp)
            modules(cloudModule, databaseModule, locationModule, repositoryModule)
        }
    }
}
