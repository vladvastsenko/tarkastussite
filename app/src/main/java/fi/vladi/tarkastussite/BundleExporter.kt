package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import java.io.File
import java.time.Instant
import java.util.Locale

internal object BundleExporter {
    fun write(file:File,s:SiteSnapshot,p:Project,internal:Boolean,selected:Set<String>,lang:String,dao:SiteDao,profile:PdfProfile=PdfProfile()) {
        val catalog=BundleCatalog.create(s,p,internal,lang)
        val items=catalog.filter{it.key in selected}
        require(items.size==selected.size && items.size in 1..200)
        val client=s.clients.find{it.id==p.clientId}
        fun t(k:Int)=Labels.text(lang,k)
        fun photosSafety(rows:List<SafetyFinding>):List<EstimatePdf.PhotoPage> {
            val byId=rows.associateBy{it.id}
            return s.safetyPhotos.filter{it.findingId in byId}.map{photo->
                val v=byId.getValue(photo.findingId)
                EstimatePdf.PhotoPage(t(if(photo.phase=="before")186 else 187)+" · "+v.zone+" · "+v.id,PhotoMarkupRenderer.hasMarks(dao,"safety",photo.id)){PhotoMarkupRenderer.renderBitmap(dao,"safety",photo.id)}
            }
        }
        fun photosWarranty(rows:List<WarrantyEvent>):List<EstimatePdf.PhotoPage> {
            val byId=rows.associateBy{it.id}
            return s.warrantyPhotos.filter{it.eventId in byId}.map{photo->
                val v=byId.getValue(photo.eventId)
                EstimatePdf.PhotoPage(t(if(photo.phase=="before")186 else 187)+" · "+v.location+" · "+v.id,PhotoMarkupRenderer.hasMarks(dao,"warranty",photo.id)){PhotoMarkupRenderer.renderBitmap(dao,"warranty",photo.id)}
            }
        }
        val documents=items.mapIndexed{index,item->
            val name=String.format(Locale.ROOT,"%03d-%s.pdf",index+1,item.kind)
            val generate:(File)->Unit={out->
                when(item.kind) {
                    "handover"->{val v=s.handovers.first{it.id==item.id};val rows=s.handoverDefects.filter{it.handoverId==v.id};EstimatePdf.write(out,HandoverDocument.create(p,client,v,rows,lang),HandoverEvidence.pages(rows,s.handoverPhotos,lang,{PhotoMarkupRenderer.hasMarks(dao,"handover",it)}){PhotoMarkupRenderer.renderBitmap(dao,"handover",it)},profile=profile)}
                    "warranty"->{val v=s.warranties.first{it.id==item.id};val rows=s.warrantyEvents.filter{it.warrantyId==v.id};EstimatePdf.write(out,WarrantyDocument.create(p,v,rows,lang),photosWarranty(rows),profile=profile)}
                    "offer","estimate"->{val v=s.estimates.first{it.id==item.id};EstimatePdf.write(out,EstimateDocument.create(v,s.estimateLines.filter{it.estimateId==v.id},p,client,lang,item.kind=="offer"),profile=profile)}
                    "change"->{val v=s.changes.first{it.id==item.id};val e=s.estimates.first{it.id==v.estimateId};EstimatePdf.write(out,ChangeDocument.create(e,v,p,client,lang),profile=profile)}
                    "diary"->DiaryPdf.write(out,p,client,s.diary.filter{it.projectId==p.id},lang,dao,profile=profile)
                    "time"->TimePdf.write(out,TimeReport.create(s.shifts.filter{it.projectId==p.id},s.workers,s.projects,lang,null,null, taskTimes=s.shiftTaskTimes),profile=profile)
                    "tasks"->EstimatePdf.write(out,buildList {
                        add(t(63)+" — "+p.name)
                        val rows=s.tasks.filter{it.projectId==p.id}
                        for(v in rows) {
                            add(v.title+" · "+v.startDate+" — "+v.endDate+" · "+v.progress+"%")
                            add(t(65)+": "+t(66+TaskRules.statuses.indexOf(v.status)))
                            val ids=assignmentIds(v.workerId,s.taskWorkers.filter{it.taskId==v.id}.map{it.workerId})
                            s.workers.filter{it.id in ids}.joinToString(", "){it.name}.takeIf{it.isNotBlank()}?.let{add(t(43)+": "+it)}
                            add(v.notes);add(t(75)+": "+v.resources);add(t(76)+": "+v.materials);add(t(77)+": "+v.risks);add(t(78)+": "+v.quality)
                            val predecessors=s.taskDependencies.filter{it.taskId==v.id}.mapNotNull{d->rows.find{it.id==d.predecessorId}?.title}
                            if(predecessors.isNotEmpty())add(t(83)+": "+predecessors.joinToString(", "))
                        }
                    },profile=profile)
                    "safety"->{val v=s.safetyRounds.first{it.id==item.id};val rows=s.safetyFindings.filter{it.roundId==v.id};EstimatePdf.write(out,SafetyDocument.create(p,v,s.safetyCounts.filter{it.roundId==v.id},rows,lang),photosSafety(rows),profile=profile)}
                    "purchase"->{val v=s.purchases.first{it.id==item.id};EstimatePdf.write(out,PurchaseDocument.create(p,s.suppliers.first{it.id==v.supplierId},v,s.purchaseDeliveries.filter{it.purchaseId==v.id},lang),profile=profile)}
                    "finance"->EstimatePdf.write(out,FinanceDocument.create(p,item.id,s.financialEntries,null,s.estimateLines,s.changes,lang),profile=profile)
                    else->error("Unsupported document")
                }
            }
            name to generate
        }
        val created=Instant.now().toString()
        BundleArchive.write(file,documents){cover,entries->
            EstimatePdf.write(cover,buildList {
                add(t(228));add(t(if(internal)230 else 229));add(p.name+" · "+p.street+" "+p.city);client?.let{add(t(0)+": "+it.name)}
                add(created);add(t(236));add(t(231))
                entries.zip(items).forEach{(entry,item)->add(entry.name+" — "+item.title+" · "+entry.size+" B")}
            },profile=profile)
        }
    }
}
