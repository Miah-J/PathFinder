package ke.ac.strathmore.pathfinder.data

import android.content.Context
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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/**
 * One completed set of recommendations. Results are stored as JSON so the screen works offline.
 *
 * [uuid] identifies the run to the study server (the local [id] means nothing off this phone).
 * [modelVersion] is the model that produced it, [participantCode] the study code it belongs to, and
 * [syncedAt] when the study server last accepted it (null while it is waiting to be sent).
 */
@Entity(tableName = "runs", indices = [Index(value = ["uuid"], unique = true)])
data class RunEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String,
    val createdAt: Long,
    val skillCount: Int,
    val topLabel: String,
    val topScore: Int,
    val resultsJson: String,
    val profileJson: String,
    val modelVersion: String? = null,
    val participantCode: String? = null,
    val syncedAt: Long? = null
)

@Entity(tableName = "saved_families")
data class SavedFamilyEntity(
    @PrimaryKey val label: String,
    val score: Int,
    val savedAt: Long
)

/**
 * "Does this match feel right?" answers. Export these for the Phase 2 evaluation.
 *
 * A changed answer is a new row, never an edit. Undoing an answer sets [deletedAt] instead of removing the row,
 * so the study server can be told it was withdrawn. [runUuid] is the [RunEntity.uuid] of the run it was given on.
 */
@Entity(tableName = "feedback", indices = [Index(value = ["uuid"], unique = true)])
data class FeedbackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String,
    val runId: Long?,
    val runUuid: String?,
    val label: String,
    val fits: Boolean,
    val reason: String?,
    val createdAt: Long,
    val participantCode: String? = null,
    val deletedAt: Long? = null,
    val syncedAt: Long? = null
)

/**
 * A stop on a Route planner that the student marked: learning it, or done ([state] is PlanMark.stored). Unmarking
 * deletes the row. Kept on the phone only; nothing here is sent to the study server.
 */
@Entity(tableName = "plan_items", primaryKeys = ["family", "skill"])
data class PlanItemEntity(
    val family: String,
    val skill: String,
    val state: String,
    val updatedAt: Long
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

    /** Marks an answer as withdrawn and queues that for the study server. A second call changes nothing. */
    @Query("UPDATE feedback SET deletedAt = :at, syncedAt = NULL WHERE id = :id AND deletedAt IS NULL")
    suspend fun softDeleteFeedback(id: Long, at: Long)

    /** Runs under this study code that the server has not accepted yet. */
    @Query("SELECT * FROM runs WHERE participantCode = :code AND syncedAt IS NULL ORDER BY createdAt")
    suspend fun unsyncedRuns(code: String): List<RunEntity>

    /** Feedback under this study code that the server has not accepted yet, including answers withdrawn since. */
    @Query("SELECT * FROM feedback WHERE participantCode = :code AND syncedAt IS NULL ORDER BY createdAt")
    suspend fun unsyncedFeedback(code: String): List<FeedbackEntity>

    /** How many runs under this study code are waiting to send, for the joined study card on Profile. */
    @Query("SELECT COUNT(*) FROM runs WHERE participantCode = :code AND syncedAt IS NULL")
    fun unsyncedRunCount(code: String): Flow<Int>

    /** How many feedback answers under this study code are waiting to send, withdrawn ones included. */
    @Query("SELECT COUNT(*) FROM feedback WHERE participantCode = :code AND syncedAt IS NULL")
    fun unsyncedFeedbackCount(code: String): Flow<Int>

    /** Runs never change after they are saved, so an accepted run is simply done. At most 500 uuids per call. */
    @Query("UPDATE runs SET syncedAt = :at WHERE uuid IN (:uuids)")
    suspend fun markRunsSynced(uuids: List<String>, at: Long)

    /**
     * Marks answers the server accepted as live. One withdrawn while the request was on its way stays queued, so the
     * deletion is sent next time instead of being lost. At most 500 uuids per call.
     */
    @Query("UPDATE feedback SET syncedAt = :at WHERE uuid IN (:uuids) AND deletedAt IS NULL")
    suspend fun markLiveFeedbackSynced(uuids: List<String>, at: Long)

    /** Marks answers the server accepted as withdrawn. At most 500 uuids per call. */
    @Query("UPDATE feedback SET syncedAt = :at WHERE uuid IN (:uuids) AND deletedAt IS NOT NULL")
    suspend fun markDeletedFeedbackSynced(uuids: List<String>, at: Long)

    /** The marked stops of one family's planner. */
    @Query("SELECT * FROM plan_items WHERE family = :family")
    fun planItems(family: String): Flow<List<PlanItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setPlanItem(item: PlanItemEntity)

    @Query("DELETE FROM plan_items WHERE family = :family AND skill = :skill")
    suspend fun clearPlanItem(family: String, skill: String)
}

