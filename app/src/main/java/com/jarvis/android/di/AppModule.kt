package com.jarvis.android.di

import android.content.Context
import androidx.room.Room
import com.jarvis.android.feature.intent.IntentAnalyzer
import com.jarvis.android.feature.voice.BilingualLanguageManager
import com.jarvis.android.feature.voice.SttPostProcessor
import com.jarvis.android.memory.db.JarvisDao
import com.jarvis.android.memory.db.JarvisDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        prettyPrint = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): JarvisDatabase {
        return Room.databaseBuilder(
            context,
            JarvisDatabase::class.java,
            "jarvis_assistant.db"
        ).fallbackToDestructiveMigration().build()
    }

    @Provides
    @Singleton
    fun provideJarvisDao(db: JarvisDatabase): JarvisDao = db.jarvisDao()

    @Provides
    @Singleton
    fun provideIntentAnalyzer(): IntentAnalyzer = IntentAnalyzer()

    @Provides
    @Singleton
    fun provideBilingualLanguageManager(): BilingualLanguageManager = BilingualLanguageManager()

    @Provides
    @Singleton
    fun provideSttPostProcessor(): SttPostProcessor = SttPostProcessor()
}
