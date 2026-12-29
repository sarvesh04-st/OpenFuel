package dev.openfuel

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.*

val lastDiaryDay:LocalDate=LocalDate.of(2200,12,31)
fun Span.shortLabel():String = when {
    first==last -> first.fmt("d MMM yyyy")
    first.year==last.year && first.month==last.month -> first.dayOfMonth.toString()+" – "+last.fmt("d MMM yyyy")
    first.year==last.year -> first.fmt("d MMM")+" – "+last.fmt("d MMM yyyy")
    else -> label()
}
fun Span.shift(by:Int):Span? {
    val a=first.plusDays(size.toLong()*by)
    val b=last.plusDays(size.toLong()*by)
    return if(a<earliestDay || b>lastDiaryDay)null else Span(a,b)
}

data class Trace(val label:String,val unit:String,val digits:Int,val code:Int,val key:String="") {
    val dietary get()=code in 0..3 || code==6
    fun value(day:DayStats):Double?=when(code) {
        6->day.n?.extra?.get(key)
        7->day.body[key]
        8->if(day.scheduled.isEmpty() || day.date>day.today)null else day.taken*100.0/day.scheduled.size
        else->day.field(code)
    }
    fun goal(day:DayStats):Double?=when(code) {
        in 0..3->day.goal.values[code]
        4->day.b.gym.water.toDouble()
        5->day.b.gym.weight
        6->day.b.tracking.targets[key]
        else->null
    }?.takeIf {it>0}
    fun amount(n:Nutrition)=if(code==6)n.extra[key] else n.reading(code)
    fun fmt(x:Double?)=x.pretty(" "+unit,digits)
    fun signed(x:Double?):String {
        if(x==null)return "—"
        val v=x.display(digits)
        return (if(v!="0" && x>0)"+" else "")+v+" "+unit
    }
}
val coreMeasures=Measure.entries.map {Trace(it.label,it.unit,it.places,it.ordinal)}
fun traces(b:Book):List<Trace> = coreMeasures+b.tracking.visible.map {Trace(it.label,it.unit,2,6,it.key)}+
    dimensions.filter {d->b.measurements.values.any {d in it}}.map {Trace(it,"cm",1,7,it)}+
    if(b.gym.supplements)listOf(Trace("Supplements","%",0,8)) else emptyList()

fun DeepReport.readings(t:Trace,completed:Boolean)=days.map {row->
    if(completed && t.dietary && !row.completed)null else t.value(row)
}

data class Movement(val name:String,val current:Double,val previous:Double?) {
    val delta get()=previous?.let {current-it}
    val impact get()=delta ?: current
}

data class Band(val below:Int,val near:Int,val above:Int) {
    val size get()=below+near+above
}

