package dev.openfuel

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.time.LocalDate

@Composable
fun Trends(vm: DiaryModel, book: Book,initial:LocalDate,back:()->Unit,completeOnly:Boolean=false) {
    val nav = vm.nav
    val index = remember(book) { ReportIndex(book) }
    var period by rememberSaveable { mutableIntStateOf(0) }
    var metric by rememberSaveable { mutableStateOf(Measure.CALORIES) }
    var until by rememberSaveable { mutableStateOf<Long?>(null) }
    val end = until?.let(LocalDate::ofEpochDay) ?: initial
    val length = reportPeriods[period]
    val report = remember(index, length, end) { index.report(end, length) }
    val series = remember(report, metric) { report.series(metric) }
    var calendar by rememberSaveable { mutableStateOf(false) }
    var exportDialog by rememberSaveable { mutableStateOf(false) }
    var pendingCsv by rememberSaveable { mutableStateOf<String?>(null) }
    val scroll = rememberLazyListState()
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) pendingCsv?.let { vm.exportReport(uri, it) }
        pendingCsv = null
    }
    fun openDay(date: LocalDate) {
        nav.day = date
        nav.tab = 0
        nav.close()
    }
    var monthly by rememberSaveable {mutableStateOf(false)}
    if(monthly) {
        BackHandler {monthly=false}
        Insights(vm,book,end,{monthly=false},completeOnly)
        return
    }
    if(nav.weekly) {
        BackHandler {nav.weekly=false}
        WeeklyView(book,end,nav.today,{nav.weekly=false},completeOnly) { nav.weekly=false; openDay(it) }
        return
    }
    if (calendar) {
        BackHandler { calendar = false }
        LogCalendar(index, end, nav.today, { calendar = false }, ::openDay, completeOnly) { date ->
            until = date.toEpochDay()
            calendar = false
        }
        return
    }
    if (exportDialog) {
        Confirm("Export daily totals?",
            report.rangeLabel() + " · " + foodMode(completeOnly) + "\n\nThe CSV includes daily entry counts, calories, macros, water and weight. Missing values stay blank. Save it somewhere private. Use Settings for a restorable backup.",
            "Save CSV", { exportDialog = false }) {
            exportDialog = false
            pendingCsv = report.csv(completeOnly)
            export.launch("$APP_NAME-${report.start}-to-${report.end}.csv")
        }
    }
    val colors = coreMeasures.map {metricTint(it)}
    val tint = colors[metric.ordinal]
    val latest = maxOf(nav.today, nav.day, end)
    LazyColumn(Modifier.fillMaxSize(), state = scroll,
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 26.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(back,Modifier.semantics {contentDescription="Back"}){Glyph("back",Accent,19)}
                Title("Daily", 20, modifier = Modifier.weight(1f))
                TextButton({nav.weekly=true},contentPadding=PaddingValues(horizontal=7.dp)) {Text("Weekly")}
                TextButton({ calendar = true },contentPadding=PaddingValues(horizontal=7.dp)) {
                    Glyph("calendar", Accent, 18)
                    Spacer(Modifier.width(7.dp))
                    Text("Calendar")
                }
                IconButton({ exportDialog = true }, Modifier.semantics { contentDescription = "Export daily totals" },
                    enabled = !vm.busy) { Glyph("export", Snow, 21) }
            }
        }
        item {
            Note(foodMode(completeOnly)+" · "+report.foodDays+"/"+report.days.size+" days",size=12)
            Choices(reportPeriods.map { "$it days" }, period) { period = it }
        }
        item {
            DatePager(report.rangeLabel(), "period",
                report.start > earliestDay, end < latest,
                { until = report.start.minusDays(1).toEpochDay() },
                { until = minOf(end.plusDays(length.toLong()), latest).toEpochDay() })
        }
        item {
            TrendChart(report, series, tint, ::openDay)
        }
        item {
            MetricGrid(report, metric, colors) { metric = it }
        }
        if (series.logged.isNotEmpty()) {
            item {
                when (metric) {
                    Measure.WEIGHT -> WeightSummary(report, series)
                    Measure.WATER -> WaterSummary(series)
                    else -> MealSummary(series,book)
                }
            }
        }
        item { ToolRow("Trends","Analytics overview","Compare dates and explore changes",back) }
        item { ToolRow("Trends","Progress reports","Monthly and yearly insights",action={monthly=true}) }
        if (series.logged.isNotEmpty()) {
            item {
                Row(Modifier.fillMaxWidth().padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Title("Daily values", 20, modifier = Modifier.weight(1f))
                    Note(metric.label, color = tint, size = 14)
                }
            }
            items(series.logged.reversed(), key = { report.days[it].date.toEpochDay() }) { i ->
                val date = report.days[i].date
                Row(Modifier.fillMaxWidth().panel(16).clickable { openDay(date) }.padding(15.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Row {Text(date.fmt("EEE, d MMM"));Text(" "+date.year)}
                        if (report.days[i].total!=null) Note(if(book.foodDayComplete(date))"Complete" else "In progress",size=12)
                    }
                    Text(metric.format(series.values[i]!!), color = tint)
                    Glyph("next", Mist, 16, Modifier.padding(start = 8.dp))
                }
            }
        }
        item {
            TextButton({ exportDialog = true }, Modifier.fillMaxWidth(), enabled = !vm.busy) {
                Glyph("export", Accent, 17)
                Spacer(Modifier.width(8.dp))
                Text("Export daily totals as CSV")
            }
        }
    }
}

