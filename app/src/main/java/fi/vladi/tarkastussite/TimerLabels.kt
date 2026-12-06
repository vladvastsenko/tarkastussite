package fi.vladi.tarkastussite

internal object TimerLabels{
    private val rows=mapOf(
        "en" to listOf("Shift timer","Start","Pause","Resume","Finish","Review shift","Timer cannot be converted to one shift. Enter the time manually."),
        "fi" to listOf("Työaika-ajastin","Aloita","Tauko","Jatka","Lopeta","Tarkista työvuoro","Ajastinta ei voi muuntaa yhdeksi työvuoroksi. Syötä aika käsin."),
        "sv" to listOf("Tidtagare för arbetspass","Starta","Pausa","Fortsätt","Avsluta","Granska arbetspass","Tidtagningen kan inte omvandlas till ett arbetspass. Ange tiden manuellt."),
        "nb" to listOf("Arbeidstimer","Start","Pause","Fortsett","Avslutt","Kontroller skift","Tidtakeren kan ikke konverteres til ett skift. Legg inn tiden manuelt."),
        "da" to listOf("Arbejdstimer","Start","Pause","Fortsæt","Afslut","Kontrollér vagt","Timeren kan ikke omdannes til én vagt. Indtast tiden manuelt."),
        "et" to listOf("Tööaja taimer","Alusta","Paus","Jätka","Lõpeta","Kontrolli vahetust","Taimerit ei saa teisendada üheks vahetuseks. Sisesta aeg käsitsi."),
        "lv" to listOf("Darba laika taimeris","Sākt","Pauze","Turpināt","Beigt","Pārbaudīt maiņu","Taimeri nevar pārvērst vienā maiņā. Ievadiet laiku manuāli."),
        "lt" to listOf("Darbo laiko laikmatis","Pradėti","Pauzė","Tęsti","Baigti","Peržiūrėti pamainą","Laikmačio negalima paversti viena pamaina. Įveskite laiką rankiniu būdu."),
        "ru" to listOf("Таймер смены","Начать","Пауза","Продолжить","Завершить","Проверить смену","Таймер нельзя преобразовать в одну смену. Введите время вручную."),
        "fr" to listOf("Minuteur de travail","Démarrer","Pause","Reprendre","Terminer","Vérifier la journée","Impossible de convertir le minuteur en une seule journée. Saisissez les heures manuellement."),
        "es" to listOf("Temporizador de turno","Iniciar","Pausa","Reanudar","Finalizar","Revisar turno","No se puede convertir el temporizador en un solo turno. Introduzca las horas manualmente."),
        "it" to listOf("Timer del turno","Avvia","Pausa","Riprendi","Termina","Verifica turno","Impossibile convertire il timer in un singolo turno. Inserisci l’orario manualmente."),
        "de" to listOf("Arbeitszeittimer","Starten","Pause","Fortsetzen","Beenden","Schicht prüfen","Der Timer kann nicht in eine Schicht umgewandelt werden. Zeit manuell eingeben."),
        "pl" to listOf("Licznik czasu pracy","Rozpocznij","Pauza","Wznów","Zakończ","Sprawdź zmianę","Nie można przekształcić licznika w jedną zmianę. Wprowadź czas ręcznie."),
        "pt" to listOf("Temporizador de turno","Iniciar","Pausa","Retomar","Terminar","Rever turno","Não é possível converter o temporizador num único turno. Introduza as horas manualmente."),
        "cs" to listOf("Časovač směny","Spustit","Pauza","Pokračovat","Ukončit","Zkontrolovat směnu","Časovač nelze převést na jednu směnu. Zadejte čas ručně."),
        "ro" to listOf("Cronometru de lucru","Pornește","Pauză","Continuă","Încheie","Verifică tura","Cronometrul nu poate fi convertit într-o singură tură. Introduceți timpul manual."),
        "hu" to listOf("Munkaidő-időzítő","Indítás","Szünet","Folytatás","Befejezés","Műszak ellenőrzése","Az időzítő nem alakítható egy műszakká. Adja meg az időt kézzel."),
        "el" to listOf("Χρονόμετρο βάρδιας","Έναρξη","Παύση","Συνέχεια","Λήξη","Έλεγχος βάρδιας","Το χρονόμετρο δεν μετατρέπεται σε μία βάρδια. Εισαγάγετε τον χρόνο χειροκίνητα."),
        "sk" to listOf("Časovač zmeny","Spustiť","Pauza","Pokračovať","Ukončiť","Skontrolovať zmenu","Časovač nemožno previesť na jednu zmenu. Zadajte čas ručne."),
        "bg" to listOf("Таймер на смяната","Старт","Пауза","Продължи","Приключи","Провери смяната","Таймерът не може да се преобразува в една смяна. Въведете времето ръчно."),
        "hr" to listOf("Mjerač radnog vremena","Pokreni","Pauza","Nastavi","Završi","Provjeri smjenu","Mjerač se ne može pretvoriti u jednu smjenu. Unesite vrijeme ručno."),
        "sl" to listOf("Časovnik izmene","Začni","Premor","Nadaljuj","Končaj","Preveri izmeno","Časovnika ni mogoče pretvoriti v eno izmeno. Vnesite čas ročno."),
        "uk" to listOf("Таймер зміни","Почати","Пауза","Продовжити","Завершити","Перевірити зміну","Таймер не можна перетворити на одну зміну. Введіть час вручну."),
        "is" to listOf("Vinnutímamælir","Byrja","Hlé","Halda áfram","Ljúka","Yfirfara vakt","Ekki er hægt að breyta mælinum í eina vakt. Sláðu tímann inn handvirkt.")
    )
    fun text(language:String,key:Int)=(rows[language] ?: rows.getValue("en"))[key]
    fun complete()=rows.keys==Labels.names.keys && rows.values.all{it.size==7 && it.all(String::isNotBlank)}
}
