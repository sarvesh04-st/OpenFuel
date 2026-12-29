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

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import android.app.DatePickerDialog

@Composable fun RecipeList(vm:DiaryModel,book:Book) {
    val nav=vm.nav
    var remove by remember {mutableStateOf<Recipe?>(null)}
    var query by rememberSaveable {mutableStateOf("")}
    Primary("Build a recipe") {nav.recipe=null; nav.page=Page.RECIPE}
    if(book.recipes.isEmpty()) {
        Note("Choose ingredients from your foods and recent logs. Enter how many portions the batch makes and log any fraction.")
    } else {
        Input("Find a recipe",query,numeric=false) {query=it}
        LazyColumn(verticalArrangement=Arrangement.spacedBy(10.dp)) {
            items(book.recipes.asReversed().filter {it.name.contains(query.trim(),true)},key={it.id}) { r ->
                Column(Modifier.fillMaxWidth().panel().padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Title(r.name,20,modifier=Modifier.weight(1f))
                        IconButton({nav.recipe=r; nav.page=Page.RECIPE},Modifier.semantics {contentDescription="Edit "+r.name}) {Glyph("edit",Accent,18)}
                        IconButton({remove=r},Modifier.semantics {contentDescription="Delete "+r.name}) {Glyph("trash",Mist,18)}
                    }
                    Note(r.parts.joinToString(" · ") {it.food.name},size=13)
                    Text(r.food.nutrients.kcal.display()+" kcal / "+r.unit,color=Accent,fontWeight=FontWeight.Medium)
                    Note(r.food.nutrients.summary(),size=13)
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
                        TextButton({
                            val copy=r.copy(name=r.name.take(72)+" (copy)",id=uid())
                            vm.update(book.saveRecipe(copy),"Recipe duplicated")
                        }) {Text("Duplicate")}
                        Button({nav.add(food=r.food)}) {Text("Log recipe")}
                    }
                }
            }
        }
    }
    remove?.let { r -> Confirm("Delete recipe?",r.name+" will be removed. Past meals stay unchanged.","Delete",{remove=null}) {
        vm.update(book.copy(recipes=book.recipes-r),"Recipe deleted") {remove=null}
    }}
}

