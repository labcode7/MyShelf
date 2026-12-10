package com.localcine.player.domain.model

data class TraktAuthState(
    val isConnected: Boolean = false,
    val username: String? = null,
    val expiresAtEpochSec: Long = 0L
)

enum class TraktScrobbleAction(val wireName: String) {
    START("start"),
    PAUSE("pause"),
    STOP("stop")
}

enum class TraktSyncStatus {
    PENDING,
    SYNCED,
    FAILED
}

data class TraktPlaybackStatus(
    val isConnected: Boolean = false,
    val lastAction: TraktScrobbleAction? = null,
    val markedWatched: Boolean = false,
    val queuedOffline: Boolean = false,
    val statusMessage: String = "Trakt not connected"
)
