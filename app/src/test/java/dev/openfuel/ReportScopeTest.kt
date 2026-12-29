package dev.openfuel

import java.time.LocalDate
import java.time.YearMonth
import java.io.ByteArrayOutputStream
import org.junit.Assert.*
import org.junit.Test

internal fun filterDiary(first:LocalDate):Book {
    val next=first.plusDays(1)
    val last=first.plusDays(2)
    val dose=Supplement("Example",1.0,"unit",listOf(480),first).toggle(next,480)
    return Book(metrics=mapOf(next to Metrics(weight=76.0),last to Metrics(500)),
        measurements=mapOf(next to mapOf("Waist" to 85.0)),
        tracking=Tracking(false,setOf("caffeine","iron")),gym=Gym(supplements=true,items=listOf(dose)))
        .log(Entry(first,0,Food("Meal",Nutrition(2000.0,100.0,extra=mapOf("caffeine" to 50.0,"iron" to 12.0)))))
        .log(Entry(next,1,Food("Snack",Nutrition(800.0,40.0,extra=mapOf("caffeine" to 100.0)))))
        .withInfo(first,DayInfo(complete=true))
}
class ReportScopeTest {
    private val first=LocalDate.of(2026,12,7)
    private fun d(n:Int)=first.plusDays(n.toLong())
    private fun report(b:Book,last:Int,only:Boolean=false)=DeepReport(b,Span(first,d(last)),d(last),only)
    private fun entry(day:Int,meal:Int,kcal:Int,name:String="Food $meal")=Entry(d(day),meal,Food(name,Nutrition(kcal.toDouble())))
    private fun rows(csv:String):List<Map<String,String>> {
        val lines=csv.trimEnd().lines().map {it.split(",")}
        return lines.drop(1).map {assertEquals(lines.first().size,it.size);lines.first().zip(it).toMap()}
    }

    @Test fun t4OnlyFullyKnownDaysIncludeZeroAndRetainPartialSubtotal() {
        val entries=listOf(Nutrition(100.0,missing=1),Nutrition(100.0),Nutrition(100.0,30.0),
            Nutrition(50.0,10.0),Nutrition(50.0,missing=1)).mapIndexed {i,n->Entry(d(minOf(i,3)),0,Food("Food",n))}
        val b=Book(entries=entries)
        val a=report(b,3)
        val c=Contrast(a,report(b,0),coreMeasures[1])
        assertEquals(listOf(null,0.0,30.0,null),c.now)
        assertEquals(15.0,c.avg!!,0.0)
        assertEquals(15.0,c.foods.single().current,0.0)
        assertEquals("2/4 known · 1 partial · 1 missing",a.food.map {it.n!!}.coverage(1))
        assertEquals("≥10 g",a.days.last().n!!.amountText(1," g"))
        val lines=rows(a.csv())
        assertEquals(listOf("","0","30",""),lines.map {it["protein_g"]})
        assertEquals("partial",lines.last()["protein_status"])
        assertEquals("10",lines.last()["protein_partial_g"])
    }

    @Test fun t7ContributionsReconcileAcrossUnequalPeriodsAndAbsentHistory() {
        val b=Book(entries=listOf(entry(0,0,600),entry(0,1,1400),entry(1,1,2400),entry(-1,2,1650),entry(-3,1,2250),entry(-4,2,1600)))
        val a=report(b,2)
        val p=DeepReport(b,Span(d(-4),d(-1)),d(2))
        val c=Contrast(a,p,coreMeasures[0])
        assertEquals(2200.0,c.avg!!,0.0)
        assertEquals(MealAverage(1,600.0,300.0),a.mealAverage(a.logs.filter {it.meal==0}))
        assertFalse(c.same)
        for(group in listOf(c.meals,c.foods)) {
            assertEquals(c.avg!!,group.sumOf {it.current},1e-9)
            assertEquals(c.change!!,group.sumOf {it.delta!!},1e-9)
        }
        val noBase=Contrast(a,DeepReport(b,Span(d(-6),d(-6)),d(2)),coreMeasures[0])
        assertNull(noBase.prior)
        assertTrue(noBase.meals.all {it.previous==null})
        assertEquals(2200.0,noBase.foods.sumOf {it.impact},1e-9)
    }

