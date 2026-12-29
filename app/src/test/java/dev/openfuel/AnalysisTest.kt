package dev.openfuel

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class AnalysisTest {
    val day=LocalDate.of(2026,3,31)
    val last=day.minusDays(6)
    val milk=Food("Milk",Nutrition(150.0,8.0,12.0,8.0))
    private val schedule=Supplement("Example",2.0,"scoops",listOf(480,960),last,stock=10.0,low=2.0,reminder=true)
    @Test fun supplementDatesAndCountsStayIndependent() {
        val s=schedule.toggle(day,480)
        assertTrue(s.valid())
        assertEquals(8.0,s.left!!,.001)
        assertEquals(schedule,s.toggle(day,480))
        assertFalse(s.copy(times=listOf(9999)).valid())
        assertFalse(s.copy(times=listOf(960)).valid())
        val gym=Gym(supplements=true,items=listOf(s))
        assertEquals(2,gym.scheduled(day).size)
        assertTrue(gym.copy(supplements=false).scheduled(day).isEmpty())
        val a=DeepReport(Book(gym=gym),Span(last,day.plusDays(2)),day)
        assertEquals(14,a.scheduled.size)
        assertEquals(1,a.supplementsDone)
        assertTrue(gym.scheduled(last.minusDays(1)).isEmpty())
    }
    @Test fun dateRangesAndSavedPhasesAreIndependentOfProfiles() {
        val g=Gym(phases=mapOf(last to "Cut",day.minusDays(2) to "Maintenance",day to ""))
        assertEquals("Cut",g.phase(last.plusDays(1)))
        assertNull(g.phase(day))
        val periods=g.phaseWindows(day)
        assertEquals(listOf(2,4),periods.map {it.second.size})
        assertEquals(day.minusDays(1),periods.first().second.last)
        assertEquals(last.minusDays(1),Span(last,day).previous().last)
        assertEquals(7,Span(last,day).previous().size)
        assertEquals(LocalDate.of(2026,4,30),nextCopy(day,3))
    }
    @Test fun reportSkipsIncompleteDaysAndMissingMetrics() {
        val b=Book(goals=Nutrition(150.0,16.0))
            .log(Entry(last,1,milk)).log(Entry(day,1,milk,4.0))
            .withInfo(last,DayInfo(complete=true,training=true)).record(last,Metrics(800,80.0))
        val r=DeepReport(b,Span(last,day),day)
        assertEquals(375.0,r.average!!.kcal,.01)
        assertEquals(1 to 1,r.adherence(0))
        assertEquals(0 to 1,r.adherence(1))
        assertEquals(0.0,r.delta!!,.001)
        assertEquals(0.1,r.paired!!,.001)
        assertEquals(800.0,r.mean(4)!!,.01)
        assertEquals(true,r.days.first().workout)
        assertNull(r.days.last().workout)
        assertEquals(listOf(1.0,1.0,2.0),rolling(listOf(1.0,null,3.0)))
        assertEquals("—",changeText(5.0,0.0))
        assertNull(r.prediction)
    }
    @Test fun plannedNutritionIsCountedOnceAndHiddenTrackersStayOutOfCsv() {
        val drink=milk.copy(nutrients=milk.nutrients.copy(extra=mapOf("caffeine" to 50.0,"iron" to 12.0)))
        val entry=Entry(day,1,drink,minute=530,workout=1)
        val b=Book(gym=Gym(times=true,tags=true),tracking=Tracking(false,setOf("caffeine","iron"))).queue(entry).eat(entry)
        val edit=b.log(b.entries.single().copy(amount=2.0))
        val a=DeepReport(edit,Span(day,day),day)
        val (head,values)=a.csv().lines().take(2).map {it.split(",")}
        assertEquals(head.size,values.size)
        val row=head.zip(values).toMap()
        assertEquals("150",row["planned_kcal"])
        assertEquals("300",row["kcal"])
        assertEquals("300",row["pre_workout_kcal"])
        assertEquals("08:50",row["first_meal"])
        assertEquals("100",row["caffeine_mg"])
        assertFalse("iron_mg" in row)
        assertFalse("taken" in row)
    }
    @Test fun weightEstimateRequiresEnoughDataAndRightDirection() {
        val weights=(0..4).associate {day.minusDays(it*7L) to Metrics(weight=75.0+it)}
        val b=Book(metrics=weights,gym=Gym(weight=73.0))
        val range=Span(day.minusDays(40),day)
        val a=DeepReport(b,range,day)
        assertEquals(day.plusWeeks(2),a.prediction)
        assertNull(DeepReport(b.copy(gym=Gym(weight=77.0)),range,day).prediction)
    }
    @Test fun largeLibraryAndDiaryKeepStableOrderAndCounts() {
        val foods=List(10000){milk.copy(name="Drink $it",id="id$it")}
        val b=Book(foods=foods,entries=List(15000){Entry(day.minusDays((it%365).toLong()),1,foods[it%10000],id="e$it")})
        assertEquals(10000,b.options().size)
        assertEquals(foods.last(),b.options().first())
        assertEquals(42,b.on(day).size)
        val report=DeepReport(b,Span(day.minusDays(364),day),day)
        assertEquals(365,report.food.size)
        assertEquals(2250000.0,report.total.kcal,.01)
    }
    @Test fun mealAndFoodChangesReconcileAcrossUnequalPeriods() {
        val b=Book(goals=Nutrition(150.0))
            .log(Entry(day.minusDays(12),1,milk,2.0))
            .log(Entry(day,2,milk,3.0))
            .log(Entry(last,1,milk.copy(name="MILK")))
            .log(Entry(last,2,Food("Toast",Nutrition(100.0))))
        val a=DeepReport(b,Span(last,day),day)
        val p=DeepReport(b,Span(last.minusDays(8),last.minusDays(1)),day)
        val c=Contrast(a,p,coreMeasures[0])
        assertFalse(c.same)
        assertEquals(350.0,c.avg!!,.001)
        assertEquals(50.0,c.change!!,.001)
        assertEquals(2,c.active.size)
        assertEquals(2,c.foods.size)
        assertEquals(50.0,c.meals.sumOf {it.delta!!},.001)
        assertEquals(50.0,c.foods.sumOf {it.delta!!},.001)
        assertEquals(275.0,c.foodsIn(2).sumOf {it.delta!!},.001)
        assertEquals(350.0,c.median!!,.001)
        assertEquals(100.0,c.dailySpread!!,.001)
        assertNull(c.byWeekday(day.minusDays(2).dayOfWeek.value).first)
        assertEquals(0,c.band.size)
    }
    @Test fun completedFilterLeavesOtherReadingsIntact() {
        val b=Book(goals=Nutrition(150.0)).log(Entry(last,1,milk)).log(Entry(day,1,milk,4.0))
            .withInfo(last,DayInfo(complete=true)).record(day,Metrics(600,78.0))
        val a=DeepReport(b,Span(last,day),day)
        val p=DeepReport(b,a.span.previous(),day)
        val c=Contrast(a,p,coreMeasures[0],true)
        assertEquals(150.0,c.avg!!,.001)
        assertEquals(Band(0,1,0),c.band)
        assertNull(c.change)
        assertNull(c.meals.single().delta)
        assertEquals(150.0,c.meals.single().current,.001)
        assertEquals(600.0,Contrast(a,p,coreMeasures[4],true).avg!!,.001)
        assertEquals(78.0,Contrast(a,p,coreMeasures[5],true).avg!!,.001)
        assertEquals("—",changeText(c.avg,0.0))
    }
    @Test fun sparseTrendUsesAllDatesAndPreservesCalendarGaps() {
        assertNull(trendPerWeek(listOf(3.0,null,5.0,8.0)))
        assertNull(trendPerWeek(List(30){if(it%15==0)4.0 else null}))
        val series=List(15){i->if(i in listOf(0,3,14))75.0-i/7.0 else null}
        assertEquals(-1.0,trendPerWeek(series)!!,.0001)
        assertTrue(trendPerWeek(series.toMutableList().also {it[3]=85.0})!! < -1.0)
        assertTrue(plotScale(listOf(0.0,null,0.0),0).pos(0.0).isFinite())
        assertTrue(plotScale(listOf(78.5,78.5),1).pos(78.5) in 0.01f..0.99f)
        assertNull(Span(earliestDay,earliestDay).shift(-1))
        assertNull(Span(lastDiaryDay,lastDiaryDay).shift(1))
    }
    @Test fun hiddenTrackersNeverAppearInMetricPicker() {
        val b=Book(tracking=Tracking(false,setOf("iron")))
        assertEquals(coreMeasures,traces(b))
        val enabled=b.copy(tracking=Tracking(true,setOf("iron")),gym=Gym(supplements=true))
        assertTrue(traces(enabled).any {it.key=="iron"})
        assertTrue(traces(enabled).any {it.code==8})
    }
}
