package com.gamevault.android

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Entity(tableName = "games", indices = [Index(value = ["rawgId"], unique = true)])
data class GameEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val rawgId: Int,
    val name: String,
    val posterUrl: String?,
    val released: String?,
    val metacritic: Int?,
    val publicRating: Double? = null,
    val description: String?,
    val genres: String,
    val developers: String = "",
    val publishers: String = "",
    val rating: Int? = null,
    val completionPercentage: Int = 0,
    val platform: String = "",
    val dateCompleted: String = "",
    val notes: String = "",
    val dateAdded: Long = System.currentTimeMillis()
)

@Dao
interface GameDao {
    @Query("SELECT * FROM games ORDER BY dateAdded DESC")
    fun observeAll(): Flow<List<GameEntity>>

    @Query("SELECT * FROM games WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): GameEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(game: GameEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(game: GameEntity): Long

    @Update
    suspend fun update(game: GameEntity)

    @Query("DELETE FROM games WHERE id = :id")
    suspend fun delete(id: Long)
}

@Database(entities = [GameEntity::class], version = 2, exportSchema = false)
abstract class GameDatabase : RoomDatabase() {
    abstract fun gameDao(): GameDao

    companion object {
        @Volatile private var instance: GameDatabase? = null
        fun get(context: Context): GameDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context, GameDatabase::class.java, "gamevault.db")
                .addMigrations(object : Migration(1, 2) {
                    override fun migrate(db: SupportSQLiteDatabase) {
                        db.execSQL("ALTER TABLE games ADD COLUMN publicRating REAL")
                    }
                }).build().also { instance = it }
        }
    }
}
