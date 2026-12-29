package dev.openfuel

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.*

// This copy is for read-only reports. Navigation, edits and backups always use the original book.
fun Book.reportBook(completeOnly:Boolean):Book = if(!completeOnly) this else copy(
    entries=entries.filter {foodDayComplete(it.date)},
    planned=planned.filter {foodDayComplete(it.date)}
)
fun foodMode(only:Boolean)=if(only)"Completed food days only" else "All logged food days"
fun DeepReport.scopeLabel()=foodMode(completeOnly)+" · "+food.size+"/"+days.size+" days"
fun Span.comparisonNote(other:Span)=listOfNotNull(
    "Dates overlap".takeIf {first<=other.last && last>=other.first},
    "Unequal ranges use the comparison average".takeIf {size!=other.size}
).joinToString(" · ")
fun DeepReport.comparedWith(other:DeepReport):String {
    val note=span.comparisonNote(other.span)
    return "Compared with "+other.span.shortLabel()+" · "+other.food.size+"/"+other.days.size+" food days"+
        (if(note.isEmpty())"" else " · "+note)
}

fun Book.trailingWeight(date:LocalDate):Double? {
    if(stats(date).weight<=0)return null
    return (0L..6L).mapNotNull { stats(date.minusDays(it)).weight.takeIf {w->w>0} }.average()
}
fun DeepReport.smoothed(t:Trace,values:List<Double?>) =
    if(t.code==5) days.map {b.trailingWeight(it.date)}
    else rolling(values).mapIndexed {i,v->v.takeIf {values[i]!=null}}

fun Trace.changeLabel(now:Double?,before:Double?):String {
    if(now==null || before==null)return "—"
    return changeText(now,before,digits).takeUnless {it=="—"} ?: signed(now-before)
}
fun Nutrition?.status(index:Int)=when {
    this==null || unknown(index)->"missing"
    incomplete(index)->"partial"
    else->"known"
}
fun List<Nutrition>.coverage(i:Int):String {
    val known=count {it.reading(i)!=null}
    val partial=count {it.status(i)=="partial"}
    val missing=size-known-partial
    return "$known/$size known"+(if(partial>0)" · $partial partial" else "")+(if(missing>0)" · $missing missing" else "")
}
data class MealAverage(val days:Int,val whenEaten:Double,val contribution:Double)
fun DeepReport.mealAverage(entries:List<Entry>):MealAverage? {
    if(entries.isEmpty() || food.isEmpty())return null
    val count=entries.distinctBy {it.date}.size
    val total=entries.sumOf {it.total.kcal}
    return MealAverage(count,total/count,total/food.size)
}

data class Projection(val date:LocalDate?,val note:String)
fun DeepReport.estimateGoal():Projection {
    val goal=b.gym.weight
    if(goal<=0)return Projection(null,"Set a goal weight to see an estimate.")
    if(weighed.size<5 || weeklyRate==null ||
        ChronoUnit.DAYS.between(weighed.first().date,weighed.last().date)<14)
        return Projection(null,"A goal estimate needs 5 weigh-ins spanning at least 14 days.")
    val last=weighed.last()
    if(ChronoUnit.DAYS.between(last.date,today) !in 0L..14L)
        return Projection(null,"A goal estimate needs a weigh-in within the past 14 days.")
    if(abs(weeklyRate)<0.01)return Projection(null,"The fitted rate is too close to zero for a goal estimate.")
    val offsets=weighed.map {ChronoUnit.DAYS.between(it.date,last.date).toDouble()}
    val x=offsets.average()
    val y=weighed.map {it.weight!!}.average()
    val rms=sqrt(weighed.indices.map {i->
        val fitted=y+(x-offsets[i])*weeklyRate/7
        (weighed[i].weight!!-fitted).pow(2)
    }.average())
    // Require fitted movement over the observed interval to exceed twice the residual RMS.
    if(abs(weeklyRate)*offsets.first()/7<=2*rms)
        return Projection(null,"Readings vary too much around the trend for a goal estimate.")
    val remaining=(goal-last.weight!!)*7/weeklyRate
    if(remaining<=0)return Projection(null,"The goal is reached or the trend is moving away from it.")
    if(remaining>3650)return Projection(null,"The projected date is too far away for an estimate.")
    val eta=last.date.plusDays(ceil(remaining).toLong())
    if(eta<=today)return Projection(null,"Add a recent weigh-in to update the estimate.")
    return Projection(eta,"Estimated goal date · "+eta.fmt("d MMM yyyy")+" if the fitted rate continues.")
}
