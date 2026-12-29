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

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.health.connect.HealthConnectManager
import android.health.connect.HealthConnectException
import android.health.connect.ReadRecordsRequestUsingFilters
import android.health.connect.ReadRecordsResponse
import android.health.connect.TimeInstantRangeFilter
import android.health.connect.datatypes.WeightRecord
import android.os.Build
import android.os.Bundle
import android.os.OutcomeReceiver
import androidx.annotation.RequiresApi
import java.time.ZoneId

private const val readWeight="android.permission.health.READ_WEIGHT"
private const val rationale="$APP_NAME reads the latest weight on the date you choose. You review the value before saving. Imported weights stay in the local diary and are included in your own exports. No background reads or uploads."

class WeightPrivacyActivity: Activity() {
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        setContentView(android.widget.TextView(this).apply {
            setPadding(64,140,64,48)
            textSize=18f
            text="$APP_NAME\n\n$rationale\n\nYou can revoke access in Health Connect. Remove a saved value by clearing weight in the daily check-in."
        })
    }
}

internal fun weightDay(date:LocalDate,zone:ZoneId)=
    date.atStartOfDay(zone).toInstant() to date.plusDays(1).atStartOfDay(zone).toInstant()

@RequiresApi(34)
private fun latestWeight(context:Context,date:LocalDate,reply:(Double?,String?)->Unit) {
    val zone=ZoneId.systemDefault()
    val manager=context.getSystemService(HealthConnectManager::class.java)
    if(manager==null) {reply(null,"Health Connect is unavailable on this device.");return}
    val (from,until)=weightDay(date,zone)
    val period=TimeInstantRangeFilter.Builder().setStartTime(from).setEndTime(until).build()
    val request=ReadRecordsRequestUsingFilters.Builder(WeightRecord::class.java).setTimeRangeFilter(period)
        .setAscending(false).setPageSize(1).build()
    try {
        manager.readRecords(request,context.mainExecutor,object:OutcomeReceiver<ReadRecordsResponse<WeightRecord>,HealthConnectException> {
            override fun onResult(result:ReadRecordsResponse<WeightRecord>) {
                val kg=result.records.firstOrNull()?.weight?.inGrams?.div(1000)
                if(kg!=null && kg in 0.001..999.99) reply(kg.display(3).toDouble(),null)
                else reply(null,"No available weight for that day.")
            }
            override fun onError(error:HealthConnectException) {reply(null,"Check Health Connect access and try a recent date.")}
        })
    } catch(e:Exception) {reply(null,"Health Connect couldn’t read that date.")}
}

@Composable fun HealthImport(vm:DiaryModel,book:Book) {
    Title("Health Connect",20)
    if(Build.VERSION.SDK_INT<34) {
        Note("One-day weight import is available on Android 14 and newer. Manual check-ins are always available.")
        return
    }
    val context=LocalContext.current
    var epoch by rememberSaveable {mutableLongStateOf(vm.nav.day.toEpochDay())}
    val date=LocalDate.ofEpochDay(epoch)
    var kg by rememberSaveable {mutableStateOf<Double?>(null)}
    var reading by remember {mutableStateOf(false)}
    var result by remember {mutableStateOf("")}
    fun read() {
        result=""
        reading=true
        if(Build.VERSION.SDK_INT>=34) latestWeight(context,date) { value,reason ->
            if(epoch==date.toEpochDay()) {kg=value; result=reason.orEmpty()}
            reading=false
        }
    }
    val ask=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if(it) read() else result="Access unavailable. You can still enter a weight manually."
    }
    Note(rationale,size=13)
    PickDate(date) {epoch=it.toEpochDay();kg=null;result=""}
    OutlinedButton({
        if(context.checkSelfPermission(readWeight)==PackageManager.PERMISSION_GRANTED) read() else ask.launch(readWeight)
    },Modifier.fillMaxWidth(),enabled=!reading && date<=vm.nav.today) {Text(if(reading) "Reading…" else "Review weight")}
    if(result.isNotBlank()) Note(result)
    kg?.let { weight ->
        ReviewWeight(vm,book,date,weight,{kg=null}) {kg=null;result="Weight saved."}
    }
}
@Composable internal fun ReviewWeight(vm:DiaryModel,book:Book,date:LocalDate,weight:Double,cancel:()->Unit,saved:()->Unit) {
    val current=book.stats(date)
    Confirm("Save "+weight.display(3)+" kg?",date.fmt("d MMM yyyy")+
        if(current.weight>0) "  ·  Replaces "+current.weight.display(3)+" kg." else "  ·  From Health Connect.",
        "Save weight",cancel) {
        vm.update(book.record(date,current.copy(weight=weight)),onDone=saved)
    }
}
