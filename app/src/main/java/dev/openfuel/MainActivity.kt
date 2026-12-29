package dev.openfuel

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay

internal const val APP_NAME = "MacroFitt"

class MainActivity : ComponentActivity() {
    internal val vm by viewModels<DiaryModel> {
        viewModelFactory { initializer { DiaryModel(application) } }
    }
    var locked by mutableStateOf(false)
    private var pending by mutableStateOf<String?>(null)
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations && privateSettings().getBoolean("locked",false)) locked=true
    }
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        pending=intent.action
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        locked=privateSettings().getBoolean("locked",false)
        if(locked) secureWindow(true)
        if(savedInstanceState==null) pending=intent.action
        setContent {
            FuelTheme(vm.preferences.look) {
                val state=androidx.compose.runtime.saveable.rememberSaveableStateHolder()
                if(locked) LockScreen(this)
                else state.SaveableStateProvider("diary") {
                    LaunchedEffect(pending,vm.book!=null,vm.welcome) {
                        if(vm.book!=null && !vm.welcome) {
                            val action=pending
                            pending=null
                            if(action?.startsWith("dev.openfuel.")==true) vm.shortcut(action.substringAfterLast('.'))
                        }
                    }
                    MacroFitt(vm)
                }
            }
        }
    }
}

data class Draft(val meal:Int, val entry:Entry?=null, val food:Food?=entry?.food, val library:Boolean=false, val planning:Boolean=false)
fun mealNow() = when(LocalTime.now().hour) {
    in 5..10 -> 0
    in 11..15 -> 1
    in 18..22 -> 2
    else -> 3
}
enum class FastPage { QUICK, COPY, BATCH }
class Navigation {
    var fast by mutableStateOf<FastPage?>(null)
    var quickMeal by mutableStateOf<Int?>(null)
    var startMeal by mutableIntStateOf(0)
    var startPreset by mutableStateOf<Preset?>(null)
    var libraryTab by mutableIntStateOf(0)
    fun batch(meal:Int=mealNow(),preset:Preset?=null) {
        startMeal=meal
        startPreset=preset
        fast=FastPage.BATCH
    }
    var page by mutableStateOf<Page?>(null)
    var recipe by mutableStateOf<Recipe?>(null)
    var weekly by mutableStateOf(false)
    var journal by mutableStateOf(false)
    var mealSetup by mutableStateOf(false)
    var editPreset by mutableStateOf(false)
    val inForm get() = page!=null || fast != null || customize || goals || metrics || draft != null || journal || mealSetup
    var tab by mutableIntStateOf(0)
    var previousTotal:Pair<LocalDate,Nutrition>?=null
    var day by mutableStateOf(LocalDate.now())
    var today by mutableStateOf(day)
    var draft by mutableStateOf<Draft?>(null)
    var goals by mutableStateOf(false)
    var customize by mutableStateOf(false)
    var metrics by mutableStateOf(false)
    fun refresh(date:LocalDate=LocalDate.now()) {
        if (date!=today && day==today && !inForm) day=date
        today=date
    }
    fun back() {
        if (draft?.planning==true) draft=null else close()
    }
    fun close() { quickMeal=null; page=null; recipe=null; journal=false; mealSetup=false; editPreset=false; fast=null; startPreset=null; customize=false; draft=null; goals=false; metrics=false }
    fun add(meal:Int=mealNow(),food:Food?=null) { draft=Draft(meal,food=food) }
}

