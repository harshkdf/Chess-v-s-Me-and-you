package com.example

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "app_state")
data class AppStateEntity(
    @PrimaryKey val id: Int = 1,
    val currentScreen: String,
    val playerName: String,
    val gameMode: String,
    val appTheme: String,
    val boardTheme: String,
    val customLightColor: Long,
    val customDarkColor: Long,
    val customImageUri: String,
    val boardHistory: String, // format: "fen1,turn1|fen2,turn2"
    val board: String,        // current board FEN
    val turn: String
)

@Dao
interface AppStateDao {
    @Query("SELECT * FROM app_state WHERE id = 1")
    fun getAppState(): Flow<AppStateEntity?>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAppStateIfNotExist(state: AppStateEntity)

    @Query("UPDATE app_state SET currentScreen = :currentScreen, playerName = :playerName, gameMode = :gameMode, appTheme = :appTheme, boardTheme = :boardTheme, customLightColor = :customLightColor, customDarkColor = :customDarkColor, customImageUri = :customImageUri WHERE id = 1")
    suspend fun updateAppInfo(currentScreen: String, playerName: String, gameMode: String, appTheme: String, boardTheme: String, customLightColor: Long, customDarkColor: Long, customImageUri: String)

    @Query("UPDATE app_state SET boardHistory = :boardHistory, board = :board, turn = :turn WHERE id = 1")
    suspend fun updateGameInfo(boardHistory: String, board: String, turn: String)
}

@Database(entities = [AppStateEntity::class], version = 2, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun appStateDao(): AppStateDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "chess_database"
                )
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
