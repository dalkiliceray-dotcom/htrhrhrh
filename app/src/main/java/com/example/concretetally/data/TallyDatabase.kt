package com.example.concretetally.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "concrete_tallies")
data class ConcreteTally(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val ticketNumber: String,
    val truckNumber: String,
    val volume: Double,
    val mixGrade: String,
    val slump: String,
    val rawOcrText: String
)

@Dao
interface TallyDao {
    @Query("SELECT * FROM concrete_tallies ORDER BY timestamp DESC")
    fun getAllTallies(): Flow<List<ConcreteTally>>

    @Query("SELECT * FROM concrete_tallies ORDER BY timestamp ASC")
    suspend fun getAllForExport(): List<ConcreteTally>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(tally: ConcreteTally)

    @Delete
    suspend fun delete(tally: ConcreteTally)
}

@Database(entities = [ConcreteTally::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun tallyDao(): TallyDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "concrete_tally_db"
                ).build().also { INSTANCE = it }
            }
    }
}
