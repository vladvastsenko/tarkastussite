package fi.vladi.tarkastussite.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/** Site observation independent of a handover decision. Handover evidence stays in its own records. */
@Entity(
    tableName = "site_defects",
    foreignKeys = [
        ForeignKey(entity = Project::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = Worker::class, parentColumns = ["id"], childColumns = ["workerId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("projectId"), Index("workerId")],
)
data class SiteDefect(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val projectId: String,
    val workerId: String? = null,
    val kind: String = "defect",
    val date: String,
    val location: String,
    val description: String,
    val action: String = "",
    val dueDate: String? = null,
    val closedDate: String? = null,
    val createdAt: String = Instant.now().toString(),
    val modifiedAt: String = createdAt,
)

@Entity(
    tableName = "site_defect_photos",
    foreignKeys = [ForeignKey(entity = SiteDefect::class, parentColumns = ["id"], childColumns = ["defectId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("defectId")],
)
data class SiteDefectPhoto(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val defectId: String,
    val jpeg: ByteArray,
    val createdAt: String = Instant.now().toString(),
)

data class SiteDefectPhotoInfo(val id: String, val defectId: String, val createdAt: String)

internal object SiteDefectRules {
    val kinds = listOf("defect", "violation")
    const val MAX_PHOTOS = 20
    const val MAX_PHOTO_BYTES = 350_000
    fun valid(value: SiteDefect): Boolean {
        if(value.projectId.isBlank() || value.workerId?.isBlank()==true || value.kind !in kinds ||
            value.location.length>200 || value.description.isBlank() || value.description.length>4_000 ||
            value.action.length>4_000)return false
        val date = parse(value.date) ?: return false
        return listOfNotNull(value.dueDate, value.closedDate).all {
            parse(it)?.let { parsed -> parsed >= date } == true
        }
    }
    private fun parse(value:String) = runCatching { LocalDate.parse(value) }.getOrNull()
}
