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


@Composable fun CaloriesPanel(vm:DiaryModel,a:DeepReport) {
    LinePlot(vm,a,"Daily calories")
    AnalysisPanel("Energy balance") {
        ValueLine("Total logged",a.total.kcal.pretty(" kcal",0))
        val (near,all)=a.adherence(0)
        ValueLine("Within 10% of goal",ratioText(near,all),Accent)
        ValueLine("Above / below / exact",if(all==0)"—" else "${a.above} / ${a.under} / ${all-a.above-a.under}")
        ValueLine("Total minus targets",a.delta.pretty(" kcal",0))
        Note(if(all==0)"Complete a day with a target to compare." else "Differences use "+all.daysLabel()+" with a completed log and a target.",size=12)
        for(weekend in listOf(false,true)) {
            val values=a.food.filter {(it.date.dayOfWeek.value>=6)==weekend}.map {it.n!!.kcal}
            ValueLine((if(weekend)"Weekend" else "Weekday")+" · "+values.size.daysLabel(),values.mean().pretty(" kcal",0))
        }
        for(high in listOf(true,false)) {
            val d=if(high)a.food.maxByOrNull {it.n!!.kcal} else a.food.minByOrNull {it.n!!.kcal}
            if(d!=null)ValueLine((if(high)"Highest" else "Lowest")+"  ·  "+d.date.fmt("d MMM"),d.n!!.kcal.pretty(" kcal",0))
        }
    }
    if(a.b.banking && !a.completeOnly) AnalysisPanel("Weekly calorie bank") {
        Note("Full Monday–Sunday budgets, including days outside this range.",size=12)
        val weeks=remember(a){a.days.map {it.date.monday()}.distinct().reversed()}
        var page by remember {mutableIntStateOf(0)}
        weeks.drop(page*8).take(8).forEach {d->
            val w=remember(a,d){a.b.week(d)}
            val bank=w.bank(a.today)
            ValueLine(d.fmt("d MMM yy"),w.budgetText(bank?.days==0))
            if(bank!=null) {
                Note(bank.allocation,size=13)
                bank.gap?.let {Note(it+" · Logged food included",size=12)}
            }
        }
        if(weeks.size>8) Row {
            TextButton({page--},enabled=page>0){Text("Newer")}
            TextButton({page++},enabled=(page+1)*8<weeks.size){Text("Older")}
        }
    }
}

@Composable fun MacroReport(vm:DiaryModel,a:DeepReport) {
    var metric by rememberSaveable {mutableIntStateOf(0)}
    Choices(macroNames,metric){metric=it}
    LinePlot(vm,a,macroNames[metric])
    val colors=if(Mono)listOf(Accent,Mist,lerp(Mist,Panel,.48f)) else listOf(Mint,Blue,Peach)
    val weights=listOf(4.0,4.0,9.0)
    val energy=weights.mapIndexed {i,n->n*a.total.values[i+1]}
    val sum=energy.sum()
    AnalysisPanel("Macro energy mix") {
        if(sum>0) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Canvas(Modifier.padding(12.dp).size(106.dp)) {
                    var angle=-90f
                    energy.forEachIndexed {i,e->val arc=(360*e/sum).toFloat()
                        drawArc(colors[i],angle,arc,false,style=Stroke(18.dp.toPx()));angle+=arc}
                }
                Column(Modifier.weight(1f)) {
                    macroNames.forEachIndexed {i,name->ValueLine(name,(100*energy[i]/sum).display(1)+"%",colors[i])}
                }
            }
            if(a.total.missing!=0 || a.total.partial!=0)Note("Some entries lack macro values. The split uses recorded grams only.",size=12)
            Note("Energy from entered grams using 4 / 4 / 9 kcal per gram.",size=12)
            val parts=a.days.map {d->weights.mapIndexed {i,w->w*(d.n?.values?.get(i+1)?:0.0)}}
            val peak=parts.maxOf {it.sum()}
            Canvas(Modifier.fillMaxWidth().height(105.dp).semantics {contentDescription="Daily energy by macro"}) {
                val w=size.width/parts.size
                parts.forEachIndexed {i,p->
                    var y=size.height
                    p.forEachIndexed {j,e->
                        val h=(e/peak*size.height).toFloat()
                        y-=h;drawRect(colors[j],Offset(w*i,y),Size(w*.84f,h))
                    }
                }
            }
            Note("Daily totals  ·  "+a.span.label(),size=12)
        } else Note("Enter grams of protein, carbs or fat to see the split.")
        ValueLine("Protein per kg",a.paired.pretty(" g/kg",2))
        Note("Uses "+a.days.count {it.proteinKg!=null}.daysLabel()+" with a weigh-in and a full protein value.",size=12)
    }
    AnalysisPanel("Target consistency") {
        val scores=macroNames.mapIndexed {i,n->
            val (hit,count)=a.adherence(i+1)
            ValueLine(n,if(count>0)"$hit / $count   ·   "+ratioText(hit,count) else "—")
            n to (if(count>0)hit.toDouble()/count else null)
        }.filter {it.second!=null}
        Note("Within 10% of dated goals on completed days.",size=12)
        if(scores.size>1 && scores.map {it.second}.distinct().size>1) {
            ValueLine("Most consistent",scores.maxBy {it.second!!}.first)
            ValueLine("Least consistent",scores.minBy {it.second!!}.first)
        }
    }
    if(a.b.gym.protein) AnalysisPanel("Protein distribution") {
        for((slot,items) in a.meals) {
            val amount=items.takeIf {it.isNotEmpty()}?.total()
            val protein=amount?.reading(1)
            ValueLine(slot.label,(amount?.amountText(1," g") ?: "—")+if(protein!=null && !a.total.incomplete(1) && a.total.protein>0)"  ·  "+(protein*100/a.total.protein).display(0)+"%" else "")
        }
    }
}