/** Room schema version: 3 adds the Route planner's plan_items table. */
private const val DB_VERSION = 3

/** The app's database file. res/xml/backup_rules.xml and data_extraction_rules.xml name it too. */
internal const val DB_NAME = "pathfinder.db"

@Database(
    entities = [RunEntity::class, SavedFamilyEntity::class, FeedbackEntity::class, PlanItemEntity::class],
    version = DB_VERSION,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): PathFinderDao

    /**
     * Deletes every row of every table and leaves no trace of them in the file: the row counters go too, the file is
     * rebuilt without its old pages (Room's clearAllTables vacuums) and the write-ahead log, which held copies, is
     * folded in and cut to nothing. Off the main thread.
     */
    fun eraseEverything() {
        openHelper.writableDatabase.execSQL("DELETE FROM sqlite_sequence")
        clearAllTables()
        query("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
    }

    companion object {
        @Volatile private var instance: AppDatabase? = null

        /**
         * Version 1 to 2 gives runs and feedback a uuid. SQLite cannot add a NOT NULL column to a table that has
         * rows, so each table is rebuilt: copy every row across (ids included) with a fresh random uuid, then swap
         * it in. Feedback is rebuilt after runs so it can look up the uuid of the run it belongs to.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `runs_v2` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`uuid` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `skillCount` INTEGER NOT NULL, " +
                        "`topLabel` TEXT NOT NULL, `topScore` INTEGER NOT NULL, `resultsJson` TEXT NOT NULL, " +
                        "`profileJson` TEXT NOT NULL, `modelVersion` TEXT, `participantCode` TEXT, `syncedAt` INTEGER)"
                )
                db.execSQL(
                    "INSERT INTO `runs_v2` (`id`, `uuid`, `createdAt`, `skillCount`, `topLabel`, `topScore`, " +
                        "`resultsJson`, `profileJson`) " +
                        "SELECT `id`, lower(hex(randomblob(16))), `createdAt`, `skillCount`, `topLabel`, `topScore`, " +
                        "`resultsJson`, `profileJson` FROM `runs`"
                )
                db.execSQL("DROP TABLE `runs`")
                db.execSQL("ALTER TABLE `runs_v2` RENAME TO `runs`")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_runs_uuid` ON `runs` (`uuid`)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `feedback_v2` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`uuid` TEXT NOT NULL, `runId` INTEGER, `runUuid` TEXT, `label` TEXT NOT NULL, " +
                        "`fits` INTEGER NOT NULL, `reason` TEXT, `createdAt` INTEGER NOT NULL, " +
                        "`participantCode` TEXT, `deletedAt` INTEGER, `syncedAt` INTEGER)"
                )
                db.execSQL(
                    "INSERT INTO `feedback_v2` (`id`, `uuid`, `runId`, `runUuid`, `label`, `fits`, `reason`, `createdAt`) " +
                        "SELECT f.`id`, lower(hex(randomblob(16))), f.`runId`, " +
                        "(SELECT r.`uuid` FROM `runs` r WHERE r.`id` = f.`runId`), " +
                        "f.`label`, f.`fits`, f.`reason`, f.`createdAt` FROM `feedback` f"
                )
                db.execSQL("DROP TABLE `feedback`")
                db.execSQL("ALTER TABLE `feedback_v2` RENAME TO `feedback`")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_feedback_uuid` ON `feedback` (`uuid`)")
            }
        }

        /**
         * Version 2 to 3 adds the Route planner's marked stops. A new table only: runs, saved families and feedback
         * are untouched, so the study build opens the same database as before.
         */
        val MIGRATION_2_3 = object : Migration(2, DB_VERSION) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `plan_items` (`family` TEXT NOT NULL, `skill` TEXT NOT NULL, " +
                        "`state` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`family`, `skill`))"
                )
            }
        }

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room
                .databaseBuilder(context.applicationContext, AppDatabase::class.java, dataFileName(DB_NAME))
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build().also { instance = it }
        }
    }
}
