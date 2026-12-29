package dev.openfuel

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class GoalsTest {
    private val monday = LocalDate.of(2026,12,28)
    private val tue = monday.plusDays(1)
    private val old = Nutrition(1950.0, 110.0)
    private val rest = Nutrition(2000.0, 120.0)
    private val lift = Nutrition(2400.0, 150.0)
    private val split = GoalPlan(monday,rest,lift,setOf(1,3,5))
    private val book = Book(goals=old).changePlan(split)
    private val food = Food("Oats",Nutrition(180.0,7.0,21.0,6.0))

    @Test fun appliesOnlyToCorrectWeekdaysAndDates() {
        val next = book.changePlan(GoalPlan(monday.plusWeeks(1),Nutrition(2100.0)))
        assertEquals(old,next.target(monday.minusDays(1)))
        assertEquals(lift,next.target(monday))
        assertEquals(rest,next.target(tue))
        assertEquals(lift,next.target(monday.plusDays(4)))
        assertEquals(2100.0,next.target(monday.plusWeeks(1)).kcal,.01)
        val change = next.changePlan(split.copy(training=Nutrition(2550.0)))
        assertEquals(2,change.plans.size)
        assertEquals(2550.0,change.target(monday).kcal,.01)
        assertEquals(2100.0,change.target(monday.plusWeeks(1)).kcal,.01)
    }

    @Test fun weeklyBudgetIncludesIndividualOverridesAndCrossesNewYear() {
        val adjusted = book.withInfo(tue,DayInfo(training=true))
        assertEquals(lift,adjusted.target(tue))
        val week = adjusted.week(monday.plusDays(6))
        assertEquals(monday,week.start)
        assertEquals(15600.0,week.budget!!,.01)
        assertEquals(15200.0,book.week(tue).budget!!,.01)
        val manual = adjusted.changePlan(split.copy(weekly=14750.0)).log(Entry(tue,1,food,1.5))
        assertEquals(14480.0,manual.week(tue).remaining!!,.01)
        assertEquals(lift,manual.target(tue))
        assertNull(Book().week(tue).budget)
        assertNull(Book().changePlan(GoalPlan(tue,rest)).week(tue).budget)
    }

    @Test fun onlyClosedDaysCountAndFoodChangesReopenThem() {
        val row=Entry(tue,1,Food("Totals",Nutrition(1800.0)))
        val b=book.log(row).withInfo(tue,DayInfo("Hello",true,false))
            .log(Entry(monday,1,Food("Totals",Nutrition(2500.0))))
        assertEquals(listOf(1),b.week(tue).eligible)
        assertEquals(1,b.week(tue).within)
        val change=b.log(row.copy(amount=0.5))
        assertFalse(change.info(tue).complete)
        assertEquals("Hello",change.info(tue).note)
        assertFalse(b.append(listOf(Entry(tue,2,food))).info(tue).complete)
        assertTrue(b.record(tue,Metrics(250)).info(tue).complete)
    }

    @Test fun historicalChartAndMealTargetsAreDateSpecific() {
        val report=ReportIndex(book).report(monday.plusDays(6),7)
        assertNull(report.series(Measure.CALORIES).goal)
        assertEquals(listOf(150.0,120.0,150.0,120.0,150.0,120.0,120.0),report.series(Measure.PROTEIN).targets)
        assertTrue(report.series(Measure.WEIGHT).targets.all {it==null})
        assertEquals(listOf(28.0,84.0,54.0),food.nutrients.macroEnergy())
    }

    @Test fun duplicateGuardUsesDateMealValuesAndPortion() {
        val a=Entry(monday,1,food)
        val b=book.log(a)
        assertTrue(b.hasDuplicate(listOf(a.copy(id=uid(),food=food.copy(id=uid(),name="oats")))))
        assertFalse(b.hasDuplicate(listOf(a)))
        assertFalse(b.hasDuplicate(listOf(a.copy(id=uid(),meal=0))))
        assertFalse(b.hasDuplicate(listOf(a.copy(id=uid(),date=tue))))
        assertFalse(b.hasDuplicate(listOf(a.copy(id=uid(),amount=2.0))))
        assertTrue(book.hasDuplicate(listOf(a,a.copy(id=uid()))))
    }

    @Test fun mealSuggestionsAndStableIds() {
        val other=food.copy(name="Apple",id=uid())
        val b=book.append(listOf(Entry(monday,0,food),Entry(tue,0,food),Entry(tue,0,other),
            Entry(tue,1,other),Entry(tue.plusDays(1),0,other)))
        assertEquals(listOf(food,other),b.suggestions(0,tue))
        assertEquals(listOf(other),b.suggestions(1,tue))
        val reordered=b.copy(slots=defaultSlots.reversed())
        assertEquals("Breakfast",reordered.slot(0).label)
        assertEquals(b.on(tue),reordered.on(tue))
        assertFalse((defaultSlots.drop(1)+defaultSlots[1]).validSlots())
    }
}
