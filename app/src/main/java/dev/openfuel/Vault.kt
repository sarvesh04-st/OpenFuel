package dev.openfuel

import android.content.Context
import android.net.Uri
import android.graphics.BitmapFactory
import java.io.*
import java.time.LocalDate
import java.util.zip.*
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.*
import javax.crypto.spec.*
import java.nio.file.Files

// The archive header also identifies earlier encrypted backups. It is independent of the display name.
private const val MAGIC="OpenFuel/1.1"
private val random=SecureRandom()
private fun nonce(n:Int)=ByteArray(n).also {random.nextBytes(it)}
private fun passwordKey(password:CharArray,salt:ByteArray):SecretKey {
    val spec=PBEKeySpec(password,salt,600000,256)
    try {return SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded,"AES")}
    finally {spec.clearPassword()}
}
private fun crypt(data:ByteArray,key:SecretKey?,index:Int,sealing:Boolean):ByteArray {
    if(key==null)return data
    val iv=if(sealing)nonce(12) else data.copyOfRange(0,12)
    val c=Cipher.getInstance("AES/GCM/NoPadding")
    c.init(if(sealing)Cipher.ENCRYPT_MODE else Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,iv))
    c.updateAAD("$MAGIC/$index".toByteArray())
    return if(sealing) iv+c.doFinal(data) else c.doFinal(data,12,data.size-12)
}
private fun InputStream.limited(limit:Int):ByteArray {
    val bytes=ByteArrayOutputStream()
    val chunk=ByteArray(16384)
    while(true) {
        val n=read(chunk)
        if(n<0)break
        require(bytes.size()+n<=limit)
        bytes.write(chunk,0,n)
    }
    return bytes.toByteArray()
}
private fun MessageDigest.account(data:ByteArray) {
    update(java.nio.ByteBuffer.allocate(4).putInt(data.size).array())
    update(data)
}

data class Verified(val book:Book,val dir:File,val photos:List<LocalDate>,val encrypted:Boolean) {
    fun discard(){dir.listFiles()?.forEach {it.delete()};dir.delete()}
    // Install missing private copies only. A failed diary transaction rolls them back.
    fun commit(context:Context,write:()->Unit) {
        val added=mutableListOf<File>()
        try {
            if(photos.isNotEmpty())context.photoFolder().mkdirs()
            photos.forEach {d->
                val to=context.photo(d)
                if(!to.exists()){
                    Files.move(File(dir,"$d.jpg").toPath(),to.toPath())
                    added+=to
                }
            }
            write()
        }catch(e:Exception){added.forEach {it.delete()};throw e}
        finally {discard()}
    }
}

private fun checkPhoto(bytes:ByteArray) {
    val bounds=BitmapFactory.Options().apply {inJustDecodeBounds=true}
    BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
    require(bounds.outMimeType=="image/jpeg" && bounds.outWidth in 1..2000 && bounds.outHeight in 1..2000)
    val preview=BitmapFactory.Options().apply {inSampleSize=8}
    requireNotNull(BitmapFactory.decodeByteArray(bytes,0,bytes.size,preview)).recycle()
}

fun writeVault(c:Context,b:Book,photos:Boolean,password:CharArray?,out:OutputStream) {
    val dates=if(photos)c.photoFolder().listFiles().orEmpty().filter {it.isFile && it.extension=="jpg"}
        .map {LocalDate.parse(it.nameWithoutExtension)}.sorted() else emptyList()
    require(dates.size<=10000)
    val salt=if(password==null) byteArrayOf() else nonce(16)
    val key=password?.let {require(it.isNotEmpty());passwordKey(it,salt)}
    val digest=MessageDigest.getInstance("SHA-256")
    ZipOutputStream(BufferedOutputStream(out)).use {zip->
        fun part(name:String,data:ByteArray) {
            zip.putNextEntry(ZipEntry(name))
            zip.write(data)
            zip.closeEntry()
        }
        part(MAGIC,salt)
        fun payload(index:Int,bytes:ByteArray){
            digest.account(bytes)
            part("part-$index",crypt(bytes,key,index,true))
        }
        val metadata=b.encode().toByteArray()
        require(metadata.size<=50_000_000)
        payload(0,metadata)
        payload(1,dates.joinToString("\n").toByteArray())
        for((i,date) in dates.withIndex()) {
            val bytes=c.photo(date).inputStream().use {it.limited(16_000_000)}
            checkPhoto(bytes)
            payload(i+2,bytes)
        }
        part("complete",crypt(digest.digest(),key,-1,true))
    }
}

fun inspectVault(c:Context,stream:InputStream,password:CharArray?):Verified {
    val temp=Files.createTempDirectory(c.cacheDir.toPath(),"verify-").toFile()
    val digest=MessageDigest.getInstance("SHA-256")
    try {
        ZipInputStream(BufferedInputStream(stream)).use {zip->
            fun part(name:String,max:Int):ByteArray {
                require(zip.nextEntry?.name==name)
                return zip.limited(max).also {zip.closeEntry()}
            }
            val salt=part(MAGIC,16)
            require(salt.size==16 || salt.isEmpty())
            val key=if(salt.isEmpty())null else passwordKey(requireNotNull(password),salt)
            fun read(index:Int,limit:Int):ByteArray {
                val bytes=crypt(part("part-$index",limit+28),key,index,false)
                require(bytes.size<=limit)
                digest.account(bytes)
                return bytes
            }
            val b=decode(read(0,50_000_000).decodeToString(throwOnInvalidSequence=true))
            val dates=read(1,125000).decodeToString().lineSequence().filter {it.isNotBlank()}.map {LocalDate.parse(it)}.toList()
            require(dates.size<=10000 && dates.distinct().size==dates.size && dates.all {it.year in 1900..2200})
            for((i,date)in dates.withIndex()) {
                val bytes=read(i+2,16_000_000)
                checkPhoto(bytes)
                File(temp,"$date.jpg").writeBytes(bytes)
            }
            val checksum=crypt(part("complete",64),key,-1,false)
            require(MessageDigest.isEqual(checksum,digest.digest()) && zip.nextEntry==null)
            return Verified(b,temp,dates,key!=null)
        }
    } catch(e:Exception){temp.listFiles()?.forEach {it.delete()};temp.delete();throw e}
}

// Verify the destination bytes so a provider failure never rotates away a working copy.
fun writeVerified(c:Context,b:Book,uri:Uri,photos:Boolean,password:CharArray?) {
    val digest=MessageDigest.getInstance("SHA-256")
    val out=checkNotNull(c.contentResolver.openOutputStream(uri,"wt"))
    java.security.DigestOutputStream(out,digest).use {writeVault(c,b,photos,password,it)}
    val expected=digest.digest()
    val input=checkNotNull(c.contentResolver.openInputStream(uri))
    java.security.DigestInputStream(input,digest).use {source->
        // The ZIP reader closes its stream before the central directory. Keep hashing
        // through EOF and require a real restore preview before marking a copy good.
        val stream=object:FilterInputStream(source){override fun close() {}}
        val verified=inspectVault(c,stream,password)
        try {
            require(verified.book==b && verified.encrypted==(password!=null))
            val buffer=ByteArray(16384)
            while(source.read(buffer)>=0) { /* include any ZIP trailer */ }
            require(MessageDigest.isEqual(expected,digest.digest()))
        } finally {verified.discard()}
    }
}
