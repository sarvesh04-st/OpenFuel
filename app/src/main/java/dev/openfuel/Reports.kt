package dev.openfuel

import java.time.LocalDate

val reportPeriods = listOf(7, 30, 90)
val earliestDay: LocalDate = LocalDate.of(1900, 1, 1)

enum class Measure(val label: String, val unit: String, val places: Int) {
    CALORIES("Calories", "kcal", 0), PROTEIN("Protein", "g", 1),
    CARBS("Carbs", "g", 1), FAT("Fat", "g", 1),
    WATER("Water", "ml", 0), WEIGHT("Weight", "kg", 2);

    fun foodValue(n: Nutrition) = n.reading(ordinal)
    fun format(value: Double) = value.display(places) + " " + unit
    fun signed(value: Double): String {
        val rounded = value.display(places)
        return (if (value > 0 && rounded != "0") "+" else "") + rounded + " " + unit
    }
}

data class ReportDay(val date: LocalDate, val foods: List<Entry>, val metrics: Metrics) {
    val total = foods.takeIf { it.isNotEmpty() }?.total()
    fun value(measure: Measure): Double? = when (measure) {
        Measure.WATER -> metrics.water.toDouble().takeIf { it > 0 }
        Measure.WEIGHT -> metrics.weight.takeIf { it > 0 }
        else -> total?.let { measure.foodValue(it) }
    }
}

data class Streaks(val current: Int, val best: Int)

// Index the diary once. Changing the range or the focus in the chart never edits it.
class ReportIndex(private val book: Book) {
    private val logged = book.entries.groupBy { it.date }
    fun day(date: LocalDate) = ReportDay(date, logged[date].orEmpty(), book.stats(date))

    fun streaks(today: LocalDate): Streaks {
        // A streak ending yesterday is still active while today is in progress.
        var last: LocalDate? = null
        var run = 0
        var longest = 0
        for (date in logged.keys.filter { it <= today }.sorted()) {
            run = if (last?.plusDays(1) == date) run + 1 else 1
            longest = maxOf(longest, run)
            last = date
        }
        return Streaks(if (last == today || last == today.minusDays(1)) run else 0, longest)
    }

    private fun window(end: LocalDate, count: Int) = List(count) {
        end.minusDays(count - 1L - it)
    }.filter { it >= earliestDay }.map(::day)

    fun report(end: LocalDate, count: Int): PeriodReport {
        require(count in reportPeriods && end.year in 1900..2200)
        val days = window(end, count)
        val previous = window(days.first().date.minusDays(1), count)
        // Use actual measurements in each trailing week, including those before the viewport.
        val rolling = days.map {book.trailingWeight(it.date)}
        return PeriodReport(days, previous, rolling, days.map {book.target(it.date)},book.gym)
    }
}

private fun List<Double>.meanOrNull() = takeIf { it.isNotEmpty() }?.average()

class PeriodReport(
    val days: List<ReportDay>,
    private val previous: List<ReportDay>,
    val weightTrend: List<Double?>,
    private val goals: List<Nutrition>,
    private val gym:Gym=Gym()
) {
    val start = days.first().date
    val end = days.last().date
    val foodDays = days.count { it.total != null }
    val averages = Measure.entries.associateWith { measure ->
        days.mapNotNull { it.value(measure) }.meanOrNull()
    }

    fun series(measure: Measure): ReportSeries {
        val prior = previous.mapNotNull { it.value(measure) }
        val recorded=days.filter {it.value(measure)!=null}
        val mealAverages=if(recorded.isEmpty() || measure.ordinal>3) emptyList() else {
            val byMeal=recorded.flatMap {it.foods}.groupBy {it.meal}
            meals.indices.map {byMeal[it].orEmpty().total().values[measure.ordinal]/recorded.size}
        }
        val targets = goals.map { n ->
            when(measure) {
                Measure.WATER -> gym.water.toDouble()
                Measure.WEIGHT -> gym.weight
                else -> measure.foodValue(n)
            }?.takeIf { it > 0 }
        }
        return ReportSeries(measure, days.map { it.value(measure) }, averages[measure],
            prior.meanOrNull(), prior.size, targets.distinct().singleOrNull(), mealAverages, targets)
    }

    // ISO dates and plain decimal numbers only. A missing observation stays blank.
    fun csv(filter:Boolean?=null) = buildString {
        append("date,food_entries,kcal,protein_g,carbs_g,fat_g,water_ml,weight_kg")
        if(filter!=null)append(",food_filter,food_days,calendar_days,from,through")
        append("\r\n")
        for (day in days) {
            append(day.date).append(',').append(day.foods.size)
            for (measure in Measure.entries) append(',').append(day.value(measure).csvNumber())
            if(filter!=null)append(",${foodMode(filter)},$foodDays,${days.size},$start,$end")
            append("\r\n")
        }
    }
}

data class ReportSeries(
    val measure: Measure,
    val values: List<Double?>,
    val average: Double?,
    val previousAverage: Double?,
    val previousCount: Int,
    val goal: Double?,
    val mealAverages: List<Double>,
    val targets: List<Double?>
) {
    val logged = values.indices.filter { values[it] != null }
    val change = if (average != null && previousAverage != null) average - previousAverage else null
}