@Composable fun MacroFitt(vm:DiaryModel) {
    val nav=vm.nav
    val book=vm.book
    val ctx=LocalContext.current
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle,nav) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            // Check immediately on return. A stopped activity has no date polling loop.
            while(true) {nav.refresh();delay(60000)}
        }
    }
    LaunchedEffect(vm.message) {
        vm.message?.let { Toast.makeText(ctx,it,Toast.LENGTH_LONG).show(); vm.message=null }
    }
    BackHandler(enabled=nav.inForm || nav.tab!=0) {
        if (nav.inForm) nav.back() else nav.tab=0
    }
    Box(Modifier.fillMaxSize().background(Night).safeDrawingPadding(),contentAlignment=Alignment.TopCenter) {
        Box(Modifier.widthIn(max=600.dp).fillMaxSize()) {
            when {
                book==null -> Column(Modifier.align(Alignment.Center).verticalScroll(rememberScrollState()).padding(28.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                    Glyph("flame",Accent,46)
                    Title(APP_NAME,26)
                    if (!vm.busy) {
                        Note("Your diary couldn’t be opened.")
                        TextButton(vm::load) { Text("Try again") }
                        RecoveryOptions(vm)
                    }
                }
                vm.welcome -> Welcome(vm)
                nav.draft!=null -> Editor(vm, book, nav.draft!!)
                nav.page!=null -> key(nav.page) { ExtraPage(vm,book,nav.page!!) }
                nav.fast==FastPage.QUICK -> QuickAdd(vm,book)
                nav.fast==FastPage.COPY -> CopyDay(vm,book)
                nav.fast==FastPage.BATCH -> key(nav.startPreset?.id) { Batch(vm,book) }
                nav.journal -> JournalEditor(vm,book)
                nav.mealSetup -> MealSetup(vm,book)
                nav.customize -> Customize(vm)
                nav.goals -> Targets(vm,book)
                nav.metrics -> MetricsEditor(vm,book)
                else -> Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        key(nav.tab) {
                            when(nav.tab) {
                                0 -> Diary(vm,book)
                                1 -> Analytics(vm,book,embedded=true)
                                2 -> Library(vm,book)
                                3 -> Settings(vm,book)
                            }
                        }
                    }
                    vm.undo?.let { item ->
                        Snackbar(Modifier.padding(horizontal=12.dp,vertical=3.dp),
                            shape=RoundedCornerShape(20.dp),containerColor=Raised,contentColor=Snow,
                            action={TextButton({vm.revert(item)},enabled=!vm.busy) { Text("Undo",color=Accent) }},
                            dismissAction={ IconButton({vm.dismissUndo(item)},Modifier.semantics { contentDescription="Dismiss" }) { Glyph("close",Mist,18) } }) {
                            Text(item.label)
                        }
                    }
                    NavigationBar(nav)
                }
            }
            vm.pendingVault?.let { prepared ->
                val saved=prepared.book
                Confirm("Verified backup", "${saved.entries.size} entries, ${saved.foods.size} foods, ${saved.recipes.size} recipes, ${saved.gym.items.size} supplement schedules and ${prepared.photos.size} photos. Replace your diary? Existing photo dates will be kept. A local copy of the current diary is saved first.",
                    "Replace diary",vm::cancelVault) {
                    if(!vm.busy) {
                        vm.pendingVault=null
                        vm.restore(saved,prepared)
                    }
                }
            }
            vm.duplicate?.let { addAnyway ->
                Confirm("Already logged?", "A matching food and portion are in this meal. Add the selected entries again?",
                    "Add anyway",{vm.duplicate=null}) { vm.duplicate=null; addAnyway() }
            }
            vm.undo?.let { item ->
                LaunchedEffect(item) { delay(8000); vm.dismissUndo(item) }

            }
            if(vm.busy && book!=null) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}
@Composable fun NavigationBar(nav:Navigation) {
    val showLabels=currentLook.tabLabels
    HorizontalDivider(color=Raised,thickness=0.7.dp)
    Row(Modifier.fillMaxWidth().heightIn(min=76.dp).padding(horizontal=5.dp),verticalAlignment=Alignment.CenterVertically) {
        currentLook.tabs.forEachIndexed { position,i ->
            val s = tabNames[i]
            if (position==2) Box(Modifier.weight(1f),contentAlignment=Alignment.Center) {
                Box(Modifier.size(54.dp).clip(CircleShape).background(Accent).clickable { nav.add() }
                    .semantics { contentDescription="Log food" },contentAlignment=Alignment.Center) { Glyph("add",Ink,29) }
            }
            val tint=if(nav.tab==i) Accent else Mist
            Column(Modifier.weight(1f).clip(RoundedCornerShape(15.dp)).clickable(role=Role.Tab) {
                if (nav.tab==0 && i==0) nav.day=nav.today
                nav.weekly=false
                nav.tab=i
            }.semantics { selected=nav.tab==i; if(!showLabels) contentDescription=s }.padding(vertical=9.dp),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(5.dp)) {
                val selectedTint=if(currentLook.reduced) tint else androidx.compose.animation.animateColorAsState(tint,label="Tab").value
                Glyph(s,selectedTint,22)
                if (showLabels) Text(s,color=selectedTint,fontWeight=FontWeight.Medium,maxLines=1,
                    autoSize=androidx.compose.foundation.text.TextAutoSize.StepBased(9.sp,12.sp))
            }
        }
    }
}
