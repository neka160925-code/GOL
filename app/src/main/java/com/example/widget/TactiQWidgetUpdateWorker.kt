package com.example.widget

import android.content.Context
import android.util.Log
import androidx.glance.appwidget.updateAll
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

class TactiQWidgetUpdateWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        private const val TAG = "TactiQWidgetWorker"
        private const val PERIODIC_WIDGET_WORK = "tactiq_widget_periodic_refresh"
        private const val IMMEDIATE_WIDGET_WORK = "tactiq_widget_immediate_refresh"

        fun ensurePeriodicUpdate(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<TactiQWidgetUpdateWorker>(
                15L,
                TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 2L, TimeUnit.MINUTES)
                .build()

            runCatching {
                WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                    PERIODIC_WIDGET_WORK,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
            }
        }

        fun enqueueImmediateRefresh(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<TactiQWidgetUpdateWorker>()
                .setConstraints(constraints)
                .build()
            runCatching {
                WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                    IMMEDIATE_WIDGET_WORK,
                    ExistingWorkPolicy.REPLACE,
                    request
                )
            }
        }
    }

    override suspend fun doWork(): Result {
        return runCatching {
            val snapshot = TactiQWidgetDataFetcher.fetchBestWidgetSnapshot(applicationContext)
            TactiQWidgetStore.save(applicationContext, snapshot)
            TactiQGlanceWidget().updateAll(applicationContext)
            Result.success()
        }.getOrElse { err ->
            Log.w(TAG, "Actualización de widget omitida: ${err.message}")
            if (runAttemptCount < 2) Result.retry() else Result.success()
        }
    }
}
