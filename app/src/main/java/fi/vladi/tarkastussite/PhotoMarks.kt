package fi.vladi.tarkastussite

import kotlinx.serialization.json.*

internal object PhotoMarks {
    data class Point(val x:Float,val y:Float)
    data class Mark(val tool:String,val color:Int,val width:Float,val points:List<Point>,val text:String="")
    val tools=listOf("free","arrow","line","rect","oval","text")
    val colors=listOf(0xffff3030.toInt(),0xffffda00.toInt(),0xff19bb62.toInt(),0xff2587ff.toInt(),0xffffffff.toInt(),0xff000000.toInt())
    fun valid(m:Mark):Boolean {
        if(m.tool !in tools || m.color !in colors || !m.width.isFinite() || m.width !in 0.002f..0.04f) return false
        if(m.points.any{!it.x.isFinite() || !it.y.isFinite() || it.x !in 0f..1f || it.y !in 0f..1f})return false
        return when(m.tool){
            "free"->m.points.size in 2..512 && m.text.isEmpty()
            "text"->m.points.size==1 && m.text.isNotBlank() && m.text.length<=120 && m.text.none{it.code<32}
            else->m.points.size==2 && m.text.isEmpty()
        }
    }
    fun encode(rows:List<Mark>):String {
        require(rows.size<=128 && rows.all(::valid))
        val s=buildJsonArray{
            rows.forEach{m->add(buildJsonObject{
                put("tool",m.tool);put("color",m.color);put("width",m.width);put("text",m.text)
                put("points",buildJsonArray{m.points.forEach{p->add(buildJsonArray{add(p.x);add(p.y)})}})
            })}
        }.toString()
        require(s.toByteArray(Charsets.UTF_8).size<=900000)
        return s
    }
    fun decode(s:String):List<Mark> {
        require(s.toByteArray(Charsets.UTF_8).size<=900000)
        val rows=Json.parseToJsonElement(s).jsonArray
        require(rows.size<=128)
        return rows.map{row->
            val o=row.jsonObject
            val points=o.getValue("points").jsonArray
            require(points.size in 1..512)
            Mark(o.getValue("tool").jsonPrimitive.content,o.getValue("color").jsonPrimitive.int,o.getValue("width").jsonPrimitive.float,
                points.map{p->val a=p.jsonArray;require(a.size==2);Point(a[0].jsonPrimitive.float,a[1].jsonPrimitive.float)},o.getValue("text").jsonPrimitive.content)
                .also{require(valid(it))}
        }
    }
    fun moved(mark:Mark,dx:Float,dy:Float):Mark {
        require(dx.isFinite() && dy.isFinite())
        val x=dx.coerceIn(-mark.points.minOf{it.x},1f-mark.points.maxOf{it.x})
        val y=dy.coerceIn(-mark.points.minOf{it.y},1f-mark.points.maxOf{it.y})
        return mark.copy(points=mark.points.map{Point((it.x+x).coerceIn(0f,1f),(it.y+y).coerceIn(0f,1f))})
    }
    class History(initial:List<Mark>){
        private var current=initial.toList()
        private val past=mutableListOf<List<Mark>>()
        private val future=mutableListOf<List<Mark>>()
        fun values():List<Mark> = current
        private fun change(next:List<Mark>):Boolean{
            if(runCatching{encode(next)}.isFailure)return false
            if(next==current)return true
            past.add(current);if(past.size>40)past.removeAt(0)
            current=next;future.clear();return true
        }
        fun add(m:Mark)=change(current+listOf(m))
        fun remove(index:Int):Boolean=if(index in current.indices)change(current.filterIndexed{i,_->i!=index})else false
        fun replace(index:Int,m:Mark):Boolean=if(index in current.indices)change(current.mapIndexed{i,v->if(i==index)m else v})else false
        fun undo(){if(past.isNotEmpty()){future.add(current);current=past.removeAt(past.lastIndex)}}
        fun redo(){if(future.isNotEmpty()){past.add(current);current=future.removeAt(future.lastIndex)}}
    }
}
