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

import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.io.File
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.lazy.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.selection.toggleable
import kotlinx.coroutines.*

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.Typeface

import android.content.Intent
import java.io.OutputStream

@Composable fun PhotoComparison(span:Span) {
    val c=LocalContext.current.applicationContext
    val dates by produceState<List<LocalDate>>(emptyList(),span) {
        value=withContext(Dispatchers.IO){c.photoFolder().listFiles().orEmpty().filter {it.extension=="jpg"}
            .mapNotNull {runCatching {LocalDate.parse(it.nameWithoutExtension)}.getOrNull()}
            .filter {it in span.first..span.last}.sorted()}
    }
    AnalysisPanel("Photo comparison") {
        if(dates.size<2) Note("Choose a range with two photos from Body journal.")
        else Row(horizontalArrangement=Arrangement.spacedBy(9.dp)) {
            repeat(2){i->
                var pos by remember(dates){mutableIntStateOf(if(i==0)0 else dates.lastIndex)}
                val date=dates[pos]
                val image by produceState<Bitmap?>(null,date){
                    value=withContext(Dispatchers.IO){BitmapFactory.decodeFile(c.photo(date).path,BitmapFactory.Options().apply {inSampleSize=2})}
                }
                Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height(206.dp).clip(RoundedCornerShape(15.dp)).background(Raised)) {
                        image?.let {Image(it.asImageBitmap(),"Progress on $date",Modifier.fillMaxSize())}
                    }
                    Note(date.fmt("d MMM yy"))
                    Row {
                        IconButton({pos--},enabled=pos>0,modifier=Modifier.semantics {contentDescription="Previous photo "+(i+1)}){Glyph("back",Accent,16)}
                        IconButton({pos++},enabled=pos<dates.lastIndex,modifier=Modifier.semantics {contentDescription="Next photo "+(i+1)}){Glyph("next",Accent,16)}
                    }
                }
            }
        }
    }
}

private fun pen(size:Float,color:Long,bold:Boolean=false)=Paint(Paint.ANTI_ALIAS_FLAG).apply {
    this.color=color.toInt(); textSize=size
    typeface=if(bold)Typeface.DEFAULT_BOLD else Typeface.DEFAULT
}
fun DeepReport.fullRange()=if(completeOnly)DeepReport(b,span,today) else this

fun DeepReport.card(out:OutputStream,other:DeepReport?=null) {
    val bmp=Bitmap.createBitmap(1080,1080,Bitmap.Config.ARGB_8888)
    try {
        val c=android.graphics.Canvas(bmp)
        c.drawColor(0xff111017.toInt())
        val lavender=0xffccb9ff
        val ink=0xff281a43
        val white=0xfffaf7ff
        val muted=0xffccc4dc
        fun label(text:String,x:Int,y:Int,width:Int,size:Int,color:Long,bold:Boolean=false) {
            val paint=pen(size.toFloat(),color,bold)
            val w=paint.measureText(text)
            if(w>width)paint.textSize*=width/w
            c.drawText(text,x.toFloat(),y.toFloat(),paint)
        }
        label("OpenFuel",64,101,390,54,lavender,true)
        label(span.shortLabel(),485,98,530,37,white)
        c.drawRoundRect(60f,151f,1020f,458f,48f,48f,pen(1f,lavender))
        label(foodMode(completeOnly),101,222,620,37,ink,true)
        label("${food.size}/${days.size} days",763,222,215,32,ink)
        label(if(food.isEmpty())"No food data" else mean(0).pretty(" kcal/day",0),101,338,860,92,ink,true)
        if(other!=null) {
            val baseline=other.mean(0).pretty(" kcal/day",0)
            val reference=if(other.food.isEmpty())"No food data" else "vs "+baseline
            label(reference+"   ·   "+other.span.shortLabel()+"   ·   ${other.food.size}/${other.days.size} food days",102,411,868,31,ink)
        } else label("Daily average on included food days",102,411,860,32,ink)
        val counts=adherence(0)
        listOf("Protein","Carbs","Fat","Water","Weight","On target").forEachIndexed {i,name->
            val x=72+i%3*329
            val y=552+i/3*201
            val t=coreMeasures[(i+1)%6]
            val values=days.mapNotNull {t.value(it)}
            val value=if(i==5)ratioText(counts.first,counts.second) else t.fmt(values.mean())
            val coverage=when {
                i!=5->values.size.daysLabel()
                counts.second==0->"No goal days"
                else->"${counts.first}/${counts.second} goal days"
            }
            label(name,x,y,285,32,muted)
            label(value,x,y+68,282,50,white,true)
            label(coverage,x,y+116,285,28,lavender)
        }
        label("Daily averages use recorded values. Water and weight use all dates.",72,970,940,28,muted)
        label("On target means within 10% of goal on completed food days.",72,1017,938,28,muted)
        check(bmp.compress(Bitmap.CompressFormat.PNG,100,out))
    }finally {bmp.recycle()}
}

@Composable fun ReportExport(vm:DiaryModel,a:DeepReport,other:DeepReport) {
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    val base="OpenFuel-"+a.span.first+"-"+a.span.last
    val csv=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")){uri->
        uri?.let {vm.exportReport(it){a.csv(other)}}
    }
    val full=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")){uri->
        uri?.let {vm.exportReport(it){a.fullRange().csv()}}
    }
    val pdf=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")){uri->
        if(uri!=null)vm.runTask("Couldn’t save the PDF."){
            withContext(Dispatchers.IO){checkNotNull(ctx.contentResolver.openOutputStream(uri,"wt")).use {a.pdf(other,it)}}
            vm.message="PDF saved"
        }
    }
    val card=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")){uri->
        if(uri!=null) vm.runTask("Couldn’t save the card.") {
            withContext(Dispatchers.IO){checkNotNull(ctx.contentResolver.openOutputStream(uri,"wt")).use {a.card(it,other)}}
            vm.message="Card saved"
        }
    }
    AnalysisPanel("Export this period") {
        Note("The CSV shows both periods, one row per date in each. The PDF compares averages and lists selected dates.")
        Note("Reports contain private information. Photos stay out of all reports.",size=13)
        Primary("Summary CSV",!vm.busy){csv.launch("$base-summary.csv")}
        Primary("Progress PDF",!vm.busy){pdf.launch("$base.pdf")}
    }
    AnalysisPanel("Full range CSV") {
        Note("All logged food days in the selected range, including open days. This ignores the food filter. Use Backup centre for a restorable diary.")
        Primary("Detailed CSV",!vm.busy){full.launch("$base-all-days.csv")}
    }
    AnalysisPanel("Summary card") {
        Note("Shows core averages, calorie comparison and goal consistency. Sharing opens the Android chooser.")
        Primary("Save image",!vm.busy){card.launch("$base.png")}
        TextButton({scope.launch {
            runCatching {
                val uri=withContext(Dispatchers.IO){
                    val dir=File(ctx.cacheDir,"cards").apply {mkdirs()}
                    dir.listFiles().orEmpty().filter {it.lastModified()<System.currentTimeMillis()-86400000}.forEach {it.delete()}
                    val file=File(dir,"OpenFuel-"+uid()+".png")
                    file.outputStream().use {a.card(it,other)}
                    androidx.core.content.FileProvider.getUriForFile(ctx,ctx.packageName+".cards",file)
                }
                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM,uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),"Share summary"))
            }.onFailure {vm.message="Couldn’t share this card."}
        }}){Text("Share card")}
    }
}
