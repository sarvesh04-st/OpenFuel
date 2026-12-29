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

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items

@Composable fun Editor(vm:DiaryModel,book:Book,d:Draft) {
    val nav=vm.nav
    val pulse=feedback()
    val entry=d.entry
    val startTime by rememberSaveable {mutableStateOf(if(entry==null && book.gym.times && !d.planning && nav.day==nav.today) minuteNow() else entry?.minute)}
    var time by rememberSaveable {mutableStateOf(startTime)}
    var tag by rememberSaveable {mutableIntStateOf(entry?.workout ?: 0)}
    val library=d.library
    val saved=library && book.foods.any { it.id==d.food?.id }
    var meal by rememberSaveable { mutableIntStateOf(d.meal) }
    var name by rememberSaveable { mutableStateOf(d.food?.name.orEmpty()) }
    var fields by rememberSaveable { mutableStateOf(d.food?.fields() ?: List(4){""}) }
    var per100 by rememberSaveable { mutableStateOf(d.food?.per100==true) }
    val initialAmount=remember(d,book.entries) {entry?.amount ?: d.food?.let { book.lastPortion(it) } ?: 1.0}
    var sourceAmount by rememberSaveable {mutableDoubleStateOf(initialAmount)}
    var sourcePer100 by rememberSaveable {mutableStateOf(per100)}
    var grams by rememberSaveable {mutableStateOf(if(per100) initialAmount.display(3) else "100")}
    var servings by rememberSaveable {mutableStateOf(if(per100) "1" else initialAmount.display(3))}
    val amount=if(per100) grams else servings
    fun setAmount(value:String) { if(per100) grams=value else servings=value }
    var switching by rememberSaveable {mutableStateOf(false)}
    var keep by rememberSaveable { mutableStateOf(false) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var unit by rememberSaveable { mutableStateOf(d.food?.serving?.takeUnless { it=="serving" }.orEmpty()) }
    var custom by rememberSaveable {mutableStateOf(unit.isNotBlank())}
    var original by rememberSaveable(stateSaver=editorSourceSaver) {mutableStateOf(d.food?.nutrients ?: Nutrition())}
    var optional by rememberSaveable {mutableStateOf(original.extra.fieldsFor(book.tracking.visible))}
    fun use(food:Food) {
        name=food.name
        per100=food.per100
        fields=food.fields()
        sourceAmount=book.lastPortion(food)
        sourcePer100=per100
        grams=if(per100) sourceAmount.display(3) else "100"
        servings=if(per100) "1" else sourceAmount.display(3)
        unit=food.serving.takeUnless { it=="serving" }.orEmpty()
        custom=unit.isNotBlank()
        original=food.nutrients
        optional=original.extra.fieldsFor(book.tracking.visible)
        keep=false
    }
    val nutrients=optional.readAmounts(original.extra)?.let {nutrition(fields,source=original)?.copy(extra=it)}?.takeIf {it.valid()}
    val q=if(library) 1.0 else amount.quantity(sourceAmount.takeIf {sourcePer100==per100})
    val populated=fields.any {it.isNotBlank()} || optional.values.any {it.isNotBlank()}
    val unitName=unit.trim().ifBlank {"serving"}
    val basis=if(per100) "100 g" else "1 $unitName"
    if(switching) {
        val targetBasis=if(per100) "1 $unitName" else "100 g"
        Confirm("Switch to $targetBasis?",
            "The same calories and nutrients will now apply to $targetBasis. No serving weight is assumed. Check the values against your label.",
            "Switch basis",{switching=false}) {
            per100=!per100
            switching=false
        }
    }
    val result=if(q!=null && nutrients!=null) nutrients * (if(per100 && !library) q/100 else q) else null
    val valid=populated && q!=null && q in 0.001..99999.0 && result?.valid()==true &&
        (!(keep || library) || name.isNotBlank())
    val visible=book.tracking.visible
    val changedFood=name!=d.food?.name.orEmpty() || fields!=(d.food?.fields() ?: List(4){""}) ||
        per100!=(d.food?.per100==true) || unitName!=(d.food?.serving ?: "serving") ||
        optional!=d.food?.nutrients?.extra.orEmpty().fieldsFor(visible) ||
        (!library && amount!=initialAmount.display(3)) || keep
    val dirty=changedFood || meal!=d.meal || time!=startTime || tag!=(entry?.workout ?: 0)
    val showUnit=!per100 && custom
    val inputs=inputSteps(5+visible.size+(if(showUnit) 1 else 0)+(if(library) 0 else 1))
    val preview=if(populated && q!=null && q in 0.001..99999.0) result?.takeIf {it.valid()} else null
    val recipeSource=remember(book.recipes,d.food) {book.recipes.any {it.id==d.food?.id}}
    val title=when {
        d.planning -> "Plan food"
        saved -> "Edit food"
        library -> "New food"
        entry!=null -> "Edit entry"
        else -> "Log food"
    }
    val action=when {
        d.planning -> "Save to plan"
        library -> "Save food"
        entry!=null -> "Save changes"
        else -> "Add to "+book.slot(meal).label.lowercase()
    }
    var replacement by remember { mutableStateOf<Food?>(null) }
    fun choose(food:Food) { if(changedFood) replacement=food else use(food) }
    replacement?.let { food ->
        Confirm("Replace food details?","Use "+food.name+" in place of the food and portion you entered?",
            "Replace",{replacement=null}) {use(food);replacement=null}
    }
    if(choosing) {
        BackHandler { choosing=false }
        Picker(book,{ choosing=false }) { food ->
            choose(food)
            choosing=false
        }
        return
    }
    if (deleting) Confirm(if(library)"Delete saved food?" else "Delete this entry?",
        if(library)"Existing diary entries will stay unchanged." else "This removes the entry from "+nav.day.fmt("d MMMM")+".",
        "Delete",{ deleting=false }) {
        val data=if(library) book.withoutFood(d.food!!.id)
            else book.copy(entries=book.entries.filterNot { it.id==entry?.id }).reopen(nav.day)
        vm.update(data,if(library) "Food deleted" else "Entry deleted") { nav.close() }
    }
    Form(vm,title,action,valid,{
        val draft=Food(name.trim().ifBlank { "Quick entry" },nutrients!!,per100,d.food?.id ?: uid(),
            estimate=fields[0].isBlank(),serving=if(per100) "serving" else unitName)
        // Retain the food link for a portion-only edit, and detach a changed snapshot.
        val food=if(saved || d.food==null || draft==d.food) draft else draft.copy(id=uid())
        if(d.planning) {
            val item=Entry(nav.day,meal,if(keep) food.copy(id=uid()) else food,q!!,entry?.id ?: uid(),time,tag,entry?.plannedEnergy)
            val next=book.queue(item)
            vm.update(if(keep) next.save(item.food) else next,"Plan saved") {
                nav.close(); nav.page=Page.PLANNER
            }
        } else if(library) vm.update(book.save(food)) {
            nav.close()
            vm.message="Food saved"
        } else {
            val log=Entry(nav.day,meal,food,q!!,entry?.id ?: uid(),time,tag,entry?.plannedEnergy)
            val next=book.log(log,keep)
            val before=book.on(log.date).total()
            val after=next.on(log.date).total()
            vm.checkDuplicates(book,listOf(log)) {
                vm.update(next,if(entry==null)"Food added" else "Entry updated") {
                nav.previousTotal=log.date to before
                pulse(goalCrossed(before,after,book.target(log.date)))
                nav.tab=0
                nav.close()
                }
            }
        }
    },nav::back,dirty=dirty,summary={
        if(preview!=null) {
            val source=when {
                fields[0].isBlank() -> "Estimated"
                recipeSource && fields[0]==d.food?.fields()?.first() -> "Recipe"
                else -> "Manual"
            }
            FoodSummary(source,if(library) basis else q!!.portionText(per100,unitName),preview)
        }
    }) {
        if(!library) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Note(nav.day.fmt("EEE, d MMM yyyy"),Modifier.weight(1f))
                if(entry==null && (book.foods.isNotEmpty() || book.entries.isNotEmpty())) {
                    TextButton({choosing=true},contentPadding=PaddingValues(horizontal=4.dp)) {
                        Glyph("Foods",Accent,16)
                        Spacer(Modifier.width(6.dp))
                        Text("Saved & recent")
                    }
                }
            }
            MealChoices(book,meal) {meal=it}
            MealDetails(book.gym,time,tag,{time=it},{tag=it})
            if(entry==null && name.isBlank() && fields.all {it.isBlank()}) {
                val frequent=remember(book,meal,nav.day) {book.suggestions(meal,nav.day)}
                if(frequent.isNotEmpty()) {
                    Note("Often at "+book.slot(meal).label.lowercase(),color=Accent,size=13)
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                        items(frequent) { f ->
                            OutlinedButton({
                                choose(f)
                            }) {Text(f.name)}
                        }
                    }
                }
            }
        }
        Input(if(library || keep) "Food name" else "Food name (optional)",name,numeric=false,
            hint="e.g. Paneer bowl",step=inputs.first(),
            issue=if((library || keep) && name.isBlank() && (populated || keep)) "Add a name to save this food" else null) {name=it}
        Choices(listOf("Per serving","Per 100 g"),if(per100) 1 else 0) {
            if(per100!=(it==1)) {
                if(populated) switching=true else per100=it==1
            }
        }
        Note("Enter values for $basis. Leave calories blank to estimate.",size=13)
        NutrientFields(fields,true,inputs.drop(1)) {fields=it}
        ExtraFields(visible,optional,inputs.drop(5)) {optional=it}
        if(!per100) {
            if(showUnit) Input("Serving unit",unit,numeric=false,hint="e.g. slice, cup, scoop",step=inputs[5+visible.size]) {
                if(it.length<=20) unit=it
            } else TextButton({custom=true},contentPadding=PaddingValues(0.dp)) {Text("Custom serving unit")}
        }
        if (!library) {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                val step=if(per100) 10.0 else 0.5
                RoundButton("minus","Decrease quantity") {setAmount(if(q!=null && q>step) (q-step).display(3) else (q?:step).display(3))}
                Input(if(per100) "Amount (g)" else unit.ifBlank {"Servings"},amount,Modifier.weight(1f),unitHint=if(per100)"g" else unitName,
                    step=inputs.last(),issue=portionIssue(amount,q,result)) {setAmount(it)}
                RoundButton("add","Increase quantity") { setAmount(((q?:0.0)+step).coerceAtMost(99999.0).display(3)) }
            }
            val sizes=if(per100) listOf(50.0,100.0,150.0,200.0) else listOf(.5,1.0,1.5,2.0)
            Choices(if(per100) listOf("50 g","100 g","150 g","200 g") else listOf("½×","1×","1½×","2×"),
                sizes.indexOf(q ?: 0.0)) {setAmount(sizes[it].display())}
        }
        if(!library) SwitchRow("Save to my foods",keep) {keep=it}
        if(preview!=null) {
            Column(Modifier.fillMaxWidth().panel(19).padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Note(preview.summary(),color=Snow,size=14)
                if(fields[0].isBlank()) Note("Estimated at 4 kcal/g for protein and carbs and 9 kcal/g for fat.",size=13)
                else MacroComparison(preview)
            }
        }
        if(!library && !d.planning && preview!=null) LivePreview(book,nav.day,preview,entry?.id)
        if(saved) TextButton({
            val copy=Food(name.trim().take(72)+" (copy)",nutrients!!,per100,
                estimate=fields[0].isBlank(),serving=if(per100) "serving" else unitName)
            vm.update(book.save(copy),"Food duplicated") {nav.close()}
        },Modifier.fillMaxWidth(),enabled=valid && !vm.busy) {Text("Duplicate food")}
        if(!d.planning && (saved || entry!=null)) TextButton({deleting=true},Modifier.fillMaxWidth()) {
            Text(if(library) "Delete saved food" else "Delete entry",color=Pink)
        }
        Spacer(Modifier.height(8.dp))
    }
}
fun Nutrition.summary() = "P "+amountText(1,"g")+"   ·   C "+amountText(2,"g")+"   ·   F "+amountText(3,"g")

