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


@Composable fun DiaryActions(nav:Navigation) {
    Row(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.CenterVertically) {
        TextButton({nav.fast=FastPage.QUICK},colors=ButtonDefaults.textButtonColors(containerColor=Accent.copy(alpha=.13f)),
            contentPadding=PaddingValues(horizontal=11.dp,vertical=6.dp)) {
            Glyph("bolt",Accent,16)
            Spacer(Modifier.width(4.dp))
            Text("Quick add",fontSize=13.sp)
        }
        RoundButton("stack","Add multiple foods",Accent,Panel) { nav.batch() }
        RoundButton("copy",if(nav.day==nav.today) "Copy yesterday" else "Copy previous day",Accent,Panel) {
            nav.fast=FastPage.COPY
        }
    }
}

@Composable fun LivePreview(book:Book,day:LocalDate,change:Nutrition,replace:String?=null) {
    val before=remember(book.entries,day) { book.on(day).total() }
    val after=remember(book.entries,day,change,replace){book.preview(day,change,replace)}
    val target=book.target(day).kcal
    val energy=Measure.CALORIES.balance(target,after.kcal)
    val label=if(target==0.0) "Daily totals" else energy.status(" kcal")
    Column(Modifier.fillMaxWidth().panel(22).padding(horizontal=16.dp,vertical=15.dp),
        verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Title("Day preview",18,modifier=Modifier.weight(1f))
            Text(label,fontSize=13.sp,color=if(energy.over && target>0) Peach else Accent,fontWeight=FontWeight.Medium)
        }
        Row {
            Note("Nutrient",Modifier.weight(1.25f),size=12)
            Note("Now",Modifier.weight(1f),size=12)
            Spacer(Modifier.width(23.dp))
            Note("After",Modifier.weight(1f),size=12)
        }
        listOf("Calories","Protein","Carbs","Fat").forEachIndexed { i,name ->
            val b=after.values[i]
            val goal=book.target(day).values[i]
            val unit=if(i==0) "" else "g"
            val tint=listOf(Accent,Blue,Mint,Peach)[i]
            Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(name,Modifier.weight(1.25f),fontSize=14.sp)
                    Text(before.amountText(i,unit),Modifier.weight(1f),color=Mist,maxLines=1,autoSize=TextAutoSize.StepBased(10.sp,15.sp))
                    Glyph("next",Mist,13,Modifier.padding(end=10.dp))
                    Text(after.amountText(i,unit),Modifier.weight(1f),color=tint,fontWeight=FontWeight.SemiBold,
                        maxLines=1,autoSize=TextAutoSize.StepBased(10.sp,15.sp))
                }
                if(goal>0.0) {
                    val fill by motionFraction((b/goal).coerceIn(0.0,1.0).toFloat(),200,name)
                    Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Raised)) {
                        Spacer(Modifier.fillMaxHeight().fillMaxWidth(fill).background(tint,CircleShape))
                    }
                }
            }
        }
        if(book.tracking.visible.isNotEmpty()) ExtraSummary(book.tracking,after)
    }
}

fun DiaryModel.commitBatch(data:Book,items:List<Entry>,label:String,pulse:(Boolean)->Unit) {
    val day=items.first().date
    val before=data.on(day).total()
    val after=before+items.total()
    checkDuplicates(data,items) {
        update(data.append(items),label) {
        nav.previousTotal=day to before
        pulse(goalCrossed(before,after,data.target(day)))
        nav.tab=0
        nav.close()
        }
    }
}

@Composable fun FoodSummary(source:String,portion:String,total:Nutrition) {
    Row(Modifier.fillMaxWidth().padding(top=8.dp),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        Text(if(portion.isBlank()) source else "$source · $portion",Modifier.weight(1f),color=Mist,
            maxLines=2,autoSize=TextAutoSize.StepBased(12.sp,15.sp))
        Title(total.kcal.display(3)+" kcal",20,Accent)
    }
}

@Composable fun MacroComparison(total:Nutrition) {
    val estimate=total.fullMacroEstimate() ?: return
    if(abs(estimate-total.kcal)>=0.5) {
        Note("For reference, 4/4/9 gives "+estimate.display(3)+" kcal. Your entered calories are used.",size=13)
    }
}

