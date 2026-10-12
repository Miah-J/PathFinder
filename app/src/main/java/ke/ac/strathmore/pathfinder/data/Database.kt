package ke.ac.strathmore.pathfinder.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/** One completed set of recommendations. Results are stored as JSON so the screen works offline. */
@Entity(tableName = "runs")
data class RunEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAt: Long,
    val skillCount: Int,
    val topLabel: String,
    val topScore: Int,
    val resultsJson: String,
    val profileJson: String
)

@Entity(tableName = "saved_families")
data class SavedFamilyEntity(
    @PrimaryKey val label: String,
    val score: Int,
    val savedAt: Long
)

/** "Does this match feel right?" answers. Export these for the Phase 2 evaluation. */
@Entity(tableName = "feedback")
data class FeedbackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val runId: Long?,
    val label: String,
    val fits: Boolean,
    val reason: String?,
    val createdAt: Long
)

@Dao
interface PathFinderDao {
    @Insert
    suspend fun insertRun(run: RunEntity): Long

    @Query("SELECT * FROM runs ORDER BY createdAt DESC")
    fun runs(): Flow<List<RunEntity>>

    @Query("SELECT * FROM runs ORDER BY createdAt DESC LIMIT 1")
    suspend fun latestRun(): RunEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(entity: SavedFamilyEntity)

    @Query("DELETE FROM saved_families WHERE label = :label")
    suspend fun unsave(label: String)

    @Query("SELECT * FROM saved_families ORDER BY savedAt DESC")
    fun saved(): Flow<List<SavedFamilyEntity>>

    @Insert
    suspend fun insertFeedback(feedback: FeedbackEntity): Long

    @Query("DELETE FROM feedback WHERE id = :id")
    suspend fun deleteFeedback(id: Long)
}

@Database(entities = [RunEntity::class, SavedFamilyEntity::class, FeedbackEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): PathFinderDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "pathfinder.db")
                .build().also { instance = it }
        }
    }
}
