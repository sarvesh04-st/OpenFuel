package dev.openfuel

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.time.LocalDate
import kotlin.math.abs

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

internal fun Context.photoFolder() = File(filesDir,"progress")
internal fun Context.photo(date:LocalDate) = File(photoFolder(),date.toString()+".jpg")

// Limit decode dimensions before loading an image. The app stores a resized copy without the source metadata.
internal fun saveProgressPhoto(context:Context,date:LocalDate,uri:Uri) {
    val resolver=context.contentResolver
    val bounds=BitmapFactory.Options().apply {inJustDecodeBounds=true}
    checkNotNull(resolver.openInputStream(uri)).use {BitmapFactory.decodeStream(it,null,bounds)}
    require(bounds.outWidth>0 && bounds.outHeight>0)
    val options=BitmapFactory.Options().apply {inSampleSize=1}
    while(maxOf(bounds.outWidth,bounds.outHeight)/options.inSampleSize>1900) options.inSampleSize*=2
    val bitmap=checkNotNull(checkNotNull(resolver.openInputStream(uri)).use {BitmapFactory.decodeStream(it,null,options)})
    val orientation=runCatching {
        checkNotNull(resolver.openInputStream(uri)).use {ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION,1)}
    }.getOrDefault(1)
    val matrix=android.graphics.Matrix().apply {
        when(orientation) {
            2 -> setScale(-1f,1f)
            3 -> setRotate(180f)
            4 -> setScale(1f,-1f)
            5 -> {setRotate(90f);postScale(-1f,1f)}
            6 -> setRotate(90f)
            7 -> {setRotate(-90f);postScale(-1f,1f)}
            8 -> setRotate(-90f)
        }
    }
    val image=Bitmap.createBitmap(bitmap,0,0,bitmap.width,bitmap.height,matrix,true)
    val dir=context.photoFolder()
    check(dir.isDirectory || dir.mkdirs())
    val tmp=File(dir,date.toString()+".part")
    try {
        tmp.outputStream().use {check(image.compress(Bitmap.CompressFormat.JPEG,90,it));it.fd.sync()}
        Files.move(tmp.toPath(),context.photo(date).toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING)
    } finally {
        if(tmp.exists()) tmp.delete()
        if(image!==bitmap) image.recycle()
        bitmap.recycle()
    }
}

@Composable fun BodyLog(vm:DiaryModel,book:Book) {
    val nav=vm.nav
    val date=nav.day
    val original=book.measurements[date].orEmpty()
    var fields by rememberSaveable(date) {mutableStateOf(dimensions.associateWith {original[it]?.display(3).orEmpty()})}
    val row=fields.readAmounts()
    val valid=row!=null && row.values.all {it in 0.001..9999.0}
    var clear by remember {mutableStateOf(false)}
    var tab by rememberSaveable {mutableIntStateOf(0)}
    val change=valid && row!=original
    fun save() {
        val next=if(row.isNullOrEmpty()) book.measurements-date else book.measurements+(date to row)
        vm.update(book.copy(measurements=next),"Measurements saved") {nav.close()}
    }
    var leaving by remember {mutableStateOf<LocalDate?>(null)}
    fun choose(newDate:LocalDate) {
        if(row!=original) leaving=newDate else nav.day=newDate
    }
    leaving?.let { target ->
        Confirm("Discard unsaved measurements?","Switch to "+target.fmt("d MMM yyyy")+"?","Discard",{leaving=null}) {
            nav.day=target;leaving=null
        }
    }
    if(clear) Confirm("Clear measurements?","Remove measurements for "+date.fmt("d MMM yyyy")+"?","Clear",{clear=false}) {save()}
    var discard by remember {mutableStateOf(false)}
    fun back() {
        if(row!=original) discard=true else nav.close()
    }
    BackHandler {back()}
    if(discard) Confirm("Discard unsaved measurements?","Your saved measurements will stay the same.","Discard",{discard=false}) {
        discard=false;nav.close()
    }
    ToolScreen("Body journal",::back) {
        PickDate(date,::choose)
        Choices(listOf("Measurements","Photos","History"),tab) {tab=it}
        when(tab) {
            0 -> {
                Note("Centimetres  ·  Fill in only what you track.")
                dimensions.chunked(2).forEach { pair ->
                    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        for(name in pair) Input(name,fields[name].orEmpty(),Modifier.weight(1f)) {v -> fields=fields+(name to v)}
                    }
                }
                if(!valid) Note("Use positive measurements up to 9999 cm.",color=Pink)
                Primary("Save measurements",change && !vm.busy) {if(row.isNullOrEmpty()) clear=true else save()}
            }
            1 -> Photos(vm,date,::choose)
            2 -> {
                if(book.measurements.isEmpty()) Note("Saved measurements will appear here.")
                for((d,measures) in book.measurements.toSortedMap(reverseOrder())) {
                    Column(Modifier.fillMaxWidth().panel().clickable {choose(d);tab=0}.padding(16.dp)) {
                        Title(d.fmt("d MMM yyyy"),18)
                        Note(measures.entries.joinToString("  ·  "){it.key+" "+it.value.display(2)+" cm"})
                    }
                }
            }
        }
    }
}

