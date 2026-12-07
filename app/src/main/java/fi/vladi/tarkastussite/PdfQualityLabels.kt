package fi.vladi.tarkastussite

internal object PdfQualityLabels {
    data class Text(val title:String,val ordinary:String,val high:String)
    private val rows=mapOf(
        "en" to Text("PDF photo quality","Standard PDF","High quality"),
        "fi" to Text("PDF-kuvien laatu","Tavallinen PDF","Korkea laatu"),
        "ru" to Text("Качество фото в PDF","Обычный PDF","Высокое качество"),
        "et" to Text("PDF-i fotode kvaliteet","Tavaline PDF","Kõrge kvaliteet"),
        "sv" to Text("Fotokvalitet i PDF","Standard-PDF","Hög kvalitet"),
        "nb" to Text("Bildekvalitet i PDF","Standard-PDF","Høy kvalitet"),
        "da" to Text("Fotokvalitet i PDF","Standard-PDF","Høj kvalitet"),
        "de" to Text("Fotoqualität im PDF","Standard-PDF","Hohe Qualität"),
        "fr" to Text("Qualité des photos du PDF","PDF standard","Haute qualité"),
        "es" to Text("Calidad de las fotos del PDF","PDF estándar","Alta calidad"),
        "it" to Text("Qualità delle foto nel PDF","PDF standard","Alta qualità"),
        "pl" to Text("Jakość zdjęć w PDF","Standardowy PDF","Wysoka jakość"),
        "lt" to Text("Nuotraukų kokybė PDF faile","Standartinis PDF","Aukšta kokybė"),
        "lv" to Text("Fotoattēlu kvalitāte PDF failā","Standarta PDF","Augsta kvalitāte"),
        "pt" to Text("Qualidade das fotografias no PDF","PDF normal","Alta qualidade"),
        "cs" to Text("Kvalita fotografií v PDF","Standardní PDF","Vysoká kvalita"),
        "sk" to Text("Kvalita fotografií v PDF","Štandardné PDF","Vysoká kvalita"),
        "hu" to Text("PDF-fotók minősége","Szabványos PDF","Kiváló minőség"),
        "ro" to Text("Calitatea fotografiilor în PDF","PDF standard","Calitate înaltă"),
        "bg" to Text("Качество на снимките в PDF","Стандартен PDF","Високо качество"),
        "hr" to Text("Kvaliteta fotografija u PDF-u","Standardni PDF","Visoka kvaliteta"),
        "sl" to Text("Kakovost fotografij v PDF-ju","Običajni PDF","Visoka kakovost"),
        "el" to Text("Ποιότητα φωτογραφιών στο PDF","Τυπικό PDF","Υψηλή ποιότητα"),
        "uk" to Text("Якість фотографій у PDF","Звичайний PDF","Висока якість"),
        "is" to Text("Myndgæði í PDF","Venjulegt PDF","Hágæði")
    )
    fun get(language:String)=rows[language] ?: rows.getValue("en")
    fun supports(language:String)=language in rows
}
