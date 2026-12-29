package dev.openfuel

import java.time.*
import org.junit.Assert.*
import org.junit.Test

class CalendarTest {
    private val zone=ZoneId.of("America/New_York")
    private val spring=LocalDate.of(2026,3,8)
    private val autumn=LocalDate.of(2026,11,1)
    private val yearEnd=LocalDate.of(2026,12,31)
    private fun at(day:LocalDate,hour:Int=0,minute:Int=0)=day.atTime(hour,minute).atZone(zone)

    @Test fun wallTimeAcrossMidnightLeapDaysSpringGapAndRepeatedHour() {
        assertEquals(yearEnd.plusDays(1),nextReminder(at(yearEnd,23,59),0).toLocalDate())
        val feb=LocalDate.of(2028,2,28)
        assertEquals(29,nextReminder(at(feb,23),420).dayOfMonth)
        assertEquals(3,nextReminder(at(feb.plusDays(1),23),420).monthValue)
        val gap=nextReminder(at(spring),150)
        assertEquals(at(spring,3,30),gap)
        assertEquals(at(spring.plusDays(1),2,30),nextReminder(gap,150))
        val first=nextReminder(at(autumn),90)
        assertEquals(first.withEarlierOffsetAtOverlap(),first)
        assertEquals(at(autumn.plusDays(1),1,30),nextReminder(first,90))
    }

    @Test fun dateBoundariesKeepPastGoalsOverridesAndPhases() {
        val old=yearEnd.minusDays(1)
        val next=yearEnd.plusDays(1)
        val gym=Gym(phases=mapOf(old to "Cut",next to "Maintenance",next.plusDays(7) to ""))
        val b=Book(gym=gym,goals=Nutrition(1500.0))
            .changePlan(GoalPlan(old,Nutrition(1800.0),Nutrition(2000.0),setOf(old.dayOfWeek.value)))
            .withInfo(old,DayInfo(training=false)).withInfo(yearEnd,DayInfo(training=true))
            .changePlan(GoalPlan(next,Nutrition(2100.0)))
        assertEquals(1500.0,b.target(old.minusDays(1)).kcal,0.0)
        assertEquals(1800.0,b.target(old).kcal,0.0)
        assertEquals(2000.0,b.target(yearEnd).kcal,0.0)
        assertEquals(2100.0,b.target(next).kcal,0.0)
        val a=DeepReport(b,Span(old,next.plusDays(7)),next.plusDays(7))
        assertEquals(listOf(false,true,null),a.days.take(3).map {it.workout})
        assertEquals(listOf("Cut","Cut","Maintenance"),a.days.take(3).map {it.phase})
        assertNull(a.days.last().phase)
        assertEquals(listOf(7,2),gym.phaseWindows(next.plusDays(8)).map {it.second.size})
        assertTrue(a.days.all {it.goal==b.target(it.date)})
    }

    @Test fun gapDispatchMatchesOriginalDoseAndSkipsAlreadyRecordedDates() {
        val gym=Gym(supplements=true,items=listOf(Supplement("Example",1.0,"unit",listOf(150),spring,reminder=true)))
        val due=nextReminder(at(spring),150)
        val tick=due.toInstant().toEpochMilli()
        assertEquals(Dose(spring,150),gym.dueDoses(tick,due).single().second)
        assertTrue(gym.dueDoses(tick,due.minusMinutes(1)).isEmpty())
        assertTrue(gym.dueDoses(tick,due.plusDays(1)).isEmpty())
        val marked=gym.change(gym.items.single().toggle(spring,150).toggle(spring.plusDays(1),150))
        assertTrue(marked.dueDoses(tick,due).isEmpty())
        assertEquals(at(spring.plusDays(2),2,30),marked.nextDose(at(spring)))
        val ended=marked.change(marked.items.single().copy(until=spring.plusDays(1)))
        assertNull(ended.nextDose(at(spring)))
        val overlap=Gym(supplements=true,items=listOf(gym.items.single().copy(times=listOf(90))))
        val second=at(autumn,1,30).withLaterOffsetAtOverlap()
        assertTrue(overlap.dueDoses(second.toInstant().toEpochMilli(),second).isEmpty())
    }

    @Test fun timeZoneChangesKeepCalendarHistoryAndLocalImportBoundaries() {
        val kolkata=ZoneId.of("Asia/Kolkata")
        val local=yearEnd.atTime(23,50).atZone(zone)
        val abroad=local.withZoneSameInstant(kolkata)
        val nav=Navigation().apply {today=yearEnd;day=yearEnd}
        nav.refresh(abroad.toLocalDate())
        assertEquals(yearEnd.plusDays(1),nav.day)
        nav.day=yearEnd.minusDays(2)
        nav.refresh(local.toLocalDate())
        assertEquals(yearEnd.minusDays(2),nav.day)
        nav.day=yearEnd
        nav.add(1)
        nav.refresh(abroad.toLocalDate())
        assertEquals(yearEnd,nav.day)
        val b=recoveryFixture(yearEnd)
        val original=b.target(yearEnd)
        val time=nextReminder(abroad,480)
        assertEquals(kolkata,time.zone)
        assertEquals(8,time.hour)
        assertEquals(original,b.target(yearEnd))
        assertEquals(1,b.on(yearEnd).size)
        assertEquals(0,b.on(yearEnd.plusDays(1)).size)
        for((day,hours) in listOf(spring to 23L,autumn to 25L)) {
            val (start,end)=weightDay(day,zone)
            assertEquals(hours,Duration.between(start,end).toHours())
            assertEquals(end,weightDay(day.plusDays(1),zone).first)
        }
    }

    @Test fun supplementHistoryAndHiddenCaffeineRemainIndependent() {
        val a=recoveryFixture(yearEnd)
        val s=a.gym.items.single()
        var b=a
        repeat(10) {i->
            b=b.copy(gym=b.gym.change(b.gym.items.single().toggle(yearEnd,960)))
            assertEquals(if(i%2==0)45.0 else 47.5,b.gym.items.single().left!!,0.0)
            assertEquals(a.on(yearEnd).total(),b.on(yearEnd).total())
        }
        assertEquals(a,b)
        val range=Span(yearEnd,yearEnd.plusDays(5))
        val report=DeepReport(b,range,yearEnd)
        assertEquals(2,report.scheduled.size)
        assertEquals(1,report.supplementsDone)
        assertEquals(47.5,s.left!!,0.0)
        assertEquals(67.5,report.total.extra["caffeine"]!!,0.0)
        val off=b.copy(tracking=Tracking(false,emptySet()))
        assertFalse("caffeine" in DeepReport(off,range,yearEnd).csv())
        assertEquals(b,off.copy(tracking=b.tracking))
    }

}
