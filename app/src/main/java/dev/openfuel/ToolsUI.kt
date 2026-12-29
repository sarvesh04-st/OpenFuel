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

enum class Page { NUTRITION, RECIPE, PLANNER, BODY, INSIGHTS, ANDROID, PROFILES, GYM, SUPPLEMENTS, ANALYTICS, VAULT }

@Composable fun ExtraPage(vm:DiaryModel,book:Book,page:Page) {
    when(page) {
        Page.NUTRITION -> NutrientSettings(vm,book)
        Page.RECIPE -> RecipeEditor(vm,book)
        Page.PLANNER -> MealPlanner(vm,book)
        Page.BODY -> BodyLog(vm,book)
        Page.INSIGHTS -> Insights(vm,book)
        Page.ANDROID -> AndroidOptions(vm,book)
        Page.PROFILES -> GoalProfiles(vm,book)
        Page.GYM -> FitnessSettings(vm,book)
        Page.SUPPLEMENTS -> Supplements(vm,book)
        Page.ANALYTICS -> Analytics(vm,book)
        Page.VAULT -> BackupPanel(vm,book)
    }
}

@Composable fun ToolRow(icon:String,title:String,detail:String,action:()->Unit) {
    Row(Modifier.fillMaxWidth().panel(19).clickable(onClick=action).padding(15.dp),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).background(Accent.copy(alpha=.12f),RoundedCornerShape(13.dp)),contentAlignment=Alignment.Center) {
            Glyph(icon,Accent,21,cut=Panel)
        }
        Column(Modifier.weight(1f).padding(horizontal=12.dp)) {
            Title(title,17)
            Note(detail,size=13)
        }
        Glyph("next",Mist,17)
    }
}

@Composable fun ToolMenu(vm:DiaryModel,book:Book) {
    val n=book.tracking.visible.size
    ToolRow("stack","Nutrition",when(n) {
        0 -> "Calories and macros only"
        1 -> "1 optional nutrient enabled"
        else -> "$n optional nutrients enabled"
    }) {vm.nav.page=Page.NUTRITION}
    ToolRow("bolt","Gym & tracking","Meal times, training tags, protein and supplements") {vm.nav.page=Page.GYM}
    if(book.gym.supplements) ToolRow("check","Supplements","Schedules, stock and history") {vm.nav.page=Page.SUPPLEMENTS}
    ToolRow("Trends","Advanced analytics","Compare periods, goals and fitness phases") {vm.nav.page=Page.ANALYTICS}
    ToolRow("goal","Goal profiles","Cut, maintenance, bulk and banking") {vm.nav.page=Page.PROFILES}
    ToolRow("calendar","Meal planner","Schedule meals without logging them") {vm.nav.page=Page.PLANNER}
    ToolRow("weight","Body journal","Measurements and progress photos") {vm.nav.page=Page.BODY}
    ToolRow("Trends","Progress reports","Monthly and yearly insights") {vm.nav.page=Page.INSIGHTS}
    ToolRow("Settings","Android & privacy","Widgets, reminders, Health Connect and lock") {vm.nav.page=Page.ANDROID}
}

@Composable fun ToolScreen(title:String,back:()->Unit,content:@Composable ColumnScope.()->Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal=18.dp)) {
        Row(Modifier.padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
            RoundButton("back","Back",Snow,Panel,back)
            Title(title,23,modifier=Modifier.weight(1f).padding(start=8.dp))
        }
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(top=4.dp,bottom=30.dp),
            verticalArrangement=Arrangement.spacedBy(14.dp),content=content)
    }
}

@Composable fun Welcome(vm:DiaryModel) {
    val restore=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) vm.inspect(uri)
    }
    ConfirmRestore(vm)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp),
        verticalArrangement=Arrangement.spacedBy(19.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Glyph("flame",Accent,35)
            Title("OpenFuel",28,modifier=Modifier.padding(start=8.dp))
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(cardBrush()).padding(24.dp),
            verticalArrangement=Arrangement.spacedBy(14.dp)) {
            Glyph("Diary",Ink,34)
            Title("Your food,\nyour diary.",37,Ink)
            Note("Log your own meals and macros. Everything works offline, without an account.",color=Ink,size=16)
        }
        Note("Start with just calories and macros. You can add nutrients and goals whenever you want.")
        ToolRow("goal","Set daily goals","Optional training and rest days") {vm.introduced();vm.nav.goals=true}
        ToolRow("export","Restore a diary","Use an OpenFuel JSON backup") {
            if(!vm.busy) restore.launch(arrayOf("application/json","text/plain","application/octet-stream"))
        }
        Primary("Open my diary") {vm.introduced()}
        Note("Use the centre + button to log food. Export a backup from Settings before switching phones.",size=13)
    }
}

