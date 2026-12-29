package dev.openfuel

import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.sqrt

data class FoodRank(val label:String,val times:Int)
data class PeriodPoint(val day:LocalDate,val value: Nutrition?,val metrics:Metrics,val goal:Double,val complete:Boolean)

class InsightData(book:Book, val month:YearMonth, val annual:Boolean) {
    val start = if(annual) LocalDate.of(month.year,1,1) else month.atDay(1)
    val end = if(annual) LocalDate.of(month.year,12,31) else month.atEndOfMonth()
    private val food=book.entries.filter {it.date in start..end}
    private val grouped=food.groupBy {it.date}
    val points=List((end.toEpochDay()-start.toEpochDay()).toInt()+1) { i ->
        val date=start.plusDays(i.toLong())
        PeriodPoint(date,grouped[date]?.total(),book.stats(date),book.target(date).kcal,book.foodDayComplete(date))
    }
    val extras=book.tracking.visible
    val logged=points.filter { it.value!=null }
    val completed=logged.filter { it.complete }
    val average=logged.map {it.value!!}.dailyAverage()
    val favourites=food.filter {it.food.name!="Quick entry"}.groupBy {it.food.name.trim().lowercase()}
        .values.sortedByDescending {it.size}.take(6).map {FoodRank(it.first().food.name,it.size)}
    val paired=logged.filter {it.metrics.weight>0}.map {it.value!!.kcal to it.metrics.weight}
    val correlation=pearson(paired)
    val matched=completed.filter {it.goal>0}
    val near=matched.count {goalBand(it.value!!.kcal,it.goal)==0}
    val weight=points.filter {it.metrics.weight>0}
    val delta=if(weight.size>1) weight.last().metrics.weight-weight.first().metrics.weight else null
    val totalWater=points.sumOf {it.metrics.water.toLong()}
    val averageWater=points.filter {it.metrics.water>0}.takeIf {it.isNotEmpty()}?.let {totalWater.toDouble()/it.size}
    val heat=points.groupBy {it.day.monthValue}
    val projectedWeek=if(completed.size>=3) completed.map {it.value!!.kcal}.average()*7 else null

    fun csv(filter:Boolean?=null) = buildString {
        append("date,complete,kcal,kcal_target,protein_g,carbs_g,fat_g,water_ml,weight_kg")
        extras.forEach {append(",").append(it.key).append("_").append(it.unit.replace("µ","u"))}
        if(filter!=null)append(",food_filter,food_days,calendar_days,from,through")
        append("\r\n")
        for(row in points) {
            append(row.day).append(',').append(if(row.complete)"yes" else "no")
            val n=row.value
            val fields=listOf(n?.kcal,row.goal.takeIf {it>0},n?.reading(1),n?.reading(2),n?.reading(3),
                row.metrics.water.toDouble().takeIf {it>0},row.metrics.weight.takeIf {it>0})
            for(value in fields) append(',').append(value.csvNumber())
            for(e in extras) append(',').append(n?.extra?.get(e.key).csvNumber())
            if(filter!=null)append(",${foodMode(filter)},${logged.size},${points.size},$start,$end")
            append("\r\n")
        }
    }
}

fun pearson(rows:List<Pair<Double,Double>>):Double? {
    if(rows.size<3) return null
    val x=rows.map {it.first}.average()
    val y=rows.map {it.second}.average()
    var xx=0.0
    var yy=0.0
    var xy=0.0
    for((a,b) in rows) {
        xx+=(a-x)*(a-x)
        yy+=(b-y)*(b-y)
        xy+=(a-x)*(b-y)
    }
    if(xx<1e-10 || yy<1e-10) return null
    return (xy/sqrt(xx*yy)).coerceIn(-1.0,1.0)
}
