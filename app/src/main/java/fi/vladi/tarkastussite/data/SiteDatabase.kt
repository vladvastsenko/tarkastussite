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

@Dao
interface SiteDao {
    @Query("SELECT * FROM clients ORDER BY name, id") fun clients(): List<Client>
    @Query("SELECT * FROM projects ORDER BY name, id") fun projects(): List<Project>
    @Query("SELECT * FROM diary ORDER BY date DESC, createdAt DESC") fun diary(): List<DiaryEntry>
    @Insert(onConflict = OnConflictStrategy.ABORT) fun insertClient(value: Client)
    @Insert(onConflict = OnConflictStrategy.ABORT) fun insertProject(value: Project)
    @Insert(onConflict = OnConflictStrategy.ABORT) fun insertDiary(value: DiaryEntry)
    @Update fun updateClient(value: Client): Int
    @Update fun updateProject(value: Project): Int
    @Update fun updateDiary(value: DiaryEntry): Int
}
@Database(entities = [Client::class, Project::class, DiaryEntry::class], version = 2, exportSchema = true)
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
        @Volatile private var instance: SiteDatabase? = null
        fun get(context: Context): SiteDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, SiteDatabase::class.java, "site.db").addMigrations(MIGRATION_1_2).build().also { instance = it }
        }
    }
}
