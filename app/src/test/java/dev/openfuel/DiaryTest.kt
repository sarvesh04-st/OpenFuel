package dev.openfuel

import java.time.LocalDate
import org.junit.Test
import org.junit.Assert.*

class DiaryTest {
    val day: LocalDate = LocalDate.of(2026,12,18)
    val macros = Nutrition(190.0,15.0,10.0,10.0)
    val item = Food("Test meal",macros)
    @Test fun manualCaloriesOverrideEstimates() {
        assertEquals(macros,nutrition(listOf("","15","10","10")))
        assertEquals(171.5,nutrition(listOf("171,5","15","10","10"))!!.kcal,0.001)
        assertEquals(0.0,nutrition(listOf("0","15","",""))!!.kcal,0.001)
        assertEquals(0.0,nutrition(listOf("","15","",""),false)!!.kcal,0.001)
        assertNull(nutrition(listOf("","-1","","")))
        assertNull(nutrition(listOf("","NaN","","")))
    }
    @Test fun portionsAndGramsScaleOnce() {
        val serving=Entry(day,2,item,1.5)
        val grams=Entry(day,0,item.copy(per100=true),150.0)
        assertEquals(285.0,serving.total.kcal,0.001)
        assertEquals(grams.total,serving.total)
        assertEquals(22.5,grams.total.protein,0.001)
        assertFalse(grams.copy(amount=0.0).valid())
        assertFalse(grams.copy(amount=Double.POSITIVE_INFINITY).valid())
    }
    @Test fun editingUpdatesOnlySelectedLog() {
        val entry=Entry(day,0,item)
        val book=Book().log(entry,true).log(Entry(day.plusDays(1),0,item))
        val edit=book.log(entry.copy(meal=1,amount=0.5))
        assertEquals(2,edit.entries.size)
        assertEquals(95.0,edit.on(day).total().kcal,0.01)
        assertEquals(190.0,edit.on(day.plusDays(1)).total().kcal,0.01)
        assertEquals(1,edit.foods.size)
        val changed=edit.save(edit.foods.single().copy(nutrients=Nutrition(500.0)))
        assertEquals(1,changed.foods.size)
        assertEquals(edit.entries,changed.entries)
    }
    @Test fun combiningMealUsesTotalsAndDoesNotDuplicateDay() {
        val book=Book().log(Entry(day,0,item)).log(Entry(day,0,item,0.5))
        val next=book.save(book.on(day).asFood("Breakfast combo"))
        assertEquals(book.entries,next.entries)
        assertEquals(285.0,next.foods.single().nutrients.kcal,0.01)
    }
    @Test fun checkInsCanBeCleared() {
        val book=Book().record(day,Metrics(500,68.5))
        assertEquals(500,book.stats(day).water)
        assertEquals(Metrics(),book.stats(day.plusDays(1)))
        assertTrue(book.record(day,Metrics()).metrics.isEmpty())
    }
    @Test fun goalFeedbackOnlyOnCrossingEnabledThresholds() {
        val goal=Nutrition(2000.0,100.0)
        assertTrue(goalCrossed(Nutrition(1800.0,99.0),Nutrition(1900.0,100.0),goal))
        assertTrue(goalCrossed(Nutrition(1990.0),Nutrition(2010.0),goal))
        assertFalse(goalCrossed(Nutrition(1990.0),Nutrition(2010.0),Nutrition()))
        assertFalse(goalCrossed(Nutrition(2110.0),Nutrition(2400.0),goal))
    }
    @Test fun keepOneVisibleSectionAndBoundMoves() {
        val look=Look().toggle(Block.MEALS).toggle(Block.METRICS)
        assertEquals(listOf(Block.ENERGY),look.toggle(Block.ENERGY).visible)
        assertEquals(look,look.move(Block.ENERGY,-1))
        assertEquals(look,look.move(Block.entries.last(),1))
        assertEquals(listOf(Block.MEALS,Block.ENERGY),look.toggle(Block.MEALS).move(Block.MEALS,-1).visible)
    }
    @Test fun repeatPreservesOriginalAndMakesFreshIds() {
        val first=Entry(day.minusDays(1),1,item,1.5)
        val b=Book().log(first).log(first.copy(id=uid())).log(first.copy(id=uid(),date=day))
        assertEquals(1,b.previousDay(day,true).size)
        assertEquals(2,b.previousDay(day,false).size)
        val p=Preset("Meal",1,b.previousDay(day,true).portions())
        val next=b.append(p.logs(day))
        assertEquals(570.0,next.on(day).total().kcal,0.001)
        assertEquals(2,next.on(day.minusDays(1)).size)
        assertTrue(next.previousDay(day,true).isEmpty())
        assertTrue(runCatching { b.append(listOf(first)) }.isFailure)
    }
    @Test fun editingNeverDoubleCountsEntryInPreview() {
        val old=Entry(day,0,item)
        val b=Book().log(old).log(Entry(day,1,item))
        assertEquals(475.0,b.preview(day,macros*1.5,old.id).kcal,0.001)
        assertEquals(665.0,b.preview(day,macros*1.5).kcal,0.001)
        assertEquals(380.0,b.on(day).total().kcal,0.001)
    }
    @Test fun memoryHandlesGramsAndLegacyIds() {
        val grams=item.copy(per100=true)
        val b=Book().log(Entry(day,0,item,2.0)).log(Entry(day,1,grams,155.0))
        assertEquals(155.0,b.lastPortion(grams.copy(id=uid())),0.01)
        assertEquals(2.0,b.lastPortion(item),0.001)
        assertEquals(1.0,b.lastPortion(item.copy(id=uid(),name="Another food")),0.001)
    }
    @Test fun deletingSavedFoodLeavesPresetsIntact() {
        val p=Preset("Brunch",0,listOf(Portion(item,1.5)))
        val b=Book().save(item).togglePin(item.id).savePreset(p)
        val next=b.withoutFood(item.id)
        assertTrue(next.favourites.isEmpty())
        assertEquals(285.0,next.presets.single().logs(day).total().kcal,0.01)
    }
}