@Composable private fun Photos(vm:DiaryModel,date:LocalDate,choose:(LocalDate)->Unit) {
    val app=LocalContext.current.applicationContext
    val scope=rememberCoroutineScope()
    var tick by remember {mutableIntStateOf(0)}
    var busy by remember {mutableStateOf(false)}
    var deleting by remember {mutableStateOf(false)}
    var replace by remember {mutableStateOf(false)}
    val list by produceState(emptyList<LocalDate>(),tick) {
        value=withContext(Dispatchers.IO) {
            app.photoFolder().listFiles().orEmpty().filter {it.extension=="jpg"}.mapNotNull {
                runCatching { LocalDate.parse(it.nameWithoutExtension) }.getOrNull()
            }.sortedDescending()
        }
    }
    val image by produceState<Bitmap?>(null,date,tick) {
        value=null
        if(date in list || app.photo(date).exists()) value=withContext(Dispatchers.IO) {
            BitmapFactory.decodeFile(app.photo(date).path)
        }
    }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) {uri ->
        if(uri!=null) scope.launch {
            busy=true
            val success=withContext(Dispatchers.IO){runCatching {saveProgressPhoto(app,date,uri)}.isSuccess}
            if(!success) vm.message="Couldn’t import this image. Choose a different file."
            tick++
            busy=false
        }
    }
    Note("One private copy per day. Photos are optional in Backup centre and excluded from plain JSON. Keep your originals because uninstalling removes these copies.",size=13)
    image?.let { Image(it.asImageBitmap(),"Progress on "+date.fmt("d MMM"),Modifier.fillMaxWidth()
        .heightIn(max=340.dp).clip(RoundedCornerShape(22.dp)),contentScale=ContentScale.Fit) }
    Primary(if(date in list)"Replace photo" else "Choose photo",!busy) {
        if(date in list) replace=true else picker.launch("image/*")
    }
    if(date in list) TextButton({deleting=true},enabled=!busy) {Text("Delete private copy",color=Pink)}
    if(list.isNotEmpty()) {
        Title("Photo dates",18)
        list.forEach { d -> TextButton({choose(d)},enabled=!busy){Text(d.fmt("EEE, d MMM yyyy"))} }
    }
    if(replace) Confirm("Replace this photo?","The old private copy will be removed when you import a new one.","Choose new",{replace=false}) {
        replace=false;picker.launch("image/*")
    }
    if(deleting) Confirm("Delete this photo?","Delete the local copy for "+date.fmt("d MMM yyyy")+"?","Delete",{deleting=false}) {
        if(!app.photo(date).delete()) vm.message="Couldn’t remove the photo."
        deleting=false;tick++
    }
}
