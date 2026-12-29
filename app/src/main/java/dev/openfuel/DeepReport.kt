package dev.openfuel

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.*

fun Iterable<Double>.mean():Double?=toList().takeIf {it.isNotEmpty()}?.average()
fun Double?.pretty(unit:String="",precision:Int=1)=this?.let {it.display(precision)+unit} ?: "—"
fun ratioText(a:Int,b:Int)=if(b==0)"—" else (100.0*a/b).display(0)+"%"
fun changeText(value:Double?,before:Double?,digits:Int=0):String {
    if(value==null || before==null || abs(before)<10.0.pow(-digits))return "—"
    val change=100*(value-before)/before
    return (if(change>0) "+" else "")+change.display(1)+"%"
}
data class Span(val first:LocalDate,val last:LocalDate) {
    val size get()=ChronoUnit.DAYS.between(first,last).toInt()+1
    fun previous()=Span(first.minusDays(size.toLong()),first.minusDays(1))
    fun label()=first.fmt("d MMM yy")+" – "+last.fmt("d MMM yy")
}
data class DayStats(val date:LocalDate,val b:Book,val today:LocalDate,val completeOnly:Boolean=false) {
    private val logged=b.on(date)
    private val info=b.info(date)
    val completed=logged.isNotEmpty() && info.complete
    val excluded=completeOnly && !completed && logged.isNotEmpty()
    val entries=if(excluded)emptyList() else logged
    val n=entries.takeIf {it.isNotEmpty()}?.total()
    val stats=b.stats(date)
    val plan=b.plan(date)
    val workout=info.training ?: plan.training?.let {b.isTraining(date,plan)}
    val goal=b.target(date,plan)
    val phase=b.gym.phase(date)
    val scheduled=if(date<=today)b.gym.scheduled(date) else emptyList()
    val taken=scheduled.count {it.second in it.first.taken}
    val weight=stats.weight.takeIf {it>0}
    val water=stats.water.takeIf {it>0}?.toDouble()
    val body=b.measurements[date].orEmpty()
    fun field(i:Int)=when(i){4->water;5->weight;else->n?.reading(i)}
    val proteinKg=weight?.let {kg->n?.reading(1)?.div(kg)}
}

