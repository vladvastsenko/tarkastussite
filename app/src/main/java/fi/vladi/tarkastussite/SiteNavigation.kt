package fi.vladi.tarkastussite

internal object SiteNavigation {
    const val HOME=14
    const val DEFECTS=17
    const val CREW_TIMERS=18
    data class Module(val id:Int,val label:Int)
    data class Group(val label:Int,val modules:List<Module>)
    val groups=listOf(
        Group(274,listOf(Module(0,0),Module(1,1),Module(2,2),Module(4,42),Module(5,63),Module(15,375),Module(DEFECTS,SiteDefectLabels.TITLE))),
        Group(275,listOf(Module(6,86),Module(7,110),Module(8,128),Module(10,190),Module(16,381))),
        Group(276,listOf(Module(9,153),Module(11,207),Module(12,217))),
        Group(277,listOf(Module(13,228))),
        Group(278,listOf(Module(3,3)))
    )
    val homeGroups=groups.filter{it.label!=278}
    fun showModuleSidebar(widthDp:Int,screen:Int)=wide(widthDp) && screen!=3
    val screens=groups.flatMap{it.modules}.map{it.id}.toSet()+setOf(HOME,CREW_TIMERS)
    fun wide(widthDp:Int)=widthDp>=840
}
