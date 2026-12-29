package dev.openfuel

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class LoggingTest {
    private val day=LocalDate.of(2026,12,22)
    private val food=Food("Bowl",Nutrition(200.0,10.0,10.0,5.0),serving="cup")

    @Test fun editorKeepsUnchangedQuantitiesAndRequiresValidEdits() {
        val amount=1.0/3
        assertEquals(amount,"0.333".quantity(amount)!!,0.0)
        assertEquals(.334,"0,334".quantity(amount)!!,0.0)
        assertNull("1,500".quantity(1.5))
        assertNull("bad".quantity(amount))
        assertEquals(125.0,food.nutrients.fullMacroEstimate()!!,0.0)
        assertNull(nutrition(listOf("200","10","","5"))!!.fullMacroEstimate())
        assertNull(food.nutrients.copy(partial=1).fullMacroEstimate())
    }

    @Test fun copyOnlyCarriesEnabledDetailsWithConsent() {
        val original=Entry(day.minusDays(1),1,food,0.125,minute=0,workout=1,plannedEnergy=22.0)
        for(times in listOf(false,true)) for(tags in listOf(false,true)) {
            val gym=Gym(times=times,tags=tags)
            val fresh=original.copyToDay(day,gym)
            assertEquals(Entry(day,1,food,.125,id=fresh.id),fresh)
            val optIn=original.copyToDay(day,gym,true)
            assertEquals(fresh.copy(id=optIn.id,minute=if(times)0 else null,workout=if(tags)1 else 0),optIn)
            assertEquals(3,setOf(original.id,fresh.id,optIn.id).size)
            assertEquals("0.125 cup",optIn.portion)
        }
    }

    @Test fun skipsByOccurrenceAndWarnsOnlyWhenCreatingAnotherMatch() {
        val old=Entry(day.minusDays(1),2,food)
        val current=Entry(day,2,food.copy(id=uid(),name="BOWL"))
        val repeat=old.copy(id=uid(),minute=500)
        val different=old.copy(id=uid(),food=food.copy(serving="plate"))
        val b=Book(entries=listOf(old,repeat,different,current))
        assertEquals(listOf(repeat,different),b.previousDay(day,true))
        assertEquals(listOf(old,repeat,different),b.previousDay(day,false))
        val copy=repeat.copyToDay(day,Gym())
        assertTrue(b.hasDuplicate(listOf(copy)))
        val next=b.append(listOf(copy))
        assertFalse(next.hasDuplicate(listOf(copy.copy(minute=360))))
        assertEquals(listOf(different),next.previousDay(day,true))
        assertFalse(b.hasDuplicate(listOf(different.copyToDay(day,Gym()))))
    }

    @Test fun shortcutsAndPresetsKeepUnitsAmountsAndIndependentIds() {
        val old=Entry(day,1,food,1.125)
        val b=Book().log(old)
        assertEquals(1.125,b.lastPortion(food),0.0)
        assertEquals(1.0,b.lastPortion(food.copy(serving="slice")),0.0)
        assertEquals(100.0,b.lastPortion(food.copy(per100=true)),0.0)
        val preset=Preset("Twice",1,listOf(old,old).portions())
        val rows=preset.logs(day,2)
        assertEquals(2,rows.distinctBy {it.id}.size)
        assertTrue(rows.all {it.id!=old.id && it.meal==2 && it.amount==1.125})
        assertTrue(b.hasDuplicate(rows))
        assertEquals(450.0,rows.total().kcal,0.0)
    }
}
