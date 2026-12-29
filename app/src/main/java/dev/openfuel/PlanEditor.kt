package dev.openfuel

import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.time.LocalDate
import kotlin.math.abs

@Composable
fun Targets(vm: DiaryModel, book: Book) {
    val date = vm.nav.day
    val original = book.plan(date)
    var split by rememberSaveable { mutableStateOf(original.training != null) }
    var tab by rememberSaveable { mutableIntStateOf(if (book.isTraining(date)) 1 else 0) }
    var rest by rememberSaveable { mutableStateOf(original.rest.values.map { it.field() }) }
    var training by rememberSaveable { mutableStateOf((original.training ?: original.rest).values.map { it.field() }) }
    var weekdays by rememberSaveable { mutableStateOf(original.weekdays.toList()) }
    var weekly by rememberSaveable { mutableStateOf(original.weekly?.field().orEmpty()) }
    var history by rememberSaveable { mutableStateOf(false) }
    if (history) {
        BackHandler { history = false }
        PlanHistory(vm,book) { history = false }
        return
    }
    val base = nutrition(rest, false)
    val workout = if (split) nutrition(training, false) else null
    val budget = weekly.number()
    val valid = base != null && (!split || workout != null) &&
        (weekly.isBlank() || (budget != null && budget in 0.001..999999.0))
    val plan = if (!valid) null else GoalPlan(date, base!!, workout, if (split) weekdays.toSet() else emptySet(), budget)
    val preview = remember(book, plan) { plan?.let { book.changePlan(it).week(date) } }
    val next = book.plans.firstOrNull { it.start > date }
    Form(vm,"Daily goals","Save goals",valid,{
        vm.update(book.changePlan(plan!!),"Goals saved") { vm.nav.close() }
    }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Note("Effective from",size=13)
                Title(date.fmt("d MMM yyyy"),19)
            }
            TextButton({history=true}) { Text("Goal history") }
        }
        if (next != null) Note("The next plan starts on " + next.start.fmt("d MMM yyyy") + ".",size=13)
        SwitchRow("Training and rest days", split) { on ->
            split = on
            if (on && original.training == null && training.all { it.isEmpty() }) training = rest
            tab = if (on) 1 else 0
        }
        if (split) {
            Note("Select your usual training days. You can override a single date in the diary.",size=13)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                listOf("Mon","Tue","Wed","Thu","Fri","Sat","Sun").forEachIndexed { i, name ->
                    val d = i+1
                    val on = d in weekdays
                    Box(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(13.dp))
                        .background(if (on) Accent else Panel).clickable {
                            weekdays = if (on) weekdays - d else weekdays + d
                        }.semantics { selected = on }, contentAlignment=Alignment.Center) {
                        Text(name, color=if (on) Ink else Snow, fontSize=13.sp)
                    }
                }
            }
            Choices(listOf("Rest targets","Training targets"),tab) {tab=it}
        }
        NutrientFields(if (split && tab == 1) training else rest,false) {
            if (split && tab == 1) training=it else rest=it
        }
        Note("Leave any target blank to turn it off.",size=13)
        HorizontalDivider(color=Raised)
        Title("Weekly budget",20)
        Input("Weekly calories (optional)",weekly,hint="Sum of daily targets",digits=6) { weekly=it }
        if (preview != null) {
            val amount = preview.budget
            Column(Modifier.fillMaxWidth().panel().padding(16.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                Note(preview.start.fmt("d MMM")+" – "+preview.end.fmt("d MMM"),size=13)
                if (amount != null) Title(amount.display(0)+" kcal",24,Accent)
                else Note("Set all seven daily targets or enter a weekly total to see this week’s budget.")
                Note("The last plan in each Monday–Sunday week sets the weekly override. Daily targets stay independent.",size=12)
            }
        } else Note("Check both targets and your weekly total.",color=Pink)
    }
}

