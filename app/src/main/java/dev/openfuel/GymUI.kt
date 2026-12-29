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


@Composable fun FitnessSettings(vm:DiaryModel,b:Book) {
    val g=b.gym
    var clocks by rememberSaveable {mutableStateOf(g.times)}
    var tags by rememberSaveable {mutableStateOf(g.tags)}
    var protein by rememberSaveable {mutableStateOf(g.protein)}
    var supp by rememberSaveable {mutableStateOf(g.supplements)}
    var caffeine by rememberSaveable {mutableStateOf("caffeine" in b.tracking.selected)}
    var water by rememberSaveable {mutableStateOf(g.water.takeIf {it>0}?.toString().orEmpty())}
    var weight by rememberSaveable {mutableStateOf(g.weight.field())}
    val ml=water.wholeAmount()
    val kg=weight.ifBlank {"0"}.number()
    Form(vm,"Gym & tracking","Save tracking",ml!=null && kg!=null && kg<=999.99,{
        val gym=g.copy(times=clocks,tags=tags,protein=protein,supplements=supp,water=ml!!,weight=kg!!)
        val keys=b.tracking.selected
        val t=b.tracking.copy(selected=if(caffeine)keys+"caffeine" else keys-"caffeine")
        vm.update(b.copy(gym=gym,tracking=t),"Tracking updated") {vm.nav.close()}
    }) {
        Note("Choose what to show. Turning a tracker off keeps your history.")
        Column(Modifier.fillMaxWidth().panel().padding(15.dp)) {
            SwitchRow("Meal timestamps",clocks){clocks=it}
            SwitchRow("Workout meal tags",tags){tags=it}
            SwitchRow("Protein by meal",protein){protein=it}
            SwitchRow("Caffeine",caffeine){caffeine=it}
            SwitchRow("Supplement tracker",supp){supp=it}
        }
        if(caffeine) Note("Enter mg on a food or in Quick add. Enable meal timestamps for the caffeine timeline.",size=13)
        if(supp) Note("Save, then open Supplements in Settings or the diary to set your schedule.",size=13)
        Title("Optional goals",19)
        Input("Daily water (ml)",water,whole=true){water=it}
        Input("Goal weight (kg)",weight){weight=it}
        Note("Leave either goal blank to hide it. Changes affect comparisons across the selected report period.",size=13)
    }
}

@Composable fun PhaseControls(vm:DiaryModel,b:Book,day:LocalDate) {
    val phase=b.gym.phase(day)
    Title("Fitness phase",19)
    Note(day.fmt("d MMM yyyy")+"  ·  "+(phase ?: "Unassigned"))
    Note("Label this date and the days until the next phase. Applying a saved profile also starts a phase.",size=13)
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        (profilesList+"").forEach {name ->
            FilterChip(phase.orEmpty()==name,{
                vm.update(b.copy(gym=b.gym.copy(phases=b.gym.phases+(day to name))),"Phase updated")
            },{Text(name.ifBlank {"End phase"})},enabled=!vm.busy)
        }
    }
    b.gym.phases.toSortedMap(reverseOrder()).forEach { (start,name) ->
        Row(verticalAlignment=Alignment.CenterVertically) {
            Note(start.fmt("d MMM yyyy")+"  ·  "+name.ifBlank {"Ended"},Modifier.weight(1f))
            TextButton({vm.update(b.copy(gym=b.gym.copy(phases=b.gym.phases-start)),"Phase removed")}){Text("Remove")}
        }
    }
}

