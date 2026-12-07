package fi.vladi.tarkastussite

internal object SiteGuideLabels {
    internal data class Reminder(
        val title: String, val message: String, val open: String,
        val dontShowAgain: String, val proceed: String
    )

    private val reminders = mapOf(
        "bg" to Reminder("Прочетете ръководството за потребителя", "Прочетете внимателно инструкциите. Необходимо е време, за да се запознаете с функциите на приложението и да настроите приложението според нуждите си.", "Отваряне на ръководството", "Не показвай отново", "Продължаване"),
        "cs" to Reminder("Přečtěte si uživatelskou příručku", "Pečlivě si přečtěte pokyny. Seznámení s funkcemi aplikace a přizpůsobení nastavení vašim potřebám vyžaduje určitý čas.", "Otevřít uživatelskou příručku", "Znovu nezobrazovat", "Pokračovat"),
        "da" to Reminder("Læs brugervejledningen", "Læs vejledningen grundigt. Det tager lidt tid at lære appens funktioner at kende og tilpasse indstillingerne til dine behov.", "Åbn brugervejledningen", "Vis ikke igen", "Fortsæt"),
        "de" to Reminder("Bitte lesen Sie die Bedienungsanleitung", "Bitte lesen Sie die Anleitung sorgfältig. Es braucht etwas Zeit, um die Funktionen der App kennenzulernen und die Einstellungen an Ihre Bedürfnisse anzupassen.", "Bedienungsanleitung öffnen", "Nicht mehr anzeigen", "Weiter"),
        "el" to Reminder("Διαβάστε τον οδηγό χρήσης", "Διαβάστε προσεκτικά τις οδηγίες. Χρειάζεται χρόνος για να γνωρίσετε τις λειτουργίες της εφαρμογής και να προσαρμόσετε τις ρυθμίσεις στις ανάγκες σας.", "Άνοιγμα οδηγού χρήσης", "Να μην εμφανιστεί ξανά", "Συνέχεια"),
        "en" to Reminder("Please read the user guide", "Please take the time to read the instructions carefully. The application requires some time to become familiar with its features and configure it for your needs.", "Open user guide", "Don't show again", "Continue"),
        "es" to Reminder("Consulte el manual de usuario", "Lea atentamente las instrucciones. Se necesita algo de tiempo para conocer las funciones de la aplicación y adaptar la configuración a sus necesidades.", "Abrir el manual de usuario", "No volver a mostrar", "Continuar"),
        "et" to Reminder("Tutvu kasutusjuhendiga", "Palun loe kasutusjuhend hoolikalt läbi. Rakenduse võimalustega tutvumine ja seadistuste kohandamine oma vajadustele võtab veidi aega.", "Ava kasutusjuhend", "Ära kuva enam", "Jätka"),
        "fi" to Reminder("Tutustu käyttöohjeeseen", "Lue käyttöohje huolellisesti. Sovelluksen toimintoihin tutustuminen ja asetusten määrittäminen omiin tarpeisiin vievät jonkin verran aikaa.", "Avaa käyttöohje", "Älä näytä uudelleen", "Jatka"),
        "fr" to Reminder("Veuillez consulter le guide utilisateur", "Veuillez lire attentivement les instructions. Il faut un peu de temps pour découvrir les fonctionnalités de l’application et adapter les réglages à vos besoins.", "Ouvrir le guide utilisateur", "Ne plus afficher", "Continuer"),
        "hr" to Reminder("Pročitajte korisnički priručnik", "Pažljivo pročitajte upute. Potrebno je neko vrijeme za upoznavanje funkcija aplikacije i prilagodbu postavki vašim potrebama.", "Otvori korisnički priručnik", "Ne prikazuj ponovno", "Nastavi"),
        "hu" to Reminder("Olvassa el a használati útmutatót", "Kérjük, figyelmesen olvassa el az útmutatót. Az alkalmazás funkcióinak megismerése és a beállítások testreszabása időt igényel.", "Használati útmutató megnyitása", "Ne jelenjen meg újra", "Folytatás"),
        "is" to Reminder("Lestu notendahandbókina", "Lestu leiðbeiningarnar vandlega. Það tekur nokkurn tíma að kynnast eiginleikum forritsins og laga stillingarnar að þínum þörfum.", "Opna notendahandbók", "Ekki sýna aftur", "Halda áfram"),
        "it" to Reminder("Consulta il manuale utente", "Leggi attentamente le istruzioni. È necessario un po’ di tempo per conoscere le funzioni dell’applicazione e adattare le impostazioni alle tue esigenze.", "Apri il manuale utente", "Non mostrare più", "Continua"),
        "lt" to Reminder("Susipažinkite su naudojimo instrukcija", "Atidžiai perskaitykite naudojimo instrukciją. Norint susipažinti su programėlės funkcijomis ir pritaikyti nustatymus savo poreikiams, reikia šiek tiek laiko.", "Atverti naudojimo instrukciją", "Daugiau nerodyti", "Tęsti"),
        "lv" to Reminder("Iepazīstieties ar lietošanas instrukciju", "Lūdzu, rūpīgi izlasiet lietošanas instrukciju. Lai iepazītos ar lietotnes iespējām un pielāgotu iestatījumus savām vajadzībām, nepieciešams nedaudz laika.", "Atvērt lietošanas instrukciju", "Vairs nerādīt", "Turpināt"),
        "nb" to Reminder("Les brukerveiledningen", "Les veiledningen nøye. Det tar litt tid å bli kjent med appens funksjoner og tilpasse innstillingene til dine behov.", "Åpne brukerveiledningen", "Ikke vis igjen", "Fortsett"),
        "pl" to Reminder("Zapoznaj się z instrukcją obsługi", "Przeczytaj uważnie instrukcję. Poznanie funkcji aplikacji i dostosowanie ustawień do swoich potrzeb wymaga nieco czasu.", "Otwórz instrukcję obsługi", "Nie pokazuj ponownie", "Kontynuuj"),
        "pt" to Reminder("Leia o manual do utilizador", "Leia atentamente as instruções. É necessário algum tempo para conhecer as funcionalidades da aplicação e configurar as definições de acordo com as suas necessidades.", "Abrir manual do utilizador", "Não mostrar novamente", "Continuar"),
        "ro" to Reminder("Citiți ghidul utilizatorului", "Citiți cu atenție instrucțiunile. Este nevoie de timp pentru a vă familiariza cu funcțiile aplicației și a adapta setările nevoilor dumneavoastră.", "Deschideți ghidul utilizatorului", "Nu mai afișați", "Continuați"),
        "ru" to Reminder("Пожалуйста, ознакомьтесь с инструкцией", "Пожалуйста, внимательно ознакомьтесь с руководством пользователя. Программа требует некоторого времени для изучения её возможностей и настройки под ваши потребности.", "Открыть руководство", "Больше не показывать", "Продолжить"),
        "sk" to Reminder("Prečítajte si používateľskú príručku", "Pozorne si prečítajte pokyny. Oboznámenie sa s funkciami aplikácie a prispôsobenie nastavení vašim potrebám si vyžaduje určitý čas.", "Otvoriť používateľskú príručku", "Viac nezobrazovať", "Pokračovať"),
        "sl" to Reminder("Preberite uporabniški priročnik", "Pozorno preberite navodila. Za seznanitev s funkcijami aplikacije in prilagoditev nastavitev vašim potrebam je potreben čas.", "Odpri uporabniški priročnik", "Ne prikaži več", "Nadaljuj"),
        "sv" to Reminder("Läs användarhandboken", "Läs instruktionerna noggrant. Det tar lite tid att lära känna appens funktioner och anpassa inställningarna efter dina behov.", "Öppna användarhandboken", "Visa inte igen", "Fortsätt"),
        "uk" to Reminder("Прочитайте посібник користувача", "Уважно ознайомтеся з інструкціями. Потрібен час, щоб вивчити функції застосунку й налаштувати його відповідно до ваших потреб.", "Відкрити посібник користувача", "Більше не показувати", "Продовжити"),
    )

    fun reminder(language: String): Reminder = reminders[language] ?: reminders.getValue("en")
    fun complete(): Boolean = reminders.keys == Labels.names.keys && reminders.values.all {
        listOf(it.title, it.message, it.open, it.dontShowAgain, it.proceed).none(String::isBlank)
    }
}
