package fi.vladi.tarkastussite

internal object CrewTimerLabels {
    data class Copy(val title:String,val changeTask:String,val stopAll:String)
    private val copies=mapOf(
        "en" to Copy("Crew timer","Change task","Stop all"),
        "fi" to Copy("Työryhmän ajastin","Vaihda tehtävää","Pysäytä kaikki"),
        "ru" to Copy("Таймер бригады","Сменить задачу","Остановить все"),
        "et" to Copy("Brigaadi taimer","Vaheta ülesannet","Peata kõik"),
        "sv" to Copy("Arbetslagets timer","Byt uppgift","Stoppa alla"),
        "nb" to Copy("Arbeidslagets timer","Bytt oppgave","Stopp alle"),
        "da" to Copy("Holdets timer","Skift opgave","Stop alle"),
        "de" to Copy("Team-Timer","Aufgabe wechseln","Alle stoppen"),
        "fr" to Copy("Minuteur d’équipe","Changer de tâche","Tout arrêter"),
        "es" to Copy("Temporizador de equipo","Cambiar de tarea","Detener todos"),
        "it" to Copy("Timer della squadra","Cambia attività","Ferma tutti"),
        "pl" to Copy("Licznik czasu brygady","Zmień zadanie","Zatrzymaj wszystkie"),
        "lt" to Copy("Komandos laikmatis","Keisti užduotį","Sustabdyti visus"),
        "lv" to Copy("Brigādes taimeris","Mainīt uzdevumu","Apturēt visus"),
        "nl" to Copy("Ploegtimer","Taak wijzigen","Alles stoppen"),
        "pt" to Copy("Temporizador da equipa","Mudar de tarefa","Parar todos"),
        "cs" to Copy("Časovač týmu","Změnit úkol","Zastavit všechny"),
        "sk" to Copy("Časovač tímu","Zmeniť úlohu","Zastaviť všetky"),
        "hu" to Copy("Csapat időmérője","Feladat váltása","Összes leállítása"),
        "ro" to Copy("Cronometru de echipă","Schimbă sarcina","Oprește toate"),
        "bg" to Copy("Таймер на бригадата","Смени задачата","Спри всички"),
        "hr" to Copy("Mjerač vremena ekipe","Promijeni zadatak","Zaustavi sve"),
        "sl" to Copy("Časovnik ekipe","Zamenjaj nalogo","Ustavi vse"),
        "el" to Copy("Χρονόμετρο συνεργείου","Αλλαγή εργασίας","Διακοπή όλων"),
        "uk" to Copy("Таймер бригади","Змінити завдання","Зупинити всі"),
        "is" to Copy("Tímamælir vinnuhóps","Skipta um verk","Stöðva alla")
    )
    fun get(language:String):Copy=copies[language] ?: copies.getValue("en")
}
