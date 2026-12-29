package dev.openfuel

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class ReportsTest {
    private val end = LocalDate.of(2024, 3, 4)
    private fun entry(ago: Long, kcal: Double, meal: Int = 1, protein: Double = 0.0) =
        Entry(end.minusDays(ago), meal, Food("Private name", Nutrition(kcal, protein)))

    @Test fun zeroFoodValuesCountButMissingDaysDoNot() {
        val book = Book(entries = listOf(entry(2, 300.0), entry(0, 0.0)))
            .record(end.minusDays(3), Metrics(1250))
            .record(end.minusDays(2), Metrics(weight = 68.5))
        val report = ReportIndex(book).report(end, 7)
        assertEquals(2, report.foodDays)
        assertEquals(150.0, report.averages[Measure.CALORIES]!!, 0.001)
        assertEquals(0.0, report.averages[Measure.PROTEIN]!!, 0.001)
        assertEquals(1250.0, report.averages[Measure.WATER]!!, 0.001)
        assertEquals(68.5, report.averages[Measure.WEIGHT]!!, 0.001)
        assertTrue(report.series(Measure.WATER).mealAverages.isEmpty())
        assertNull(report.series(Measure.PROTEIN).goal)
        assertNull(report.series(Measure.CALORIES).change)
    }

    @Test fun averagesUseTwoNonoverlappingWindows() {
        for (length in reportPeriods) {
            val n = length.toLong()
            val b = Book(entries = listOf(entry(-1, 999.0), entry(0, 100.0), entry(n - 1, 120.0),
                entry(n, 70.0), entry(2*n - 1, 130.0), entry(2*n, 999.0)))
            val report = ReportIndex(b).report(end, length)
            assertEquals(length, report.days.size)
            assertEquals(end.minusDays(n-1), report.start)
            val series = report.series(Measure.CALORIES)
            assertEquals(2, series.previousCount)
            assertEquals(110.0, series.average!!, 0.001)
            assertEquals(100.0, series.previousAverage!!, 0.001)
            assertEquals(10.0, series.change!!, 0.001)
        }
    }

    @Test fun mealAveragesUsePortionsAndTheSameDenominator() {
        val b = Book(entries = listOf(entry(1, 350.0, 0, 20.0).copy(amount = 0.5),
            entry(0, 200.0, 1, 21.0), entry(0, 50.0, 1, 4.0)), goals = Nutrition(2000.0, 120.0))
        val report = ReportIndex(b).report(end, 7)
        assertEquals(listOf(87.5,125.0,0.0,0.0), report.series(Measure.CALORIES).mealAverages)
        val protein = report.series(Measure.PROTEIN)
        assertEquals(listOf(5.0,12.5,0.0,0.0), protein.mealAverages)
        assertEquals(protein.average!!, protein.mealAverages.sum(), 0.001)
        assertEquals(120.0, protein.goal!!, 0.001)
    }

    @Test fun weightTrendUsesTrailingCalendarDaysAndRealReadingsOnly() {
        val b = Book().record(end.minusDays(12), Metrics(weight = 80.0))
            .record(end.minusDays(7), Metrics(weight = 78.0))
            .record(end.minusDays(6), Metrics(weight = 76.0))
            .record(end, Metrics(weight = 75.0))
            .record(end.plusDays(1), Metrics(weight = 92.0))
        val report = ReportIndex(b).report(end, 7)
        assertEquals(78.0, report.weightTrend.first()!!, 0.001)
        assertEquals(75.5, report.weightTrend.last()!!, 0.001)
        assertTrue(report.weightTrend.subList(1, 6).all { it == null })
        assertEquals(75.5, report.averages[Measure.WEIGHT]!!, 0.001)
    }

    @Test fun streakCountsDistinctFoodDatesPastMidnightButIgnoresFutureEntries() {
        val b = Book(entries = listOf(12L,11L,10L,9L,2L,2L,1L,-1L,-2L,-3L).map { entry(it, 50.0) })
            .record(end, Metrics(750))
        val index = ReportIndex(b)
        assertEquals(Streaks(2, 4), index.streaks(end))
        assertEquals(Streaks(0, 4), ReportIndex(b.copy(entries = b.entries.filter { it.date < end })).streaks(end.plusDays(1)))
        assertEquals(Streaks(6, 6), ReportIndex(b.log(entry(0, 50.0))).streaks(end.plusDays(3)))
    }

    @Test fun csvIsChronologicalNumericAndLeavesGapsBlank() {
        val b = Book(entries = listOf(entry(0, 100.5, protein = 10.75), entry(0, 25.0)))
            .record(end.minusDays(4), Metrics(1250, 72.35))
        val csv = ReportIndex(b).report(end, 7).csv()
        val rows = csv.trimEnd().lines()
        assertEquals(8, rows.size)
        assertEquals("2024-02-27,0,,,,,,", rows[1])
        assertEquals("2024-02-29,0,,,,,1250,72.35", rows[3])
        assertEquals("2024-03-04,2,125.5,10.75,0,0,,", rows.last())
        assertFalse(csv.contains("Private name"))
        assertTrue(rows.all { it.split(',').size == 8 })
    }

    @Test fun emptyBookAndEarliestSupportedDate() {
        val index = ReportIndex(Book())
        val report = index.report(earliestDay, 90)
        assertEquals(1, report.days.size)
        assertNull(report.averages[Measure.CALORIES])
        assertEquals(Streaks(0,0), index.streaks(end))
        assertTrue(runCatching { index.report(earliestDay.minusDays(1), 30) }.isFailure)
    }
}
