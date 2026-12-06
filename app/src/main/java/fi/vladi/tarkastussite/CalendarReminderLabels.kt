package fi.vladi.tarkastussite

internal object CalendarReminderLabels {
    data class Wording(val delay:String,val enable:String)

    private val values=mapOf(
        "en" to Wording("Android may delay reminders unless access to alarms and reminders is allowed.", "Enable precise reminders"),
        "fi" to Wording("Android voi viivästyttää muistutuksia, jos hälytyksiä ja muistutuksia ei ole sallittu.", "Ota tarkat muistutukset käyttöön"),
        "sv" to Wording("Android kan fördröja påminnelser om alarm och påminnelser inte tillåts.", "Aktivera exakta påminnelser"),
        "nb" to Wording("Android kan forsinke påminnelser hvis alarmer og påminnelser ikke er tillatt.", "Slå på nøyaktige påminnelser"),
        "da" to Wording("Android kan forsinke påmindelser, hvis alarmer og påmindelser ikke er tilladt.", "Slå præcise påmindelser til"),
        "et" to Wording("Android võib meeldetuletusi edasi lükata, kui alarmid ja meeldetuletused pole lubatud.", "Luba täpsed meeldetuletused"),
        "lv" to Wording("Android var aizkavēt atgādinājumus, ja modinātāji un atgādinājumi nav atļauti.", "Iespējot precīzus atgādinājumus"),
        "lt" to Wording("Android gali atidėti priminimus, jei nesuteikta prieiga prie žadintuvų ir priminimų.", "Įjungti tikslius priminimus"),
        "ru" to Wording("Android может задерживать напоминания, если не разрешён доступ к будильникам и напоминаниям.", "Включить точные напоминания"),
        "fr" to Wording("Android peut retarder les rappels si l’accès aux alarmes et aux rappels n’est pas autorisé.", "Activer les rappels à l’heure prévue"),
        "es" to Wording("Android puede retrasar los recordatorios si no se permite el acceso a alarmas y recordatorios.", "Activar recordatorios puntuales"),
        "it" to Wording("Android può ritardare i promemoria se l’accesso a sveglie e promemoria non è consentito.", "Attiva i promemoria puntuali"),
        "de" to Wording("Android kann Erinnerungen verzögern, wenn der Zugriff auf Wecker und Erinnerungen nicht erlaubt ist.", "Pünktliche Erinnerungen aktivieren"),
        "pl" to Wording("Android może opóźniać przypomnienia, jeśli dostęp do alarmów i przypomnień nie jest dozwolony.", "Włącz punktualne przypomnienia"),
        "pt" to Wording("O Android pode atrasar os lembretes se não for permitido o acesso a alarmes e lembretes.", "Ativar lembretes pontuais"),
        "cs" to Wording("Android může připomenutí zpozdit, pokud není povolen přístup k budíkům a připomenutím.", "Zapnout přesná připomenutí"),
        "ro" to Wording("Android poate întârzia mementourile dacă accesul la alarme și mementouri nu este permis.", "Activează mementourile la ora stabilită"),
        "hu" to Wording("Az Android késleltetheti az emlékeztetőket, ha a riasztások és emlékeztetők nincsenek engedélyezve.", "Pontos emlékeztetők bekapcsolása"),
        "el" to Wording("Το Android μπορεί να καθυστερήσει τις υπενθυμίσεις αν δεν επιτρέπονται τα ξυπνητήρια και οι υπενθυμίσεις.", "Ενεργοποίηση υπενθυμίσεων στην ώρα τους"),
        "sk" to Wording("Android môže pripomienky oneskoriť, ak nie je povolený prístup k budíkom a pripomienkam.", "Zapnúť presné pripomienky"),
        "bg" to Wording("Android може да забави напомнянията, ако достъпът до аларми и напомняния не е разрешен.", "Включване на точни напомняния"),
        "hr" to Wording("Android može odgoditi podsjetnike ako pristup alarmima i podsjetnicima nije dopušten.", "Uključi pravodobne podsjetnike"),
        "sl" to Wording("Android lahko zakasni opomnike, če dostop do alarmov in opomnikov ni dovoljen.", "Omogoči pravočasne opomnike"),
        "uk" to Wording("Android може затримувати нагадування, якщо не дозволено доступ до будильників і нагадувань.", "Увімкнути точні нагадування"),
        "is" to Wording("Android kann að seinka áminningum ef aðgangur að vekjurum og áminningum er ekki leyfður.", "Virkja tímanlegar áminningar"),
    )

    fun forLanguage(language:String):Wording=values[language] ?: values.getValue("en")
    fun complete():Boolean=values.keys==Labels.names.keys && values.values.all{it.delay.isNotBlank() && it.enable.isNotBlank()}
}