@Composable fun SavedThemes(vm:DiaryModel) {
    val store=LocalContext.current.getSharedPreferences("themes",0)
    val look=currentLook
    var name by rememberSaveable {mutableStateOf("")}
    var names by remember {mutableStateOf(store.all.keys.sorted())}
    var deleting by remember {mutableStateOf<String?>(null)}
    Title("Saved themes",20)
    Row(verticalAlignment=Alignment.CenterVertically) {
        Input("Theme name",name,Modifier.weight(1f),numeric=false) {name=it}
        TextButton({
            val spec=listOf(look.tint.name,look.custom?.toString() ?: "",look.light,look.black).joinToString("|")
            store.edit().putString(name.trim(),spec).apply()
            names=store.all.keys.sorted()
            name=""
        },enabled=name.isNotBlank() && name.trim() !in names) {Text("Save")}
    }
    names.forEach { item ->
        Row(Modifier.fillMaxWidth().panel(15).clickable {
            val bits=store.getString(item,null)?.split("|") ?: return@clickable
            if(bits.size==4) vm.preferences.set(look.copy(tint=Tint.entries.firstOrNull {it.name==bits[0]} ?: Tint.LAVENDER,
                custom=bits[1].toIntOrNull(),light=bits[2].toBoolean(),black=bits[3].toBoolean()))
        }.padding(start=16.dp),verticalAlignment=Alignment.CenterVertically) {
            Text(item,Modifier.weight(1f))
            IconButton({deleting=item},Modifier.semantics {contentDescription="Remove theme $item"}) {Glyph("trash",Mist,18)}
        }
    }
    deleting?.let { value ->
        Confirm("Delete this theme?",value,"Delete",{deleting=null}) {
            store.edit().remove(value).apply(); names=store.all.keys.sorted(); deleting=null
        }
    }
}

@Composable fun BankCard(week:WeekSummary,today:LocalDate) {
    val bank=week.bank(today)
    Column(Modifier.fillMaxWidth().padding(top=12.dp).panel().padding(17.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
        Title("Calorie bank",19)
        if(bank==null) Note("Set a weekly budget in Daily goals.")
        else {
            Title(week.budgetText(bank.days==0),23,if(bank.available<0)Peach else Accent)
            Note(bank.allocation,color=Snow)
            bank.gap?.let {Note(it+" · Logged food included",size=12)}
        }
    }
}

@Composable fun GoalProfiles(vm:DiaryModel,book:Book) {
    val day=vm.nav.day
    val plan=book.plan(day)
    var confirm by rememberSaveable {mutableStateOf<String?>(null)}
    ToolScreen("Goal profiles",vm.nav::close) {
        Note("Save the goals for "+day.fmt("d MMM yyyy")+" as a profile. Apply a profile from the diary date until the next plan.")
        profilesList.forEach { name ->
            val saved=book.profiles[name]
            Column(Modifier.fillMaxWidth().panel().padding(16.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                Title(name,19)
                if(saved==null) Note("No targets saved") else {
                    Note(saved.rest.kcal.display()+" kcal  ·  "+saved.rest.summary())
                    saved.training?.let {Note("Training  ·  "+it.kcal.display()+" kcal  ·  "+it.summary())}
                    saved.weekly?.let {Note("Weekly  ·  "+it.display()+" kcal")}
                }
                Row {
                    TextButton({confirm="Save "+name}) {Text(if(saved==null) "Save current" else "Replace with current")}
                    if(saved!=null) TextButton({confirm="Apply "+name}) {Text("Apply")}
                }
            }
        }
        var banking by remember {mutableStateOf(book.banking)}
        LaunchedEffect(vm.busy,book.banking){if(!vm.busy) banking=book.banking}
        SwitchRow("Calorie banking",banking) {
            if(!vm.busy){banking=it;vm.update(book.copy(banking=it))}
        }
        PhaseControls(vm,book,day)
        Note("All logged food counts. The bank splits the balance across unfinished days from today onward. Daily targets stay fixed.",size=13)
        if(book.banking) BankCard(book.week(day),vm.nav.today)
        TextButton({vm.nav.page=null;vm.nav.goals=true}) {Text("Edit daily goals")}
    }
    confirm?.let { operation ->
        val name=operation.substringAfter(" ")
        val save=operation.startsWith("Save")
        Confirm("$operation?",if(save) "Use the current targets and schedule for this profile." else
            "This changes your goals from "+day.fmt("d MMM yyyy")+".","Confirm",{confirm=null}) {
            val next=if(save) book.copy(profiles=book.profiles+(name to plan)) else
                book.changePlan(book.profiles.getValue(name).copy(start=day)).copy(gym=book.gym.copy(phases=book.gym.phases+(day to name)))
            vm.update(next) {confirm=null;vm.message=if(save) "Profile saved" else "Profile applied"}
        }
    }
}