    @Test fun percentagesRequireAtLeastOneDisplayIncrement() {
        val t=coreMeasures[1]
        assertEquals("—",t.changeLabel(1.0,null))
        assertEquals("+1 g",t.changeLabel(1.0,0.0))
        assertEquals("+1 g",t.changeLabel(1.0,.001))
        assertEquals("+100%",t.changeLabel(.2,.1))
        assertEquals("+100%",coreMeasures[5].changeLabel(.02,.01))
        assertEquals("+1 kcal",coreMeasures[0].changeLabel(1.1,.1))
    }

    @Test fun t8SevenCalendarDaysAtRecordedDatesOnlyOnBothCharts() {
        val b=Book(metrics=mapOf(d(-7) to Metrics(weight=120.0),d(-6) to Metrics(weight=80.0),
            d(-1) to Metrics(weight=78.0),first to Metrics(weight=76.0)))
        val a=report(b,6)
        val p=DeepReport(b,a.span.previous(),d(6))
        val daily=ReportIndex(b).report(d(6),7)
        val c=Contrast(a,p,coreMeasures[5])
        assertEquals(listOf(78.0,null,null,null,null,null,null),c.currentRoll)
        assertEquals(daily.weightTrend,c.currentRoll)
        assertEquals((120.0+80+78)/3,c.pastRoll.last()!!,0.0)
        assertEquals(76.0,c.avg!!,0.0)
        assertEquals(76.0,daily.averages[Measure.WEIGHT]!!,0.0)
        assertNull(a.shift)
        assertNull(a.weeklyRate)
    }

    @Test fun estimatesRequireRecentConsistentProgressAndFourteenDays() {
        fun fit(values:List<Double>,offsets:List<Int> = listOf(0,3,7,11,14),age:Int=0,goal:Double=70.0):DeepReport {
            val weights=values.mapIndexed {i,v->d(offsets[i]) to Metrics(weight=v)}.toMap()
            return report(Book(metrics=weights,gym=Gym(weight=goal)),offsets.last()+age)
        }
        val good=listOf(79.0,78.0,77.0,76.0,75.0)
        assertNotNull(fit(good).prediction)
        assertNotNull(fit(good,age=14).prediction)
        assertNull(fit(good,age=15).prediction)
        assertNull(fit(good,goal=76.0).prediction)
        assertNull(fit(good,goal=75.0).prediction)
        assertNull(fit(good,goal=74.0,age=7).prediction)
        assertNull(fit(good,listOf(0,4,8,11,13)).prediction)
        assertNull(fit(good.take(4),listOf(0,4,8,14)).prediction)
        assertNull(fit(List(5){75.0}).prediction)
        assertNull(fit(listOf(75.01,75.01,75.0,75.0,75.0)).prediction)
        val noisy=fit(listOf(78.0,70.0,88.0,68.0,76.0))
        assertTrue(noisy.weeklyRate!!<0)
        assertTrue("vary" in noisy.projection.note)
        assertNull(noisy.prediction)
    }

