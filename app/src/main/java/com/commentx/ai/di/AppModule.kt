package com.commentx.ai.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import com.commentx.ai.BuildConfig
import com.commentx.ai.data.local.AppDatabase
import com.commentx.ai.data.local.HistoryDao
import com.commentx.ai.data.local.appDataStore
import com.commentx.ai.data.ocr.MlKitTextRecognizer
import com.commentx.ai.data.remote.ApiConfigInterceptor
import com.commentx.ai.data.remote.CommentApi
import com.commentx.ai.data.remote.defaultBaseUrl
import com.commentx.ai.data.repository.CommentRepositoryImpl
import com.commentx.ai.data.repository.HistoryRepositoryImpl
import com.commentx.ai.data.repository.ProfileRepositoryImpl
import com.commentx.ai.data.repository.SettingsRepositoryImpl
import com.commentx.ai.domain.repository.CommentRepository
import com.commentx.ai.domain.repository.HistoryRepository
import com.commentx.ai.domain.repository.ProfileRepository
import com.commentx.ai.domain.repository.ScreenTextRecognizer
import com.commentx.ai.domain.repository.SettingsRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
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
object AppModule {
    @Provides @Singleton
    fun json(): Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
        explicitNulls = false
    }

    @Provides @Singleton
    fun dataStore(@ApplicationContext context: Context): DataStore<Preferences> = context.appDataStore

    @Provides @Singleton
    fun database(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "commentx.db").build()

    @Provides @Singleton
    fun okHttp(config: ApiConfigInterceptor): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(config)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .apply {
            if (BuildConfig.DEBUG) {
                // BASIC = method, URL, status only. Post text and profile are never logged.
                addInterceptor(HttpLoggingInterceptor().apply {
                    level = HttpLoggingInterceptor.Level.BASIC
                    redactHeader("Authorization")
                })
            }
        }
        .build()

    @Provides @Singleton
    fun api(client: OkHttpClient, json: Json): CommentApi = Retrofit.Builder()
        .baseUrl(defaultBaseUrl())
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json; charset=UTF-8".toMediaType()))
        .build()
        .create(CommentApi::class.java)

    @Provides
    fun historyDao(db: AppDatabase): HistoryDao = db.historyDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class BindingsModule {
    @Binds abstract fun profiles(impl: ProfileRepositoryImpl): ProfileRepository
    @Binds abstract fun settings(impl: SettingsRepositoryImpl): SettingsRepository
    @Binds abstract fun history(impl: HistoryRepositoryImpl): HistoryRepository
    @Binds abstract fun comments(impl: CommentRepositoryImpl): CommentRepository
    @Binds abstract fun recognizer(impl: MlKitTextRecognizer): ScreenTextRecognizer
}