@Composable fun TrainingPanel(a:DeepReport) {
    AnalysisPanel("Training vs rest") {
        Note("Each average uses days with a reading and a scheduled or selected day type. ${a.food.count {it.workout==null}} food days have no type.",size=13)
        for(train in listOf(true,false)){
            val days=a.days.filter {it.workout==train && (it.n!=null || it.weight!=null || it.water!=null)}
            Title((if(train)"Training" else "Rest")+"   ·   "+days.size.daysLabel(),18,Accent)
            Measure.entries.forEachIndexed {i,m->
                val values=days.mapNotNull {it.field(i)}
                ValueLine(m.label+" · "+values.size.daysLabel(),values.mean().pretty(" "+m.unit,m.places))
            }
        }
        if(a.days.none {it.workout!=null})Note("Set a training schedule in Daily goals to start comparing.",size=13)
    }
    if(a.b.gym.tags) for(tag in 1..2) AnalysisPanel(workoutLabels[tag]) {
        val meals=a.logs.filter {it.workout==tag}
        val days=meals.map {it.date}.distinct().size
        if(days>0) {
            val values=meals.groupBy {it.date}.values.map {it.total()}
            val n=values.dailyAverage()!!
            ValueLine(days.daysLabel()+" with tag",n.kcal.pretty(" kcal/day",0))
            Note(n.summary())
            if(values.any {it.missing!=0 || it.partial!=0})for(i in 1..3)
                Note(coreMeasures[i].label+" · "+values.coverage(i),size=12)
        } else Note("Tag a food in Quick add or the editor.")
    }
}

@Composable fun BodyPanel(vm:DiaryModel,a:DeepReport) {
    var metric by rememberSaveable {mutableIntStateOf(0)}
    val names=listOf("Weight")+dimensions
    Filters(names,metric){metric=it}
    LinePlot(vm,a,names[metric])
    AnalysisPanel("Weight milestones") {
        val start=a.weighed.firstOrNull()?.weight
        Note((if(a.weighed.size==1)"1 weigh-in" else "${a.weighed.size} weigh-ins")+" in range. A trailing value uses the weigh-in day and six preceding calendar days.",size=12)
        ValueLine("First / latest raw",start.pretty(" kg",2)+"  /  "+a.weighed.lastOrNull()?.weight.pretty(" kg",2))
        ValueLine("First to last",a.shift.pretty(" kg",2)+if(start!=null && a.shift!=null)"  ·  "+(100*a.shift/start).display(2)+"%" else "")
        ValueLine("Fitted rate per week",a.weeklyRate.pretty(" kg",2))
        val goal=a.b.gym.weight
        if(goal>0){
            ValueLine("Goal",goal.pretty(" kg",2))
            val last=a.weighed.lastOrNull()?.weight
            if(last!=null)ValueLine("Distance to goal",abs(goal-last).pretty(" kg",2))
            Note(a.projection.note,size=12)
        }
        for(d in dimensions) {
            val v=a.days.mapNotNull {it.body[d]}
            if(v.isNotEmpty())ValueLine(d,v.first().pretty(" cm")+" → "+v.last().pretty(" cm"))
        }
    }
    val paired=a.days.filter {it.body["Waist"]!=null && it.weight!=null}
    if(paired.size>=2) AnalysisPanel("Waist and weight") {
        ValueLine("Paired days",paired.size.toString())
        for(d in listOf(paired.first(),paired.last()))ValueLine(d.date.fmt("d MMM yy"),d.body["Waist"].pretty(" cm")+"   ·   "+d.weight.pretty(" kg"))
    }
    PhotoComparison(a.span)
}

