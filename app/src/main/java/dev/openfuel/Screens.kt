package dev.openfuel

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import java.time.LocalDate
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts

private fun Int.countLabel(singular:String,plural:String=singular+"s") =
    toString()+" "+if(this==1) singular else plural

@Composable fun Settings(vm:DiaryModel,book:Book) {
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if(uri!=null) vm.export(uri)
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=18.dp)
        .padding(top=22.dp,bottom=18.dp),verticalArrangement=Arrangement.spacedBy(15.dp)) {
        Title("Settings",27)
        Row(Modifier.fillMaxWidth().panel().clickable { vm.nav.customize=true }.padding(18.dp),
            verticalAlignment=Alignment.CenterVertically) {
            Glyph("brush",Accent)
            Column(Modifier.weight(1f).padding(horizontal=12.dp)) {
                Title("Personalize",20)
                val look=vm.preferences.look
                Note((if(look.custom!=null) "Custom" else look.tint.label) + (if(look.light) "  ·  Light" else if(look.black) "  ·  AMOLED" else "  ·  Dark") + "  ·  Diary layout",size=13)
            }
            Glyph("next",Mist,18)
        }
        Column(Modifier.fillMaxWidth().panel().clickable {vm.nav.goals=true}.padding(18.dp),
            verticalArrangement=Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Glyph("goal",Accent)
                Title("Daily goals",20,modifier=Modifier.weight(1f).padding(start=10.dp))
                Glyph("next",Mist,18)
            }
            val units=listOf(" kcal","g protein","g carbs","g fat")
            Note(vm.nav.day.fmt("d MMM yyyy") + if(book.plan(vm.nav.day).training==null) "" else if(book.isTraining(vm.nav.day)) "  ·  Training" else "  ·  Rest",color=Accent,size=13)
            val goals=book.target(vm.nav.day).values.mapIndexedNotNull { i,v -> if(v>0) v.display()+units[i] else null }
            Note(goals.joinToString("  ·  ").ifBlank {"Set the calorie and macro targets you want to see."})
        }
        Row(Modifier.fillMaxWidth().panel().clickable { vm.nav.mealSetup=true }.padding(18.dp),
            verticalAlignment=Alignment.CenterVertically) {
            Glyph("Lunch",Accent)
            Column(Modifier.weight(1f).padding(horizontal=12.dp)) {
                Title("Customize meals",20)
                Note("Names, icons and order",size=13)
            }
            Glyph("next",Mist,18)
        }
        Title("More tools",20)
        ToolMenu(vm,book)
        Title("Your data",20,modifier=Modifier.padding(top=6.dp))
        ToolRow("export","Backup centre","Scheduled copies, encryption and photos") {vm.nav.page=Page.VAULT}
        Column(Modifier.fillMaxWidth().panel().padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Note("$APP_NAME keeps your diary on this device. Export before changing phones. Plain JSON excludes photos. Backup centre can include them.")
            Text("${book.entries.size.countLabel("entry","entries")}   ·   ${book.foods.size.countLabel("saved food")}   ·   ${book.presets.size.countLabel("preset")}",color=Accent,fontSize=14.sp)
            Primary("Export backup",!vm.busy) { export.launch("$APP_NAME-${LocalDate.now()}.json") }
            Note("Last export  ·  "+backupTime(vm.lastExport),size=13)
            RecoveryOptions(vm)
            Note("Backups are plain JSON files. Choose a private location.",size=13)
        }
        Row(Modifier.padding(vertical=9.dp),verticalAlignment=Alignment.CenterVertically) {
            Glyph("flame",Accent,22)
            Note("$APP_NAME   /   ${BuildConfig.VERSION_NAME}   ·   Offline edition",Modifier.padding(start=8.dp),size=13)
        }
    }
}

private fun backupTime(timestamp:Long) = if(timestamp==0L) "Never" else
    java.text.SimpleDateFormat("d MMM yyyy, HH:mm",java.util.Locale.ENGLISH).format(java.util.Date(timestamp))

@Composable
fun RecoveryOptions(vm: DiaryModel) {
    val restore=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) vm.inspect(uri)
    }
    ConfirmRestore(vm)
    if(vm.book==null) RestoreArchive(vm)
    OutlinedButton({restore.launch(arrayOf("application/json","text/plain","application/octet-stream"))},
        Modifier.fillMaxWidth().heightIn(min=50.dp),enabled=!vm.busy,shape=RoundedCornerShape(17.dp)) {
        Text("Restore from file")
    }
    var show by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable {show=!show}.padding(vertical=12.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Title("Local backups",18)
            Note("Latest  ·  "+backupTime(vm.backups.firstOrNull()?.timestamp ?: 0L),size=13)
        }
        Glyph(if(show) "down" else "next",Accent,18)
    }
    if(show) {
        Note("The last seven saved days stay on this phone. Uninstalling removes these copies.",size=13)
        vm.backups.forEach { copy ->
            val name = when(copy.file.nameWithoutExtension) {
                "before-restore" -> "Before last restore"
                "before-upgrade" -> "Before upgrade"
                else -> "Daily snapshot"
            }
            Row(Modifier.fillMaxWidth().clickable(enabled=!vm.busy) {vm.inspectLocal(copy)}.padding(vertical=10.dp),
                verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(name,color=Snow)
                    Note(backupTime(copy.timestamp),size=13)
                }
                Text("Review",color=Accent)
            }
        }
    }
}

@Composable fun ConfirmRestore(vm:DiaryModel) {
    vm.candidate?.let { data ->
        Confirm("Replace local data?",
            "The backup has ${data.entries.size.countLabel("entry","entries")}, ${data.foods.size.countLabel("saved food")}, ${data.presets.size.countLabel("preset")}, ${data.plans.size.countLabel("plan")} and ${data.recipes.size.countLabel("recipe")}. Restoring replaces all diary data, including measurements. Your photos stay on this device. A copy of the current diary is kept first.",
            "Replace", {vm.candidate=null}) { vm.restore(data) }
    }
}
