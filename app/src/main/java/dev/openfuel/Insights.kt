package dev.openfuel

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.time.LocalDate
import kotlin.math.abs

import java.time.YearMonth
import androidx.compose.ui.geometry.Offset

@Composable fun Insights(vm:DiaryModel,book:Book,initial:LocalDate=vm.nav.day,back:()->Unit=vm.nav::close,completeOnly:Boolean=false) {
    val nav=vm.nav
    var anchor by rememberSaveable {mutableLongStateOf(initial.withDayOfMonth(1).toEpochDay())}
    val month=YearMonth.from(LocalDate.ofEpochDay(anchor))
    var annual by rememberSaveable {mutableStateOf(false)}
    val data=remember(book,month,annual){InsightData(book,month,annual)}
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if(uri!=null) vm.exportReport(uri){data.csv(completeOnly)}
    }
    ToolScreen("Progress reports",back) {
        Choices(listOf("Monthly","Yearly"),if(annual)1 else 0) {annual=it==1}
        val step=if(annual) 12L else 1L
        DatePager(if(annual) month.year.toString() else data.start.fmt("MMMM yyyy"),"report",
            month.minusMonths(step).year>=1900,month.plusMonths(step).year<=2200,
            {anchor=month.minusMonths(step).atDay(1).toEpochDay()},{anchor=month.plusMonths(step).atDay(1).toEpochDay()})
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(25.dp)).background(cardBrush()).padding(18.dp),
            verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Note(foodMode(completeOnly)+" · "+data.logged.size+"/"+data.points.size+" days",color=Ink)
            Title(data.average?.let {it.kcal.display(0)+" kcal/day"} ?: "No food in range",32,Ink)
            data.average?.let {
                Text(it.summary(),color=Ink)
                val values=data.logged.map {row->row.value!!}
                if(values.any {n->n.missing!=0 || n.partial!=0})for(i in 1..3)
                    Note(coreMeasures[i].label+" · "+values.coverage(i),color=Ink,size=12)
            }
            HorizontalDivider(color=Ink.copy(alpha=.16f))
            Note("${data.completed.size} complete  ·  ${data.logged.size-data.completed.size} in progress",color=Ink)
        }
        Column(Modifier.fillMaxWidth().panel().padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Title("Logging calendar",19)
            if(!annual) {
                val cells=List<PeriodPoint?>(data.start.dayOfWeek.value-1) {null}+data.points
                Row { listOf("M","T","W","T","F","S","S").forEach {Box(Modifier.weight(1f),contentAlignment=Alignment.Center){Note(it,size=11)}} }
                cells.chunked(7).forEach { row ->
                    Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                        repeat(7) { i ->
                            val p=row.getOrNull(i)
                            val shade=when {
                                p==null -> Color.Transparent
                                p.complete -> Accent
                                p.value!=null -> Accent.copy(alpha=.25f)
                                else -> Raised
                            }
                            Box(Modifier.weight(1f).heightIn(min=37.dp).clip(RoundedCornerShape(10.dp)).background(shade)
                                .clickable(enabled=p!=null) {p?.let {nav.day=it.day;nav.tab=0;nav.close()}},
                                contentAlignment=Alignment.Center) {
                                if(p!=null) Text(p.day.dayOfMonth.toString(),Modifier.semantics {
                                    contentDescription=p.day.fmt("d MMM yyyy")+", "+p.status()
                                },color=if(p.complete) Ink else Snow,fontSize=13.sp)
                            }
                        }
                    }
                }
                Note(if(completeOnly)"Bright days have a completed food log. Tap a date to open it." else "Bright days are complete. Tinted days have food entries in progress. Tap a date to open it.",size=12)
            } else {
                data.heat.values.chunked(3).forEach { row ->
                    Row(horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                        row.forEach { days ->
                            val count=days.count {it.value!=null}
                            val start=days.first().day
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                .background(Accent.copy(alpha=.05f+count*.44f/days.size)).clickable {
                                    anchor=start.toEpochDay();annual=false
                                }.padding(9.dp)) {
                                Text(start.fmt("MMM"),fontWeight=FontWeight.Medium)
                                Note("$count days",color=Snow,size=12)
                            }
                        }
                    }
                }
                Note("Darker or brighter tiles show more logged days. Tap a month for daily totals.",size=12)
            }
        }
        Column(Modifier.fillMaxWidth().panel().padding(17.dp),verticalArrangement=Arrangement.spacedBy(11.dp)) {
            Title("Your patterns",19)
            if(data.matched.isNotEmpty()) Note("${data.near} of ${data.matched.size} completed days were within 10% of their calorie goal.")
            data.averageWater?.let { Note("You averaged "+it.display(0)+" ml across "+data.points.count {p->p.metrics.water>0}.daysLabel()+" with water logged.") }
            data.delta?.let { Note("Weight changed by "+Measure.WEIGHT.signed(it)+" across ${data.weight.size} weigh-ins.") }
            val projected=data.projectedWeek
            if(projected!=null) {
                val budget=book.week(if(nav.day in data.start..data.end) nav.day else data.end).budget
                Title(projected.display(0)+" kcal / week",23,Accent)
                Note("Seven days at the average of ${data.completed.size} completed food logs."+
                    if(budget!=null && abs(projected-budget)<0.5) " This matches the selected weekly budget."
                    else if(budget!=null) " That’s "+abs(projected-budget).display(0)+" kcal "+(if(projected>budget)"above" else "below")+" the selected weekly budget." else "",size=13)
            } else Note("Mark three logged days complete to project a weekly calorie total.",size=13)
        }
        if(data.extras.isNotEmpty()) OptionalTrends(data,book.tracking)
        Correlation(data)
        if(data.favourites.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().panel().padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                Title("Frequent foods",19)
                data.favourites.forEach { item ->
                    Row {Text(item.label,Modifier.weight(1f)); Text("${item.times}×",color=Accent)}
                }
            }
        }
        Primary("Export report as CSV",!vm.busy) {export.launch("$APP_NAME-${data.start}-${data.end}.csv")}
        Note("Includes daily totals, targets, check-ins and visible nutrients. Choose a private destination.",size=12)
    }
}

