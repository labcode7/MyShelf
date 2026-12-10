package com.localcine.player.data.repository

import android.content.Context
import android.net.Uri
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.localcine.player.data.local.db.TraktQueueDao
import com.localcine.player.data.local.preferences.SecureTokenStore
import com.localcine.player.data.remote.trakt.TraktOAuthManager
import com.localcine.player.data.remote.trakt.TraktScrobbleManager
import com.localcine.player.data.worker.TraktSyncWorker
import com.localcine.player.domain.model.LocalVideoItem
import com.localcine.player.domain.model.TraktAuthState
import com.localcine.player.domain.model.TraktPlaybackStatus
import com.localcine.player.domain.model.TraktScrobbleAction
import com.localcine.player.domain.repository.MediaLibraryRepository
import com.localcine.player.domain.repository.TraktRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TraktRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val secureTokenStore: SecureTokenStore,
    private val traktQueueDao: TraktQueueDao,
    private val oAuthManager: TraktOAuthManager,
    private val scrobbleManager: TraktScrobbleManager,
    private val mediaLibraryRepository: MediaLibraryRepository
) : TraktRepository {

    override fun observeAuthState(): Flow<TraktAuthState> = secureTokenStore.traktAuthState

    override fun observePendingQueueCount(): Flow<Int> = traktQueueDao.observePendingCount()

    override suspend fun buildAuthorizeUrl(): String = oAuthManager.buildAuthorizeUrl()

    override suspend fun handleOAuthCallback(uri: Uri): Result<TraktAuthState> {
        val result = oAuthManager.handleOAuthCallback(uri)
        if (result.isSuccess) {
            scheduleOnlineSyncWorker()
        }
        return result
    }

    override suspend fun disconnect() {
        oAuthManager.disconnect()
    }

    override suspend fun scrobble(
        video: LocalVideoItem,
        action: TraktScrobbleAction,
        progressPercent: Float
    ): TraktPlaybackStatus {
        return scrobbleManager.scrobble(
            video = video,
            action = action,
            rawProgressPercent = progressPercent,
            onOfflineQueued = ::scheduleOnlineSyncWorker
        )
    }

    override suspend fun toggleWatchedAndSync(videoId: Long, watched: Boolean) {
        val video = mediaLibraryRepository.getVideoById(videoId) ?: return
        scrobbleManager.toggleWatched(video, watched, ::scheduleOnlineSyncWorker)
    }

    override suspend fun drainPendingQueueAndRefreshWatched(): Int {
        return scrobbleManager.drainPendingQueueAndRefreshWatched()
    }

    private fun scheduleOnlineSyncWorker() {
        val request = OneTimeWorkRequestBuilder<TraktSyncWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            TraktSyncWorker.UNIQUE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}
