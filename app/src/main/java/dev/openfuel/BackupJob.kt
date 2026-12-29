package dev.openfuel

import android.app.*
import android.app.job.*
import android.content.*
import android.net.Uri
import android.provider.DocumentsContract
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.File
import java.security.KeyStore
import java.time.LocalDate
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.*

// Keep the original keystore alias so saved scheduled-backup passwords still work.
private const val alias="OpenFuel.autoBackup"
private const val jobId=8811
internal fun Context.archivePrefs()=getSharedPreferences("archive",Context.MODE_PRIVATE)
private fun localKey(create:Boolean):SecretKey {
    val store=KeyStore.getInstance("AndroidKeyStore").apply {load(null)}
    (store.getKey(alias,null) as? SecretKey)?.let {return it}
    check(create)
    return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply {
        init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).build())
    }.generateKey()
}
private fun protect(secret:CharArray):String {
    val c=Cipher.getInstance("AES/GCM/NoPadding")
    c.init(Cipher.ENCRYPT_MODE,localKey(true))
    val bytes=secret.concatToString().toByteArray()
    try {return Base64.encodeToString(c.iv+c.doFinal(bytes),Base64.NO_WRAP)}
    finally {bytes.fill(0)}
}
private fun reveal(value:String):CharArray {
    val data=Base64.decode(value,Base64.NO_WRAP)
    val c=Cipher.getInstance("AES/GCM/NoPadding")
    c.init(Cipher.DECRYPT_MODE,localKey(false),GCMParameterSpec(128,data,0,12))
    val bytes=c.doFinal(data,12,data.size-12)
    try {return bytes.decodeToString().toCharArray()}finally {bytes.fill(0)}
}
val intervals=listOf("Off","Daily","Weekly","Monthly")
fun nextCopy(last:LocalDate,interval:Int)=when(interval) {
    1->last.plusDays(1)
    2->last.plusWeeks(1)
    3->last.plusMonths(1)
    else->LocalDate.MAX
}
private val archiveLock=Any()

fun configureCopies(c:Context,folder:String,interval:Int,keep:Int,photos:Boolean,password:CharArray?)=synchronized(archiveLock) {
    val scheduler=checkNotNull(c.getSystemService(JobScheduler::class.java))
    val prefs=c.archivePrefs()
    if(interval==0) {
        scheduler.cancel(jobId)
        check(prefs.edit().putInt("interval",0).remove("wrapped").putString("status","Scheduling off").commit())
    } else {
        require(folder.isNotBlank() && interval in 1..3 && keep in 1..30)
        val protected=password?.let {protect(it)}
        val job=JobInfo.Builder(jobId,ComponentName(c,BackupJob::class.java)).setPersisted(true)
            .setPeriodic(86400000L).build()
        check(scheduler.schedule(job)==JobScheduler.RESULT_SUCCESS)
        check(prefs.edit().putString("folder",folder).putInt("interval",interval).putInt("keep",keep)
            .putBoolean("photos",photos).putString("wrapped",protected).remove("last")
            .putString("status","Scheduled  ·  "+intervals[interval]).commit())
    }
}

// Keep the Android folder boundary small so rotation and failure handling can be
// exercised with a disposable destination independently of the document picker.
internal interface BackupFolder {
    fun create(name:String):Uri
    fun name(uri:Uri):String?
    fun remove(uri:Uri):Boolean
}
private class DocumentsFolder(c:Context,tree:Uri):BackupFolder {
    private val resolver=c.contentResolver
    private val folder=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree))
    override fun create(name:String)=checkNotNull(DocumentsContract.createDocument(resolver,folder,"application/octet-stream",name))
    override fun name(uri:Uri):String? {
        val column=DocumentsContract.Document.COLUMN_DISPLAY_NAME
        return resolver.query(uri,arrayOf(column),null,null,null)?.use {if(it.moveToFirst())it.getString(0) else null}
    }
    override fun remove(uri:Uri)=DocumentsContract.deleteDocument(resolver,uri)
}

