package fi.vladi.tarkastussite

internal object PdfLayoutLabels {
    // layout, company, registration code, registered address, left, right, top, bottom, first page, last page, all pages, photos per page, first and last
    private val rows=mapOf(
        "en" to "PDF layout|Company name|Registration code|Registered address|Left|Right|Top|Bottom|First page|Last page|All pages|Photos per page|First and last",
        "fi" to "PDF-asettelu|Yrityksen nimi|Y-tunnus|Yrityksen osoite|Vasen|Oikea|Ylhäällä|Alhaalla|Ensimmäinen sivu|Viimeinen sivu|Kaikki sivut|Kuvia sivulla|Ensimmäinen ja viimeinen",
        "ru" to "Оформление PDF|Название фирмы|Регистрационный код|Юридический адрес|Слева|Справа|Сверху|Снизу|Первая страница|Последняя страница|Все страницы|Фотографий на странице|Первая и последняя",
        "et" to "PDF-i kujundus|Ettevõtte nimi|Registrikood|Juriidiline aadress|Vasakul|Paremal|Ülal|All|Esimene leht|Viimane leht|Kõik lehed|Fotosid lehel|Esimene ja viimane",
        "sv" to "PDF-layout|Företagsnamn|Organisationsnummer|Registrerad adress|Vänster|Höger|Överst|Nederst|Första sidan|Sista sidan|Alla sidor|Foton per sida|Första och sista",
        "nb" to "PDF-oppsett|Firmanavn|Organisasjonsnummer|Registrert adresse|Venstre|Høyre|Øverst|Nederst|Første side|Siste side|Alle sider|Bilder per side|Første og siste",
        "da" to "PDF-layout|Firmanavn|Registreringsnummer|Registreret adresse|Venstre|Højre|Øverst|Nederst|Første side|Sidste side|Alle sider|Fotos pr. side|Første og sidste",
        "de" to "PDF-Layout|Firmenname|Registernummer|Geschäftsanschrift|Links|Rechts|Oben|Unten|Erste Seite|Letzte Seite|Alle Seiten|Fotos pro Seite|Erste und letzte",
        "fr" to "Mise en page PDF|Nom de société|Numéro d’immatriculation|Adresse du siège|Gauche|Droite|Haut|Bas|Première page|Dernière page|Toutes les pages|Photos par page|Première et dernière",
        "es" to "Diseño PDF|Nombre de empresa|Número de registro|Domicilio social|Izquierda|Derecha|Arriba|Abajo|Primera página|Última página|Todas las páginas|Fotos por página|Primera y última",
        "it" to "Impaginazione PDF|Ragione sociale|Numero di registrazione|Sede legale|Sinistra|Destra|Alto|Basso|Prima pagina|Ultima pagina|Tutte le pagine|Foto per pagina|Prima e ultima",
        "pl" to "Układ PDF|Nazwa firmy|Numer rejestracyjny|Adres siedziby|Lewo|Prawo|Góra|Dół|Pierwsza strona|Ostatnia strona|Wszystkie strony|Zdjęcia na stronę|Pierwsza i ostatnia",
        "lt" to "PDF maketas|Įmonės pavadinimas|Registracijos kodas|Registracijos adresas|Kairėje|Dešinėje|Viršuje|Apačioje|Pirmas puslapis|Paskutinis puslapis|Visi puslapiai|Nuotraukos puslapyje|Pirmas ir paskutinis",
        "lv" to "PDF izkārtojums|Uzņēmuma nosaukums|Reģistrācijas numurs|Juridiskā adrese|Pa kreisi|Pa labi|Augšā|Apakšā|Pirmā lapa|Pēdējā lapa|Visas lapas|Fotoattēli lapā|Pirmā un pēdējā",
        "pt" to "Layout PDF|Nome da empresa|Número de registo|Sede social|Esquerda|Direita|Topo|Fundo|Primeira página|Última página|Todas as páginas|Fotos por página|Primeira e última",
        "cs" to "Rozvržení PDF|Název firmy|Registrační číslo|Sídlo firmy|Vlevo|Vpravo|Nahoře|Dole|První strana|Poslední strana|Všechny strany|Fotografie na stranu|První a poslední",
        "sk" to "Rozloženie PDF|Názov firmy|Registračné číslo|Sídlo firmy|Vľavo|Vpravo|Hore|Dole|Prvá strana|Posledná strana|Všetky strany|Fotografie na stranu|Prvá a posledná",
        "hu" to "PDF-elrendezés|Cégnév|Nyilvántartási szám|Székhely|Balra|Jobbra|Felül|Alul|Első oldal|Utolsó oldal|Minden oldal|Fotók oldalanként|Első és utolsó",
        "ro" to "Aspect PDF|Denumirea firmei|Cod de înregistrare|Sediu social|Stânga|Dreapta|Sus|Jos|Prima pagină|Ultima pagină|Toate paginile|Fotografii pe pagină|Prima și ultima",
        "bg" to "Оформление на PDF|Име на фирмата|Регистрационен код|Адрес на управление|Вляво|Вдясно|Горе|Долу|Първа страница|Последна страница|Всички страници|Снимки на страница|Първа и последна",
        "hr" to "Izgled PDF-a|Naziv tvrtke|Registracijski broj|Sjedište tvrtke|Lijevo|Desno|Gore|Dolje|Prva stranica|Zadnja stranica|Sve stranice|Fotografije po stranici|Prva i zadnja",
        "sl" to "Postavitev PDF|Naziv podjetja|Registrska številka|Sedež podjetja|Levo|Desno|Zgoraj|Spodaj|Prva stran|Zadnja stran|Vse strani|Fotografije na stran|Prva in zadnja",
        "el" to "Διάταξη PDF|Επωνυμία εταιρείας|Αριθμός μητρώου|Έδρα εταιρείας|Αριστερά|Δεξιά|Πάνω|Κάτω|Πρώτη σελίδα|Τελευταία σελίδα|Όλες οι σελίδες|Φωτογραφίες ανά σελίδα|Πρώτη και τελευταία",
        "uk" to "Оформлення PDF|Назва компанії|Реєстраційний код|Юридична адреса|Ліворуч|Праворуч|Зверху|Знизу|Перша сторінка|Остання сторінка|Усі сторінки|Фотографій на сторінці|Перша й остання",
        "is" to "PDF-útlit|Heiti fyrirtækis|Skráningarnúmer|Lögheimili|Vinstri|Hægri|Efst|Neðst|Fyrsta síða|Síðasta síða|Allar síður|Myndir á síðu|Fyrsta og síðasta"
    )
    fun get(language:String,index:Int)=(rows[language] ?: rows.getValue("en")).split('|')[index]
    fun complete()=rows.keys==Labels.names.keys && rows.values.all{it.split('|').size==13}
}
