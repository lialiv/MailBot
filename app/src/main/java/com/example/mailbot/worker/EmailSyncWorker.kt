package com.example.mailbot.worker

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.mailbot.data.repository.AuthRepository
import com.example.mailbot.data.repository.EmailRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

@HiltWorker
class EmailSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val emailRepository: EmailRepository,
    private val authRepository: AuthRepository,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val accountId = authRepository.authState.value.accountEmail
            ?: return Result.failure() // Not signed in

        val token = authRepository.getAccessToken()
            ?: return Result.retry() // Token issue — retry

        return try {
            Log.d(TAG, "Starting email sync for $accountId")
            val syncResult = emailRepository.syncEmails(accountId)
            Log.d(TAG, "Sync complete: fetched=${syncResult.fetched}, classified=${syncResult.classified}")
            Result.success()
        } catch (e: retrofit2.HttpException) {
            when (e.code()) {
                401 -> {
                    Log.w(TAG, "Auth expired during sync, will retry")
                    Result.retry() // Token refresh needed
                }
                429 -> {
                    Log.w(TAG, "Rate limited, will retry with backoff")
                    Result.retry() // Rate limited — backoff will handle
                }
                else -> {
                    Log.e(TAG, "HTTP error during sync: ${e.code()}", e)
                    if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.failure()
                }
            }
        } catch (e: java.io.IOException) {
            Log.e(TAG, "Network error during sync", e)
            Result.retry() // Network issue — retry
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error during sync", e)
            Result.failure()
        }
    }

    companion object {
        const val TAG = "EmailSyncWorker"
        const val WORK_NAME = "email_sync_periodic"
        private const val MAX_RETRIES = 3

        /**
         * Schedule periodic sync. Call after sign-in.
         */
        fun schedule(context: Context, intervalMinutes: Long = 15) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<EmailSyncWorker>(
                intervalMinutes, TimeUnit.MINUTES,
            )
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    30, TimeUnit.SECONDS,
                )
                .addTag(TAG)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }

        /**
         * Cancel periodic sync. Call on sign-out.
         */
        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