@Composable fun FoodPanel(a:DeepReport) {
    var sort by rememberSaveable {mutableIntStateOf(0)}
    AnalysisPanel("Top foods") {
        Choices(listOf("Frequency","Calories","Protein"),sort){sort=it}
        val groups=remember(a,sort){a.ranked.values.map {items->
            items.first().food.name to when(sort){0->items.size.toDouble();1->items.total().kcal;else->items.total().reading(1)}
        }.sortedByDescending {it.second}}
        if(groups.isEmpty())Note("Name foods to compare them here.")
        groups.take(10).forEach {(name,v)->
            ValueLine(name,if(sort==0 && v==1.0)"1 log" else v.pretty(listOf(" logs"," kcal"," g")[sort]))
        }
        ValueLine("Distinct named foods",groups.size.toString(),Accent)
    }
    AnalysisPanel("Meal patterns") {
        for((slot,entries) in a.meals) {
            val avg=a.mealAverage(entries)
            val time=entries.mapNotNull {it.minute}.groupingBy {it/60}.eachCount().maxByOrNull {it.value}?.key
            ValueLine(slot.label,avg?.contribution.pretty(" kcal/day"))
            if(avg!=null) Note(avg.whenEaten.pretty(" kcal")+" when eaten · "+avg.days+"/"+a.food.size+" days"+
                if(a.b.gym.times && time!=null)"   ·   "+(time*60).clockLabel() else "",size=12)
        }
        Note("Each contribution uses every included food day. The second line uses only days with that meal."+if(a.b.gym.times)" Times show the busiest hour." else "",size=12)
        val repeated=a.logs.groupBy {it.date to it.meal}.values.map {items->
            items.map {it.food.name}.sorted().joinToString(" + ")
        }.groupingBy {it}.eachCount().filterValues {it>1}.entries.sortedByDescending {it.value}
        if(repeated.isNotEmpty())Title("Repeated meals",16)
        repeated.take(5).forEach {ValueLine(it.key,it.value.toString()+" times")}
    }
    AnalysisPanel("Planning") {
        val fromPlan=a.logs.mapNotNull {it.plannedEnergy}
        val original=a.planned.total().kcal+fromPlan.sum()
        ValueLine("Plan total",if(fromPlan.isEmpty() && a.planned.isEmpty())"—" else original.pretty(" kcal",0))
        ValueLine("Eaten",a.total.kcal.pretty(" kcal",0))
        if(fromPlan.isNotEmpty() || a.planned.isNotEmpty())ValueLine("Eaten minus plan",(a.total.kcal-original).pretty(" kcal",0))
        ValueLine("Still planned",a.planned.total().kcal.pretty(" kcal",0))
        Note("Includes items marked eaten since v1.1 and items still planned. Deleted entries are excluded.",size=13)
    }
}

@Composable fun HydrationPanel(vm:DiaryModel,a:DeepReport) {
    LinePlot(vm,a,"Daily water")
    AnalysisPanel("Hydration") {
        ValueLine("Logged days",a.waterDays.size.toString())
        ValueLine("Total",(a.waterDays.sum()/1000).pretty(" L",2))
        val target=a.b.gym.water
        if(target>0) {
            ValueLine("Current target","$target ml")
            ValueLine("Days reaching goal",ratioText(a.waterDays.count {it>=target},a.waterDays.size))
        } else Note("Add a water goal in Gym & tracking to see completion.")
    }
}

