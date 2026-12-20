package fi.vladi.tarkastussite

internal object SiteOfflineLabels {
    data class Copy(val title: String, val note: String, val retry: String, val learn: String, val benefit: String, val back: String, val network: String, val subscription: String)
    private fun row(s: String) = s.split('|').let { require(it.size == 8); Copy(it[0],it[1],it[2],it[3],it[4],it[5],it[6],it[7]) }
    private val rows = mapOf(
        "en" to row("No internet connection|The free version requires an internet connection. Offline work is available with Premium.|Check again|Learn about Premium|Work without an internet connection|Back|Connection settings|Manage subscription"),
        "fi" to row("Ei internetyhteyttä|Maksuton versio vaatii internetyhteyden. Premiumilla voit työskennellä ilman verkkoyhteyttä.|Tarkista uudelleen|Tietoa Premiumista|Työskentely ilman internetyhteyttä|Takaisin|Yhteysasetukset|Hallitse tilausta"),
        "ru" to row("Нет подключения к интернету|Для работы в бесплатной версии необходимо подключение к интернету. Автономная работа доступна с подпиской Premium.|Повторить проверку|Узнать о Premium|Работа без подключения к интернету|Назад|Настройки подключения|Управление подпиской"),
        "et" to row("Internetiühendus puudub|Tasuta versioon vajab internetiühendust. Võrguta töötamine on saadaval Premiumiga.|Kontrolli uuesti|Teave Premiumi kohta|Töö ilma internetiühenduseta|Tagasi|Ühenduse seaded|Halda tellimust"),
        "sv" to row("Ingen internetanslutning|Gratisversionen kräver internetanslutning. Med Premium kan du arbeta offline.|Kontrollera igen|Läs om Premium|Arbeta utan internetanslutning|Tillbaka|Anslutningsinställningar|Hantera prenumeration"),
        "no" to row("Ingen internettilkobling|Gratisversjonen krever internettilkobling. Med Premium kan du arbeide frakoblet.|Sjekk på nytt|Les om Premium|Arbeid uten internettilkobling|Tilbake|Tilkoblingsinnstillinger|Administrer abonnement"),
        "da" to row("Ingen internetforbindelse|Gratisversionen kræver internetforbindelse. Med Premium kan du arbejde offline.|Kontrollér igen|Læs om Premium|Arbejd uden internetforbindelse|Tilbage|Forbindelsesindstillinger|Administrer abonnement"),
        "de" to row("Keine Internetverbindung|Die kostenlose Version benötigt eine Internetverbindung. Mit Premium können Sie offline arbeiten.|Erneut prüfen|Mehr über Premium|Arbeiten ohne Internetverbindung|Zurück|Verbindungseinstellungen|Abo verwalten"),
        "fr" to row("Pas de connexion Internet|La version gratuite nécessite une connexion Internet. Premium permet de travailler hors ligne.|Vérifier à nouveau|Découvrir Premium|Travailler sans connexion Internet|Retour|Paramètres de connexion|Gérer l’abonnement"),
        "es" to row("Sin conexión a Internet|La versión gratuita requiere conexión a Internet. Con Premium puedes trabajar sin conexión.|Volver a comprobar|Más sobre Premium|Trabajar sin conexión a Internet|Volver|Ajustes de conexión|Gestionar suscripción"),
        "it" to row("Nessuna connessione a Internet|La versione gratuita richiede una connessione a Internet. Premium consente di lavorare offline.|Controlla di nuovo|Scopri Premium|Lavorare senza connessione a Internet|Indietro|Impostazioni di connessione|Gestisci abbonamento"),
        "pl" to row("Brak połączenia z internetem|Wersja bezpłatna wymaga połączenia z internetem. Praca offline jest dostępna z Premium.|Sprawdź ponownie|Dowiedz się o Premium|Praca bez połączenia z internetem|Wstecz|Ustawienia połączenia|Zarządzaj subskrypcją"),
        "lt" to row("Nėra interneto ryšio|Nemokamai versijai reikalingas interneto ryšys. Su Premium galima dirbti neprisijungus.|Tikrinti dar kartą|Sužinoti apie Premium|Darbas be interneto ryšio|Atgal|Ryšio nustatymai|Tvarkyti prenumeratą"),
        "lv" to row("Nav interneta savienojuma|Bezmaksas versijai vajadzīgs interneta savienojums. Darbs bezsaistē ir pieejams ar Premium.|Pārbaudīt vēlreiz|Uzzināt par Premium|Darbs bez interneta savienojuma|Atpakaļ|Savienojuma iestatījumi|Pārvaldīt abonementu"),
        "is" to row("Engin nettenging|Ókeypis útgáfan krefst nettengingar. Með Premium geturðu unnið án nettengingar.|Athuga aftur|Kynna sér Premium|Vinna án nettengingar|Til baka|Tengistillingar|Stjórna áskrift"),
        "pt" to row("Sem ligação à Internet|A versão gratuita requer uma ligação à Internet. Com Premium pode trabalhar offline.|Verificar novamente|Saber mais sobre Premium|Trabalhar sem ligação à Internet|Voltar|Definições de ligação|Gerir subscrição"),
        "cs" to row("Bez připojení k internetu|Bezplatná verze vyžaduje připojení k internetu. S Premium lze pracovat offline.|Zkontrolovat znovu|Zjistit více o Premium|Práce bez připojení k internetu|Zpět|Nastavení připojení|Spravovat předplatné"),
        "sk" to row("Bez pripojenia na internet|Bezplatná verzia vyžaduje pripojenie na internet. S Premium môžete pracovať offline.|Skontrolovať znova|Viac o Premium|Práca bez pripojenia na internet|Späť|Nastavenia pripojenia|Spravovať predplatné"),
        "hu" to row("Nincs internetkapcsolat|Az ingyenes verzió internetkapcsolatot igényel. Premiummal internet nélkül is dolgozhat.|Újraellenőrzés|További információ a Premiumról|Munka internetkapcsolat nélkül|Vissza|Kapcsolati beállítások|Előfizetés kezelése"),
        "ro" to row("Nu există conexiune la internet|Versiunea gratuită necesită o conexiune la internet. Cu Premium puteți lucra offline.|Verifică din nou|Află mai multe despre Premium|Lucru fără conexiune la internet|Înapoi|Setări de conectare|Gestionează abonamentul"),
        "bg" to row("Няма връзка с интернет|Безплатната версия изисква интернет връзка. Работа офлайн е достъпна с Premium.|Провери отново|Научи за Premium|Работа без интернет връзка|Назад|Настройки на връзката|Управление на абонамента"),
        "hr" to row("Nema internetske veze|Besplatna verzija zahtijeva internetsku vezu. Uz Premium možete raditi izvan mreže.|Provjeri ponovno|Saznaj više o Premiumu|Rad bez internetske veze|Natrag|Postavke veze|Upravljanje pretplatom"),
        "sl" to row("Ni internetne povezave|Brezplačna različica zahteva internetno povezavo. Delo brez povezave je na voljo s Premiumom.|Preveri znova|Več o Premiumu|Delo brez internetne povezave|Nazaj|Nastavitve povezave|Upravljaj naročnino"),
        "el" to row("Δεν υπάρχει σύνδεση στο διαδίκτυο|Η δωρεάν έκδοση απαιτεί σύνδεση στο διαδίκτυο. Με το Premium μπορείτε να εργάζεστε εκτός σύνδεσης.|Έλεγχος ξανά|Μάθετε για το Premium|Εργασία χωρίς σύνδεση στο διαδίκτυο|Πίσω|Ρυθμίσεις σύνδεσης|Διαχείριση συνδρομής"),
        "uk" to row("Немає підключення до інтернету|Для роботи в безплатній версії потрібне підключення до інтернету. Автономна робота доступна з Premium.|Перевірити знову|Дізнатися про Premium|Робота без підключення до інтернету|Назад|Налаштування підключення|Керувати підпискою")
    )
    fun get(language: String): Copy = rows[if(language == "nb") "no" else language] ?: rows.getValue("en")
    fun languages(): Set<String> = rows.keys
}
