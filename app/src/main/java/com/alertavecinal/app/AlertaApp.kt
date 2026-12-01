package com.alertavecinal.app

import android.app.Application
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.alertavecinal.app.di.*
import org.koin.core.context.startKoin
import org.koin.android.ext.koin.androidContext
import org.osmdroid.config.Configuration
import java.io.File
class AlertaApp: Application() {
    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.USE_EMULATORS && FirebaseApp.getApps(this).isEmpty()) {
            FirebaseApp.initializeApp(this, FirebaseOptions.Builder().setProjectId("demo-alertavecinal").setApplicationId("1:123456789:android:1234567890abcdef").setApiKey("demo-api-key").setStorageBucket("demo-alertavecinal.appspot.com").build())
        }
        Configuration.getInstance().apply { userAgentValue = packageName; osmdroidBasePath = File(filesDir,"osmdroid"); osmdroidTileCache = File(osmdroidBasePath,"tiles") }
        startKoin { androidContext(this@AlertaApp); modules(cloudModule,databaseModule,locationModule,repositoryModule) }
    }
}
