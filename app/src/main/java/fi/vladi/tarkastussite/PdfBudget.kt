package fi.vladi.tarkastussite

/** Fail explicitly instead of producing a silently incomplete or unbounded document.
 * PdfDocument can retain native page resources until writeTo/close. */
internal class PdfBudget {
    private var pages=0
    private var photos=0
    private var text=0L
    fun page(){require(++pages<=1000){"PDF page budget"}}
    fun photo(){require(++photos<=200){"PDF photo budget"}}
    fun text(value:String){text+=value.length;require(value.length<=250000 && text<=2_000_000){"PDF text budget"}}
}
