package fi.vladi.tarkastussite

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import java.io.File

/** The local picker and one-time shared-folder grant are intentionally separate. */
internal object SitePdfDestination {
    const val REQUEST = CommonDrivePdf.PUBLISH_REQUEST
    private val cacheName = Regex("(diary|time|tasks|estimate|offer|change|finance|safety|purchase|handover|warranty|shared|checklist)-[a-f0-9-]+[.]pdf|drive-preview-[0-9]+[.]pdf")

    fun deviceIntent(name:String)=Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
        type="application/pdf"
        addCategory(Intent.CATEGORY_OPENABLE)
        putExtra(Intent.EXTRA_LOCAL_ONLY,true)
        putExtra(Intent.EXTRA_TITLE,DrivePdfPreview.displayName(name))
    }

    private val localProviders=setOf("com.android.externalstorage.documents","com.android.providers.downloads.documents","com.android.providers.media.documents")
    fun isLocalDestination(uri:Uri):Boolean =
        uri.scheme==ContentResolver.SCHEME_CONTENT && uri.authority in localProviders

    fun folderIntent(expected:Uri)=Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)
        putExtra(DocumentsContract.EXTRA_INITIAL_URI,
            DocumentsContract.buildDocumentUriUsingTree(expected,DocumentsContract.getTreeDocumentId(expected)))
    }

    fun isExactWriteGrant(expected:Uri,result:Intent?):Boolean=runCatching {
        val response=requireNotNull(result)
        val selected=requireNotNull(response.data)
        response.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION != 0 &&
            expected.scheme==ContentResolver.SCHEME_CONTENT &&
            expected.authority!=null && selected.scheme==expected.scheme &&
            selected.authority==expected.authority && DocumentsContract.isTreeUri(selected) &&
            DocumentsContract.getTreeDocumentId(selected)==DocumentsContract.getTreeDocumentId(expected)
    }.getOrDefault(false)

    data class Pending(val cacheName:String,val name:String,val tree:String,val authorization:String,val sourceName:String?) {
        fun cacheFile(root:File):File? = cacheName.takeIf{SitePdfDestination.cacheName.matches(it)}
            ?.let{File(root,it)}?.takeIf{it.isFile && it.canonicalFile.parentFile==root.canonicalFile}
        fun store(out:Bundle){
            out.putString("pdfShareCache",cacheName)
            out.putString("pdfShareName",name)
            out.putString("pdfShareTree",tree)
            out.putString("pdfShareAuthorization",authorization)
            out.putString("pdfShareSource",sourceName)
        }
        companion object {
            fun restore(state:Bundle?):Pending? {
                state ?: return null
                return Pending(state.getString("pdfShareCache") ?: return null,state.getString("pdfShareName") ?: return null,
                    state.getString("pdfShareTree") ?: return null,state.getString("pdfShareAuthorization") ?: return null,state.getString("pdfShareSource"))
            }
        }
    }

    data class Copy(val device:String,val shared:String,val notConnected:String,val grant:String,val failure:String)
    private val copy=mapOf(
        "en" to Copy("On this device","In the shared PDF folder","Connect a shared PDF folder in Settings first.","Select the same shared PDF folder to allow saving.","Could not save to the shared PDF folder. Check the connection and write access."),
        "fi" to Copy("Tälle laitteelle","Jaettuun PDF-kansioon","Yhdistä ensin jaettu PDF-kansio asetuksissa.","Salli tallennus valitsemalla sama jaettu PDF-kansio.","Jaettuun PDF-kansioon ei voitu tallentaa. Tarkista yhteys ja kirjoitusoikeus."),
        "sv" to Copy("På den här enheten","I den delade PDF-mappen","Anslut först en delad PDF-mapp i inställningarna.","Välj samma delade PDF-mapp för att tillåta sparande.","Det gick inte att spara i den delade PDF-mappen. Kontrollera anslutningen och skrivbehörigheten."),
        "nb" to Copy("På denne enheten","I den delte PDF-mappen","Koble først til en delt PDF-mappe i innstillingene.","Velg den samme delte PDF-mappen for å tillate lagring.","Kunne ikke lagre i den delte PDF-mappen. Kontroller tilkoblingen og skrivetilgangen."),
        "da" to Copy("På denne enhed","I den delte PDF-mappe","Tilslut først en delt PDF-mappe i indstillingerne.","Vælg den samme delte PDF-mappe for at tillade lagring.","Kunne ikke gemme i den delte PDF-mappe. Kontrollér forbindelsen og skriveadgangen."),
        "et" to Copy("Sellesse seadmesse","Jagatud PDF-kausta","Ühenda esmalt seadetes jagatud PDF-kaust.","Salvestamise lubamiseks vali sama jagatud PDF-kaust.","Jagatud PDF-kausta salvestamine nurjus. Kontrolli ühendust ja kirjutusõigust."),
        "lv" to Copy("Šajā ierīcē","Kopīgotajā PDF mapē","Vispirms iestatījumos pievienojiet kopīgoto PDF mapi.","Lai atļautu saglabāšanu, atlasiet to pašu kopīgoto PDF mapi.","Neizdevās saglabāt kopīgotajā PDF mapē. Pārbaudiet savienojumu un rakstīšanas atļauju."),
        "lt" to Copy("Šiame įrenginyje","Bendrinamame PDF aplanke","Pirmiausia nustatymuose prijunkite bendrinamą PDF aplanką.","Norėdami leisti įrašyti, pasirinkite tą patį bendrinamą PDF aplanką.","Nepavyko įrašyti bendrinamame PDF aplanke. Patikrinkite ryšį ir rašymo teisę."),
        "ru" to Copy("На устройстве","В общую папку PDF","Сначала подключите общую папку PDF в настройках.","Чтобы разрешить сохранение, выберите ту же общую папку PDF.","Не удалось сохранить в общую папку PDF. Проверьте подключение и право на запись."),
        "fr" to Copy("Sur cet appareil","Dans le dossier PDF partagé","Connectez d’abord un dossier PDF partagé dans les paramètres.","Sélectionnez le même dossier PDF partagé pour autoriser l’enregistrement.","Impossible d’enregistrer dans le dossier PDF partagé. Vérifiez la connexion et les droits d’écriture."),
        "es" to Copy("En este dispositivo","En la carpeta PDF compartida","Conecta primero una carpeta PDF compartida en los ajustes.","Selecciona la misma carpeta PDF compartida para permitir el guardado.","No se pudo guardar en la carpeta PDF compartida. Comprueba la conexión y el permiso de escritura."),
        "it" to Copy("Su questo dispositivo","Nella cartella PDF condivisa","Collega prima una cartella PDF condivisa nelle impostazioni.","Seleziona la stessa cartella PDF condivisa per consentire il salvataggio.","Impossibile salvare nella cartella PDF condivisa. Verifica la connessione e i permessi di scrittura."),
        "de" to Copy("Auf diesem Gerät","Im freigegebenen PDF-Ordner","Verbinde zuerst einen freigegebenen PDF-Ordner in den Einstellungen.","Wähle denselben freigegebenen PDF-Ordner, um das Speichern zu erlauben.","Speichern im freigegebenen PDF-Ordner fehlgeschlagen. Prüfe Verbindung und Schreibzugriff."),
        "pl" to Copy("Na tym urządzeniu","W udostępnionym folderze PDF","Najpierw połącz udostępniony folder PDF w ustawieniach.","Wybierz ten sam udostępniony folder PDF, aby zezwolić na zapis.","Nie udało się zapisać w udostępnionym folderze PDF. Sprawdź połączenie i uprawnienia do zapisu."),
        "pt" to Copy("Neste dispositivo","Na pasta partilhada de PDF","Ligue primeiro uma pasta partilhada de PDF nas definições.","Selecione a mesma pasta partilhada de PDF para permitir a gravação.","Não foi possível guardar na pasta partilhada de PDF. Verifique a ligação e a permissão de escrita."),
        "cs" to Copy("V tomto zařízení","Ve sdílené složce PDF","Nejprve v nastavení připojte sdílenou složku PDF.","Ukládání povolíte výběrem stejné sdílené složky PDF.","Do sdílené složky PDF se nepodařilo uložit. Zkontrolujte připojení a oprávnění k zápisu."),
        "ro" to Copy("Pe acest dispozitiv","În dosarul PDF partajat","Conectați mai întâi un dosar PDF partajat în setări.","Selectați același dosar PDF partajat pentru a permite salvarea.","Salvarea în dosarul PDF partajat nu a reușit. Verificați conexiunea și dreptul de scriere."),
        "hu" to Copy("Ezen az eszközön","A megosztott PDF-mappába","Először csatlakoztasson megosztott PDF-mappát a beállításokban.","A mentés engedélyezéséhez válassza ki ugyanazt a megosztott PDF-mappát.","Nem sikerült menteni a megosztott PDF-mappába. Ellenőrizze a kapcsolatot és az írási jogosultságot."),
        "el" to Copy("Σε αυτή τη συσκευή","Στον κοινόχρηστο φάκελο PDF","Συνδέστε πρώτα έναν κοινόχρηστο φάκελο PDF στις ρυθμίσεις.","Επιλέξτε τον ίδιο κοινόχρηστο φάκελο PDF για να επιτρέψετε την αποθήκευση.","Η αποθήκευση στον κοινόχρηστο φάκελο PDF απέτυχε. Ελέγξτε τη σύνδεση και το δικαίωμα εγγραφής."),
        "sk" to Copy("V tomto zariadení","V zdieľanom priečinku PDF","Najprv pripojte zdieľaný priečinok PDF v nastaveniach.","Ukladanie povolíte výberom rovnakého zdieľaného priečinka PDF.","Do zdieľaného priečinka PDF sa nepodarilo uložiť. Skontrolujte pripojenie a oprávnenie na zápis."),
        "bg" to Copy("На това устройство","В споделената папка за PDF","Първо свържете споделена папка за PDF в настройките.","Изберете същата споделена папка за PDF, за да разрешите записването.","Неуспешно запазване в споделената папка за PDF. Проверете връзката и правото за запис."),
        "hr" to Copy("Na ovom uređaju","U dijeljenoj PDF mapi","Najprije u postavkama povežite dijeljenu PDF mapu.","Odaberite istu dijeljenu PDF mapu kako biste dopustili spremanje.","Spremanje u dijeljenu PDF mapu nije uspjelo. Provjerite vezu i dopuštenje za pisanje."),
        "sl" to Copy("V tej napravi","V skupni mapi PDF","V nastavitvah najprej povežite skupno mapo PDF.","Za dovoljenje za shranjevanje izberite isto skupno mapo PDF.","Shranjevanje v skupno mapo PDF ni uspelo. Preverite povezavo in dovoljenje za pisanje."),
        "uk" to Copy("На цьому пристрої","У спільну папку PDF","Спочатку підключіть спільну папку PDF в налаштуваннях.","Щоб дозволити збереження, виберіть ту саму спільну папку PDF.","Не вдалося зберегти у спільну папку PDF. Перевірте підключення та право на запис."),
        "is" to Copy("Á þessu tæki","Í sameiginlegu PDF-möppunni","Tengdu fyrst sameiginlega PDF-möppu í stillingum.","Veldu sömu sameiginlegu PDF-möppuna til að heimila vistun.","Ekki tókst að vista í sameiginlegu PDF-möppunni. Athugaðu tengingu og skrifheimild."),
    )
    fun labels(language:String)=copy[language.substringBefore('-')] ?: copy.getValue("en")
    fun translationsComplete()=copy.keys==Labels.names.keys && copy.values.all {
        listOf(it.device,it.shared,it.notConnected,it.grant,it.failure).all(String::isNotBlank)
    }
}
