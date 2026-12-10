package com.localcine.player.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface LocalVideoDao {

    @Query("SELECT * FROM local_videos ORDER BY dateAddedSec DESC")
    fun observeAllVideos(): Flow<List<LocalVideoEntity>>

    @Query("SELECT * FROM local_videos ORDER BY dateAddedSec DESC")
    suspend fun getAllVideos(): List<LocalVideoEntity>

    @Query("SELECT * FROM local_videos WHERE id = :videoId")
    fun observeVideoById(videoId: Long): Flow<LocalVideoEntity?>

    @Query("SELECT * FROM local_videos WHERE id = :videoId")
    suspend fun getVideoById(videoId: Long): LocalVideoEntity?

    @Query("SELECT * FROM local_videos WHERE uri = :uri LIMIT 1")
    suspend fun getVideoByUri(uri: String): LocalVideoEntity?

    @Query(
        """
        SELECT * FROM local_videos 
        WHERE lastPositionMs > 5000 AND isWatchedTrakt = 0 
        ORDER BY COALESCE(lastPlayedAtMs, dateAddedSec * 1000) DESC
        """
    )
    fun observeContinueWatching(): Flow<List<LocalVideoEntity>>

    @Query("SELECT * FROM local_videos WHERE tmdbMovieId = :tmdbId LIMIT 1")
    fun observeVideoByMovieTmdbId(tmdbId: Long): Flow<LocalVideoEntity?>

    @Query("SELECT * FROM local_videos WHERE tmdbTvShowId = :showTmdbId ORDER BY seasonNumber ASC, episodeNumber ASC")
    fun observeVideosByShowTmdbId(showTmdbId: Long): Flow<List<LocalVideoEntity>>

    @Query(
        """
        SELECT * FROM local_videos 
        WHERE tmdbTvShowId = :showTmdbId 
          AND (
            (seasonNumber = :currentSeason AND episodeNumber > :currentEpisode)
            OR (seasonNumber > :currentSeason)
          )
        ORDER BY seasonNumber ASC, episodeNumber ASC
        LIMIT 1
        """
    )
    suspend fun getNextEpisodeVideo(
        showTmdbId: Long,
        currentSeason: Int,
        currentEpisode: Int
    ): LocalVideoEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertVideo(video: LocalVideoEntity): Long

    @Query(
        """
        UPDATE local_videos SET 
            filePath = :filePath,
            fileName = :fileName,
            fileSizeBytes = :fileSizeBytes,
            durationMs = CASE WHEN :durationMs > 0 THEN :durationMs ELSE durationMs END,
            folderName = :folderName,
            storageLocation = :storageLocation
        WHERE id = :id
        """
    )
    suspend fun updateScannedFields(
        id: Long,
        filePath: String?,
        fileName: String,
        fileSizeBytes: Long,
        durationMs: Long,
        folderName: String?,
        storageLocation: String
    )

    @Query("UPDATE local_videos SET durationMs = :durationMs WHERE id = :videoId AND durationMs <= 0")
    suspend fun updateDurationIfMissing(videoId: Long, durationMs: Long)

    @Query("UPDATE local_videos SET localFramePath = :path WHERE id = :videoId")
    suspend fun updateLocalFramePath(videoId: Long, path: String?)

    @Query("UPDATE local_videos SET openSubtitlesHash = :hash WHERE id = :videoId")
    suspend fun updateOpenSubtitlesHash(videoId: Long, hash: String?)

    @Query(
        """
        UPDATE local_videos SET 
            mediaType = :mediaType,
            tmdbMovieId = :tmdbMovieId,
            tmdbTvShowId = :tmdbTvShowId,
            imdbId = :imdbId,
            seasonNumber = :seasonNumber,
            episodeNumber = :episodeNumber,
            tmdbMatchedAtMs = :matchedAtMs
        WHERE id = :videoId
        """
    )
    suspend fun updateTmdbMatch(
        videoId: Long,
        mediaType: String,
        tmdbMovieId: Long?,
        tmdbTvShowId: Long?,
        imdbId: String?,
        seasonNumber: Int?,
        episodeNumber: Int?,
        matchedAtMs: Long
    )

    @Query(
        """
        UPDATE local_videos SET 
            lastPositionMs = :positionMs,
            durationMs = CASE WHEN :durationMs > 0 THEN :durationMs ELSE durationMs END,
            lastPlayedAtMs = :playedAtMs
        WHERE id = :videoId
        """
    )
    suspend fun updatePlaybackProgress(
        videoId: Long,
        positionMs: Long,
        durationMs: Long,
        playedAtMs: Long
    )

    @Query("UPDATE local_videos SET lastPositionMs = 0, lastPlayedAtMs = NULL WHERE id = :videoId")
    suspend fun clearContinueWatching(videoId: Long)

    @Query("UPDATE local_videos SET isHiddenFromLibrary = :hidden WHERE id = :videoId")
    suspend fun setHiddenFromLibrary(videoId: Long, hidden: Boolean)

    @Query("UPDATE local_videos SET tmdbMovieId = NULL, tmdbTvShowId = NULL, imdbId = NULL, isHiddenFromLibrary = 1, manualMatchLocked = 1 WHERE id = :videoId")
    suspend fun unmatchAndHideVideo(videoId: Long)

    @Query(
        """
        UPDATE local_videos SET 
            mediaType = :mediaType,
            tmdbMovieId = :tmdbMovieId,
            tmdbTvShowId = :tmdbTvShowId,
            imdbId = :imdbId,
            seasonNumber = :seasonNumber,
            episodeNumber = :episodeNumber,
            isHiddenFromLibrary = 0,
            manualMatchLocked = 1,
            tmdbMatchedAtMs = :matchedAtMs
        WHERE id = :videoId
        """
    )
    suspend fun updateManualTmdbMatch(
        videoId: Long,
        mediaType: String,
        tmdbMovieId: Long?,
        tmdbTvShowId: Long?,
        imdbId: String?,
        seasonNumber: Int?,
        episodeNumber: Int?,
        matchedAtMs: Long
    )

    @Query("UPDATE local_videos SET isWatchedTrakt = :watched WHERE id = :videoId")
    suspend fun setWatchedTrakt(videoId: Long, watched: Boolean)

    @Query("UPDATE local_videos SET isWatchedTrakt = 1 WHERE tmdbMovieId = :tmdbMovieId")
    suspend fun markMovieWatchedByTmdbId(tmdbMovieId: Long)

    @Query(
        """
        UPDATE local_videos SET isWatchedTrakt = 1 
        WHERE tmdbTvShowId = :showTmdbId AND seasonNumber = :seasonNumber AND episodeNumber = :episodeNumber
        """
    )
    suspend fun markEpisodeWatchedByTmdb(showTmdbId: Long, seasonNumber: Int, episodeNumber: Int)

    @Query("UPDATE local_videos SET tmdbMovieId = NULL, tmdbTvShowId = NULL, tmdbMatchedAtMs = NULL")
    suspend fun clearTmdbMatches()

    @Query("DELETE FROM local_videos WHERE uri NOT IN (:activeUris)")
    suspend fun deleteMissingVideos(activeUris: List<String>)

    @Query("DELETE FROM local_videos")
    suspend fun deleteAll()
}