@Composable fun DoseLine(vm:DiaryModel,b:Book,s:Supplement,d:Dose) {
    val done=d in s.taken
    val missed=!done && d.date<vm.nav.today
    val left=s.left
    Row(Modifier.fillMaxWidth().toggleable(done,d.date<=vm.nav.today && !vm.busy,Role.Checkbox) {
        vm.update(b.copy(gym=b.gym.change(s.toggle(d.date,d.minute))),if(done)"Dose unmarked" else "Dose recorded")
    }.padding(vertical=7.dp),verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(s.name,fontWeight=FontWeight.Medium)
            Note(d.minute.clockLabel()+"  ·  "+s.amount.display(3)+" "+s.unit+if(missed)"  ·  Missed" else "",size=13)
            if(left!=null && left<=s.low) Note("Low stock  ·  "+left.display(3)+" "+s.unit,color=Peach,size=12)
        }
        Checkbox(done,null)
    }
}

@Composable fun SupplementCard(vm:DiaryModel,b:Book) {
    val todo=b.gym.scheduled(vm.nav.day)
    Column(Modifier.fillMaxWidth().panel().padding(16.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Title("Supplements",19,modifier=Modifier.weight(1f))
            TextButton({vm.nav.page=Page.SUPPLEMENTS}){Text("Manage")}
        }
        if(todo.isEmpty()) Note("Nothing scheduled. Add a supplement in Manage.")
        else {
            Note(todo.count {it.second in it.first.taken}.toString()+" of "+todo.size+" taken",color=Accent)
            todo.forEach {(s,d)-> DoseLine(vm,b,s,d)}
        }
    }
}

