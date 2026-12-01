package com.example.data.local

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.remote.FeedFetcherService
import java.util.concurrent.TimeUnit

class WatchRadarWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val db = AppDatabase.getInstance(applicationContext)
            val ruleDao = db.watchRuleDao()
            val feedDao = db.feedDao()
            val rules = ruleDao.getEnabledRulesOnce().map { it.toDomain() }
            if (rules.isEmpty()) {
                return Result.success()
            }

            val enabledFeeds = feedDao.getAllFeedsOnce().map { it.toDomain() }.filter { it.enabled }
            if (enabledFeeds.isEmpty()) {
                return Result.success()
            }

            val fetcher = FeedFetcherService()
            val allItems = enabledFeeds.flatMap { feed ->
                fetcher.fetchFeed(feed).getOrDefault(emptyList())
            }

            val now = System.currentTimeMillis()
            for (rule in rules) {
                val match = allItems.firstOrNull { rule.matches(it) }
                if (match != null && match.infoHash != rule.lastMatchedHash) {
                    ruleDao.updateMatchState(
                        id = rule.id,
                        title = match.title,
                        hash = match.infoHash,
                        checkedAt = now
                    )
                    NotificationHelper.postWatchMatchNotification(
                        context = applicationContext,
                        ruleKeyword = rule.keyword,
                        matchedTitle = match.title,
                        magnetUri = match.magnetUri,
                        notificationId = rule.id.hashCode()
                    )
                } else {
                    ruleDao.updateMatchState(
                        id = rule.id,
                        title = rule.lastMatchedTitle,
                        hash = rule.lastMatchedHash,
                        checkedAt = now
                    )
                }
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "anipulse_watch_radar_periodic"

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<WatchRadarWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
