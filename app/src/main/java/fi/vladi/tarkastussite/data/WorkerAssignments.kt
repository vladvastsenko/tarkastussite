package fi.vladi.tarkastussite.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(tableName="site_defect_workers", primaryKeys=["defectId","workerId"],
    foreignKeys=[
        ForeignKey(entity=SiteDefect::class,parentColumns=["id"],childColumns=["defectId"],onDelete=ForeignKey.CASCADE),
        ForeignKey(entity=Worker::class,parentColumns=["id"],childColumns=["workerId"],onDelete=ForeignKey.CASCADE)
    ], indices=[Index("workerId")])
data class DefectWorker(val defectId:String,val workerId:String)

@Entity(tableName="site_task_workers", primaryKeys=["taskId","workerId"],
    foreignKeys=[
        ForeignKey(entity=SiteTask::class,parentColumns=["id"],childColumns=["taskId"],onDelete=ForeignKey.CASCADE),
        ForeignKey(entity=Worker::class,parentColumns=["id"],childColumns=["workerId"],onDelete=ForeignKey.RESTRICT)
    ], indices=[Index("workerId")])
data class TaskWorker(val taskId:String,val workerId:String)

@Entity(tableName="project_workers", primaryKeys=["projectId","workerId"],
    foreignKeys=[
        ForeignKey(entity=Project::class,parentColumns=["id"],childColumns=["projectId"],onDelete=ForeignKey.CASCADE),
        ForeignKey(entity=Worker::class,parentColumns=["id"],childColumns=["workerId"],onDelete=ForeignKey.CASCADE)
    ], indices=[Index("workerId")])
data class ProjectWorker(val projectId:String,val workerId:String)