@Composable fun RecipeEditor(vm:DiaryModel,book:Book) {
    val nav=vm.nav
    val r=nav.recipe
    val foods=remember(book,r) { r?.parts.orEmpty().map {it.food}+book.options() }
    val id=rememberSaveable {r?.id ?: uid()}
    var name by rememberSaveable {mutableStateOf(r?.name.orEmpty())}
    var servings by rememberSaveable {mutableStateOf(r?.servings?.display(3) ?: "1")}
    var unit by rememberSaveable {mutableStateOf(r?.unit?.takeUnless {it=="serving"}.orEmpty())}
    var selection by rememberSaveable {mutableStateOf(r?.parts.orEmpty().indices.toList())}
    var amounts by rememberSaveable {mutableStateOf(foods.mapIndexed { i,f ->
        (r?.parts?.getOrNull(i)?.amount ?: f.defaultAmount).display(3)
    })}
    var pick by rememberSaveable {mutableStateOf(false)}
    var query by rememberSaveable {mutableStateOf("")}
    if(pick) {
        BackHandler {pick=false}
        Column(Modifier.fillMaxSize().padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                RoundButton("back","Back",Snow,Panel) {pick=false}
                Title("Ingredients",22,modifier=Modifier.weight(1f))
                TextButton({pick=false}) {Text("Done")}
            }
            Input("Search ingredients",query,numeric=false) {query=it}
            val shown=foods.indices.filter { i -> foods[i].name.contains(query.trim(),true) &&
                (i < (r?.parts?.size ?: 0) || r?.parts.orEmpty().none {it.food==foods[i]}) }
            if(shown.isEmpty()) Note("No matching ingredients.")
            LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                items(shown) { i ->
                    Row(Modifier.fillMaxWidth().panel(17).clickable {
                        selection=if(i in selection) selection-i else selection+i
                    }.padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(foods[i].name,fontWeight=FontWeight.Medium)
                            Note(foods[i].nutrients.kcal.display()+" kcal / "+foods[i].unit,size=13)
                        }
                        Checkbox(i in selection,null)
                    }
                }
            }
        }
        return
    }
    val parts=selection.map {i -> Portion(foods[i],amounts[i].quantity(r?.parts?.getOrNull(i)?.amount) ?: 0.0)}
    val recipe=Recipe(name.trim(),parts,servings.quantity(r?.servings) ?: 0.0,unit.trim().ifBlank {"serving"},id)
    val valid=recipe.valid()
    val inputs=inputSteps(3+selection.size)
    val dirty=if(r==null) name.isNotBlank() || unit.isNotBlank() || servings!="1" || selection.isNotEmpty()
        else recipe!=r
    Form(vm,if(r==null)"New recipe" else "Edit recipe","Save recipe",valid,{
        vm.update(book.saveRecipe(recipe),"Recipe saved") {nav.close()}
    },dirty=dirty) {
        Input("Recipe name",name,numeric=false,hint="e.g. Overnight oats",step=inputs[0],
            issue=if(name.isBlank() && selection.isNotEmpty()) "Give this recipe a name" else null) { name=it }
        Row(horizontalArrangement=Arrangement.spacedBy(9.dp)) {
            Input("Portions made",servings,Modifier.weight(1f),step=inputs[1],
                issue=if(recipe.servings>0 && parts.all {it.valid()} && !recipe.food.nutrients.valid())
                    "Increase the yield or reduce ingredients" else portionIssue(servings,recipe.servings,null)) {servings=it}
            Input("Unit",unit,Modifier.weight(1f),false,"serving",step=inputs[2]) {if(it.length<=20)unit=it}
        }
        if(foods.isEmpty()) {
            ToolRow("Foods","Save an ingredient","Add a food before building your first recipe") {
                nav.close();nav.libraryTab=0;nav.draft=Draft(0,library=true)
            }
        } else {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Title("Ingredients",19,modifier=Modifier.weight(1f))
                TextButton({query="";pick=true}) {Text("Choose ingredients")}
            }
            selection.forEachIndexed { position,i -> key(i) {
                val f=foods[i]
                Row(Modifier.fillMaxWidth().panel(16).padding(start=13.dp,top=9.dp,bottom=9.dp),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(f.name,fontWeight=FontWeight.Medium)
                        Note(f.nutrients.kcal.display()+" kcal / "+f.unit,size=12)
                    }
                    Input(if(f.per100) "Grams" else f.unit,amounts[i],Modifier.width(106.dp),unitHint=if(f.per100)"g" else f.serving,
                        step=inputs[3+position],issue=portionIssue(amounts[i],parts[position].amount,parts[position].total)) { v ->
                        amounts=amounts.toMutableList().apply { set(i,v) }
                    }
                    IconButton({selection=selection-i},Modifier.semantics {contentDescription="Remove "+f.name}) { Glyph("close",Mist,17) }
                }
            }}
            if(selection.isEmpty()) Note("Select foods and enter the quantities used for the whole batch.")
            else if(recipe.servings in 0.001..99999.0 && parts.all {it.valid()} && recipe.food.nutrients.valid()) {
                val per=recipe.food.nutrients
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(cardBrush()).padding(18.dp),
                    verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Note("Per "+recipe.unit,color=Ink)
                    Title(per.kcal.display()+" kcal",32,Ink)
                    Text(per.summary(),color=Ink)
                    HorizontalDivider(color=Ink.copy(alpha=.2f))
                    Note("Full batch  ·  "+recipe.total.kcal.display()+" kcal",color=Ink)
                }
                ExtraSummary(book.tracking,per)
            } else Note("Use positive portions and check each amount.",color=Pink)
        }
    }
}

@Composable fun PlanBanner(vm:DiaryModel,book:Book) {
    val items=book.planned.filter { it.date==vm.nav.day }
    ToolRow("calendar","Meal planner",if(items.isEmpty()) "Plan today or another date" else
        "${items.size} planned  ·  ${items.total().kcal.display()} kcal") {vm.nav.page=Page.PLANNER}
}

