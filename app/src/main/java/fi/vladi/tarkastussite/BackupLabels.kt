package fi.vladi.tarkastussite

internal object BackupLabels {
    private val rows=mapOf(
        "en" to listOf("Create encrypted backup","Use at least 12 characters. Keep the password safe: it cannot be recovered.","Repeat password","Backup saved"),
        "fi" to listOf("Luo salattu varmuuskopio","Käytä vähintään 12 merkkiä. Säilytä salasana turvallisesti: sitä ei voi palauttaa.","Toista salasana","Varmuuskopio tallennettu"),
        "sv" to listOf("Skapa krypterad säkerhetskopia","Använd minst 12 tecken. Förvara lösenordet säkert: det kan inte återställas.","Upprepa lösenord","Säkerhetskopian sparad"),
        "nb" to listOf("Opprett kryptert sikkerhetskopi","Bruk minst 12 tegn. Oppbevar passordet trygt: det kan ikke gjenopprettes.","Gjenta passordet","Sikkerhetskopien er lagret"),
        "da" to listOf("Opret krypteret sikkerhedskopi","Brug mindst 12 tegn. Opbevar adgangskoden sikkert: den kan ikke gendannes.","Gentag adgangskoden","Sikkerhedskopien er gemt"),
        "et" to listOf("Loo krüpteeritud varukoopia","Kasuta vähemalt 12 märki. Hoia parooli turvaliselt: seda ei saa taastada.","Korda parooli","Varukoopia salvestatud"),
        "lv" to listOf("Izveidot šifrētu dublējumu","Izmantojiet vismaz 12 rakstzīmes. Glabājiet paroli droši: to nevar atjaunot.","Atkārtojiet paroli","Dublējums saglabāts"),
        "lt" to listOf("Kurti šifruotą atsarginę kopiją","Naudokite bent 12 simbolių. Saugokite slaptažodį: jo atkurti negalima.","Pakartokite slaptažodį","Atsarginė kopija išsaugota"),
        "ru" to listOf("Создать зашифрованную копию","Используйте не менее 12 символов. Сохраните пароль в безопасном месте: восстановить его невозможно.","Повторите пароль","Резервная копия сохранена"),
        "fr" to listOf("Créer une sauvegarde chiffrée","Utilisez au moins 12 caractères. Conservez le mot de passe en lieu sûr : il ne peut pas être récupéré.","Répéter le mot de passe","Sauvegarde enregistrée"),
        "es" to listOf("Crear copia cifrada","Usa al menos 12 caracteres. Guarda la contraseña en un lugar seguro: no se puede recuperar.","Repetir contraseña","Copia guardada"),
        "it" to listOf("Crea backup cifrato","Usa almeno 12 caratteri. Conserva la password al sicuro: non può essere recuperata.","Ripeti password","Backup salvato"),
        "de" to listOf("Verschlüsseltes Backup erstellen","Verwenden Sie mindestens 12 Zeichen. Bewahren Sie das Passwort sicher auf: Es kann nicht wiederhergestellt werden.","Passwort wiederholen","Backup gespeichert"),
        "pl" to listOf("Utwórz zaszyfrowaną kopię","Użyj co najmniej 12 znaków. Zachowaj hasło w bezpiecznym miejscu: nie można go odzyskać.","Powtórz hasło","Kopia zapisana"),
        "pt" to listOf("Criar cópia cifrada","Use pelo menos 12 caracteres. Guarde a palavra-passe em segurança: não pode ser recuperada.","Repetir palavra-passe","Cópia guardada"),
        "cs" to listOf("Vytvořit šifrovanou zálohu","Použijte alespoň 12 znaků. Heslo bezpečně uschovejte: nelze je obnovit.","Zopakujte heslo","Záloha uložena"),
        "ro" to listOf("Creează o copie criptată","Folosește cel puțin 12 caractere. Păstrează parola în siguranță: nu poate fi recuperată.","Repetă parola","Copie salvată"),
        "hu" to listOf("Titkosított biztonsági mentés","Használjon legalább 12 karaktert. Őrizze meg a jelszót: nem állítható helyre.","Jelszó ismétlése","Biztonsági mentés elmentve"),
        "el" to listOf("Δημιουργία κρυπτογραφημένου αντιγράφου","Χρησιμοποιήστε τουλάχιστον 12 χαρακτήρες. Φυλάξτε τον κωδικό με ασφάλεια: δεν ανακτάται.","Επανάληψη κωδικού","Το αντίγραφο αποθηκεύτηκε"),
        "sk" to listOf("Vytvoriť šifrovanú zálohu","Použite aspoň 12 znakov. Heslo bezpečne uschovajte: nedá sa obnoviť.","Zopakujte heslo","Záloha uložená"),
        "bg" to listOf("Създаване на шифровано копие","Използвайте поне 12 знака. Пазете паролата: тя не може да бъде възстановена.","Повторете паролата","Копието е запазено"),
        "hr" to listOf("Izradi šifriranu sigurnosnu kopiju","Upotrijebite najmanje 12 znakova. Čuvajte lozinku na sigurnom: ne može se obnoviti.","Ponovite lozinku","Sigurnosna kopija spremljena"),
        "sl" to listOf("Ustvari šifrirano varnostno kopijo","Uporabite vsaj 12 znakov. Geslo varno shranite: ni ga mogoče obnoviti.","Ponovite geslo","Varnostna kopija shranjena"),
        "uk" to listOf("Створити зашифровану копію","Використайте щонайменше 12 символів. Збережіть пароль у безпечному місці: його неможливо відновити.","Повторіть пароль","Резервну копію збережено"),
        "is" to listOf("Búa til dulkóðað afrit","Notaðu að minnsta kosti 12 stafi. Geymdu lykilorðið örugglega: ekki er hægt að endurheimta það.","Endurtaktu lykilorð","Afrit vistað")
    )
    fun text(language:String,key:Int)=(rows[language] ?: rows.getValue("en"))[key]
    fun complete()=rows.keys==Labels.names.keys && rows.values.all{it.size==4 && it.all(String::isNotBlank)}
}