@Dao
interface TmdbCacheDao {
    @Query("SELECT * FROM tmdb_movies")
    fun observeAllMovies(): Flow<List<TmdbMovieEntity>>

    @Query("SELECT * FROM tmdb_movies WHERE tmdbId = :tmdbId")
    fun observeMovie(tmdbId: Long): Flow<TmdbMovieEntity?>

    @Query("SELECT * FROM tmdb_movies WHERE tmdbId = :tmdbId")
    suspend fun getMovie(tmdbId: Long): TmdbMovieEntity?

    @Upsert
    suspend fun upsertMovie(movie: TmdbMovieEntity)

    @Query("SELECT * FROM tmdb_tv_shows")
    fun observeAllShows(): Flow<List<TmdbTvShowEntity>>

    @Query("SELECT * FROM tmdb_tv_shows WHERE tmdbId = :tmdbId")
    fun observeShow(tmdbId: Long): Flow<TmdbTvShowEntity?>

    @Query("SELECT * FROM tmdb_tv_shows WHERE tmdbId = :tmdbId")
    suspend fun getShow(tmdbId: Long): TmdbTvShowEntity?

    @Upsert
    suspend fun upsertShow(show: TmdbTvShowEntity)

    @Query("SELECT * FROM tmdb_episodes WHERE showTmdbId = :showTmdbId ORDER BY seasonNumber ASC, episodeNumber ASC")
    fun observeEpisodesForShow(showTmdbId: Long): Flow<List<TmdbEpisodeEntity>>

