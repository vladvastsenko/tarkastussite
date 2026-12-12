package fi.vladi.tarkastussite

internal object CrewTimerLabels {
    data class Copy(val title:String,val changeTask:String,val stopAll:String,val exportExcel:String)
    private val copies=mapOf(
        "en" to Copy("Crew timer","Change task","Stop all","Export to Excel"),
        "fi" to Copy("Työryhmän ajastin","Vaihda tehtävää","Pysäytä kaikki","Vie Exceliin"),
        "ru" to Copy("Таймер бригады","Сменить задачу","Остановить все","Экспорт в Excel"),
        "et" to Copy("Brigaadi taimer","Vaheta ülesannet","Peata kõik","Ekspordi Excelisse"),
        "sv" to Copy("Arbetslagets timer","Byt uppgift","Stoppa alla","Exportera till Excel"),
        "nb" to Copy("Arbeidslagets timer","Bytt oppgave","Stopp alle","Eksporter til Excel"),
        "da" to Copy("Holdets timer","Skift opgave","Stop alle","Eksportér til Excel"),
        "de" to Copy("Team-Timer","Aufgabe wechseln","Alle stoppen","Nach Excel exportieren"),
        "fr" to Copy("Minuteur d’équipe","Changer de tâche","Tout arrêter","Exporter vers Excel"),
        "es" to Copy("Temporizador de equipo","Cambiar de tarea","Detener todos","Exportar a Excel"),
        "it" to Copy("Timer della squadra","Cambia attività","Ferma tutti","Esporta in Excel"),
        "pl" to Copy("Licznik czasu brygady","Zmień zadanie","Zatrzymaj wszystkie","Eksportuj do Excela"),
        "lt" to Copy("Komandos laikmatis","Keisti užduotį","Sustabdyti visus","Eksportuoti į „Excel“"),
        "lv" to Copy("Brigādes taimeris","Mainīt uzdevumu","Apturēt visus","Eksportēt uz Excel"),
        "nl" to Copy("Ploegtimer","Taak wijzigen","Alles stoppen","Exporteren naar Excel"),
        "pt" to Copy("Temporizador da equipa","Mudar de tarefa","Parar todos","Exportar para o Excel"),
        "cs" to Copy("Časovač týmu","Změnit úkol","Zastavit všechny","Exportovat do Excelu"),
        "sk" to Copy("Časovač tímu","Zmeniť úlohu","Zastaviť všetky","Exportovať do Excelu"),
        "hu" to Copy("Csapat időmérője","Feladat váltása","Összes leállítása","Exportálás Excelbe"),
        "ro" to Copy("Cronometru de echipă","Schimbă sarcina","Oprește toate","Exportă în Excel"),
        "bg" to Copy("Таймер на бригадата","Смени задачата","Спри всички","Експорт в Excel"),
        "hr" to Copy("Mjerač vremena ekipe","Promijeni zadatak","Zaustavi sve","Izvezi u Excel"),
        "sl" to Copy("Časovnik ekipe","Zamenjaj nalogo","Ustavi vse","Izvozi v Excel"),
        "el" to Copy("Χρονόμετρο συνεργείου","Αλλαγή εργασίας","Διακοπή όλων","Εξαγωγή στο Excel"),
        "uk" to Copy("Таймер бригади","Змінити завдання","Зупинити всі","Експорт в Excel"),
        "is" to Copy("Tímamælir vinnuhóps","Skipta um verk","Stöðva alla","Flytja út í Excel")
    )
    private data class Status(val running:String,val paused:String,val unsaved:String)
    private val statuses=mapOf(
        "en" to Status("Running","Paused","Not saved"),
        "fi" to Status("Käynnissä","Tauolla","Tallentamatta"),
        "ru" to Status("Работают","На паузе","Не сохранены"),
        "et" to Status("Töös","Pausil","Salvestamata"),
        "sv" to Status("Pågår","Pausade","Ej sparade"),
        "nb" to Status("Pågår","På pause","Ikke lagret"),
        "da" to Status("I gang","På pause","Ikke gemt"),
        "de" to Status("Laufen","Pausiert","Nicht gespeichert"),
        "fr" to Status("En cours","En pause","Non enregistrés"),
        "es" to Status("En marcha","En pausa","Sin guardar"),
        "it" to Status("In corso","In pausa","Non salvati"),
        "pl" to Status("W toku","Wstrzymane","Niezapisane"),
        "lt" to Status("Vyksta","Pristabdyta","Neišsaugota"),
        "lv" to Status("Darbojas","Pauzē","Nav saglabāts"),
        "nl" to Status("Actief","Gepauzeerd","Niet opgeslagen"),
        "pt" to Status("Em curso","Em pausa","Por guardar"),
        "cs" to Status("Běží","Pozastaveno","Neuloženo"),
        "sk" to Status("Bežia","Pozastavené","Neuložené"),
        "hu" to Status("Fut","Szünetel","Nincs mentve"),
        "ro" to Status("În curs","În pauză","Nesalvate"),
        "bg" to Status("Текат","На пауза","Незапазени"),
        "hr" to Status("Aktivni","Na pauzi","Nespremljeni"),
        "sl" to Status("V teku","Na premoru","Neshranjeni"),
        "el" to Status("Σε εξέλιξη","Σε παύση","Μη αποθηκευμένα"),
        "uk" to Status("Працюють","На паузі","Не збережені"),
        "is" to Status("Í gangi","Í hléi","Óvistað")
    )
    fun status(language:String,members:List<CrewMember>):String {
        val copy=statuses[language] ?: statuses.getValue("en")
        val paused=members.count{it.timer.paused}
        val unsaved=members.count{it.timer.stopped}
        val running=members.size-paused-unsaved
        return listOf(copy.running to running,copy.paused to paused,copy.unsaved to unsaved)
            .filter{it.second>0}.joinToString(" · "){(label,count)->"$label: $count"}
    }
    fun get(language:String):Copy=copies[language] ?: copies.getValue("en")
}
