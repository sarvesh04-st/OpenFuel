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

fun Book.options():List<Food> {
    val saved=sortedFoods()
    val keys=saved.mapTo(hashSetOf()) {it.identity()}
    return saved+entries.asReversed().mapNotNull { if(keys.add(it.food.identity())) it.food else null }
}

@Composable fun Batch(vm:DiaryModel,book:Book) {
    val nav=vm.nav
    val day=nav.day
    val preset=nav.startPreset
    val editing=nav.editPreset && preset!=null
    var name by rememberSaveable {mutableStateOf(preset?.name.orEmpty())}
    val foods=remember(book,preset,editing) {
        if(preset==null) book.options()
        else preset.parts.map { it.food } + if(editing) book.options().filterNot { f -> preset.parts.any {it.food==f} } else emptyList()
    }
    var review by rememberSaveable { mutableStateOf(preset!=null) }
    var selection by rememberSaveable { mutableStateOf(if(preset!=null) preset.parts.indices.toList() else emptyList<Int>()) }
    var meal by rememberSaveable { mutableIntStateOf(nav.startMeal) }
    val original=remember(foods,preset,book.entries) {
        foods.mapIndexed { i,f -> preset?.parts?.getOrNull(i)?.amount ?: book.lastPortion(f) }
    }
    var quantities by rememberSaveable { mutableStateOf(original.map {it.display(3)}) }
    var query by rememberSaveable { mutableStateOf("") }
    var naming by rememberSaveable { mutableStateOf(false) }
    val pulse=feedback()
    val parts=selection.map { i -> Portion(foods[i],quantities[i].quantity(original[i])?:0.0) }
    val valid=parts.isNotEmpty() && parts.all {it.valid()}
    val total=parts.sumNutrients()
    if(!review) {
        BackHandler(enabled=editing) {review=true}
        val matches=foods.indices.filter { foods[it].name.contains(query.trim(),true) }
        Column(Modifier.fillMaxSize().padding(horizontal=18.dp).padding(bottom=14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Row(Modifier.padding(top=7.dp),verticalAlignment=Alignment.CenterVertically) {
                RoundButton("back","Back",Snow,Panel) {if(editing) review=true else nav.close()}
                Title("Select foods",24,modifier=Modifier.weight(1f).padding(start=8.dp))
                if(selection.isNotEmpty()) TextButton({selection=emptyList()}) { Text("Clear") }
            }
            if(foods.isNotEmpty()) Input("Search foods",query,numeric=false) {query=it}
            if(foods.isEmpty() && book.presets.isEmpty()) {
                LibraryHint("Foods","Start with a food","Save or log a food and it will appear here for your next meal.","Log food") {
                    nav.close()
                    nav.add()
                }
            } else {
                LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    if(!editing && book.presets.isNotEmpty() && query.isBlank() && selection.isEmpty()) {
                        item { Note("Meal presets",color=Accent) }
                        items(book.presets.asReversed()) { p ->
                            Row(Modifier.fillMaxWidth().panel(17).clickable { nav.batch(p.meal,p) }
                                .padding(15.dp),verticalAlignment=Alignment.CenterVertically) {
                                Glyph("stack",Accent,20)
                                Text(p.name,Modifier.weight(1f).padding(horizontal=10.dp))
                                Note(p.parts.sumNutrients().kcal.display()+" kcal")
                                Glyph("next",Mist,18)
                            }
                        }
                    }
                    if(foods.isNotEmpty()) item { Note("Saved & recent",color=Accent) }
                    if(matches.isEmpty() && query.isNotBlank()) item { Note("No matching foods.") }
                    items(matches) { i ->
                        val f=foods[i]
                        val checked=i in selection
                        Row(Modifier.fillMaxWidth().panel(18).clickable(role=Role.Checkbox) {
                            selection=if(checked) selection-i else selection+i
                        }.semantics { stateDescription=if(checked) "Selected" else "Not selected" }
                            .padding(horizontal=14.dp,vertical=13.dp),verticalAlignment=Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(f.name,fontSize=16.sp,fontWeight=FontWeight.Medium)
                                Note(f.nutrients.kcal.display()+" kcal / "+f.unit,size=13)
                            }
                            if(f.id in book.favourites) Glyph("pinned",Accent,18,Modifier.padding(end=9.dp))
                            Checkbox(checked,null)
                        }
                    }
                }
                if(foods.isNotEmpty()) Primary(if(selection.isEmpty()) "Select foods to continue" else "Review portions · "+selection.size,
                    selection.isNotEmpty()) {review=true}
            }
        }
        return
    }
    val back:()->Unit={ if(preset!=null) nav.close() else review=false }
    BackHandler { back() }
    if(naming) {
        NamePreset(vm,book,meal,parts,{naming=false}) {
            naming=false
            nav.libraryTab=1
            nav.tab=2
            nav.close()
        }
        return
    }
    val duplicate=editing && book.presets.any {it.id!=preset?.id && it.name.equals(name.trim(),true)}
    val inputs=inputSteps(selection.size+if(editing) 1 else 0)
    val dirty=preset!=null && (name!=preset.name || meal!=nav.startMeal || parts!=preset.parts)
    Form(vm,if(editing) "Edit preset" else if(preset==null) "Review portions" else "Use preset",
        if(editing) "Save changes" else "Add to "+book.slot(meal).label.lowercase(),
        valid && (!editing || name.isNotBlank() && !duplicate),{
            if(editing) {
                val changed=preset!!.copy(name=name.trim(),meal=meal,parts=parts)
                vm.update(book.savePreset(changed),"Preset updated") {nav.close()}
            } else {
            val items=parts.map { it.log(day,meal) }
            vm.commitBatch(book,items,if(items.size==1) "Food added" else "${items.size} foods added",pulse)
            }
        },back=back,dirty=dirty) {
        if(editing) {
            Input("Preset name",name,numeric=false,step=inputs.first()) {name=it}
            if(duplicate) Note("Choose another name.",color=Pink)
        } else if(preset!=null) Title(preset.name,20,Accent)
        Note(day.fmt("EEE, d MMM yyyy")+"  ·  "+total.kcal.display()+" kcal")
        MealChoices(book,meal) {meal=it}
        selection.forEachIndexed { position,i ->
            val f=foods[i]
            val portion=parts[position]
            key(i) {
                Row(Modifier.fillMaxWidth().panel(18).padding(start=14.dp,end=5.dp,top=8.dp,bottom=12.dp),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end=5.dp)) {
                        Text(f.name,fontWeight=FontWeight.Medium)
                        if(portion.valid()) Note(portion.total.kcal.display()+" kcal",color=Accent,size=13)
                        else Note("Check portion",color=Pink,size=12)
                    }
                    Input(if(f.per100)"Grams" else if(f.serving=="serving") "Servings" else f.serving,quantities[i],Modifier.width(108.dp),unitHint=if(f.per100)"g" else f.serving,
                        step=inputs[position+if(editing) 1 else 0],issue=portionIssue(quantities[i],portion.amount,portion.total)) { v ->
                        quantities=quantities.toMutableList().apply { set(i,v) }
                    }
                    IconButton({selection=selection-i},Modifier.semantics {contentDescription="Remove "+f.name},
                        enabled=selection.size>1) {
                        Glyph("close",if(selection.size>1) Mist else Raised,18)
                    }
                }
            }
        }
        if(editing) TextButton({review=false}) {Text("Change ingredients")} else if(valid) LivePreview(book,day,total)
        if(preset==null) TextButton({naming=true},Modifier.fillMaxWidth(),enabled=valid) {
            Glyph("stack",Accent,18)
            Text("Save as meal preset",Modifier.padding(start=8.dp))
        } else if(editing) Note("Changes apply to future uses of this preset.",size=13) else Note("Portion changes apply only to this entry.",size=13)
    }
}
