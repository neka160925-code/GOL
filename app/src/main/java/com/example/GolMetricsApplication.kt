package com.example

import android.app.Application
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import com.example.data.network.TactiQNetworkClient
import com.example.notifications.MatchReminderScheduler
import com.example.widget.TactiQWidgetUpdateWorker
import com.google.firebase.FirebaseApp

class GolMetricsApplication : Application(), ImageLoaderFactory {

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient { TactiQNetworkClient.imageClient }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_crest_disk_cache"))
                    .maxSizeBytes(50L * 1024L * 1024L)
                    .build()
            }
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .allowHardware(true)
            .respectCacheHeaders(false)
            .crossfade(false)
            .build()
    }

    override fun onCreate() {
        super.onCreate()
        TactiQNetworkClient.init(this)
        MatchReminderScheduler.ensurePeriodicAlertsWorker(this)
        TactiQWidgetUpdateWorker.ensurePeriodicUpdate(this)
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