    @Query("SELECT * FROM tmdb_episodes")
    fun observeAllEpisodes(): Flow<List<TmdbEpisodeEntity>>

    @Query("SELECT * FROM tmdb_episodes WHERE showTmdbId = :showTmdbId AND seasonNumber = :season AND episodeNumber = :episode")
    suspend fun getEpisode(showTmdbId: Long, season: Int, episode: Int): TmdbEpisodeEntity?

    @Upsert
    suspend fun upsertEpisode(episode: TmdbEpisodeEntity)

    @Query("DELETE FROM tmdb_movies")
    suspend fun clearMovies()

    @Query("DELETE FROM tmdb_tv_shows")
    suspend fun clearShows()

    @Query("DELETE FROM tmdb_episodes")
    suspend fun clearEpisodes()
}

@Dao
interface LocalSubtitleDao {
    @Query("SELECT * FROM local_subtitles WHERE videoId = :videoId ORDER BY isActive DESC, isAiSynced DESC, createdAtMs DESC")
    fun observeForVideo(videoId: Long): Flow<List<LocalSubtitleEntity>>

    @Query("SELECT * FROM local_subtitles WHERE videoId = :videoId")
    suspend fun getForVideo(videoId: Long): List<LocalSubtitleEntity>

    @Query("SELECT * FROM local_subtitles WHERE id = :subtitleId")
    suspend fun getById(subtitleId: Long): LocalSubtitleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(subtitle: LocalSubtitleEntity): Long

    @Query("UPDATE local_subtitles SET isActive = CASE WHEN id = :subtitleId THEN 1 ELSE 0 END WHERE videoId = :videoId")
    suspend fun setActiveSubtitle(videoId: Long, subtitleId: Long)

    @Query("UPDATE local_subtitles SET isActive = 0 WHERE videoId = :videoId")
    suspend fun clearActiveSubtitle(videoId: Long)

    @Query("UPDATE local_subtitles SET offsetMs = :offsetMs WHERE id = :subtitleId")
    suspend fun updateOffset(subtitleId: Long, offsetMs: Long)

    @Query("DELETE FROM local_subtitles WHERE id = :subtitleId")
    suspend fun deleteById(subtitleId: Long)
}

@Dao
interface TraktQueueDao {
    @Query("SELECT COUNT(*) FROM trakt_pending_scrobbles WHERE syncStatus != 'SYNCED'")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT * FROM trakt_pending_scrobbles WHERE syncStatus != 'SYNCED' ORDER BY createdAtMs ASC")
    suspend fun getPendingItems(): List<TraktPendingScrobbleEntity>

    @Insert
    suspend fun enqueue(item: TraktPendingScrobbleEntity): Long

    @Query("UPDATE trakt_pending_scrobbles SET syncStatus = 'SYNCED', lastError = NULL WHERE id = :id")
    suspend fun markSynced(id: Long)

    @Query("UPDATE trakt_pending_scrobbles SET syncStatus = 'FAILED', retryCount = retryCount + 1, lastError = :error WHERE id = :id")
    suspend fun markFailed(id: Long, error: String)

    @Query("DELETE FROM trakt_pending_scrobbles WHERE syncStatus = 'SYNCED' AND createdAtMs < :olderThanMs")
    suspend fun pruneSynced(olderThanMs: Long)
}

@Dao
interface SkipSegmentDao {
    @Query("SELECT * FROM skip_segments WHERE videoId = :videoId ORDER BY startMs ASC")
    fun observeForVideo(videoId: Long): Flow<List<SkipSegmentEntity>>

    @Query("SELECT * FROM skip_segments WHERE videoId = :videoId ORDER BY startMs ASC")
    suspend fun getForVideo(videoId: Long): List<SkipSegmentEntity>

    @Query(
        """
        SELECT * FROM skip_segments 
        WHERE tmdbId = :tmdbId 
          AND (:seasonNumber IS NULL OR seasonNumber = :seasonNumber)
          AND (:episodeNumber IS NULL OR episodeNumber = :episodeNumber)
        ORDER BY startMs ASC
        """
    )
    suspend fun getByTmdbKey(
        tmdbId: Long,
        seasonNumber: Int?,
        episodeNumber: Int?
    ): List<SkipSegmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<SkipSegmentEntity>)

    @Query("DELETE FROM skip_segments WHERE videoId = :videoId")
    suspend fun deleteForVideo(videoId: Long)
}
