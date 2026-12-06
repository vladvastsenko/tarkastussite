package fi.vladi.tarkastussite

import java.io.*
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Versioned authenticated envelope for private logical ZIP backups.
 * Fixed-size records bound memory usage even when a provider buffers GCM decryption.
 * The encrypted length, record index and complete header are authenticated.
 * No plaintext destination is published before every record is verified.
 */
internal object BackupEncryption {
    private val MAGIC="TSITEENC".toByteArray(Charsets.US_ASCII)
    private const val VERSION=1
    private const val ITERATIONS=600_000
    private const val CHUNK=1024*1024
    private const val TAG=16
    private const val HEADER=8+4+16+8+8
    private const val LIMIT=540L*1024*1024
    private val random=SecureRandom()

    fun isEncrypted(input:File):Boolean = input.inputStream().use{
        val magic=ByteArray(MAGIC.size)
        var offset=0
        while(offset<magic.size){
            val n=it.read(magic,offset,magic.size-offset)
            if(n<0)return@use false
            offset+=n
        }
        magic.contentEquals(MAGIC)
    }

    private fun key(password:CharArray,salt:ByteArray):ByteArray{
        require(password.size in 1..1024)
        val spec=PBEKeySpec(password,salt,ITERATIONS,256)
        try{return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded}
        finally{spec.clearPassword()}
    }

    private data class Header(val bytes:ByteArray,val salt:ByteArray,val prefix:ByteArray,val length:Long)
    private fun header(length:Long):Header{
        require(length in 1..LIMIT)
        val salt=ByteArray(16).also{random.nextBytes(it)}
        val prefix=ByteArray(8).also{random.nextBytes(it)}
        val bytes=ByteBuffer.allocate(HEADER).put(MAGIC).putInt(VERSION).put(salt).put(prefix).putLong(length).array()
        return Header(bytes,salt,prefix,length)
    }
    private fun parse(bytes:ByteArray):Header{
        val b=ByteBuffer.wrap(bytes)
        val magic=ByteArray(8).also{b.get(it)}
        require(magic.contentEquals(MAGIC) && b.int==VERSION)
        val salt=ByteArray(16).also{b.get(it)}
        val prefix=ByteArray(8).also{b.get(it)}
        val length=b.long
        require(length in 1..LIMIT)
        return Header(bytes,salt,prefix,length)
    }
    private fun cipher(mode:Int,key:ByteArray,header:Header,index:Int):Cipher{
        val count=ByteBuffer.allocate(4).putInt(index).array()
        val nonce=header.prefix+count
        return Cipher.getInstance("AES/GCM/NoPadding").apply{
            init(mode,SecretKeySpec(key,"AES"),GCMParameterSpec(128,nonce))
            updateAAD(header.bytes)
            updateAAD(count)
        }
    }

    // Callers supply new destinations within app-private storage.
    // createNewFile reserves the name without replacing an existing backup.
    private fun publish(output:File,action:(File)->Unit){
        require(!output.exists())
        val dir=requireNotNull(output.absoluteFile.parentFile)
        val temp=File.createTempFile("site-crypt-",".tmp",dir)
        var reserved=false
        try{
            action(temp)
            check(output.createNewFile())
            reserved=true
            check(temp.renameTo(output))
            reserved=false
        }finally{
            temp.delete()
            if(reserved)output.delete()
        }
    }

    fun encrypt(input:File,output:File,password:CharArray){
        require(input.isFile && input.canonicalFile!=output.canonicalFile)
        val h=header(input.length())
        val k=key(password,h.salt)
        try{
            publish(output){temp->
                DataInputStream(BufferedInputStream(input.inputStream())).use{src->
                    FileOutputStream(temp).use{raw->
                        val dst=BufferedOutputStream(raw)
                        dst.write(h.bytes)
                        val buffer=ByteArray(CHUNK)
                        try{
                            var left=h.length
                            var index=0
                            while(left>0){
                                val n=minOf(CHUNK.toLong(),left).toInt()
                                src.readFully(buffer,0,n)
                                dst.write(cipher(Cipher.ENCRYPT_MODE,k,h,index++).doFinal(buffer,0,n))
                                left-=n
                            }
                            require(src.read()==-1)
                            dst.flush();raw.fd.sync()
                        }finally{buffer.fill(0)}
                    }
                }
            }
        }finally{k.fill(0)}
    }

    fun decrypt(input:File,output:File,password:CharArray){
        require(input.isFile && input.canonicalFile!=output.canonicalFile)
        DataInputStream(BufferedInputStream(input.inputStream())).use{src->
            val h=parse(ByteArray(HEADER).also{src.readFully(it)})
            val records=(h.length+CHUNK-1)/CHUNK
            require(input.length()==HEADER.toLong()+h.length+records*TAG)
            val k=key(password,h.salt)
            try{
                publish(output){temp->
                    FileOutputStream(temp).use{raw->
                        val dst=BufferedOutputStream(raw)
                        var left=h.length
                        var index=0
                        while(left>0){
                            val n=minOf(CHUNK.toLong(),left).toInt()
                            val encoded=ByteArray(n+TAG).also{src.readFully(it)}
                            val plain=cipher(Cipher.DECRYPT_MODE,k,h,index++).doFinal(encoded)
                            try{require(plain.size==n);dst.write(plain)}finally{plain.fill(0)}
                            left-=n
                        }
                        require(src.read()==-1)
                        dst.flush();raw.fd.sync()
                    }
                }
            }finally{k.fill(0)}
        }
    }
}
