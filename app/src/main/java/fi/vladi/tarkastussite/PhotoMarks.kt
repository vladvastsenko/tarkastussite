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
    class History(initial:List<Mark>){
        private val past=initial.toMutableList()
        private val future=mutableListOf<Mark>()
        fun values():List<Mark> = past.toList()
        fun add(m:Mark):Boolean {
            if(past.size>=128 || !valid(m) || runCatching{encode(past+listOf(m))}.isFailure)return false
            past.add(m);future.clear();return true
        }
        fun undo(){if(past.isNotEmpty())future.add(past.removeAt(past.lastIndex))}
        fun redo(){if(future.isNotEmpty())past.add(future.removeAt(future.lastIndex))}
    }
}
