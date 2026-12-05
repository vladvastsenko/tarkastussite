package fi.vladi.tarkastussite

internal object SiteNavigation {
    const val HOME=14
    data class Module(val id:Int,val label:Int)
    data class Group(val label:Int,val modules:List<Module>)
    val groups=listOf(
        Group(274,listOf(Module(0,0),Module(1,1),Module(2,2),Module(4,42),Module(5,63))),
        Group(275,listOf(Module(6,86),Module(7,110),Module(8,128),Module(10,190))),
        Group(276,listOf(Module(9,153),Module(11,207),Module(12,217))),
        Group(277,listOf(Module(13,228))),
        Group(278,listOf(Module(3,3)))
    )
    val managementGroup=groups.first{it.label==274}
    val homeGroups=groups.filter{it.label!=274 && it.label!=278}
    val quickGroups=groups.filter{it.label!=274}
    val screens=groups.flatMap{it.modules}.map{it.id}.toSet()+HOME
    fun wide(widthDp:Int)=widthDp>=840
}
