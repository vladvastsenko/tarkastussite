package fi.vladi.tarkastussite.data

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.time.Instant
import java.util.UUID

private fun newId() = UUID.randomUUID().toString()
private fun now() = Instant.now().toString()

@Entity(tableName = "clients")
data class Client(@PrimaryKey val id: String = newId(), val name: String, val contact: String = "", val createdAt: String = now(), val modifiedAt: String = createdAt)

@Entity(tableName = "projects", foreignKeys = [ForeignKey(entity = Client::class, parentColumns = ["id"], childColumns = ["clientId"], onDelete = ForeignKey.RESTRICT)], indices = [Index("clientId")])
data class Project(@PrimaryKey val id: String = newId(), val clientId: String, val name: String, val street: String = "", val city: String = "", val country: String = "FI", val createdAt: String = now(), val modifiedAt: String = createdAt)

@Entity(tableName = "diary", foreignKeys = [ForeignKey(entity = Project::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.RESTRICT)], indices = [Index("projectId")])
data class DiaryEntry(@PrimaryKey val id: String = newId(), val projectId: String, val date: String, val notes: String, val createdAt: String = now(), val modifiedAt: String = createdAt,
    @ColumnInfo(defaultValue = "''") val weather: String = "",
    val workerCount: Int? = null,
    @ColumnInfo(defaultValue = "''") val workPerformed: String = "",
    @ColumnInfo(defaultValue = "''") val deliveries: String = "",
    @ColumnInfo(defaultValue = "''") val interruptions: String = "",
    @ColumnInfo(defaultValue = "''") val safety: String = "",
    @ColumnInfo(defaultValue = "''") val responsible: String = ""
)

@Entity(tableName = "diary_photos", foreignKeys = [ForeignKey(entity = DiaryEntry::class, parentColumns = ["id"], childColumns = ["diaryId"], onDelete = ForeignKey.RESTRICT)], indices = [Index("diaryId")])
data class DiaryPhoto(@PrimaryKey val id: String = newId(), val diaryId: String, val jpeg: ByteArray, val createdAt: String = now())

data class DiaryPhotoInfo(val id: String, val diaryId: String, val createdAt: String)

@Dao
interface SiteDao {
    @Query("SELECT * FROM clients ORDER BY name, id") fun clients(): List<Client>
    @Query("SELECT * FROM projects ORDER BY name, id") fun projects(): List<Project>
    @Query("SELECT * FROM diary ORDER BY date DESC, createdAt DESC") fun diary(): List<DiaryEntry>
    @Query("SELECT id, diaryId, createdAt FROM diary_photos ORDER BY createdAt, id") fun photos(): List<DiaryPhotoInfo>
    @Query("SELECT jpeg FROM diary_photos WHERE id = :id") fun photoBytes(id: String): ByteArray?
    @Insert(onConflict = OnConflictStrategy.ABORT) fun insertPhoto(value: DiaryPhoto)
    @Query("DELETE FROM diary_photos WHERE id = :id AND diaryId = :diaryId") fun deletePhoto(id: String, diaryId: String): Int
    @Insert(onConflict = OnConflictStrategy.ABORT) fun insertClient(value: Client)
    @Insert(onConflict = OnConflictStrategy.ABORT) fun insertProject(value: Project)
    @Insert(onConflict = OnConflictStrategy.ABORT) fun insertDiary(value: DiaryEntry)
    @Update fun updateClient(value: Client): Int
    @Update fun updateProject(value: Project): Int
    @Update fun updateDiary(value: DiaryEntry): Int
}
@Database(entities = [Client::class, Project::class, DiaryEntry::class, DiaryPhoto::class], version = 3, exportSchema = true)
abstract class SiteDatabase : RoomDatabase() {
    abstract fun dao(): SiteDao
    companion object {
        internal val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (column in listOf("weather", "workPerformed", "deliveries", "interruptions", "safety", "responsible")) {
                    db.execSQL("ALTER TABLE diary ADD COLUMN ${column} TEXT NOT NULL DEFAULT ''")
                }
                db.execSQL("ALTER TABLE diary ADD COLUMN workerCount INTEGER")
            }
        }
        internal val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS diary_photos (id TEXT NOT NULL PRIMARY KEY, diaryId TEXT NOT NULL, jpeg BLOB NOT NULL, createdAt TEXT NOT NULL, FOREIGN KEY(diaryId) REFERENCES diary(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_diary_photos_diaryId ON diary_photos(diaryId)")
            }
        }
        @Volatile private var instance: SiteDatabase? = null
        fun get(context: Context): SiteDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, SiteDatabase::class.java, "site.db").addMigrations(MIGRATION_1_2, MIGRATION_2_3).build().also { instance = it }
        }
    }
}
