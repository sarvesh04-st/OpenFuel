package dev.openfuel

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import java.time.LocalDate
import kotlin.math.abs

@Composable fun NamePreset(vm:DiaryModel,book:Book,meal:Int,parts:List<Portion>,close:()->Unit,done:()->Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    val duplicate=book.presets.any { it.name.equals(name.trim(),true) }
    BackHandler(onBack=close)
    val preset=remember(name,meal,parts) { Preset(name.trim(),meal,parts) }
    Form(vm,"New preset","Save preset",!duplicate && preset.valid(),{
        vm.update(book.savePreset(preset)) { vm.message="Preset saved"; done() }
    },back=close,dirty=name.isNotBlank()) {
        Input("Preset name",name,numeric=false,hint="e.g. Training breakfast",step=inputSteps(1).first()) { name=it }
        if(duplicate) Note("Choose a different name.",color=Pink)
        val total=parts.sumNutrients()
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(cardBrush()).padding(18.dp),
            verticalArrangement=Arrangement.spacedBy(5.dp)) {
            Text(book.slot(meal).label+"  ·  "+parts.size+(if(parts.size==1) " food" else " foods"),color=Ink)
            Title(total.kcal.display()+" kcal",30,Ink)
            Note(total.summary(),color=Ink)
        }
        Title("Included foods",19)
        parts.forEach { part ->
            Row(Modifier.fillMaxWidth().panel(16).padding(15.dp),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(part.food.name,fontWeight=FontWeight.Medium)
                    Note(part.amount.portionText(part.food.per100,part.food.serving),size=13)
                }
                Text(part.total.kcal.display()+" kcal",color=Accent)
            }
        }
        Note("You can change each portion when you use the preset. Saving it leaves your diary unchanged.",size=13)
    }
}

@Composable fun Library(vm:DiaryModel,book:Book) {
    val nav=vm.nav
    val pinned=book.favourites
    val pulse=feedback()
    var query by rememberSaveable { mutableStateOf("") }
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
    val saved=nav.libraryTab==0
    val foods=remember(book.foods,pinned){book.sortedFoods()}
    val term=query.trim()
    val matches=remember(foods,term) {if(term.isEmpty()) foods else foods.filter {it.name.contains(term,true)}}
    val presets=remember(book.presets,term) {book.presets.asReversed().filter { it.name.contains(term,true) }}
    book.presets.find {it.id==removing}?.let { preset ->
        Confirm("Delete preset?",preset.name+" will be removed from your presets. Your diary stays the same.",
            "Delete",{removing=null}) {
            vm.update(book.copy(presets=book.presets-preset),"Preset deleted") {removing=null}
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal=18.dp),verticalArrangement=Arrangement.spacedBy(13.dp)) {
        Row(Modifier.padding(top=14.dp),verticalAlignment=Alignment.CenterVertically) {
            Title("My foods",27,modifier=Modifier.weight(1f))
            if(book.foods.isNotEmpty() || book.entries.isNotEmpty()) {
                TextButton({nav.batch()}) { Text("Select foods") }
            }
            RoundButton("add","New food",Ink,Accent) { nav.draft=Draft(0,library=true) }
        }
        Choices(listOf("Saved","Meal presets","Recipes"),nav.libraryTab) {nav.libraryTab=it;query=""}
        if(nav.libraryTab==2) RecipeList(vm,book)
        else if(saved && book.foods.isEmpty()) {
            LibraryHint("Foods","Your own food list","Save the foods you eat often, then star your favourites for quick access.","Create food") {
                nav.draft=Draft(0,library=true)
            }
        } else if(!saved && book.presets.isEmpty()) {
            LibraryHint("stack","Repeat a meal","Expand a meal in your diary and tap Save preset, or select foods and save their portions together.",
                if(foods.isEmpty() && book.entries.isEmpty()) "Go to diary" else "Select ingredients") {
                    if(foods.isEmpty() && book.entries.isEmpty()) nav.tab=0 else nav.batch()
            }
        } else {
            Input(if(saved) "Search my foods" else "Search presets",query,numeric=false) {query=it}
            LazyColumn(verticalArrangement=Arrangement.spacedBy(9.dp),contentPadding=PaddingValues(bottom=22.dp)) {
                if(saved) {
                    if(pinned.isNotEmpty()) item {Note("Bolt logs the last portion to "+book.slot(mealNow()).label.lowercase()+"  ·  "+nav.day.fmt("d MMM"),size=13)}
                    if(matches.isEmpty()) item { Note("No matches for this search.") }
                    items(matches,key={it.id}) { food ->
                        val pin=food.id in pinned
                        Row(Modifier.fillMaxWidth().panel(20).padding(horizontal=4.dp,vertical=8.dp),
                            verticalAlignment=Alignment.CenterVertically) {
                            IconButton({
                                vm.update(book.togglePin(food.id)) {pulse(false)}
                            },Modifier.semantics { contentDescription=if(pin) "Unpin "+food.name else "Pin "+food.name }) {
                                Glyph(if(pin) "pinned" else "star",if(pin) Accent else Mist,21)
                            }
                            Column(Modifier.weight(1f).clickable(onClickLabel="Edit food") {
                                nav.draft=Draft(0,food=food,library=true)
                            }.padding(horizontal=4.dp,vertical=6.dp),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                                Text(food.name,fontSize=17.sp,fontWeight=FontWeight.SemiBold)
                                Note(food.nutrients.kcal.display()+" kcal / "+food.unit,color=Accent)
                                Note(food.nutrients.summary(),size=12)
                            }
                            if(pin) RoundButton("bolt","Quick log "+food.name) {
                                val log=Entry(nav.day,mealNow(),food,book.lastPortion(food))
                                vm.commitBatch(book,listOf(log),"Added to "+book.slot(log.meal).label,pulse)
                            }
                            RoundButton("add","Log "+food.name) {nav.add(food=food)}
                        }
                    }
                } else {
                    if(presets.isEmpty()) item { Note("No matching presets.") }
                    items(presets,key={it.id}) { preset ->
                        Column(Modifier.fillMaxWidth().panel(21).padding(16.dp),
                            verticalArrangement=Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                Glyph(book.slot(preset.meal).icon,mealColors[preset.meal],21)
                                Title(preset.name,19,modifier=Modifier.weight(1f).padding(horizontal=10.dp))
                                IconButton({nav.batch(preset.meal,preset);nav.editPreset=true},
                                    Modifier.semantics {contentDescription="Edit "+preset.name}) {Glyph("edit",Accent,19)}
                                IconButton({ removing=preset.id },Modifier.semantics {contentDescription="Delete "+preset.name}) {
                                    Glyph("trash",Mist,19)
                                }
                            }
                            Note(preset.parts.joinToString(" · "){ it.food.name })
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                Text(preset.parts.sumNutrients().kcal.display()+" kcal",Modifier.weight(1f),color=Accent)
                                Button({nav.batch(preset.meal,preset)}) { Text("Use preset") }
                            }
                        }
                    }
                }
            }
        }
    }
}
@Composable fun LibraryHint(icon:String,title:String,description:String,label:String,click:()->Unit) {
    Column(Modifier.fillMaxWidth().panel(24).padding(22.dp),verticalArrangement=Arrangement.spacedBy(13.dp)) {
        Glyph(icon,Accent,35)
        Title(title,21)
        Note(description)
        Primary(label,click=click)
    }
}