class Contrast(val a:DeepReport,val p:DeepReport,val t:Trace,val completeOnly:Boolean=a.completeOnly) {
    val now=a.readings(t,completeOnly)
    val past=p.readings(t,completeOnly)
    val goals=a.days.map {t.goal(it)}
    val active=now.indices.filter {now[it]!=null}
    val base=past.indices.filter {past[it]!=null}
    val avg=now.filterNotNull().mean()
    val prior=past.filterNotNull().mean()
    val change=if(avg!=null && prior!=null)avg-prior else null
    val same=now.size==past.size
    val paired=active.filter {goals[it]!=null}
    val goalAvg=paired.map {goals[it]!!}.mean()
    val goalGap=paired.map {now[it]!!-goals[it]!!}.mean()
    val goalDays=paired.filter {if(t.dietary) a.days[it].completed else true}
    val band=goalDays.map {goalBand(now[it]!!,goals[it]!!)}.let {v->
        Band(v.count {it<0},v.count {it==0},v.count {it>0})
    }
    val min=active.minByOrNull {now[it]!!}
    val max=active.maxByOrNull {now[it]!!}
    val median=now.filterNotNull().sorted().let {v->if(v.isEmpty()) null else (v[(v.size-1)/2]+v[v.size/2])/2}
    val dailySpread=avg?.let {v->now.filterNotNull().takeIf {it.size>1}?.map {abs(it-v)}?.average()}
    val weeklyTrend=trendPerWeek(now)
    val currentRoll=a.smoothed(t,now)
    val pastRoll=p.smoothed(t,past)
    fun byWeekday(index:Int,previous:Boolean=false):Pair<Double?,Int> {
        val report=if(previous)p else a
        val readings=if(previous)past else now
        val values=report.days.indices.mapNotNull {i->readings[i]?.takeIf {report.days[i].date.dayOfWeek.value==index}}
        return values.mean() to values.size
    }
    // Contributions use the period's full number of qualifying days. Missing a meal
    // on an otherwise logged day contributes zero. Empty days never enter the divisor.
    private fun splits(kind:Int,meal:Int?=null):List<Movement>{
        if(!t.dietary || active.isEmpty()) return emptyList()
        val labels=mutableMapOf<String,String>()
        fun totals(r:DeepReport,indices:List<Int>):Map<String,Double> {
            val sums=mutableMapOf<String,Double>()
            for(i in indices) for(e in r.days[i].entries) {
                if(meal!=null && meal!=e.meal)continue
                val v=t.amount(e.total) ?: continue
                val name=if(kind==0)r.b.slot(e.meal).label else e.food.name.trim()
                val key=if(kind==0)e.meal.toString() else name.lowercase()
                labels.getOrPut(key){name}
                sums[key]=(sums[key] ?: 0.0)+v
            }
            return sums.mapValues {it.value/indices.size}
        }
        val n=totals(a,active)
        val b=totals(p,base)
        return (n.keys+b.keys).map {Movement(labels.getValue(it),n[it] ?: 0.0,if(base.isEmpty())null else b[it] ?: 0.0)}
            .sortedByDescending {abs(it.impact)}
    }
    val meals by lazy {splits(0)}
    val foods by lazy {splits(1)}
    fun foodsIn(id:Int)=splits(1,id)
    fun direction():String {
        if(avg==null)return "No "+t.label.lowercase()+" readings in this range"
        if(prior==null)return "No readings in the comparison period"
        val delta=change ?: return "—"
        return if(delta.display(t.digits)=="0")"About the same as the comparison period"
        else t.fmt(abs(delta))+(if(delta>0)" higher" else " lower")+" per recorded day"
    }
}

// Least-squares slope on calendar offsets. Missing dates keep their distance.
fun trendPerWeek(series:List<Double?>):Double? {
    val ids=series.indices.filter {series[it]!=null}
    if(ids.size<3 || ids.last()-ids.first()<6)return null
    val x=ids.average()
    val y=ids.map {series[it]!!}.average()
    return 7*ids.sumOf {(it-x)*(series[it]!!-y)}/ids.sumOf {(it-x)*(it-x)}
}

data class Scale(val bottom:Double,val top:Double,val precision:Int) {
    val mid get()=(bottom+top)*.5
    fun pos(v:Double)=((top-v)/(top-bottom)).toFloat().coerceIn(0f,1f)
}
fun plotScale(readings:List<Double?>,digits:Int):Scale {
    val all=readings.filterNotNull()
    if(all.isEmpty())return Scale(0.0,1.0,1)
    val min=all.min()
    val max=all.max()
    val pad=maxOf((max-min)*.1,if(min==max)max(max*.05,10.0.pow(-digits)) else 0.000001)
    val raw=maxOf(1e-6,(max-min+2*pad)/5)
    val power=10.0.pow(floor(log10(raw)))
    val tick=listOf(1.0,2.0,2.5,5.0,10.0).firstOrNull {it*power>=raw}?.times(power) ?: power*10
    val low=(floor((min-pad)/tick)*tick).coerceAtLeast(0.0)
    val high=ceil((max+pad)/tick)*tick
    val precision=when {high-low>=5->0;high-low>=.5->1;high-low>=.05->2;else->3}
    return Scale(low,high,precision)
}