@Composable fun PickDate(day:LocalDate,choose:(LocalDate)->Unit) {
    val context=LocalContext.current
    Row(Modifier.fillMaxWidth().panel(17),verticalAlignment=Alignment.CenterVertically) {
        IconButton({choose(day.minusDays(1))},Modifier.semantics {contentDescription="Previous day"},enabled=day>earliestDay) {
            Glyph("back",Accent,18)
        }
        TextButton({
            val dialog=DatePickerDialog(context,{_,y,m,d -> choose(LocalDate.of(y,m+1,d))},day.year,day.monthValue-1,day.dayOfMonth)
            val zone=java.time.ZoneId.systemDefault()
            dialog.datePicker.minDate=earliestDay.atStartOfDay(zone).toInstant().toEpochMilli()
            dialog.datePicker.maxDate=LocalDate.of(2200,12,31).atStartOfDay(zone).toInstant().toEpochMilli()
            dialog.show()
        },Modifier.weight(1f)) {Text(day.fmt("EEE, d MMM yyyy"))}
        IconButton({choose(day.plusDays(1))},Modifier.semantics {contentDescription="Next day"},enabled=day<LocalDate.of(2200,12,31)) {
            Glyph("next",Accent,18)
        }
    }
}

@Composable fun MealPlanner(vm:DiaryModel,book:Book) {
    val nav=vm.nav
    val date=nav.day
    val rows=book.planned.filter {it.date==date}
    var confirm by remember { mutableStateOf<Entry?>(null) }
    var meal by rememberSaveable {mutableIntStateOf(mealNow())}
    var from by rememberSaveable {mutableStateOf(false)}
    ToolScreen("Meal planner",nav::close) {
        PickDate(date) {nav.day=it}
        Column(Modifier.fillMaxWidth().panel().padding(17.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
            Note("Planned  ·  "+date.fmt("d MMM"))
            Title(rows.total().kcal.display()+" kcal",29,Accent)
            Note(rows.total().summary())
            Note("Eaten + planned  ·  "+(book.on(date).total()+rows.total()).kcal.display()+" kcal",size=13)
            ExtraSummary(book.tracking,rows.total())
        }
        MealChoices(book,meal) {meal=it}
        Primary("Plan a food") {nav.draft=Draft(meal,planning=true)}
        if(book.recipes.isNotEmpty() || book.presets.isNotEmpty()) {
            TextButton({from=!from}) {Text("From recipes or presets")}
            if(from) {
                book.recipes.forEach { r ->
                    ToolRow("Foods",r.name,r.food.nutrients.kcal.display()+" kcal per "+r.unit) {
                        nav.draft=Draft(meal,food=r.food,planning=true)
                    }
                }
                book.presets.forEach { p ->
                    ToolRow("stack",p.name,"Plan ${p.parts.size} items for "+book.slot(meal).label) {
                        vm.update(book.copy(planned=book.planned+p.logs(date,meal))) {from=false;vm.message="Preset planned"}
                    }
                }
            }
        }
        Note("Only foods marked eaten count toward your diary. Tap a planned food to edit it.",size=13)
        book.slots.forEach { slot ->
            val items=rows.filter {it.meal==slot.id}
            if(items.isNotEmpty()) Title(slot.label,19)
            items.forEach { row ->
                Row(Modifier.fillMaxWidth().panel(17).padding(10.dp),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).clickable {nav.draft=Draft(row.meal,entry=row,planning=true)}.padding(5.dp)) {
                        Text(row.food.name,fontWeight=FontWeight.Medium)
                        Note(row.portion+"  ·  "+row.total.kcal.display()+" kcal",size=12)
                    }
                    TextButton({
                        vm.checkDuplicates(book,listOf(row)) {
                            vm.update(book.eat(row),"Logged "+row.food.name) {nav.close();nav.tab=0}
                        }
                    },enabled=date<=nav.today) {Text("Eaten")}
                    IconButton({confirm=row},Modifier.semantics {contentDescription="Remove "+row.food.name}) {Glyph("trash",Mist,18)}
                }
            }
        }
    }
    confirm?.let { item ->
        Confirm("Remove from plan?",item.food.name+" on "+item.date.fmt("d MMM"),"Remove",{confirm=null}) {
            vm.update(book.copy(planned=book.planned-item)) {confirm=null}
        }
    }
}
