package dev.openfuel

import java.time.LocalDate

val mealIcons = meals + listOf("bolt", "flame", "star", "water", "goal", "stack", "spark", "Foods")
data class MealSlot(val id: Int, val label: String, val icon: String)
val defaultSlots = meals.mapIndexed { i, name -> MealSlot(i, name, name) }

fun List<MealSlot>.validSlots() = map { it.id }.sorted() == meals.indices.toList() &&
    all { it.label.isNotBlank() && it.label.length <= 22 && it.icon in mealIcons } &&
    map { it.label.trim().lowercase() }.distinct().size == size

data class DayInfo(val note: String = "", val complete: Boolean = false, val training: Boolean? = null)
data class GoalPlan(
    val start: LocalDate, val rest: Nutrition, val training: Nutrition? = null,
    val weekdays: Set<Int> = emptySet(), val weekly: Double? = null
) {
    fun valid() = start.year in 1900..2200 && rest.valid() && training?.valid() != false &&
        weekdays.all { it in 1..7 } && (training != null || weekdays.isEmpty()) &&
        (weekly == null || weekly in 0.001..999999.0)
}

// Old diaries have one set of global targets. It remains the baseline before the first dated plan.
fun Book.plan(date: LocalDate) = plans.lastOrNull { it.start <= date } ?: GoalPlan(earliestDay, goals)
fun Book.info(date: LocalDate) = journal[date] ?: DayInfo()
// Retain old journal flags in backups, but require at least one actual food entry for reports.
fun Book.foodDayComplete(date:LocalDate)=info(date).complete && on(date).isNotEmpty()

// The 10% limits are inclusive, including small binary errors from portion multiplication.
fun goalBand(value:Double,target:Double):Int {
    require(target>0)
    val ratio=value/target
    return when {
        ratio<0.9-1e-12 -> -1
        ratio>1.1+1e-12 -> 1
        else -> 0
    }
}

fun Book.isTraining(date: LocalDate, p: GoalPlan = plan(date)) =
    p.training != null && (info(date).training ?: (date.dayOfWeek.value in p.weekdays))
fun Book.target(date: LocalDate,p: GoalPlan=plan(date)): Nutrition {
    return if (isTraining(date, p)) p.training!! else p.rest
}
fun Book.changePlan(p: GoalPlan): Book {
    require(p.valid())
    return copy(plans = (plans.filterNot { it.start == p.start } + p).sortedBy { it.start })
}
fun Book.withInfo(date: LocalDate, value: DayInfo): Book {
    require(date.year in 1900..2200 && value.note.length <= 2000)
    val updated=if(value.complete && !info(date).complete && on(date).isEmpty())
        value.copy(complete=false) else value
    return copy(journal = if (updated == DayInfo()) journal - date else journal + (date to updated))
}
fun Book.reopen(date: LocalDate): Book {
    val current = info(date)
    return if (current.complete) withInfo(date, current.copy(complete = false)) else this
}

fun LocalDate.monday() = minusDays(dayOfWeek.value - 1L)
data class WeekSummary(val start: LocalDate, val daily: List<Nutrition?>, val targets: List<Nutrition>,
                       val completed: List<Boolean>, val manualBudget: Double?) {
    val end = start.plusDays(6)
    val budget = manualBudget ?: targets.takeIf { row -> row.all { it.kcal > 0 } }?.sumOf { it.kcal }
    val total = daily.filterNotNull().reduceOrNull(Nutrition::plus) ?: Nutrition()
    val count = daily.count { it != null }
    val average = daily.filterNotNull().dailyAverage()
    val remaining = budget?.minus(total.kcal)
    val eligible = completed.indices.filter { completed[it] && daily[it]!=null && targets[it].kcal > 0 }
    val within = eligible.count { i ->
        goalBand(daily[i]!!.kcal, targets[i].kcal)==0
    }
}

fun Book.week(date: LocalDate): WeekSummary {
    val first = date.monday()
    val days = List(7) { first.plusDays(it.toLong()) }
    return WeekSummary(first, days.map { on(it).takeIf {rows->rows.isNotEmpty()}?.total() }, days.map { target(it) },
        days.map { foodDayComplete(it) }, plan(days.last()).weekly)
}

data class FoodIdentity(val name:String,val per100:Boolean,val unit:String,val nutrients:Nutrition)
data class PortionKey(val meal:Int,val amount:Double,val food:FoodIdentity)
fun Food.identity() = FoodIdentity(name.trim().lowercase(),per100,serving,nutrients)
fun Entry.portionKey() = PortionKey(meal,amount,food.identity())
fun samePortion(a: Entry, b: Entry) = a.date==b.date && a.portionKey()==b.portionKey()

fun Book.hasDuplicate(items: List<Entry>): Boolean {
    val seen = mutableSetOf<Pair<LocalDate,PortionKey>>()
    for(item in items) {
        val rows=on(item.date)
        // Editing just the time or tag on an intentional repeat creates no new match.
        if(rows.any {it.id==item.id && samePortion(it,item)}) continue
        if(!seen.add(item.date to item.portionKey()) || rows.any {samePortion(it,item)}) return true
    }
    return false
}
fun Book.suggestions(meal: Int, date: LocalDate): List<Food> {
    val known = foods.associateBy { it.identity() }
    return entries.asReversed().filter { it.meal == meal && it.date <= date && it.food.name != "Quick entry" }
        .groupBy { it.food.identity() }.values.sortedByDescending { it.size }
        .take(5).map { group -> known[group.first().food.identity()] ?: group.first().food }
}
