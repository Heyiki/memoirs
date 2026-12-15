package com.heyiki.memoirs.app.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Entity(tableName = "notebooks")
data class NotebookRow(@PrimaryKey val id: String, val document: String)

@Dao
interface NotebookDao {
    @Query("SELECT * FROM notebooks ORDER BY rowid")
    fun observe(): Flow<List<NotebookRow>>
    @Query("SELECT * FROM notebooks ORDER BY rowid")
    suspend fun all(): List<NotebookRow>
    @Upsert
    suspend fun save(row: NotebookRow)
    @Query("DELETE FROM notebooks WHERE id = :id")
    suspend fun delete(id: String)
}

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

@Entity(tableName = "restored_backups")
data class RestoredBackupRow(@PrimaryKey val id: String)

@Dao
interface RestoredBackupDao {
    @Query("SELECT EXISTS(SELECT 1 FROM restored_backups WHERE id = :id)")
    suspend fun contains(id: String): Boolean

    @Insert
    suspend fun save(row: RestoredBackupRow)
}

@Database(entities = [JournalRow::class, NotebookRow::class, RestoredBackupRow::class], version = 3, exportSchema = true)
abstract class JournalDatabase : RoomDatabase() {
    abstract fun journals(): JournalDao
    abstract fun notebooks(): NotebookDao
    abstract fun restoredBackups(): RestoredBackupDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `notebooks` (`id` TEXT NOT NULL, `document` TEXT NOT NULL, PRIMARY KEY(`id`))")
            }
        }
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `restored_backups` (`id` TEXT NOT NULL, PRIMARY KEY(`id`))")
            }
        }
    }
}
