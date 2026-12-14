package com.example.memoirs.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "journals")
data class JournalRow(
    @PrimaryKey val id: String,
    val date: String,
    val createdAt: Long,
    val document: String,
)

@Dao
interface JournalDao {
    @Query("SELECT * FROM journals ORDER BY date DESC, createdAt DESC")
    fun observe(): Flow<List<JournalRow>>

    @Query("SELECT * FROM journals ORDER BY date DESC, createdAt DESC")
    suspend fun all(): List<JournalRow>

    @Query("SELECT * FROM journals WHERE id = :id")
    suspend fun find(id: String): JournalRow?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(row: JournalRow)

    @Query("DELETE FROM journals WHERE id = :id")
    suspend fun delete(id: String)
}

@Database(entities = [JournalRow::class], version = 1, exportSchema = true)
abstract class JournalDatabase : RoomDatabase() {
    abstract fun journals(): JournalDao
}