@Composable
private fun PlanHistory(vm: DiaryModel, book: Book, close: () -> Unit) {
    var remove by remember { mutableStateOf<GoalPlan?>(null) }
    remove?.let { plan ->
        Confirm("Remove this plan?", "The previous targets will apply from " + plan.start.fmt("d MMM yyyy") + " until the next change. Food logs stay intact.",
            "Remove",{remove=null}) {
            vm.update(book.copy(plans=book.plans-plan),"Plan removed") { remove=null; vm.nav.close() }
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            RoundButton("back","Back to goals",Snow,Panel,close)
            Title("Goal history",24,modifier=Modifier.padding(start=8.dp))
        }
        Note("Choose a date in your diary to change goals from that date forward.")
        for (p in book.plans.asReversed()) {
            Column(Modifier.fillMaxWidth().panel().padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Title(p.start.fmt("d MMM yyyy"),19,Accent,Modifier.weight(1f))
                    IconButton({remove=p},Modifier.semantics {contentDescription="Remove plan "+p.start}) {Glyph("trash",Mist,19)}
                }
                Note((if(p.training==null) "Daily" else "Rest")+"  ·  "+p.rest.kcal.display()+" kcal")
                Text(p.rest.summary())
                p.training?.let {
                    Note("Training  ·  "+it.kcal.display()+" kcal")
                    Text(it.summary())
                    Note(p.weekdays.sorted().joinToString("  ") { d -> listOf("Mon","Tue","Wed","Thu","Fri","Sat","Sun")[d-1] }.ifBlank {"Manual selection"})
                }
                p.weekly?.let {Note("Weekly budget  ·  "+it.display()+" kcal")}
            }
        }
        Title("Original targets",18)
        Note(book.goals.kcal.display()+" kcal  ·  "+book.goals.summary())
    }
}

@Composable
fun JournalEditor(vm: DiaryModel, book: Book) {
    val date = vm.nav.day
    val info = book.info(date)
    var note by rememberSaveable { mutableStateOf(info.note) }
    val hasFood=book.on(date).isNotEmpty()
    var done by rememberSaveable { mutableStateOf(book.foodDayComplete(date)) }
    var type by rememberSaveable { mutableIntStateOf(when(info.training) { null -> 0; true -> 1; false -> 2 }) }
    val plan = book.plan(date)
    val split = plan.training != null
    val changed = DayInfo(note.trim(),if(hasFood)done else info.complete, if (!split) info.training else listOf(null,true,false)[type])
    val updated = book.withInfo(date,changed)
    val target = updated.target(date)
    var discard by rememberSaveable { mutableStateOf(false) }
    var savingForGoals by rememberSaveable { mutableStateOf(false) }
    fun openGoals() {
        vm.nav.journal=false
        vm.nav.goals=true
    }
    fun goBack() {
        if (changed==info) vm.nav.close() else discard=true
    }
    BackHandler { goBack() }
    if (discard) Confirm("Discard day changes?", "Your edits to this day haven’t been saved.", "Discard",
        {discard=false}) {vm.nav.close()}
    if (savingForGoals) Confirm("Save this day first?", "Save your edits before opening daily goals.",
        "Save and continue", {savingForGoals=false}) {
        savingForGoals=false
        vm.update(updated,"Day saved") { openGoals() }
    }
    Form(vm,"Day details","Save day",true,{
        vm.update(updated,"Day saved") { vm.nav.close() }
    },back=::goBack) {
        Title(date.fmt("EEEE, d MMM yyyy"),19,Accent)
        if (split) {
            Choices(listOf("Schedule","Training","Rest"),type) {type=it}
            Note(if(updated.isTraining(date)) "Training day" else "Rest day")
        }
        Column(Modifier.fillMaxWidth().panel().clickable(enabled=!vm.busy) {
            if (changed==info) openGoals() else savingForGoals=true
        }.padding(16.dp)) {
            Note("Daily goals  ·  Tap to edit",size=13)
            Title(if(target.kcal>0) target.kcal.display()+" kcal" else "Set daily goals",21)
            Note(target.summary(),size=13)
        }
        SwitchRow("Day complete",done,enabled=hasFood) {done=it}
        Note(if(hasFood)"Completed days count toward goal consistency. Changing a food entry reopens the day."
            else "Log food to mark this day complete. You can still save notes.",size=13)
        OutlinedTextField(note,{if(it.length<=2000) note=it},Modifier.fillMaxWidth(),
            label={Text("Daily notes")},minLines=4,maxLines=10,shape=RoundedCornerShape(16.dp),
            supportingText={Text("${note.length} / 2000")})
    }
}