@Composable fun FoodItem(food:Food,action:String,icon:String,click:()->Unit) {
    Row(Modifier.fillMaxWidth().panel(18).clickable(onClickLabel=action,onClick=click).padding(16.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Text(food.name,fontSize=17.sp,fontWeight=FontWeight.SemiBold)
            Note(food.nutrients.kcal.display()+" kcal / "+food.unit,color=Accent)
            Note(food.nutrients.summary(),size=13)
        }
        Glyph(icon,Accent,20)
    }
}
@Composable fun Picker(book:Book,back:()->Unit,choose:(Food)->Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var mode by rememberSaveable { mutableIntStateOf(if(book.foods.isEmpty()) 1 else 0) }
    val recent=remember(book.entries) {
        book.entries.asReversed().map { it.food }.distinctBy { it.identity() }
    }
    Column(Modifier.fillMaxSize().padding(horizontal=18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Row(Modifier.padding(top=8.dp),verticalAlignment=Alignment.CenterVertically) {
            RoundButton("back","Back",Snow,Panel,back)
            Title("Choose a food",22,modifier=Modifier.padding(start=8.dp))
        }
        Input("Find a food",query,numeric=false) {query=it}
        Choices(listOf("Saved","Recent"),mode) {mode=it}
        val matches=(if(mode==0) book.sortedFoods() else recent).filter { it.name.contains(query.trim(),true) }
        if(matches.isEmpty()) Note("No matching foods.")
        LazyColumn(verticalArrangement=Arrangement.spacedBy(9.dp),contentPadding=PaddingValues(bottom=24.dp)) {
            items(matches) { food -> FoodItem(food,"Use this food",if(mode==0 && food.id in book.favourites) "pinned" else "next") {choose(food)} }
        }
    }
}
