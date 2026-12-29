package dev.openfuel

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZonedDateTime
import org.junit.Assert.*
import org.junit.Test

class FuelTest {
    private val date=LocalDate.of(2024,2,29)
    private val oats=Food("Oats",Nutrition(400.0,12.0,60.0,8.0,mapOf("iron" to 8.0,"fibre" to 10.0)),true)
    private val milk=Food("Milk",Nutrition(100.0,5.0,10.0,3.0,mapOf("calcium" to 110.0)),serving="cup")
    private val recipe=Recipe("Porridge",listOf(Portion(oats,50.0),Portion(milk,2.0)),2.0,"bowl")
    @Test fun extraTrackingDefaultsOffAndSwitchesAreIndependent() {
        assertTrue(Book().tracking.visible.isEmpty())
        val keys=setOf("iron","fibre","sugar","sodium","d")
        val t=Tracking(false,keys,mapOf("iron" to 9.0))
        assertEquals(setOf("fibre","sugar","sodium"),t.visible.map {it.key}.toSet())
        assertEquals(keys,t.copy(micros=true).visible.map {it.key}.toSet())
        val edits=mapOf("fibre" to "6.5","sugar" to "")
        assertEquals(mapOf("iron" to 8.0,"fibre" to 6.5),edits.readAmounts(oats.nutrients.extra))
        assertFalse(Tracking(true,setOf("unknown")).valid())
    }
    @Test fun extraValuesScaleOnceInRecipesAndServings() {
        assertTrue(recipe.valid())
        assertEquals(200.0,recipe.food.nutrients.kcal,.001)
        assertEquals(2.0,recipe.food.nutrients.extra.getValue("iron"),.001)
        assertEquals(110.0,recipe.food.nutrients.extra.getValue("calcium"),.001)
        val e=Entry(date,0,recipe.food,1.5)
        assertEquals("1.5 bowl",e.portion)
        assertEquals(300.0,e.total.kcal,.001)
        assertEquals(3.75,e.total.extra.getValue("fibre"),.001)
        assertFalse(recipe.copy(servings=0.0).valid())
        val edited=Book().saveRecipe(recipe).log(e).saveRecipe(recipe.copy(servings=1.0))
        assertEquals(1,edited.recipes.size)
        assertEquals(300.0,edited.entries.single().total.kcal,.001)
    }
    @Test fun plannerNeverCountsUntilEaten() {
        val e=Entry(date,2,recipe.food)
        val queued=Book().queue(e).queue(e.copy(amount=2.0))
        assertEquals(1,queued.planned.size)
        assertEquals(0.0,queued.week(date).total.kcal,.001)
        val logged=queued.eat(queued.planned.single())
        assertTrue(logged.planned.isEmpty())
        assertEquals(400.0,logged.week(date).total.kcal,.001)
        assertTrue(runCatching {logged.eat(e)}.isFailure)
    }
    @Test fun monthlyAndYearlyReportsHideDisabledValuesAndKeepRecordedZeroes() {
        val b=Book(tracking=Tracking(false,setOf("iron","sugar","fibre")))
            .log(Entry(date,0,oats,50.0)).log(Entry(date,1,milk))
            .log(Entry(date.plusDays(1),1,milk))
            .log(Entry(date.minusDays(1),0,Food("Tea",Nutrition(extra=mapOf("sugar" to 0.0)))))
        val month=InsightData(b,YearMonth.from(date),false)
        assertEquals(29,month.points.size)
        assertEquals(2,month.logged.size)
        assertEquals(150.0,month.average!!.kcal,.01)
        assertFalse(month.csv().contains("iron"))
        assertTrue(month.csv().lines().first().endsWith("fibre_g,sugar_g"))
        assertTrue(month.csv().lines()[28].endsWith(",,0"))
        val year=InsightData(b.copy(tracking=b.tracking.copy(micros=true)),YearMonth.from(date),true)
        assertEquals(366,year.points.size)
        assertTrue(year.csv().contains("iron_mg"))
        assertEquals(FoodRank("Milk",2),year.favourites.first())
    }
    @Test fun pairedWeightStatisticsAndProjectionUseActualDays() {
        var b=Book()
        for(i in 0L..2L) {
            val day=date.minusDays(i)
            b=b.log(Entry(day,0,milk,1.0+i)).record(day,Metrics(weight=70.0-i)).withInfo(day,DayInfo(complete=true))
        }
        val report=InsightData(b,YearMonth.from(date),false)
        assertEquals(-1.0,report.correlation!!,.001)
        assertEquals(1400.0,report.projectedWeek!!,.001)
        assertNull(pearson(listOf(2.0 to 50.0,2.0 to 51.0,2.0 to 52.0)))
    }
    @Test fun bankCountsPreviouslyLoggedFoodAndOnlyUnfinishedDays() {
        val b=Book(goals=Nutrition(2000.0)).log(Entry(date,0,milk,10.0)).withInfo(date,DayInfo(complete=true))
        val bank=b.week(date).bank(date.monday())!!
        assertEquals(6,bank.days)
        assertEquals(13000.0/6,bank.daily!!,.001)
        assertNull(Book().week(date).bank(date))
    }
    @Test fun remindersUseLocalTimeAcrossClockChanges() {
        val now=ZonedDateTime.parse("2026-03-07T19:00:00-05:00[America/New_York]")
        val next=nextReminder(now,480)
        assertEquals(8,next.hour)
        assertEquals(8,next.dayOfMonth)
        assertEquals(-14400,next.offset.totalSeconds)
    }
}
