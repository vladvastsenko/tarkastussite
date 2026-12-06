package fi.vladi.tarkastussite

import java.time.LocalTime
import java.util.UUID

/** Stores a user's reminder preference keyed to a source deadline, not another business event. */
internal object LinkedReminder {
    fun validKey(key:String):Boolean{
        val parts=key.split(':',limit=2)
        return key.length<=200 && parts.size==2 && CalendarLinks.Kind.entries.any{it.name==parts[0]} &&
            parts[1].isNotBlank() && parts[1].none{it.isISOControl()}
    }
    fun id(key:String)=UUID.nameUUIDFromBytes(("site-linked:"+key).toByteArray(Charsets.UTF_8)).toString()
    fun event(deadline:CalendarLinks.Deadline,project:String,language:String,time:LocalTime,lead:Int):CalendarEvent{
        val module=SiteNavigation.groups.flatMap{it.modules}.first{it.id==deadline.kind.module}
        val title=listOf(Labels.text(language,module.label),Labels.text(language,deadline.kind.label),deadline.title)
            .filter{it.isNotBlank()}.joinToString(" · ").take(200)
        return CalendarEvent(id=id(deadline.key),title=title,date=deadline.date,time=time,
            notes=project.take(2000),reminderMinutes=lead,linkKey=deadline.key)
    }
    fun reconcile(saved:List<CalendarEvent>,deadlines:List<CalendarLinks.Deadline>,projects:Map<String,String>,language:String):List<CalendarEvent>{
        val byKey=deadlines.associateBy{it.key}
        return saved.mapNotNull{old->
            val key=old.linkKey
            if(key==null)old else byKey[key]?.let{v->
                event(v,projects[v.projectId].orEmpty(),language,old.time,requireNotNull(old.reminderMinutes))
                    .copy(delivered=old.delivered && old.date==v.date)
            }
        }
    }
}