    @Test fun t9FoodFilterLeavesIndependentReadingsAndFullReportIntact() {
        val b=filterDiary(first)
        for(only in listOf(false,true)) {
            val a=report(b,2,only)
            val p=DeepReport(b,a.span.previous(),d(2),only)
            val expected=if(only)2000.0 else 1400.0
            assertEquals(expected,Contrast(a,p,coreMeasures[0]).avg!!,0.0)
            assertEquals(expected,a.average!!.kcal,0.0)
            assertEquals(expected,InsightData(b.reportBook(only),YearMonth.from(first),false).average!!.kcal,0.0)
            assertEquals(expected,ReportIndex(b.reportBook(only)).report(d(2),7).averages[Measure.CALORIES]!!,0.0)
            assertEquals(500.0,a.mean(4)!!,0.0)
            assertEquals(76.0,a.mean(5)!!,0.0)
            assertEquals(85.0,a.days[1].body["Waist"]!!,0.0)
            assertEquals(1,a.supplementsDone)
            val csv=a.csv(p)
            assertFalse("iron" in csv)
            val data=rows(csv)
            assertEquals(6,data.size)
            assertEquals(expected,data.filter {it["period"]=="selected"}.mapNotNull {it["kcal"]?.toDoubleOrNull()}.average(),0.0)
            assertEquals("500",data[2]["water_ml"])
            assertEquals("85",data[1]["waist_cm"])
            assertEquals("1",data[1]["taken"])
            assertEquals(if(only)"" else "100",data[1]["caffeine_mg"])
            assertEquals(if(only)"excluded" else "open",data[1]["food_state"])
            assertEquals(foodMode(only),data[0]["food_filter"])
            val pdf=ByteArrayOutputStream().also {a.pdf(p,it)}.toString("US-ASCII")
            assertTrue(foodMode(only) in pdf)
            assertTrue("("+expected.toInt()+")" in pdf)
            assertTrue("(500)" in pdf)
            assertEquals(!only,"(800)" in pdf)
            assertFalse("Iron" in pdf)
            assertFalse("/Image" in pdf)
        }
        assertEquals("800",rows(report(b,2).csv())[1]["kcal"])
        assertEquals(2,b.entries.size)
    }

    @Test fun singleDayFlatSparseAndOverlappingWindows() {
        val b=Book(entries=listOf(entry(0,1,2000),entry(2,1,2000),entry(3,1,2000)))
        val one=report(b,0)
        val p=report(b,2)
        for(size in listOf(1,7,30,365,3660)) {
            val a=report(b,size-1)
            val c=Contrast(a,p,coreMeasures[0])
            assertEquals(2000.0,c.avg!!,0.0)
            assertTrue("overlap" in a.comparedWith(p))
            assertTrue("Unequal" in a.comparedWith(p))
            val scale=plotScale(c.now,0)
            assertTrue(scale.pos(2000.0) in 0f..1f)
            if(size>1)assertNull(c.currentRoll[1])
        }
        assertNull(Contrast(one,p,coreMeasures[0]).weeklyTrend)
        val empty=report(Book(),6)
        assertTrue(Contrast(empty,p,coreMeasures[0]).currentRoll.all {it==null})
        assertTrue(plotScale(listOf(0.0),0).pos(0.0).isFinite())
    }

    @Test fun dailyAndCalendarCsvRetainExactAmountsAndScope() {
        val value=123.1234567
        val b=filterDiary(first).log(Entry(first,1,Food("Test",Nutrition(value))))
            .withInfo(first,DayInfo(complete=true))
        for(only in listOf(false,true)) {
            val scoped=b.reportBook(only)
            val month=InsightData(scoped,YearMonth.from(first),false)
            val week=ReportIndex(scoped).report(d(2),7)
            val exports=listOf(week.csv(only),month.csv(only),report(b,2,only).csv())
            for(csv in exports) {
                val data=rows(csv).associateBy {it["date"]}
                val row=data.getValue(first.toString())
                assertEquals(foodMode(only),row["food_filter"])
                assertEquals(if(only)"1" else "2",row["food_days"])
                assertEquals(2000.0+value,row.getValue("kcal").toDouble(),0.0)
                assertEquals(if(only)"" else "800",data.getValue(d(1).toString())["kcal"])
                assertEquals("500",data.getValue(d(2).toString())["water_ml"])
                assertFalse(csv.contains("iron"))
            }
        }
    }

}