private fun PeriodReport.rangeLabel(): String =
    start.fmt(if (start.year == end.year) "d MMM" else "d MMM yyyy") + " – " + end.fmt("d MMM yyyy")

@Composable
fun DatePager(title: String, unit: String, before: Boolean, after: Boolean, back: () -> Unit, next: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(back, Modifier.semantics { contentDescription = "Previous $unit" }, enabled = before) {
            Glyph("next", if (before) Snow else Raised, 20, Modifier.rotate(180f))
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Text(title, fontFamily = Display, fontWeight = FontWeight.Medium,
                autoSize = TextAutoSize.StepBased(11.sp, 17.sp), maxLines = 1)
        }
        IconButton(next, Modifier.semantics { contentDescription = "Next $unit" }, enabled = after) {
            Glyph("next", if (after) Snow else Raised, 20)
        }
    }
}

@Composable
private fun MetricGrid(report: PeriodReport, active: Measure, colors: List<Color>, select: (Measure) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Measure.entries.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { metric ->
                    val chosen = active == metric
                    val shade = colors[metric.ordinal]
                    val text = if (chosen) Ink else Snow
                    val count = report.days.count {it.value(metric)!=null}
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(17.dp))
                        .background(if (chosen) shade else Panel)
                        .clickable(role = Role.Tab) { select(metric) }.semantics {
                            selected = chosen
                            stateDescription = "Daily average " + (report.averages[metric]?.let(metric::format) ?: "unavailable")+", "+count.daysLabel()
                        }.padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Text(metric.label,Modifier.weight(1f),color=if(chosen)Ink else Mist,fontWeight=FontWeight.Medium,
                                maxLines=1,autoSize=TextAutoSize.StepBased(9.sp,13.sp))
                            Text(" ${count}d",color=if(chosen)Ink else Mist,fontSize=10.sp)
                        }
                        Text(report.averages[metric]?.let(metric::format) ?: "—", color = text,
                            fontFamily = Display, fontWeight = FontWeight.Bold,
                            maxLines = 1, autoSize = TextAutoSize.StepBased(9.sp, 18.sp))
                    }
                }
            }
        }
    }
}

@Composable
private fun MealSummary(series: ReportSeries,book:Book) {
    val colors = mealColors
    val total = series.mealAverages.sum()
    Column(Modifier.fillMaxWidth().panel(23).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Title("${series.measure.label} by meal", 20)
        Note("Contribution per day across "+series.logged.size+" days with a full value", size = 13)
        if (total > 0) {
            Row(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape),
                horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                book.slots.forEach { slot ->
                    val i=slot.id
                    val value=series.mealAverages[i]
                    if (value > 0) Spacer(Modifier.weight((value / total).toFloat().coerceAtLeast(Float.MIN_VALUE))
                        .fillMaxHeight().background(colors[i]))
                }
            }
        }
        book.slots.forEach { slot ->
            val i=slot.id
            val value=series.mealAverages[i]
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Glyph(slot.icon, colors[i], 19,cut=Panel)
                Text(slot.label, Modifier.weight(1f), fontSize = 14.sp)
                Text(series.measure.format(value), fontWeight = FontWeight.Medium, fontSize = 14.sp)
                Box(Modifier.widthIn(min = 42.dp), contentAlignment = Alignment.CenterEnd) {
                    Note(if (total > 0) (value * 100 / total).display(0) + "%" else "—", size = 13)
                }
            }
        }
    }
}

@Composable
private fun WeightSummary(report: PeriodReport, series: ReportSeries) {
    val first = series.logged.first()
    val last = series.logged.last()
    Column(Modifier.fillMaxWidth().panel().padding(18.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Title("Weight change", 20)
        if (first == last) {
            Note("Log a second weigh-in on another day to see the change.")
        } else {
            Note("First to last weigh-in",size=13)
            Title(Measure.WEIGHT.signed(series.values[last]!! - series.values[first]!!), 24, metricTint(coreMeasures[5]))
            trendPerWeek(series.values)?.let {Note("Fitted trend · "+Measure.WEIGHT.signed(it)+"/week",size=13)}
            for (i in listOf(first, last)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Note(report.days[i].date.fmt("EEE, d MMM yyyy"), Modifier.weight(1f))
                    Text(Measure.WEIGHT.format(series.values[i]!!))
                }
            }
        }
    }
}

@Composable
private fun WaterSummary(series: ReportSeries) {
    val values = series.values.filterNotNull()
    Column(Modifier.fillMaxWidth().panel().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Title("Water logged", 20)
        Title((values.sum() / 1000).display(3) + " L", 25, Blue)
        Note("Daily range   " + values.min().display(0) + " – " + values.max().display(0) + " ml")
    }
}
