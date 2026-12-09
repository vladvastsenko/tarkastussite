package fi.vladi.tarkastussite

internal object RecordDeleteLabels {
    data class Copy(val confirm:String,val attachments:String,val blocked:String)
    private val rows=mapOf(
        "en" to Copy("Delete this record? This cannot be undone.", "Attachments will also be deleted", "Cannot delete this record. It is locked or has dependent records."),
        "fi" to Copy("Poistetaanko tämä merkintä? Toimintoa ei voi perua.", "Myös liitteet poistetaan", "Merkintää ei voi poistaa. Se on lukittu tai siihen liittyy muita merkintöjä."),
        "sv" to Copy("Ta bort den här posten? Åtgärden kan inte ångras.", "Bilagorna tas också bort", "Posten kan inte tas bort. Den är låst eller har beroende poster."),
        "nb" to Copy("Slette denne oppføringen? Dette kan ikke angres.", "Vedleggene slettes også", "Oppføringen kan ikke slettes. Den er låst eller har avhengige oppføringer."),
        "da" to Copy("Vil du slette denne post? Handlingen kan ikke fortrydes.", "Vedhæftningerne slettes også", "Posten kan ikke slettes. Den er låst eller har tilknyttede poster."),
        "et" to Copy("Kas kustutada see kirje? Toimingut ei saa tagasi võtta.", "Kustutatakse ka manused", "Kirjet ei saa kustutada. See on lukustatud või sellega on seotud teisi kirjeid."),
        "lv" to Copy("Vai dzēst šo ierakstu? Darbību nevar atsaukt.", "Tiks dzēsti arī pielikumi", "Ierakstu nevar dzēst. Tas ir bloķēts vai tam ir saistīti ieraksti."),
        "lt" to Copy("Ištrinti šį įrašą? Veiksmo negalima atšaukti.", "Taip pat bus ištrinti priedai", "Įrašo ištrinti negalima. Jis užrakintas arba turi susietų įrašų."),
        "ru" to Copy("Удалить эту запись? Действие нельзя отменить.", "Приложенные файлы тоже будут удалены", "Удалить запись нельзя: она заблокирована или от неё зависят другие записи."),
        "fr" to Copy("Supprimer cette entrée ? Cette action est irréversible.", "Les pièces jointes seront aussi supprimées", "Impossible de supprimer cette entrée : elle est verrouillée ou liée à d’autres entrées."),
        "es" to Copy("¿Eliminar este registro? Esta acción no se puede deshacer.", "También se eliminarán los archivos adjuntos", "No se puede eliminar el registro: está bloqueado o tiene registros vinculados."),
        "it" to Copy("Eliminare questa voce? L’operazione non può essere annullata.", "Verranno eliminati anche gli allegati", "Impossibile eliminare la voce: è bloccata o vi sono voci collegate."),
        "de" to Copy("Diesen Eintrag löschen? Das lässt sich nicht rückgängig machen.", "Anhänge werden ebenfalls gelöscht", "Der Eintrag kann nicht gelöscht werden. Er ist gesperrt oder mit anderen Einträgen verknüpft."),
        "pl" to Copy("Usunąć ten wpis? Tej czynności nie można cofnąć.", "Załączniki również zostaną usunięte", "Nie można usunąć wpisu. Jest zablokowany lub ma powiązane wpisy."),
        "pt" to Copy("Eliminar este registo? Não é possível anular esta ação.", "Os anexos também serão eliminados", "Não é possível eliminar o registo: está bloqueado ou tem registos associados."),
        "cs" to Copy("Odstranit tento záznam? Tuto akci nelze vrátit zpět.", "Odstraní se také přílohy", "Záznam nelze odstranit. Je uzamčený nebo na něj navazují další záznamy."),
        "ro" to Copy("Ștergeți această înregistrare? Acțiunea nu poate fi anulată.", "Se vor șterge și atașamentele", "Înregistrarea nu poate fi ștearsă. Este blocată sau are înregistrări asociate."),
        "hu" to Copy("Törli ezt a bejegyzést? A művelet nem vonható vissza.", "A mellékletek is törlődnek", "A bejegyzés nem törölhető: zárolt, vagy más bejegyzések kapcsolódnak hozzá."),
        "el" to Copy("Να διαγραφεί αυτή η εγγραφή; Η ενέργεια δεν αναιρείται.", "Θα διαγραφούν και τα συνημμένα", "Η εγγραφή δεν μπορεί να διαγραφεί: είναι κλειδωμένη ή έχει συνδεδεμένες εγγραφές."),
        "sk" to Copy("Odstrániť tento záznam? Túto akciu nemožno vrátiť späť.", "Odstránia sa aj prílohy", "Záznam nemožno odstrániť. Je uzamknutý alebo naň nadväzujú iné záznamy."),
        "bg" to Copy("Да се изтрие ли този запис? Действието не може да бъде отменено.", "Прикачените файлове също ще бъдат изтрити", "Записът не може да бъде изтрит: заключен е или има свързани записи."),
        "hr" to Copy("Izbrisati ovaj zapis? Radnja se ne može poništiti.", "Izbrisat će se i privici", "Zapis se ne može izbrisati. Zaključan je ili ima povezane zapise."),
        "sl" to Copy("Želite izbrisati ta zapis? Dejanja ni mogoče razveljaviti.", "Izbrisane bodo tudi priloge", "Zapisa ni mogoče izbrisati. Je zaklenjen ali ima povezane zapise."),
        "uk" to Copy("Видалити цей запис? Дію неможливо скасувати.", "Вкладення також буде видалено", "Запис неможливо видалити: він заблокований або від нього залежать інші записи."),
        "is" to Copy("Eyða þessari færslu? Ekki er hægt að afturkalla aðgerðina.", "Viðhengjum verður einnig eytt", "Ekki er hægt að eyða færslunni. Hún er læst eða tengist öðrum færslum."),
    )
    fun get(language:String):Copy=rows[language] ?: rows.getValue("en")
    fun complete():Boolean=rows.keys==Labels.names.keys && rows.values.all{
        it.confirm.isNotBlank() && it.attachments.isNotBlank() && it.blocked.isNotBlank()
    }
}
