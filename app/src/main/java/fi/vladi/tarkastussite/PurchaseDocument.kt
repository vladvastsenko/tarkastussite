package fi.vladi.tarkastussite
import fi.vladi.tarkastussite.data.*

internal object PurchaseDocument {
    fun create(project:Project,supplier:Supplier,v:PurchaseItem,rows:List<PurchaseDelivery>,lang:String):List<String> {
        require(project.id==v.projectId && supplier.id==v.supplierId && PurchaseRules.valid(v) && rows.all{it.purchaseId==v.id})
        fun t(k:Int)=Labels.text(lang,k)
        val a=requireNotNull(PurchaseRules.amounts(v))
        return buildList {
            add(t(190)+" — "+v.description);add(v.date+" · "+v.id);add(project.name+" · "+project.street+" "+project.city)
            add(t(191)+": "+supplier.name);add(supplier.contact);add(t(203)+": "+v.reference)
            add(t(65)+": "+t(when(v.status){"planned"->66;"ordered"->195;else->196}))
            v.expectedDate?.let{add(t(202)+": "+it)}
            add(t(94)+": "+v.quantity+" "+v.unit);add(t(99)+": "+EstimateMath.money(a.net,v.currency));add(t(100)+": "+EstimateMath.money(a.vat,v.currency));add(t(101)+": "+EstimateMath.money(a.gross,v.currency))
            add(t(197)+": "+PurchaseRules.accepted(rows).toPlainString()+" "+v.unit);add(t(198)+": "+PurchaseRules.rejected(rows).toPlainString()+" "+v.unit);add(t(201)+": "+PurchaseRules.remaining(v,rows).toPlainString()+" "+v.unit)
            add(v.notes);add(t(205))
            for(d in rows){add(d.date+" · "+d.reference+" · "+d.receivedBy);add(t(197)+": "+d.accepted+" · "+t(198)+": "+d.rejected);add(d.notes)}
        }
    }
}
