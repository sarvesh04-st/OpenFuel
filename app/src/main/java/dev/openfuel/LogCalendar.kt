package dev.openfuel

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun LogCalendar(index: ReportIndex, initial: LocalDate, today: LocalDate,
                close: () -> Unit, open: (LocalDate) -> Unit, completeOnly:Boolean=false, setEnd: (LocalDate) -> Unit) {
    var focus by rememberSaveable { mutableStateOf(initial.toEpochDay()) }
    val date = LocalDate.ofEpochDay(focus)
    val month = YearMonth.from(date)
    val days = remember(index, month) { (1..month.lengthOfMonth()).map { index.day(month.atDay(it)) } }
    val selected = days[date.dayOfMonth - 1]
    val streaks = remember(index, today) { index.streaks(today) }
    val pad = days.first().date.dayOfWeek.value - 1
    val foodDays = days.count { it.total != null }
    val pulse = feedback()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)
        .padding(top = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundButton("back", "Back to trends", Snow, Panel, close)
            Title("Log calendar", 23, modifier = Modifier.weight(1f).padding(start = 8.dp))
            TextButton({ focus = today.toEpochDay() }) { Text("Today") }
        }
        Note(foodMode(completeOnly)+" · Streaks use the same filter",size=12)
        Row(Modifier.fillMaxWidth().panel().padding(horizontal = 17.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Glyph("flame", Accent, 29, cut = Panel)
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Note("Food streak", size = 13)
                Title(streaks.current.daysLabel(), 22, Accent)
            }
            VerticalDivider(Modifier.height(35.dp), color = Raised)
            Column(Modifier.weight(1f).padding(start = 18.dp)) {
                Note("All-time best", size = 13)
                Title(streaks.best.daysLabel(), 22)
            }
        }
        Column(Modifier.fillMaxWidth().panel(24).padding(horizontal = 12.dp).padding(top = 4.dp, bottom = 15.dp)) {
            DatePager(date.fmt("MMMM yyyy"), "month",
                month > YearMonth.of(1900, 1), month < YearMonth.of(2200, 12),
                { focus = date.minusMonths(1).toEpochDay() },
                { focus = date.plusMonths(1).toEpochDay() })
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                listOf("M","T","W","T","F","S","S").forEach {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Note(it, size = 12) }
                }
            }
            repeat((days.size + pad + 6) / 7) { week ->
                Row(Modifier.fillMaxWidth()) {
                    repeat(7) { col ->
                        val day = days.getOrNull(week * 7 + col - pad)
                        Box(Modifier.weight(1f).heightIn(min = 46.dp), contentAlignment = Alignment.Center) {
                            if (day != null) {
                                CalendarDay(day, day.date == date, day.date == today) {
                                    if (day.date != date) pulse(false)
                                    focus = day.date.toEpochDay()
                                }
                            }
                        }
                    }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 12.dp), color = Raised)
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Indicator(Accent, "Food  ·  " + foodDays.daysLabel())
                Indicator(if (Mono) Accent else Blue, "Check-in", square = true)
            }
        }
        Column(Modifier.fillMaxWidth().panel().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Title(date.fmt("EEE, d MMM yyyy"), 18, modifier = Modifier.weight(1f))
                selected.total?.let { Title(Measure.CALORIES.format(it.kcal), 19, Accent) }
            }
            val total = selected.total
            if (total == null) Note(if(completeOnly)"No completed food log" else "No food logged", size = 13)
            else {
                Note(total.summary(), size = 13)
                if(total.partial!=0 || total.missing!=0)Note("≥ shows a partial total. A dash means missing.",size=12)
            }
            val check = listOf(Measure.WATER, Measure.WEIGHT).mapNotNull { metric ->
                selected.value(metric)?.let { metric.label + "  " + metric.format(it) }
            }
            if (check.isNotEmpty()) Note(check.joinToString("   ·   "), size = 13)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton({ setEnd(date) }, Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) {
                    Text("End range here")
                }
                Button({ open(date) }, Modifier.weight(1f), contentPadding = PaddingValues(8.dp)) {
                    Text("Open diary")
                }
            }
        }
        Note(if(completeOnly)"Mark consecutive days complete to build a streak." else "Log food on consecutive days to build a streak. If you logged yesterday, you have until midnight to keep it going.", size = 13)
    }
}

internal fun Int.daysLabel() = if (this == 1) "1 day" else "$this days"

@Composable
private fun Indicator(tint: Color, label: String, square: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Spacer(Modifier.size(7.dp).background(tint, if (square) RoundedCornerShape(1.dp) else CircleShape))
        Note(label, size = 12)
    }
}

@Composable
private fun CalendarDay(day: ReportDay, active: Boolean, today: Boolean, select: () -> Unit) {
    val food = day.total != null
    val stats = day.metrics != Metrics()
    val shape = RoundedCornerShape(14.dp)
    val fill = when {
        active -> Accent
        food -> Accent.copy(alpha = .14f)
        else -> Color.Transparent
    }
    val text = if (active) Ink else if (food || today) Accent else Snow
    Column(Modifier.fillMaxWidth().padding(1.dp).clip(shape).background(fill)
        .then(if (today && !active) Modifier.border(1.dp, Accent, shape) else Modifier)
        .clickable(role = Role.Button, onClick = select)
        .clearAndSetSemantics {
            contentDescription = day.date.fmt("d MMMM yyyy")
            stateDescription = (if (today) "Today, " else "") +
                (if (food) "Food logged" else "No food shown") + (if (stats) ", check-in" else "")
            selected = active
            role = Role.Button
            onClick { select(); true }
        }.heightIn(min = 44.dp).padding(vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(day.date.dayOfMonth.toString(), fontSize = 15.sp, fontWeight = FontWeight.Medium, color = text)
        Row(Modifier.padding(top = 3.dp).height(5.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (food) Spacer(Modifier.size(5.dp).background(if (active) Ink else Accent, CircleShape))
            if (stats) Spacer(Modifier.size(5.dp).background(if (active) Ink else Blue, RoundedCornerShape(1.dp)))
        }
    }
}