data class CompareMetric(val trace:Trace,val now:Double?,val then:Double?,val count:Int,val priorCount:Int)
class DeepReport(val b:Book,val span:Span,val today:LocalDate,val completeOnly:Boolean=false) {
    init {require(span.size in 1..3660)}
    val days=List(span.size){DayStats(span.first.plusDays(it.toLong()),b,today,completeOnly)}
    val food=days.filter {it.n!=null}
    val finished=food.filter {it.completed}
    // The overview only needs day totals. Index individual entries on demand for detail panels.
    val logs by lazy {food.flatMap {it.entries}}
    val planned by lazy {b.planned.filter {it.date in span.first..span.last && (!completeOnly || b.foodDayComplete(it.date))}}
    val total by lazy {logs.total()}
    val average by lazy {food.map {it.n!!}.dailyAverage()}
    val eligible=finished.filter {it.goal.kcal>0}
    val under=eligible.count {it.n!!.kcal<it.goal.kcal}
    val above=eligible.count {it.n!!.kcal>it.goal.kcal}
    val delta=eligible.takeIf {it.isNotEmpty()}?.sumOf {it.n!!.kcal-it.goal.kcal}
    val weighed=days.filter {it.weight!=null}
    val shift=if(weighed.size>=2) weighed.last().weight!!-weighed.first().weight!! else null
    val weeklyRate=trendPerWeek(days.map {it.weight})
    val paired=days.mapNotNull {it.proteinKg}.mean()
    val ranked by lazy {logs.filterNot {it.food.name=="Quick entry"}.groupBy {it.food.name.trim().lowercase()}}
    val scheduled=days.filter {it.date<=today}.flatMap {it.scheduled}
    val supplementsDone=scheduled.count {it.second in it.first.taken}
    val extras=b.tracking.visible
    val waterDays=days.mapNotNull {it.water}
    val meals by lazy {b.slots.associateWith {slot -> logs.filter {it.meal==slot.id}}}
    val largestMeal by lazy {meals.maxByOrNull {it.value.total().kcal}}
    val projection by lazy {estimateGoal()}
    val prediction get()=projection.date
    fun adherence(i:Int):Pair<Int,Int> {
        val rows=finished.filter {it.goal.values[i]>0 && it.field(i)!=null}
        return rows.count {goalBand(it.field(i)!!,it.goal.values[i])==0} to rows.size
    }
    fun mean(i:Int)=days.mapNotNull {it.field(i)}.mean()
    fun compare(other:DeepReport)=traces(b).map {t->
        val now=days.mapNotNull {t.value(it)}
        val prior=other.days.mapNotNull {t.value(it)}
        CompareMetric(t,now.mean(),prior.mean(),now.size,prior.size)
    }
    fun insights(other:DeepReport)=buildList {
        val deltaProtein=coreMeasures[1].changeLabel(mean(1),other.mean(1))
        if(deltaProtein!="—")add("Average protein changed by $deltaProtein compared with the other period.")
        val (hit,all)=adherence(0)
        if(all>0)add("$hit of $all completed days were within 10% of your calorie target.")
        if(total.kcal>0)largestMeal?.let {add(it.key.label+" supplied "+(100*it.value.total().kcal/total.kcal).display(0)+"% of logged calories.")}
        shift?.let {add("Weight changed by "+it.display(2)+" kg across "+weighed.size+" weigh-ins.")}
        if(scheduled.isNotEmpty())add("$supplementsDone of "+scheduled.size+" scheduled servings were marked taken.")
        food.maxByOrNull {it.n!!.kcal}?.let {add("Highest intake was "+it.n!!.kcal.display(0)+" kcal on "+it.date.fmt("EEE, d MMM")+".")}
    }
    fun csv(other:DeepReport?=null):String=buildString {
        val header=mutableListOf("date","phase","training","complete","entry_count","kcal","protein_g","carbs_g","fat_g","goal_kcal","goal_protein_g","goal_carbs_g","goal_fat_g","water_ml","weight_kg","planned_kcal")
        if(b.gym.supplements)header+=listOf("scheduled","taken")
        if(b.gym.tags)header+=listOf("pre_workout_kcal","post_workout_kcal")
        if(b.gym.times)header+=listOf("first_meal","last_meal")
        header+=extras.map {it.key+"_"+it.unit.replace("µ","u")}
        header+=dimensions.map {it.lowercase().replace(" ","_")+"_cm"}
        header+=b.slots.map {"meal_"+it.id+"_kcal"}
        header+=listOf("period","from","through","food_filter","food_days","calendar_days","food_state")
        for(name in listOf("protein","carbs","fat"))header+=listOf(name+"_status",name+"_partial_g")
        appendLine(header.joinToString(","))
        fun rows(report:DeepReport,period:String) {
            val plans=report.planned.groupBy {it.date}
            for(row in report.days) {
                val line=mutableListOf(row.date.toString(),row.phase.orEmpty(),row.workout?.toString().orEmpty(),row.completed.toString(),row.entries.size.toString())
                fun number(v:Double?){line.add(v.csvNumber())}
                repeat(4){number(row.field(it))}
                row.goal.values.forEach {number(it.takeIf {g->g>0})}
                number(row.water);number(row.weight);number((plans[row.date].orEmpty().map {it.total.kcal}+row.entries.mapNotNull {it.plannedEnergy}).takeIf {it.isNotEmpty()}?.sum())
                if(b.gym.supplements)line+=listOf(row.scheduled.size.toString(),row.taken.toString())
                if(b.gym.tags)for(t in 1..2)number(row.entries.filter {it.workout==t}.takeIf {it.isNotEmpty()}?.total()?.kcal)
                if(b.gym.times) {
                    val times=row.entries.mapNotNull {it.minute}
                    line+=listOf(times.minOrNull()?.clockLabel().orEmpty(),times.maxOrNull()?.clockLabel().orEmpty())
                }
                extras.forEach {number(row.n?.extra?.get(it.key))}
                dimensions.forEach {number(row.body[it])}
                b.slots.forEach {s->number(row.entries.filter {it.meal==s.id}.takeIf {it.isNotEmpty()}?.total()?.kcal)}
                val state=when {
                    row.excluded->"excluded"
                    row.completed->"completed"
                    row.n!=null->"open"
                    else->"empty"
                }
                line+=listOf(period,report.span.first.toString(),report.span.last.toString(),foodMode(report.completeOnly),
                    report.food.size.toString(),report.days.size.toString(),state)
                for(i in 1..3) {
                    val status=if(row.excluded)"excluded" else row.n.status(i)
                    line+=status
                    number(row.n?.values?.get(i)?.takeIf {status=="partial"})
                }
                appendLine(line.joinToString(","))
            }
        }
        rows(this@DeepReport,"selected")
        if(other!=null)rows(other,"comparison")
    }
}

fun Double?.csvNumber()=this?.let {java.math.BigDecimal.valueOf(it).stripTrailingZeros().toPlainString()}.orEmpty()
fun rolling(values:List<Double?>)=values.indices.map {i -> values.subList(maxOf(0,i-6),i+1).filterNotNull().mean()}
fun Gym.phaseWindows(last:LocalDate):List<Pair<String,Span>> {
    val starts=phases.keys.filter {it<=last}.sorted()
    return starts.mapIndexedNotNull {i,date->phases[date]?.takeIf {it.isNotBlank()}?.let {
        it to Span(date,starts.getOrNull(i+1)?.minusDays(1) ?: last)
    }}.reversed()
}