private fun PeriodPoint.status() = when {complete -> "Complete";value!=null -> "In progress";else -> "No food"}

@Composable private fun OptionalTrends(data:InsightData,tracking:Tracking) {
    Column(Modifier.fillMaxWidth().panel().padding(17.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Title("Nutrient averages",19)
        Note("Each average uses only the days you entered that nutrient.",size=13)
        data.extras.forEach { n ->
            val values=data.points.mapNotNull { it.value?.extra?.get(n.key) }
            val target=tracking.targets[n.key]
            val avg=values.takeIf { it.isNotEmpty() }?.average()
            Row(verticalAlignment=Alignment.CenterVertically) {
                Note(n.label+" · "+values.size.daysLabel(),Modifier.weight(1f))
                Text((avg?.display(2) ?: "—")+(target?.let {" / "+it.display(2)} ?: "")+" "+n.unit,color=Accent,fontSize=14.sp)
            }
            if(avg!=null && target!=null && target>0) {
                Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(Raised)) {
                    Spacer(Modifier.fillMaxHeight().fillMaxWidth((avg/target).coerceIn(0.0,1.0).toFloat()).background(Accent))
                }
            }
        }
    }
}

@Composable private fun Correlation(data:InsightData) {
    val rows=data.paired
    val points=Accent
    val grid=Mist.copy(alpha=.18f)
    Column(Modifier.fillMaxWidth().panel().padding(17.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Title("Calories and weight",19)
        if(data.correlation==null) Note("Log at least three days with both calories and weight. Both values need to vary.",size=13)
        else {
            val xmin=rows.minOf {it.first}; val xmax=rows.maxOf {it.first}
            val ymin=rows.minOf {it.second}; val ymax=rows.maxOf {it.second}
            Title("r = "+data.correlation.display(2),23,Accent)
            Note("${rows.size} paired days  ·  Weight in kg",size=13)
            Row {
                Column(Modifier.height(130.dp),verticalArrangement=Arrangement.SpaceBetween) {
                    Note(ymax.display(2),size=11)
                    Note(ymin.display(2),size=11)
                }
                Canvas(Modifier.weight(1f).height(130.dp).padding(8.dp).semantics {
                    contentDescription="Weight vs calories, correlation "+data.correlation.display(2)
                }) {
                    repeat(5) { val y=it*size.height/4; drawLine(grid,Offset(0f,y),Offset(size.width,y),1.dp.toPx()) }
                    for((x,y) in rows) drawCircle(points.copy(alpha=.76f),4.dp.toPx(),
                        Offset(((x-xmin)/(xmax-xmin)).toFloat()*size.width,(1-(y-ymin)/(ymax-ymin)).toFloat()*size.height))
                }
            }
            Row(Modifier.fillMaxWidth().padding(start=32.dp),horizontalArrangement=Arrangement.SpaceBetween) {
                Note(xmin.display()+" kcal",size=11);Note(xmax.display()+" kcal",size=11)
            }
            Note("This compares same-day records. A correlation can’t establish cause.",size=12)
        }
    }
}
