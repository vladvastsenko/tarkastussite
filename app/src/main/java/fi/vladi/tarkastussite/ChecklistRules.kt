package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import java.time.LocalDate

internal object ChecklistRules{
    fun normalize(raw:String)=raw.lineSequence().map{it.trim()}.filter{it.isNotEmpty()}.joinToString("\n")
    fun items(raw:String)=raw.split('\n')
    fun validTemplate(title:String,raw:String):Boolean{
        if(title.isBlank() || title.length>200 || title.any{it.isISOControl()} || raw.length>40099)return false
        val rows=items(raw)
        return rows.size in 1..100 && rows.all{it.isNotBlank() && it.length<=400 && it.none{c->c.isISOControl()}}
    }
    fun validRun(title:String,raw:String,checks:String,date:String,notes:String)=
        validTemplate(title,raw) && checks.length==items(raw).size && checks.all{it=='0'||it=='1'} &&
            runCatching{LocalDate.parse(date);true}.getOrDefault(false) && notes.length<=4000 &&
            notes.none{it.isISOControl() && it!='\n'}
    fun valid(v:ChecklistTemplate)=validTemplate(v.title,v.items)
    fun valid(v:ChecklistRun)=v.projectId.isNotBlank() && validRun(v.title,v.items,v.checks,v.date,v.notes)
    fun create(template:ChecklistTemplate,projectId:String,date:LocalDate):ChecklistRun{
        require(valid(template))
        return ChecklistRun(projectId=projectId,title=template.title,date=date.toString(),items=template.items,
            checks="0".repeat(items(template.items).size)).also{require(valid(it))}
    }
    fun document(v:ChecklistRun,project:Project,client:Client?,language:String):List<String>{
        require(valid(v) && v.projectId==project.id)
        fun t(key:Int)=Labels.text(language,key)
        return buildList{
            add(t(375)+" · "+v.title);add(t(5)+": "+project.name)
            add(listOf(project.street,project.city,project.country).filter{it.isNotBlank()}.joinToString(" · "))
            client?.let{add(t(0)+": "+it.name)}
            add(t(12)+": "+v.date);add(t(69)+": "+v.checks.count{it=='1'}+"/"+v.checks.length)
            items(v.items).forEachIndexed{i,item->add((i+1).toString()+". "+item+" — "+t(if(v.checks[i]=='1')69 else 380))}
            if(v.notes.isNotBlank())add(t(20)+": "+v.notes)
        }
    }
}
