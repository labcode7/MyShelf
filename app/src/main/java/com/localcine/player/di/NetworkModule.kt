package com.localcine.player.di

import com.localcine.player.BuildConfig
import com.localcine.player.data.remote.gemini.GeminiInteractionsApi
import com.localcine.player.data.remote.subtitle.OpenSubtitlesApi
import com.localcine.player.data.remote.subtitle.SubDlApi
import com.localcine.player.data.remote.tmdb.TmdbApi
import com.localcine.player.data.remote.trakt.TraktApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
        isLenient = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)

        if (BuildConfig.DEBUG) {
            builder.addInterceptor(
                HttpLoggingInterceptor().apply {
                    level = HttpLoggingInterceptor.Level.BASIC
                }
            )
        }
        return builder.build()
    }

    @Provides
    @Singleton
    fun provideTmdbApi(client: OkHttpClient, json: Json): TmdbApi {
        return Retrofit.Builder()
            .baseUrl(TmdbApi.BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(TmdbApi::class.java)
    }

    @Provides
    @Singleton
    fun provideOpenSubtitlesApi(client: OkHttpClient, json: Json): OpenSubtitlesApi {
        return Retrofit.Builder()
            .baseUrl(OpenSubtitlesApi.BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(OpenSubtitlesApi::class.java)
    }

    @Provides
    @Singleton
    fun provideSubDlApi(client: OkHttpClient, json: Json): SubDlApi {
        return Retrofit.Builder()
            .baseUrl(SubDlApi.BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(SubDlApi::class.java)
    }

    @Provides
    @Singleton
    fun provideGeminiInteractionsApi(client: OkHttpClient, json: Json): GeminiInteractionsApi {
        return Retrofit.Builder()
            .baseUrl(GeminiInteractionsApi.BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(GeminiInteractionsApi::class.java)
    }

    @Provides
    @Singleton
    fun provideTraktApi(client: OkHttpClient, json: Json): TraktApi {
        return Retrofit.Builder()
            .baseUrl(TraktApi.BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(TraktApi::class.java)
    }
}
