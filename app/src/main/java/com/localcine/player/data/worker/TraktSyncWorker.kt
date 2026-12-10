package com.localcine.player.data.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.localcine.player.domain.repository.TraktRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class TraktSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val traktRepository: TraktRepository
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return runCatching {
            traktRepository.drainPendingQueueAndRefreshWatched()
        }.fold(
            onSuccess = { Result.success() },
            onFailure = { if (runAttemptCount < 4) Result.retry() else Result.failure() }
        )
    }

    companion object {
        const val UNIQUE_WORK_NAME = "localcine_trakt_sync"
    }
}
