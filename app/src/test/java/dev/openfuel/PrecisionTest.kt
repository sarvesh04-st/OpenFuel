package dev.openfuel

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class PrecisionTest {
    @Test fun decimalSeparatorsRequireAnExplicitChoiceForGrouping() {
        for(value in listOf("1.5","1,5","1.500"))assertEquals(1.5,value.number()!!,1e-9)
        assertEquals(.125,"0,125".number()!!,1e-9)
        for(value in listOf("1,500","12,345","123,000","",",","-1","abc","1e2","1.0023","1,00,000"))assertNull(value.number())
        assertEquals(NumberChoices("1.5","1500"),"1,500".numberChoices())
        assertEquals(NumberChoices("12","12000"),"12,000".numberChoices())
        assertNull(nutrition(listOf("1,500","","","")))
        assertNull("1,500".wholeAmount())
        assertNull("-5".wholeAmount())
        assertNull("100000".wholeAmount())
    }

    @Test fun displayOnlyRoundingAndManualOverride() {
        val fields=listOf("","10","20","5")
        val auto=nutrition(fields)!!
        val manual=nutrition(listOf("180")+fields.drop(1))!!
        assertEquals(165.0,auto.kcal,1e-9)
        assertEquals(Nutrition(247.5,15.0,30.0,7.5),Portion(Food("Test",auto,true),150.0).total)
        assertEquals(Nutrition(270.0,15.0,30.0,7.5),Portion(Food("Test",manual,true),150.0).total)
        for(value in listOf(1999.9,2000.0,2000.1))
            assertEquals("At goal",Measure.CALORIES.balance(2000.0,value).status(" kcal"))
        assertEquals("1 kcal over",Measure.CALORIES.balance(2000.0,2000.5).status(" kcal"))
        assertEquals("At goal",Measure.PROTEIN.balance(100.0,99.99).status("g"))
        assertEquals("0.1g over",Measure.PROTEIN.balance(100.0,100.05).status("g"))
        assertEquals("1752 kcal left",Measure.CALORIES.balance(2000.0,247.5).status(" kcal"))
    }
    @Test fun unknownAndZeroStayDistinctThroughPortionsAndDailyAverages() {
        val date=LocalDate.of(2026,12,7)
        fun food(p:String)=Food("Food",nutrition(listOf("100",p,"0","0"))!!)
        val entries=listOf("","0","30","10","").mapIndexed {i,p->
            Entry(date.plusDays(minOf(i,3).toLong()),0,food(p))
        }
        val b=Book(entries=entries,goals=Nutrition(300.0,30.0))
        val span=Span(date,date.plusDays(3))
        val report=DeepReport(b,span,span.last)
        assertEquals(listOf(null,0.0,30.0,null),report.days.map {it.field(1)})
        assertEquals(15.0,report.mean(1)!!,.001)
        assertEquals(15.0,b.week(date).average!!.protein,.001)
        val other=ReportIndex(b).report(span.last,7)
        assertEquals(15.0,other.averages[Measure.PROTEIN]!!,.001)
        assertEquals(15.0,other.series(Measure.PROTEIN).mealAverages.sum(),.001)
        val last=report.days.last().n!!
        assertEquals("≥10g",last.amountText(1,"g"))
        assertEquals("—",b.on(date).total().amountText(1,"g"))
        assertEquals("0g",b.on(date.plusDays(1)).total().amountText(1,"g"))
        assertTrue((food("").nutrients+food("").nutrients).unknown(1))
        assertTrue(Portion(food(""),1.5).total.unknown(1))
        assertEquals("0",food("0").fields()[1])
        assertEquals("",food("").fields()[1])
        assertTrue(b.preview(date,food("").nutrients).unknown(1))
        assertEquals(0 to 0,report.adherence(1))
    }

    @Test fun unchangedEditorFieldsKeepRecipePrecisionAndPartialFlags() {
        val source=Recipe("Batch",listOf(Portion(Food("Pot",Nutrition(1000.0,11.0,partial=1)),1.0)),3.0).food
        val reopened=nutrition(source.fields(),source=source.nutrients)!!
        assertEquals(source.nutrients,reopened)
        assertEquals(1000.0,(reopened*3.0).kcal,1e-9)
        assertTrue(reopened.incomplete(1))
        assertFalse(nutrition(source.fields().toMutableList().apply {this[1]="20"},source=source.nutrients)!!.incomplete(1))
    }
    @Test fun adherenceAndLegacyFlagsUseTheSameDatesEverywhere() {
        val day=LocalDate.of(2026,12,7)
        val entries=listOf(1800.0,2200.0,2201.0,500.0).mapIndexed { i,k ->
            Entry(day.plusDays(i.toLong()),1,Food("Meal",Nutrition(k)))
        }
        val flags=(0L..4L).associate {day.plusDays(it) to DayInfo("Keep",it!=3L)}
        val b=Book(entries=entries,journal=flags,goals=Nutrition(2000.0))
        val empty=day.plusDays(4)
        assertTrue(b.info(empty).complete)
        assertFalse(b.foodDayComplete(empty))
        assertFalse(Book().withInfo(empty,DayInfo("New",true)).info(empty).complete)
        val month=InsightData(b,java.time.YearMonth.from(day),false)
        val span=Span(day,day.plusDays(6))
        val a=DeepReport(b,span,span.last)
        val w=b.week(day)
        assertEquals(2 to 3,w.within to w.eligible.size)
        assertEquals(2 to 3,month.near to month.matched.size)
        assertEquals(2 to 3,a.adherence(0))
        assertEquals(Band(0,2,1),Contrast(a,DeepReport(b,span.previous(),span.last),coreMeasures[0]).band)
        assertTrue(month.csv().contains("$empty,no,"))
        assertFalse(b.log(entries.first().copy(amount=1.1)).foodDayComplete(day))
        assertTrue(b.withInfo(day,b.info(day).copy(note="Updated")).foodDayComplete(day))
        val zero=b.log(Entry(empty,1,Food("Zero",Nutrition()))).withInfo(empty,DayInfo(complete=true))
        assertTrue(zero.foodDayComplete(empty))
        assertEquals(4,zero.week(day).eligible.size)
        assertEquals(0,zero.copy(goals=Nutrition()).week(day).eligible.size)
    }

    @Test fun bankAllocatesTodayForwardWhileCountingPastFoodExactlyOnce() {
        val mon=LocalDate.of(2026,12,28)
        val thu=mon.plusDays(3)
        val rows=listOf(1000.0,2000.0,2000.0,1000.0).mapIndexed { i,k ->
            Entry(mon.plusDays(i.toLong()),0,Food("Meal",Nutrition(k)))
        }
        val days=listOf(1L,2L).associate {mon.plusDays(it) to DayInfo(complete=true)}
        val b=Book(entries=rows,goals=Nutrition(2000.0),journal=days)
        val week=b.week(thu)
        val bank=week.bank(thu)!!
        assertEquals(8000.0,bank.available,.001)
        assertEquals(2000.0,bank.daily!!,.001)
        assertEquals(4,bank.days)
        assertEquals(1,bank.pastOpen)
        assertEquals(5,week.bank(mon.minusDays(1))!!.days)
        assertEquals(5,week.bank(mon.plusWeeks(1))!!.pastOpen)
        assertNull(week.bank(mon.plusWeeks(1))!!.daily)
        assertEquals(3,b.withInfo(thu,DayInfo(complete=true)).week(thu).bank(thu)!!.days)
        assertNull(Book().week(thu).bank(thu))
        val later=b.changePlan(GoalPlan(thu,Nutrition(2500.0)))
        assertEquals(16000.0,later.week(thu).budget!!,.001)
        assertEquals(2000.0,later.target(mon).kcal,.001)
        assertEquals(2500.0,later.target(thu).kcal,.001)
        val exact=later.changePlan(GoalPlan(mon.plusDays(6),Nutrition(2200.0),weekly=6000.0))
        assertEquals(0.0,exact.week(thu).bank(thu)!!.daily!!,.001)
        assertEquals("At weekly budget",exact.week(thu).budgetText())
        val excess=exact.log(Entry(thu,2,Food("Extra",Nutrition(110.0)))).week(thu)
        assertEquals("110 kcal over budget",excess.budgetText())
        assertEquals(0.0,excess.bank(thu)!!.daily!!,.001)
        val closed=week.copy(completed=List(7){true}).bank(mon)!!
        assertNull(closed.daily)
        assertEquals(0,closed.days)
    }

    @Test fun dashboardPercentAgreesWithDisplayedBalance() {
        val calories=Measure.CALORIES
        assertEquals("—",calories.goalPercent(40.0,0.0))
        assertEquals("0%",calories.goalPercent(0.0,2200.0))
        assertEquals("<1%",calories.goalPercent(1.0,2200.0))
        assertEquals("<100%",calories.goalPercent(2199.0,2200.0))
        assertEquals("100%",calories.goalPercent(2199.7,2200.0))
        assertEquals(">100%",calories.goalPercent(2201.0,2200.0))
        assertEquals("108%",calories.goalPercent(2385.0,2200.0))
        assertEquals("999%+",calories.goalPercent(197530.0,2200.0))
        assertEquals("<100%",Measure.entries[1].goalPercent(259.5,260.0))
    }
}
