package fi.vladi.tarkastussite.tep

import kotlinx.serialization.json.*
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

/** Bounded structural preflight before JSON materialization; no ambiguous duplicate keys. */
object StrictJson {
    fun objectOf(bytes:ByteArray):JsonObject {
        val s=Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString()
        Scan(s).check()
        return Json.parseToJsonElement(s).jsonObject
    }
    private class Scan(private val s:String){
        private var i=0
        private var nodes=0
        private fun ws(){while(i<s.length && s[i] in " \t\r\n")i++}
        private fun take(c:Char):Boolean{ws();if(i<s.length && s[i]==c){i++;return true};return false}
        private fun quoted():String{
            ws();require(i<s.length && s[i]=='"');val start=i++
            while(i<s.length){
                val c=s[i++]
                if(c=='"')return s.substring(start,i)
                require(c.code>=32)
                if(c=='\\'){require(i<s.length);i++}
            }
            error("Unterminated JSON string")
        }
        private fun value(depth:Int){
            require(depth<=32 && ++nodes<=100000)
            ws();require(i<s.length)
            when(s[i]){
                '{'->{
                    i++;val keys=hashSetOf<String>()
                    if(take('}'))return
                    do{
                        val key=Json.parseToJsonElement(quoted()).jsonPrimitive.content
                        require(keys.add(key)){"Duplicate JSON key"}
                        require(take(':'));value(depth+1)
                    }while(take(','))
                    require(take('}'))
                }
                '['->{i++;if(take(']'))return;do{value(depth+1)}while(take(','));require(take(']'))}
                '"'->{quoted()}
                else->{
                    val start=i
                    while(i<s.length && s[i] !in ",]} \t\r\n")i++
                    require(i>start)
                    val token=s.substring(start,i)
                    require(token=="true" || token=="false" || token=="null" ||
                        token.matches(NUMBER))
                }
            }
        }
        fun check(){value(0);ws();require(i==s.length)}
        companion object {private val NUMBER=Regex("-?(0|[1-9][0-9]*)([.][0-9]+)?([eE][+-]?[0-9]+)?")}
    }
}
