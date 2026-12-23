package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "match_records")
data class MatchRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val modeId: String,
    val score: Int,
    val eliminations: Int,
    val headshots: Int,
    val accuracyPercent: Int,
    val waveReached: Int,
    val victory: Boolean,
    val evenFooting: Boolean,
    val weaponCode: String,
    val playedAtMillis: Long
)

@Dao
interface MatchRecordDao {
    @Insert
    suspend fun insert(record: MatchRecord)

    @Query("SELECT * FROM match_records ORDER BY playedAtMillis DESC LIMIT 40")
    fun observeRecent(): Flow<List<MatchRecord>>

    @Query("SELECT COALESCE(MAX(score), 0) FROM match_records WHERE modeId = :modeId")
    fun observeHighScore(modeId: String): Flow<Int>

    @Query("SELECT COALESCE(SUM(eliminations), 0) FROM match_records")
    fun observeTotalEliminations(): Flow<Int>

    @Query("SELECT COALESCE(SUM(headshots), 0) FROM match_records")
    fun observeTotalHeadshots(): Flow<Int>

    @Query("SELECT COALESCE(MAX(waveReached), 0) FROM match_records WHERE modeId = 'drone_waves'")
    fun observeBestWave(): Flow<Int>

    @Query("SELECT COUNT(*) FROM match_records WHERE victory = 1 AND modeId = 'bomb_defusal'")
    fun observeBombsDefused(): Flow<Int>

    @Query("SELECT COALESCE(AVG(accuracyPercent), 0) FROM match_records")
    fun observeAvgAccuracy(): Flow<Int>

    @Query("DELETE FROM match_records")
    suspend fun clearAll()
}

@Database(entities = [MatchRecord::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun matchRecordDao(): MatchRecordDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "redline_camplay.db"
                ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
        }
    }
}
