package com.luchangcs.swan.core.data.di

import android.content.Context
import androidx.room.Room
import com.luchangcs.swan.core.database.SwanDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): SwanDatabase =
        Room.databaseBuilder(context, SwanDatabase::class.java, SwanDatabase.NAME)
            .addMigrations(SwanDatabase.MIGRATION_1_2, SwanDatabase.MIGRATION_2_3, SwanDatabase.MIGRATION_3_4, SwanDatabase.MIGRATION_4_5)
            .build()
}