@Composable fun Supplements(vm:DiaryModel,b:Book) {
    val nav=vm.nav
    val g=b.gym
    var tab by rememberSaveable {mutableIntStateOf(0)}
    var adding by rememberSaveable {mutableStateOf(false)}
    var refill by rememberSaveable {mutableStateOf("")}
    var stop by remember {mutableStateOf<Supplement?>(null)}
    val date=nav.day
    if(adding) {
        BackHandler {adding=false}
        AddSupplement(vm,b) {adding=false;tab=0}
        return
    }
    ToolScreen("Supplements",nav::close) {
        PickDate(date){nav.day=it}
        Choices(listOf("Daily","Schedule","History"),tab){tab=it}
        when(tab) {
            0 -> {
                val items=g.scheduled(date)
                if(items.isEmpty()) Note("No supplements scheduled for this date.")
                else Column(Modifier.fillMaxWidth().panel().padding(15.dp)) {
                    items.forEach { (s,d)-> DoseLine(vm,b,s,d) }
                }
            }
            1 -> {
                Note("End a schedule before changing the amount or times. Previous doses stay in History.",size=13)
                g.items.filter {it.until==null}.forEach {s ->
                    key(s.id) {
                        Column(Modifier.fillMaxWidth().panel().padding(16.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
                            Title(s.name,19)
                            Note(s.amount.display(3)+" "+s.unit+"   ·   "+s.times.joinToString(", "){it.clockLabel()})
                            Note("From "+s.since.fmt("d MMM yyyy")+"  ·  Reminders "+if(s.reminder)"on" else "off",size=12)
                            s.left?.let {v -> Note("In stock  ·  "+v.display(3)+" "+s.unit,color=if(v<=s.low) Peach else Mint)}
                            if(refill==s.id) {
                                var amount by rememberSaveable {mutableStateOf("")}
                                Input("New stock ("+s.unit+")",amount){amount=it}
                                val new=amount.number()
                                TextButton({vm.update(b.copy(gym=g.change(s.copy(stock=new!!+s.amount*s.taken.size))),"Stock updated"){refill=""}},enabled=new!=null) { Text("Update stock") }
                            }
                            Row {
                                TextButton({refill=if(refill==s.id)"" else s.id}){Text(if(refill==s.id)"Cancel" else "Set stock")}
                                TextButton({stop=s}){Text("End schedule",color=Pink)}
                            }
                        }
                    }
                }
            }
            else -> {
                Note("30 days through "+date.fmt("d MMM yyyy")+"  ·  Tap a date to review doses.")
                repeat(30){ i ->
                    val day=date.minusDays(i.toLong())
                    val items=g.scheduled(day)
                    if(items.isNotEmpty() && day<=nav.today) {
                        Column(Modifier.fillMaxWidth().panel(16).clickable {nav.day=day;tab=0}.padding(14.dp)) {
                            val missing=items.filter {it.second !in it.first.taken}
                            Text(day.fmt("EEE d MMM")+"  ·  "+(items.size-missing.size)+"/"+items.size+" taken")
                            if(missing.isNotEmpty()) Note((if(day==nav.today)"Pending" else "Missed")+"  ·  "+missing.joinToString {it.first.name+" "+it.second.minute.clockLabel()},size=12)
                        }
                    }
                }
            }
        }
        Primary("Add supplement"){adding=true}
        Note("Supplements track completion only. Log any calories or caffeine separately as food.",size=13)
    }
    stop?.let {s->
        Confirm("End "+s.name+"?","Future reminders will stop. Recorded doses will stay in your history.","End",{stop=null}){
            val end=maxOf(nav.today.minusDays(1),s.taken.maxOfOrNull {it.date} ?: java.time.LocalDate.MIN)
            val next=if(end<s.since) g.copy(items=g.items-s) else g.change(s.copy(until=end,reminder=false))
            vm.update(b.copy(gym=next),"Schedule ended"){stop=null}
        }
    }
}

@Composable private fun AddSupplement(vm:DiaryModel,b:Book,back:()->Unit) {
    val c=LocalContext.current
    var name by rememberSaveable {mutableStateOf("")}
    var unit by rememberSaveable {mutableStateOf("")}
    var amount by rememberSaveable {mutableStateOf("")}
    var times by rememberSaveable {mutableStateOf(listOf(480))}
    var reminder by rememberSaveable {mutableStateOf(false)}
    var stock by rememberSaveable {mutableStateOf("")}
    var low by rememberSaveable {mutableStateOf("")}
    val request=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        reminder=it
        if(!it) vm.message="Notifications are off. The schedule can still be saved."
    }
    val s=Supplement(name.trim(),amount.number() ?: 0.0,unit.trim(),times,vm.nav.day,
        if(stock.isBlank()) null else stock.number() ?: -1.0,low.ifBlank {"0"}.number() ?: -1.0,reminder)
    fun choose(old:Int?) {
        val at=old ?: 720
        android.app.TimePickerDialog(c,{_,h,m-> val v=h*60+m
            if(v in times && v!=old) vm.message="That time is already on your schedule."
            else times=(times.filterNot {it==old}+v).sorted()
        },at/60,at%60,true).show()
    }
    Form(vm,"New supplement","Save supplement",s.valid(),{
        vm.update(b.copy(gym=b.gym.change(s)),"Supplement added",onDone=back)
    },back) {
        Note("Daily from "+s.since.fmt("d MMM yyyy"))
        Input("Supplement name",name,numeric=false){name=it}
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Input("Amount",amount,Modifier.weight(1f),unitHint=unit){amount=it}
            Input("Unit",unit,Modifier.weight(1f),false,"g, mg, scoop"){if(it.length<=20)unit=it}
        }
        Title("Daily times",19)
        times.forEach {m->
            Row(Modifier.fillMaxWidth().panel(16),verticalAlignment=Alignment.CenterVertically) {
                TextButton({choose(m)},Modifier.weight(1f)){Text(m.clockLabel())}
                IconButton({times=times-m},Modifier.semantics {contentDescription="Remove "+m.clockLabel()},enabled=times.size>1){Glyph("close",Mist,18)}
            }
        }
        TextButton({choose(null)}){Text("Add time")}
        SwitchRow("Daily notifications",reminder) {
            if(it && !notificationsAllowed(c)) request.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            else reminder=it
        }
        Title("Inventory",18)
        Note("Optional. Use the same unit as the serving.",size=13)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Input("In stock",stock,Modifier.weight(1f),unitHint=unit){stock=it}
            Input("Low at",low,Modifier.weight(1f),unitHint=unit){low=it}
        }
    }
}
