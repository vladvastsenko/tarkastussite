package fi.vladi.tarkastussite

internal object SiteProfile {
    const val GREETING_MS=2500L
    fun onboarded(completed:Boolean,legacyFlagPresent:Boolean)=completed||legacyFlagPresent
    fun documentLanguage(saved:String?,ui:String):String =
        saved?.takeIf{it in Labels.names} ?: ui.takeIf{it in Labels.names} ?: "en"
    fun validName(value:String)=value.length<=100 && value.none{it.isISOControl()}
    fun greeting(language:String,hour:Int,firstName:String):String{
        require(hour in 0..23)
        val key=when(hour){in 5..11->324;in 12..17->325;else->326}
        val greeting=Labels.text(language,key)
        val name=firstName.trim().takeIf(::validName).orEmpty()
        return if(name.isBlank()) greeting else "$greeting, $name"
    }
}
