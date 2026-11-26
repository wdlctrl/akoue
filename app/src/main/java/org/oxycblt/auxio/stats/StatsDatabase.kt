/*
 * Copyright (c) 2026 wdlctrl
 * StatsDatabase.kt is part of akoue, a fork of Auxio.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package org.oxycblt.auxio.stats

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

/**
 * How many times a song was listened to. Keyed by the song UID, but the path is kept too so the
 * count survives a tag edit (which changes the UID).
 */
@Entity(indices = [Index("path")])
data class PlayStat(
    @PrimaryKey val uid: String,
    val path: String,
    val count: Int,
    @ColumnInfo(name = "last_played_ms") val lastPlayedMs: Long,
)

@Dao
abstract class PlayStatDao {
    @Query("SELECT * FROM PlayStat") abstract fun all(): Flow<List<PlayStat>>

    @Query("SELECT * FROM PlayStat WHERE uid = :uid")
    abstract suspend fun byUid(uid: String): PlayStat?

    @Query("SELECT * FROM PlayStat WHERE path = :path LIMIT 1")
    abstract suspend fun byPath(path: String): PlayStat?

    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun put(stat: PlayStat)

    @Query("DELETE FROM PlayStat WHERE uid = :uid") abstract suspend fun delete(uid: String)

    /** Add one play, adopting an older row with the same path if the UID changed. */
    @Transaction
    open suspend fun recordPlay(uid: String, path: String, atMs: Long) {
        val existing = byUid(uid) ?: byPath(path)
        if (existing != null && existing.uid != uid) delete(existing.uid)
        put(PlayStat(uid, path, (existing?.count ?: 0) + 1, atMs))
    }
}

@Database(entities = [PlayStat::class], version = 1, exportSchema = false)
abstract class StatsDatabase : RoomDatabase() {
    abstract fun playStatDao(): PlayStatDao
}

@Module
@InstallIn(SingletonComponent::class)
class StatsModule {
    @Singleton
    @Provides
    fun database(@ApplicationContext context: Context) =
        Room.databaseBuilder(context.applicationContext, StatsDatabase::class.java, "stats.db")
            .build()

    @Provides fun playStatDao(database: StatsDatabase) = database.playStatDao()
}
