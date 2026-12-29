package dev.openfuel

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.time.LocalDate

@Composable
fun TrendChart(report: PeriodReport, series: ReportSeries, tint: Color, open: (LocalDate) -> Unit) {
    val metric = series.measure
    val n = report.days.size
    var focus by rememberSaveable(report.end, n, metric) { mutableIntStateOf(-1) }
    val chosen = focus.takeIf { it in report.days.indices }
    val pulse = feedback()
    Column(Modifier.fillMaxWidth().panel(26).padding(17.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Note("${metric.label}  ·  Daily average", Modifier.weight(1f), Snow, 14)
            Note("${series.logged.size} / $n days", size = 13)
        }
        if(metric.ordinal in 1..3) {
            val values=report.days.mapNotNull {it.total}
            if(series.logged.size<values.size)Note(values.coverage(metric.ordinal)+" · Partial days are excluded",size=12)
        }
        if (series.average == null) {
            Column(Modifier.fillMaxWidth().padding(vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Glyph(when (metric) {
                    Measure.WATER -> "water"
                    Measure.WEIGHT -> "weight"
                    else -> "Trends"
                }, tint, 34)
                Title("No entries in this period", 18)
                Note(when (metric) {
                    Measure.WATER -> "Add water in your daily check-in."
                    Measure.WEIGHT -> "Add a weight in your daily check-in."
                    else -> "Log a meal to see your daily totals."
                })
                TextButton({ open(report.end) }) { Text("Open diary  ·  " + report.end.fmt("d MMM")) }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(metric.format(series.average), Modifier.weight(1f, false),
                    fontFamily = Display, fontWeight = FontWeight.Bold, color = tint,
                    maxLines = 1, autoSize = TextAutoSize.StepBased(14.sp, 34.sp))
                if (series.change != null) {
                    Text(metric.signed(series.change),
                        Modifier.background(tint.copy(alpha = .12f), CircleShape).padding(horizontal = 10.dp, vertical = 5.dp),
                        color = tint, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
            val prior = if (series.previousAverage == null) "No entries in previous $n days"
                else "Previous $n days   " + metric.format(series.previousAverage) +
                    "  ·  ${series.previousCount} logged"
            Note(prior, size = 13)
            Plot(report, series, tint, chosen, {open(report.days[it].date)}) { index ->
                if (focus != index) pulse(false)
                focus = index
            }
            if (metric == Measure.WEIGHT) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.size(7.dp).background(tint, CircleShape))
                    Note("Weigh-in", Modifier.padding(start = 6.dp, end = 14.dp), size = 12)
                    Spacer(Modifier.width(16.dp).height(2.dp).background(if(Mono)Mist else Mint))
                    Note("7-day average", Modifier.padding(start = 6.dp), size = 12)
                }
                Note("Trailing week on weigh-in dates, including earlier readings. The period average uses raw weights.",size=12)
            }
            if (series.targets.any { it != null }) {
                val ink = Snow
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(20.dp, 2.dp)) {
                        repeat(3) { i -> drawLine(ink, Offset(size.width * .4f * i, center.y),
                            Offset(size.width * (.4f * i + .2f), center.y), 1.dp.toPx()) }
                    }
                    Note(if(series.goal!=null) "Daily goal   " + metric.format(series.goal) else "Daily targets vary by date", Modifier.padding(start = 7.dp), size = 12)
                }
            }
            if (chosen == null) {
                Note("Tap or drag across the chart to inspect a day", size = 12)
            } else {
                val day = report.days[chosen].date
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Raised)
                    .clickable(onClickLabel = "Open diary") { open(day) }
                    .heightIn(min = 48.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(vertical = 7.dp)) {
                        Row {
                            Note(day.fmt("EEE, d MMM"), color = Snow, size = 13)
                            Note(" "+day.year, color = Snow, size = 13)
                        }
                        if (series.goal == null) series.targets[chosen]?.let { Note("Goal  " + metric.format(it),size=12) }
                        if (metric == Measure.WEIGHT) report.weightTrend[chosen]?.let {
                            Note("7-day avg " + metric.format(it), size = 12)
                        }
                    }
                    Text(series.values[chosen]?.let(metric::format) ?: report.days[chosen].total.partialLabel(metric.ordinal) ?: "No reading", color = tint, fontSize = 14.sp)
                    Glyph("next", Mist, 16, Modifier.padding(start = 7.dp))
                }
                TextButton({focus=-1}){Text("Reset")}
            }
        }
    }
}

