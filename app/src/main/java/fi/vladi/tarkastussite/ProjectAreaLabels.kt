package fi.vladi.tarkastussite

internal object ProjectAreaLabels {
    data class Copy(val area:String,val areas:String,val wholeProject:String)
    private val rows=mapOf(
        "en" to Copy("Project area","Project areas","Whole project"),
        "fi" to Copy("Kohteen osa","Kohteen osat","Koko kohde"),
        "sv" to Copy("Projektområde","Projektområden","Hela projektet"),
        "nb" to Copy("Prosjektområde","Prosjektområder","Hele prosjektet"),
        "da" to Copy("Projektområde","Projektområder","Hele projektet"),
        "et" to Copy("Objekti osa","Objekti osad","Kogu objekt"),
        "lv" to Copy("Objekta daļa","Objekta daļas","Viss objekts"),
        "lt" to Copy("Objekto dalis","Objekto dalys","Visas objektas"),
        "ru" to Copy("Участок объекта","Участки объекта","Весь объект"),
        "fr" to Copy("Zone du projet","Zones du projet","Tout le projet"),
        "es" to Copy("Zona del proyecto","Zonas del proyecto","Todo el proyecto"),
        "it" to Copy("Zona del progetto","Zone del progetto","Intero progetto"),
        "de" to Copy("Projektbereich","Projektbereiche","Gesamtes Projekt"),
        "pl" to Copy("Część obiektu","Części obiektu","Cały obiekt"),
        "pt" to Copy("Zona do projeto","Zonas do projeto","Projeto completo"),
        "cs" to Copy("Část objektu","Části objektu","Celý objekt"),
        "ro" to Copy("Zonă a proiectului","Zone ale proiectului","Întregul proiect"),
        "hu" to Copy("Projektterület","Projektterületek","A teljes projekt"),
        "el" to Copy("Τμήμα έργου","Τμήματα έργου","Ολόκληρο το έργο"),
        "sk" to Copy("Časť objektu","Časti objektu","Celý objekt"),
        "bg" to Copy("Участък от обекта","Участъци от обекта","Целият обект"),
        "hr" to Copy("Dio objekta","Dijelovi objekta","Cijeli objekt"),
        "sl" to Copy("Del objekta","Deli objekta","Celoten objekt"),
        "uk" to Copy("Ділянка об’єкта","Ділянки об’єкта","Увесь об’єкт"),
        "is" to Copy("Hluti verks","Hlutar verks","Allt verkið"),
        "nl" to Copy("Projectzone","Projectzones","Hele project")
    )
    fun get(language:String):Copy=rows[language] ?: rows.getValue("en")
    fun complete():Boolean=rows.keys.containsAll(Labels.names.keys)
}
