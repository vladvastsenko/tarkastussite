package fi.vladi.tarkastussite

internal object SiteProfile {
    const val GREETING_MS=2500L
    fun onboarded(completed:Boolean,legacyFlagPresent:Boolean)=completed||legacyFlagPresent
    fun startupLanguage(saved: String?, completed: Boolean, phoneLanguage: String): String {
        if (saved != null) return saved.takeIf { it in Labels.names } ?: "en"
        if (completed) return "en"
        val suggested = when (phoneLanguage.lowercase(java.util.Locale.ROOT)) {
            "no", "nb" -> if ("nb" in Labels.names) "nb" else "no"
            else -> phoneLanguage.lowercase(java.util.Locale.ROOT)
        }
        return suggested.takeIf { it in Labels.names } ?: "en"
    }
    fun documentLanguage(saved:String?,ui:String):String =
        saved?.takeIf{it in Labels.names} ?: ui.takeIf{it in Labels.names} ?: "en"
    fun validName(value:String)=value.length<=100 && value.none{it.isISOControl()}
    fun validPhone(value:String)=value.length<=64 && value.none{it.isISOControl()} && (value.isBlank() || value.any{it.isDigit()})
    fun validEmail(value:String)=value.length<=254 && value.none{it.isWhitespace() || it.isISOControl()} &&
        (value.isEmpty() || (value.count{it=='@'}==1 && value.substringBefore('@').isNotEmpty() && value.substringAfter('@').isNotEmpty()))
    fun greeting(language:String,hour:Int,firstName:String):String{
        require(hour in 0..23)
        val key=when(hour){in 5..11->324;in 12..17->325;else->326}
        val greeting=Labels.text(language,key)
        val name=firstName.trim().takeIf(::validName).orEmpty()
        return if(name.isBlank()) greeting else "$greeting, $name"
    }
}