internal fun scheduledCopy(c:Context,force:Boolean=false,today:LocalDate=LocalDate.now(),
                           destination:BackupFolder?=null)=synchronized(archiveLock) {
    val prefs=c.archivePrefs()
    val interval=prefs.getInt("interval",0)
    val last=prefs.getString("last",null)?.let {LocalDate.parse(it)}
    if(interval==0 || (!force && last!=null && nextCopy(last,interval)>today))return@synchronized
    val diary=File(c.filesDir,"diary.json")
    require(diary.isFile)
    val b=decode(diary.readText())
    val tree=Uri.parse(prefs.getString("folder",null)!!)
    val folder=destination ?: DocumentsFolder(c,tree)
    val suffix=uid()
    val name="$APP_NAME-$today-$suffix.ofb"
    val history="history-$tree"
    val previous=prefs.getString(history,"").orEmpty().lines().filter {it.isNotEmpty()}
    val keep=prefs.getInt("keep",7).also {require(it in 1..30)}
    val key=prefs.getString("wrapped",null)?.let {reveal(it)}
    try {
        val uri=folder.create(name)
        // A faulty provider may hand back a previous destination. Never open it for writing.
        check(previous.none {it.substringAfter(' ')==uri.toString()})
        try {
            writeVerified(c,b,uri,prefs.getBoolean("photos",false),key)
        } catch(e:Exception) {
            runCatching {if(folder.name(uri)==name)folder.remove(uri)}
            throw e
        }
        val items=previous+"$name $uri"
        // Record the recoverable new file before pruning. Keep failed deletions for retry.
        check(prefs.edit().putString(history,items.joinToString("\n"))
            .putString("last",today.toString()).putString("status","Verified  ·  $today").commit())
        val retry=items.dropLast(keep).filter {item->
            runCatching {
                val old=Uri.parse(item.substringAfter(' '))
                val original=item.substringBefore(' ')
                val display=folder.name(old) ?: return@runCatching false
                // Older versions stored only the UUID. Require the entire generated filename.
                val matching=if(original.startsWith("$APP_NAME-") || original.startsWith("OpenFuel-"))display==original else
                    Regex("OpenFuel-[0-9]{4}-[0-9]{2}-[0-9]{2}-"+Regex.escape(original)+"[.]ofb").matches(display)
                matching && old!=uri && !folder.remove(old)
            }.getOrDefault(true)
        }
        val status=if(retry.isEmpty())"Verified  ·  $today" else "Verified  ·  $today  ·  Older copies pending cleanup"
        check(prefs.edit().putString(history,(retry+items.takeLast(keep)).joinToString("\n")).putString("status",status).commit())
    } finally {key?.fill(0.toChar())}
}
fun copyFailure(c:Context) {
    c.archivePrefs().edit().putString("status","Backup failed. Check folder access and available space.").apply()
    if(!notificationsAllowed(c))return
    val m=c.getSystemService(NotificationManager::class.java) ?: return
    m.createNotificationChannel(NotificationChannel("copies","Backup status",NotificationManager.IMPORTANCE_DEFAULT))
    try {
        m.notify(804,Notification.Builder(c,"copies").setSmallIcon(R.drawable.flame_layer)
            .setContentTitle(APP_NAME).setContentText("Backup failed. Review Backup centre.")
            .setContentIntent(openAction(c,"diary")).setAutoCancel(true).build())
    } catch(_:SecurityException) {
        // The saved failure status remains available even if alerts were just disabled.
    }
}
class BackupJob:JobService() {
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    private var running:Job?=null
    override fun onStartJob(params:JobParameters):Boolean {
        running=scope.launch {
            try {scheduledCopy(applicationContext)}
            catch(_:Exception){if(isActive)copyFailure(applicationContext)}
            if(isActive)jobFinished(params,false)
        }
        return true
    }
    override fun onStopJob(params:JobParameters):Boolean {running?.cancel();return true}
    override fun onDestroy(){scope.cancel();super.onDestroy()}
}