@Composable fun QuickAdd(vm:DiaryModel,book:Book) {
    val day=vm.nav.day
    val pulse=feedback()
    val initialMeal=rememberSaveable {vm.nav.quickMeal ?: mealNow()}
    var meal by rememberSaveable { mutableIntStateOf(initialMeal) }
    var values by rememberSaveable { mutableStateOf(List(4){""}) }
    val initialTime by rememberSaveable {mutableStateOf(if(book.gym.times && day==vm.nav.today) minuteNow() else null)}
    var time by rememberSaveable {mutableStateOf(initialTime)}
    var tag by rememberSaveable {mutableIntStateOf(0)}
    var extra by rememberSaveable {mutableStateOf(emptyMap<String,Double>().fieldsFor(book.tracking.visible))}
    val total=extra.readAmounts()?.let { nutrition(values)?.copy(extra=it) }?.takeIf { it.valid() }
    val populated=values.any {it.isNotBlank()} || extra.values.any {it.isNotBlank()}
    val valid=total!=null && populated
    val inputs=inputSteps(4+extra.size)
    Form(vm,"Quick add","Add to "+book.slot(meal).label.lowercase(),valid,{
        val food=Food("Quick entry",total!!,estimate=values[0].isBlank())
        vm.commitBatch(book,listOf(Entry(day,meal,food,minute=time,workout=tag)),"Added to "+book.slot(meal).label.lowercase(),pulse)
    },dirty=populated || meal!=initialMeal || time!=initialTime || tag!=0,summary={
        if(valid) FoodSummary(if(values[0].isBlank()) "Estimated calories" else "Manual calories","",total!!)
    }) {
        Note(day.fmt("EEEE, d MMM yyyy"))
        MealChoices(book,meal) { meal=it }
        MealDetails(book.gym,time,tag,{time=it},{tag=it})
        NutrientFields(values,true,inputs) { values=it }
        ExtraFields(book.tracking.visible,extra,inputs.drop(4)) {extra=it}
        if(values[0].isBlank()) Note("Enter calories or leave them blank to estimate from macros.",size=13)
        else if(valid) MacroComparison(total!!)
        if(valid) LivePreview(book,day,total!!)
    }
}

@Composable fun CopyDay(vm:DiaryModel,book:Book) {
    val nav=vm.nav
    val day=nav.day
    val prev=day.minusDays(1)
    val source=remember(book.entries,day) { book.on(prev) }
    val unique=remember(book.entries,day) { book.previousDay(day,true) }
    var skip by rememberSaveable { mutableStateOf(true) }
    val rows=if(skip) unique else source
    var selected by rememberSaveable { mutableStateOf(meals.indices.toList()) }
    val pick=rows.filter { it.meal in selected }
    val pulse=feedback()
    var keepDetails by rememberSaveable {mutableStateOf(false)}
    val withTime=book.gym.times && pick.any {it.minute!=null}
    val withTags=book.gym.tags && pick.any {it.workout!=0}
    val details=when {
        withTime && withTags -> "Keep meal times and workout tags"
        withTime -> "Keep meal times"
        withTags -> "Keep workout tags"
        else -> null
    }
    val count=pick.size
    val title=if(day==nav.today) "Copy yesterday" else "Copy previous day"
    Form(vm,title,if(count==1) "Copy 1 entry" else "Copy $count entries",count>0,{
        val logs=pick.map { it.copyToDay(day,book.gym,keepDetails) }
        vm.commitBatch(book,logs,if(count==1) "1 entry copied" else "$count entries copied",pulse)
    }) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Title(prev.fmt("d MMM"),21)
            Glyph("next",Accent,19,Modifier.padding(horizontal=8.dp))
            Title(day.fmt("d MMM"),21,Accent)
        }
        if(source.isEmpty()) {
            Note("No meals logged on "+prev.fmt("d MMMM")+". Pick a different day in your diary to copy its previous day.")
        } else {
            val duplicate=source.size-unique.size
            if(duplicate>0) {
                Column(Modifier.fillMaxWidth().panel().padding(horizontal=15.dp,vertical=8.dp)) {
                    SwitchRow("Skip matching entries",skip) {skip=it}
                    Note(if(skip) "$duplicate already logged on "+day.fmt("d MMM")+"."
                        else "Matching foods will be added a second time.",color=if(skip) Mist else Peach,size=13)
                }
            }
            if(rows.isEmpty()) Note("Everything from this day is already logged.")
            else {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Title("Choose meals",19,modifier=Modifier.weight(1f))
                    val full=rows.all { it.meal in selected }
                    TextButton({ selected=if(full) emptyList() else meals.indices.toList() }) {
                        Text(if(full) "Clear all" else "Select all")
                    }
                }
                book.slots.forEach { slot ->
                    val i=slot.id
                    val meal=slot.label
                    val group=rows.filter { it.meal==i }
                    if(group.isNotEmpty()) {
                        val checked=i in selected
                        Row(Modifier.fillMaxWidth().panel(18).clickable(role=Role.Checkbox) {
                            selected=if(checked) selected-i else selected+i
                        }.semantics { stateDescription=if(checked) "Selected" else "Not selected" }
                            .padding(horizontal=14.dp,vertical=13.dp),verticalAlignment=Alignment.CenterVertically) {
                            Glyph(slot.icon,mealColors[i],21)
                            Column(Modifier.weight(1f).padding(horizontal=10.dp)) {
                                Text(meal,fontWeight=FontWeight.Medium)
                                Note(group.joinToString(" · ") {it.food.name+" × "+it.portion},size=12)
                            }
                            Text(group.total().kcal.display(0)+" kcal",fontSize=13.sp)
                            Checkbox(checked,null,Modifier.padding(start=8.dp))
                        }
                    }
                }
                if(details!=null) SwitchRow(details,keepDetails) {keepDetails=it}
                Note("Only selected foods and portions are added. Plans, water and weight stay unchanged.",size=13)
                LivePreview(book,day,pick.total())
            }
        }
    }
}
