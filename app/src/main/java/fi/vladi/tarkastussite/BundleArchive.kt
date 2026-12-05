package fi.vladi.tarkastussite

import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal object BundleArchive {
    data class Entry(val name:String,val size:Long,val sha256:String)
    private const val LIMIT=256L*1024*1024
    fun write(file:File,documents:List<Pair<String,(File)->Unit>>,cover:(File,List<Entry>)->Unit) {
        require(documents.size in 1..200)
        require(documents.map{it.first}.distinct().size==documents.size)
        require(documents.all{it.first.matches(Regex("[a-z0-9_-]+[.]pdf")) && it.first!="00-index.pdf"})
        val temporary=File.createTempFile("bundle-part-",".pdf",file.parentFile)
        val entries=mutableListOf<Entry>()
        var total=0L
        try {
            file.outputStream().use{out->
                ZipOutputStream(out).use{zip->
                    fun add(name:String):Entry {
                        require(temporary.length() in 1..LIMIT)
                        total+=temporary.length();require(total<=LIMIT)
                        val digest=MessageDigest.getInstance("SHA-256")
                        zip.putNextEntry(ZipEntry(name))
                        temporary.inputStream().use{input->
                            val buffer=ByteArray(8192)
                            while(true){val n=input.read(buffer);if(n<0)break;digest.update(buffer,0,n);zip.write(buffer,0,n)}
                        }
                        zip.closeEntry()
                        return Entry(name,temporary.length(),digest.digest().joinToString(""){"%02x".format(it.toInt() and 255)})
                    }
                    documents.forEach{(name,generate)->
                        temporary.outputStream().close();generate(temporary);entries.add(add(name))
                    }
                    temporary.outputStream().close();cover(temporary,entries.toList());entries.add(add("00-index.pdf"))
                    zip.putNextEntry(ZipEntry("SHA256SUMS.txt"))
                    zip.write(entries.joinToString("\n",postfix="\n"){it.sha256+"  "+it.name}.toByteArray(Charsets.UTF_8));zip.closeEntry()
                    zip.finish();zip.flush();out.fd.sync()
                }
            }
        } catch(e:Throwable){file.delete();throw e} finally {temporary.delete()}
    }
}
