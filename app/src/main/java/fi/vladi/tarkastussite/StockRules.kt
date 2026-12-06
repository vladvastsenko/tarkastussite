package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Locale

/** Accepted delivery rows are stock receipts, never copied into the movement table. */
internal object StockRules{
    data class Key(val projectId:String,val material:String,val unit:String)
    data class Movement(val key:Key,val date:String,val amount:BigDecimal,val label:String,val unit:String,val sourceId:String)
    data class Balance(val key:Key,val label:String,val unit:String,val quantity:BigDecimal)
    private fun norm(value:String)=value.trim().replace(Regex("\\s+")," ").lowercase(Locale.ROOT)
    fun key(project:String,material:String,unit:String)=Key(project,norm(material),norm(unit))
    fun valid(v:StockMove)=v.projectId.isNotBlank() && v.material.isNotBlank() && v.material.length<=200 &&
        v.unit.isNotBlank() && v.unit.length<=40 && (v.material+v.unit).none{it.isISOControl()} &&
        v.direction in listOf("in","out") && EstimateMath.decimal(v.quantity)?.signum()==1 &&
        runCatching{LocalDate.parse(v.date);true}.getOrDefault(false) && v.notes.length<=4000 &&
        v.notes.none{it.isISOControl() && it!='\n'}
    fun movements(purchases:List<PurchaseItem>,deliveries:List<PurchaseDelivery>,moves:List<StockMove>):List<Movement>{
        val byId=purchases.associateBy{it.id}
        return buildList{
            for(d in deliveries.distinctBy{it.id}){
                val p=byId[d.purchaseId] ?: continue
                val q=requireNotNull(EstimateMath.decimal(d.accepted))
                if(q.signum()>0)add(Movement(key(p.projectId,p.description,p.unit),d.date,q,p.description,p.unit,"delivery:"+d.id))
            }
            for(v in moves.distinctBy{it.id}){
                require(valid(v));val q=requireNotNull(EstimateMath.decimal(v.quantity))
                add(Movement(key(v.projectId,v.material,v.unit),v.date,if(v.direction=="out")q.negate() else q,v.material,v.unit,"manual:"+v.id))
            }
        }
    }
    fun balances(purchases:List<PurchaseItem>,deliveries:List<PurchaseDelivery>,moves:List<StockMove>,through:LocalDate?=null):List<Balance> =
        movements(purchases,deliveries,moves).filter{through==null || LocalDate.parse(it.date)<=through}.groupBy{it.key}.map{(k,rows)->
            Balance(k,rows.first().label,rows.first().unit,rows.fold(BigDecimal.ZERO){a,v->a+v.amount})
        }.sortedWith(compareBy<Balance>{it.key.projectId}.thenBy{it.key.material}.thenBy{it.key.unit})
    // Daily aggregates: no fabricated intraday ordering for date-only records.
    fun validHistory(purchases:List<PurchaseItem>,deliveries:List<PurchaseDelivery>,moves:List<StockMove>):Boolean =
        movements(purchases,deliveries,moves).groupBy{it.key}.values.all{rows->
            var total=BigDecimal.ZERO
            rows.groupBy{LocalDate.parse(it.date)}.toSortedMap().values.all{daily->
                total=daily.fold(total){a,v->a+v.amount};total.signum()>=0
            }
        }
    fun canAppend(v:StockMove,purchases:List<PurchaseItem>,deliveries:List<PurchaseDelivery>,moves:List<StockMove>):Boolean =
        valid(v) && moves.none{it.id==v.id} && validHistory(purchases,deliveries,moves+v)
    fun display(q:BigDecimal)=q.stripTrailingZeros().toPlainString()
}