@Composable
private fun Plot(report: PeriodReport, series: ReportSeries, tint: Color, selected: Int?, open:(Int)->Unit, choose: (Int) -> Unit) {
    val n = report.days.size
    val weight = series.measure == Measure.WEIGHT
    val grid = Mist
    val line = Snow
    val base = Panel
    val trend = if(Mono)Mist else Mint
    val values = series.values
    val range = values.filterNotNull() + series.targets.filterNotNull() + if (weight) report.weightTrend.filterNotNull() else emptyList()
    val low = if (weight) (range.min() - 0.2).coerceAtLeast(0.0) else 0.0
    val high = if (weight) range.max() + 0.2 else maxOf(range.max(), series.targets.filterNotNull().maxOrNull() ?: 0.0, 1.0) * 1.08
    var animate by remember(report.end,n,series.measure) {mutableStateOf(false)}
    LaunchedEffect(report.end,n,series.measure) {animate=true}
    val reveal by androidx.compose.animation.core.animateFloatAsState(if(animate) 1f else 0f,
        androidx.compose.animation.core.tween(340),label="Chart reveal")
    val onChoose by rememberUpdatedState(choose)
    fun inspect(x: Float, width: Int) {
        onChoose((x * n / width.coerceAtLeast(1)).toInt().coerceIn(0, n - 1))
    }
    Row(Modifier.fillMaxWidth().padding(top = 7.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Canvas(Modifier.fillMaxWidth().height(137.dp)
                .pointerInput(n) { detectTapGestures { inspect(it.x, size.width) } }
                .pointerInput(n) {
                    detectHorizontalDragGestures(onDragStart = { inspect(it.x, size.width) }) { change, _ ->
                        inspect(change.position.x, size.width)
                    }
                }
                .semantics {
                    contentDescription = "Daily ${series.measure.label.lowercase()} chart"
                    val mark=selected ?: series.logged.last()
                    stateDescription=report.days[mark].date.fmt("d MMM yyyy")+", "+
                        (values[mark]?.let(series.measure::format) ?: report.days[mark].total.partialLabel(series.measure.ordinal) ?: "No reading")+
                        (if(weight && report.weightTrend[mark]!=null)", 7-day average "+series.measure.format(report.weightTrend[mark]!!) else "")
                    chartActions(n-1,mark,selected!=null,onChoose,open)
                }) {
                val step = size.width / n
                val pad = 5.dp.toPx()
                val bottom = size.height - pad
                fun x(i: Int) = (i + .5f) * step
                fun y(value: Double) = bottom - ((value - low) / (high - low)).toFloat() * (bottom - pad)
                fun rule(at: Float, shade: Color, dash: Boolean = false) {
                    drawLine(shade, Offset(0f, at), Offset(size.width, at), (if (dash) 1.dp else 0.7.dp).toPx(),
                        pathEffect = if (dash) PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())) else null)
                }
                repeat(4) { rule(pad + it * (bottom - pad) / 3, grid.copy(alpha = .14f)) }
                if (selected != null) {
                    drawLine(tint.copy(alpha = .56f), Offset(x(selected), 0f),
                        Offset(x(selected), bottom), 1.5.dp.toPx())
                }
                if(weight && series.goal!=null)rule(y(series.goal),line,true)
                if (weight) {
                    var last: Offset? = null
                    var previous = -1
                    for (i in series.logged) {
                        val point = Offset(x(i), y(report.weightTrend[i]!!))
                        // A week can include older observations, but the plot never bridges a missing date.
                        if (last != null && i - previous == 1)
                            drawLine(trend, last, point, 2.5.dp.toPx(), StrokeCap.Round)
                        drawCircle(trend, 2.2.dp.toPx(), point)
                        last = point
                        previous = i
                    }
                    for (i in series.logged) {
                        val point = Offset(x(i), y(values[i]!!))
                        val radius = (if (selected == i) 4.5.dp else if (n > 30) 1.8.dp else 3.3.dp).toPx()
                        drawCircle(base, radius + 1.4.dp.toPx(), point)
                        drawCircle(tint, radius, point)
                    }
                } else {
                    val bar = minOf(step * (if (n > 30) .76f else .68f), 36.dp.toPx())
                    val gradient = Brush.verticalGradient(listOf(tint, tint.copy(alpha = .62f)))
                    for ((i, v) in values.withIndex()) {
                        if(v==null)continue
                        val height = maxOf(3.dp.toPx(), (bottom - y(v))*reveal)
                        val start = Offset(x(i) - bar / 2, bottom - height)
                        val radius = CornerRadius(minOf(bar / 2, 8.dp.toPx()))
                        drawRoundRect(gradient, start, Size(bar, height), radius,
                            alpha = if (selected == null || selected == i) 1f else .55f)
                    }
                    if(series.goal!=null) rule(y(series.goal),line,true)
                    else series.targets.forEachIndexed { i, value ->
                        if(value!=null) {
                            val width=step*.8f
                            drawLine(line,Offset(x(i)-width/2,y(value)),Offset(x(i)+width/2,y(value)),1.4.dp.toPx())
                        }
                    }
                }
                if (selected != null) {
                    drawCircle(line, minOf(step / 2, 3.dp.toPx()), Offset(x(selected), bottom))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                val labels = if (n <= 7) report.days.indices.toList() else List(5) { it * (n - 1) / 4 }
                labels.forEach { i ->
                    Box(if (n <= 7) Modifier.weight(1f) else Modifier, contentAlignment = Alignment.Center) {
                        Note(report.days[i].date.fmt(if (n <= 7) "EEE" else "d MMM"),
                            color = if (selected == i) tint else Mist, size = 11)
                    }
                }
            }
        }
        if (weight) {
            Column(Modifier.padding(start = 8.dp).height(137.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Note(high.display(2), size = 11)
                Note(low.display(2), size = 11)
            }
        }
    }
}