@Composable fun DosePanel(vm:DiaryModel,a:DeepReport) {
    LinePlot(vm,a,"Supplement completion")
    AnalysisPanel("Scheduled servings") {
        val due=a.scheduled
        if(due.isEmpty())Note("No servings scheduled through today in this range.")
        ValueLine("Taken","${a.supplementsDone} / ${due.size}  ·  "+ratioText(a.supplementsDone,due.size))
        val missing=due.filter {it.second.date<a.today && it.second !in it.first.taken}
        ValueLine("Missed before today",missing.size.toString())
        due.groupBy {it.first.id}.values.forEach {items->
            val count=items.count {it.second in it.first.taken}
            ValueLine(items.first().first.name,"$count / ${items.size}   ·   "+ratioText(count,items.size))
        }
        if(missing.isNotEmpty())Title("Recent misses",16)
        missing.takeLast(8).reversed().forEach {(s,d)->ValueLine(s.name,d.date.fmt("d MMM")+"  ·  "+d.minute.clockLabel())}
    }
}

@Composable fun MicroPanel(vm:DiaryModel,a:DeepReport) {
    var index by rememberSaveable {mutableIntStateOf(0)}
    Filters(a.extras.map {it.label},index){index=it}
    val item=a.extras[index.coerceIn(a.extras.indices)]
    val values=a.days.map {it.n?.extra?.get(item.key)}
    LinePlot(vm,a,item.label)
    AnalysisPanel("Recorded nutrients") {
        ValueLine("Days with a value",values.count {it!=null}.toString()+" / "+a.food.size)
        val target=a.b.tracking.targets[item.key]
        if(target!=null) {
            ValueLine("Target",target.pretty(" "+item.unit,3))
            val readings=values.filterNotNull()
            ValueLine("At or above target",ratioText(readings.count {it>=target},readings.size))
        }
        Note("Missing values are excluded. Entries without nutrient data can leave a day partially recorded.",size=13)
    }
    if(item.key=="caffeine")AnalysisPanel("Caffeine timeline") {
        val items=a.logs.filter {"caffeine" in it.food.nutrients.extra}
            .sortedWith(compareByDescending<Entry>{it.date}.thenBy {it.minute})
        if(items.isEmpty())Note("Record caffeine in mg to see entries here.")
        items.take(24).forEach {e->
            ValueLine(e.food.name+"  ·  "+e.date.fmt("d MMM")+(if(a.b.gym.times)e.minute?.let {" "+it.clockLabel()}.orEmpty() else ""),e.total.extra["caffeine"].pretty(" mg"))
        }
    }
}

@Composable fun PhasePanel(a:DeepReport,open:(Span)->Unit) {
    val phases=a.b.gym.phaseWindows(a.today)
    Note("All saved phases through today. Pick a phase to load its dates across Analytics.")
    if(phases.isEmpty())Note("Open Goal profiles to label a phase. Earlier days stay unassigned until you choose a start date.")
    for((label,s) in phases) AnalysisPanel(label+"  ·  "+s.size+" days") {
        Note(s.label())
        if(s.size<=3660){
            val report=remember(a,s){DeepReport(a.b,s,a.today,a.completeOnly)}
            ValueLine("Avg energy · "+report.food.size.daysLabel(),report.average?.kcal.pretty(" kcal",0))
            ValueLine("Avg protein · "+report.food.count {it.field(1)!=null}.daysLabel(),report.average?.reading(1).pretty(" g"))
            ValueLine("First / last",report.weighed.firstOrNull()?.weight.pretty(" kg")+" / "+report.weighed.lastOrNull()?.weight.pretty(" kg"))
            ValueLine("Fitted rate",report.weeklyRate.pretty(" kg/week",2))
            val (hit,count)=report.adherence(0)
            ValueLine("Within calorie goal ±10%",ratioText(hit,count))
            dimensions.forEach {d->
                val values=report.days.mapNotNull {it.body[d]}
                if(values.size>=2) ValueLine(d,(values.last()-values.first()).pretty(" cm",2))
            }
            TextButton({open(s)}){Text("View and export phase")}
        } else Note("Use a custom period of up to 3,660 days.")
    }
}
