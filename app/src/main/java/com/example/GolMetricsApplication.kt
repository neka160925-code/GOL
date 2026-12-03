package com.example

import android.app.Application
import android.util.Log
import com.google.firebase.FirebaseApp

class GolMetricsApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        try {
            if (FirebaseApp.getApps(this).isEmpty()) {
                val app = FirebaseApp.initializeApp(this)
                if (app == null) {
                    Log.w(
                        "GolMetricsApplication",
                        "FirebaseApp.initializeApp returned null; verifica google-services.json y applicationId."
                    )
                }
            }
        } catch (e: Exception) {
            Log.e("GolMetricsApplication", "Error al inicializar FirebaseApp", e)
        }
    }
}
