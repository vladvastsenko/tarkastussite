package fi.vladi.tarkastussite

internal object DriveWorkspaceLabels {
    internal data class Text(
        val chooseFolder: String, val changeFolder: String, val sendProject: String,
        val receiveProject: String, val sharedPdfs: String, val advanced: String,
        val scope: String, val sent: String, val received: String
    )

    private val rows = mapOf(
        "en" to Text("Choose folder", "Change folder", "Send project", "Get project", "Shared PDFs", "Advanced", "Transfer project and client details or selected PDFs when you choose. This is not a full backup.", "Project sent", "Project received"),
        "fi" to Text("Valitse kansio", "Vaihda kansiota", "Lähetä kohde", "Hae kohde", "Jaetut PDF-tiedostot", "Lisäasetukset", "Siirrä kohteen ja asiakkaan tiedot tai valitut PDF-tiedostot. Tämä ei ole täydellinen varmuuskopio.", "Kohde lähetetty", "Kohde vastaanotettu"),
        "sv" to Text("Välj mapp", "Byt mapp", "Skicka projekt", "Hämta projekt", "Delade PDF-filer", "Avancerat", "Överför projekt- och kunduppgifter eller valda PDF-filer. Det här är ingen fullständig säkerhetskopia.", "Projekt skickat", "Projekt hämtat"),
        "nb" to Text("Velg mappe", "Bytt mappe", "Send prosjekt", "Hent prosjekt", "Delte PDF-filer", "Avansert", "Overfør prosjekt- og kundeopplysninger eller utvalgte PDF-filer. Dette er ikke en full sikkerhetskopi.", "Prosjekt sendt", "Prosjekt hentet"),
        "da" to Text("Vælg mappe", "Skift mappe", "Send projekt", "Hent projekt", "Delte PDF-filer", "Avanceret", "Overfør projekt- og kundeoplysninger eller valgte PDF-filer. Dette er ikke en fuld sikkerhedskopi.", "Projekt sendt", "Projekt hentet"),
        "et" to Text("Vali kaust", "Muuda kausta", "Saada objekt", "Too objekt", "Jagatud PDF-failid", "Täpsemad seaded", "Edasta objekti ja kliendi andmed või valitud PDF-failid. See ei ole täielik varukoopia.", "Objekt saadetud", "Objekt vastu võetud"),
        "lv" to Text("Atlasīt mapi", "Mainīt mapi", "Nosūtīt objektu", "Saņemt objektu", "Kopīgotie PDF faili", "Papildu iestatījumi", "Pārsūtiet objekta un klienta datus vai atlasītos PDF failus. Šī nav pilna dublējumkopija.", "Objekts nosūtīts", "Objekts saņemts"),
        "lt" to Text("Pasirinkti aplanką", "Keisti aplanką", "Siųsti objektą", "Gauti objektą", "Bendrinami PDF failai", "Išplėstiniai nustatymai", "Perkelkite objekto ir kliento duomenis arba pasirinktus PDF failus. Tai nėra visa atsarginė kopija.", "Objektas išsiųstas", "Objektas gautas"),
        "ru" to Text("Выбрать папку", "Сменить папку", "Отправить объект", "Получить объект", "Общие PDF", "Дополнительные настройки", "Можно передать сведения об объекте и клиенте или выбранные PDF. Полная резервная копия создаётся отдельно.", "Объект отправлен", "Объект получен"),
        "fr" to Text("Choisir un dossier", "Changer de dossier", "Envoyer un chantier", "Récupérer un chantier", "PDF partagés", "Options avancées", "Transférez les informations du chantier et du client ou les PDF sélectionnés. Ce n’est pas une sauvegarde complète.", "Chantier envoyé", "Chantier récupéré"),
        "es" to Text("Elegir carpeta", "Cambiar carpeta", "Enviar obra", "Recibir obra", "PDF compartidos", "Avanzado", "Transfiere los datos de la obra y del cliente o los PDF seleccionados. No es una copia de seguridad completa.", "Obra enviada", "Obra recibida"),
        "it" to Text("Scegli cartella", "Cambia cartella", "Invia cantiere", "Ricevi cantiere", "PDF condivisi", "Opzioni avanzate", "Trasferisci i dati del cantiere e del cliente o i PDF selezionati. Non è un backup completo.", "Cantiere inviato", "Cantiere ricevuto"),
        "de" to Text("Ordner auswählen", "Ordner ändern", "Projekt senden", "Projekt abrufen", "Freigegebene PDFs", "Erweitert", "Übertragen Sie Projekt- und Kundendaten oder ausgewählte PDFs. Dies ist keine vollständige Sicherung.", "Projekt gesendet", "Projekt abgerufen"),
        "pl" to Text("Wybierz folder", "Zmień folder", "Wyślij obiekt", "Pobierz obiekt", "Udostępnione pliki PDF", "Ustawienia zaawansowane", "Przenieś dane obiektu i klienta lub wybrane pliki PDF. To nie jest pełna kopia zapasowa.", "Obiekt wysłany", "Obiekt pobrany"),
        "pt" to Text("Escolher pasta", "Alterar pasta", "Enviar obra", "Receber obra", "PDF partilhados", "Opções avançadas", "Transfira os dados da obra e do cliente ou os PDF selecionados. Não é uma cópia de segurança completa.", "Obra enviada", "Obra recebida"),
        "cs" to Text("Vybrat složku", "Změnit složku", "Odeslat stavbu", "Přijmout stavbu", "Sdílené soubory PDF", "Pokročilé", "Přeneste údaje o stavbě a zákazníkovi nebo vybrané soubory PDF. Nejde o úplnou zálohu.", "Stavba odeslána", "Stavba přijata"),
        "ro" to Text("Alege dosarul", "Schimbă dosarul", "Trimite șantierul", "Primește șantierul", "Fișiere PDF partajate", "Setări avansate", "Transferă datele despre șantier și client sau fișierele PDF selectate. Nu este o copie de rezervă completă.", "Șantier trimis", "Șantier primit"),
        "hu" to Text("Mappa kiválasztása", "Mappa váltása", "Projekt küldése", "Projekt fogadása", "Megosztott PDF-ek", "Speciális beállítások", "A projekt és az ügyfél adatai vagy a kijelölt PDF-ek vihetők át. Ez nem teljes biztonsági mentés.", "Projekt elküldve", "Projekt fogadva"),
        "el" to Text("Επιλογή φακέλου", "Αλλαγή φακέλου", "Αποστολή έργου", "Λήψη έργου", "Κοινόχρηστα PDF", "Σύνθετες ρυθμίσεις", "Μεταφέρετε στοιχεία έργου και πελάτη ή επιλεγμένα PDF. Δεν είναι πλήρες αντίγραφο ασφαλείας.", "Το έργο στάλθηκε", "Το έργο ελήφθη"),
        "sk" to Text("Vybrať priečinok", "Zmeniť priečinok", "Odoslať stavbu", "Prijať stavbu", "Zdieľané súbory PDF", "Rozšírené", "Preneste údaje o stavbe a zákazníkovi alebo vybrané súbory PDF. Nejde o úplnú zálohu.", "Stavba odoslaná", "Stavba prijatá"),
        "bg" to Text("Избор на папка", "Смяна на папката", "Изпращане на обект", "Получаване на обект", "Споделени PDF файлове", "Разширени настройки", "Прехвърлете данните за обекта и клиента или избрани PDF файлове. Това не е пълно резервно копие.", "Обектът е изпратен", "Обектът е получен"),
        "hr" to Text("Odaberi mapu", "Promijeni mapu", "Pošalji projekt", "Preuzmi projekt", "Dijeljeni PDF-ovi", "Napredno", "Prenesite podatke o projektu i klijentu ili odabrane PDF-ove. Ovo nije potpuna sigurnosna kopija.", "Projekt je poslan", "Projekt je preuzet"),
        "sl" to Text("Izberi mapo", "Zamenjaj mapo", "Pošlji objekt", "Prevzemi objekt", "PDF-i v skupni rabi", "Napredne nastavitve", "Prenesite podatke o objektu in stranki ali izbrane PDF-je. To ni popolna varnostna kopija.", "Objekt je poslan", "Objekt je prejet"),
        "uk" to Text("Вибрати папку", "Змінити папку", "Надіслати об’єкт", "Отримати об’єкт", "Спільні PDF", "Додаткові налаштування", "Передавайте дані об’єкта й клієнта або вибрані PDF. Повну резервну копію створюють окремо.", "Об’єкт надіслано", "Об’єкт отримано"),
        "is" to Text("Velja möppu", "Skipta um möppu", "Senda verkefni", "Sækja verkefni", "Samnýtt PDF-skjöl", "Ítarlegar stillingar", "Flyttu upplýsingar um verkefnið og viðskiptavininn eða valin PDF-skjöl. Þetta er ekki fullt öryggisafrit.", "Verkefni sent", "Verkefni sótt")
    )

    fun get(language: String): Text = rows[language] ?: rows.getValue("en")
    fun complete(): Boolean = rows.keys == Labels.names.keys && rows.values.all {
        listOf(it.chooseFolder, it.changeFolder, it.sendProject, it.receiveProject, it.sharedPdfs,
            it.advanced, it.scope, it.sent, it.received).all(String::isNotBlank)
    }
}
