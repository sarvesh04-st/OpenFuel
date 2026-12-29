package dev.openfuel

import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.time.LocalDate
import kotlin.math.abs

@Composable fun CheckIn(vm:DiaryModel,book:Book,compact:Boolean,separate:Boolean) {
    val nav=vm.nav
    val day=nav.day
    val stats=book.stats(day)
    val pulse=feedback()
    val glass=currentLook.glass
    if(!compact) {
        SectionTitle(if(separate) "Water" else "Daily check-in")
        Spacer(Modifier.height(12.dp))
    }
    Row(Modifier.fillMaxWidth().panel().padding(horizontal=9.dp,vertical=if(compact) 3.dp else 10.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Row(Modifier.weight(1f).clickable { nav.metrics=true }.padding(7.dp),verticalAlignment=Alignment.CenterVertically) {
            Glyph("water",Blue,22)
            Column(Modifier.padding(start=9.dp)) {
                if(!compact) Note(if(separate) "Glass  ·  $glass ml" else "Water",size=13)
                Title("${stats.water} ml",17)
            }
        }
        RoundButton("add","Add $glass ml",Blue) {
            if (stats.water<=99999-glass) vm.update(book.record(day,stats.copy(water=stats.water+glass)),"Water added") { pulse(false) }
            else vm.message="Water exceeds the daily field limit."
        }
        if(!separate) {
            VerticalDivider(Modifier.padding(horizontal=6.dp).height(35.dp),color=Raised)
            Box(Modifier.weight(1.15f)) { WeightCard(nav,stats,compact,false) }
        }
    }
}

@Composable fun WeightCard(nav:Navigation,stats:Metrics,compact:Boolean,separate:Boolean=true) {
    Row(Modifier.fillMaxWidth().then(if(separate) Modifier.panel() else Modifier)
        .clickable {nav.metrics=true}.padding(if(separate) 15.dp else 7.dp),verticalAlignment=Alignment.CenterVertically) {
        Glyph("weight",Peach,22)
        Column(Modifier.padding(start=9.dp)) {
            if(!compact) Note("Weight",size=13)
            Title(if(stats.weight==0.0) "Add kg" else stats.weight.display(2)+" kg",17)
        }
    }
}

@Composable fun StreakCard(book:Book,today:LocalDate,compact:Boolean) {
    val streaks=remember(book.entries,today){ReportIndex(book).streaks(today)}
    Row(Modifier.fillMaxWidth().panel().padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
        Glyph("flame",Accent,25,cut=Panel)
        Title("${streaks.current}-day streak",18,modifier=Modifier.weight(1f).padding(start=10.dp))
        if(!compact) Note("Best  ·  ${streaks.best}",color=Accent)
    }
}

@Composable fun NotesCard(nav:Navigation,info:DayInfo,compact:Boolean) {
    Column(Modifier.fillMaxWidth().panel().clickable {nav.journal=true}.padding(16.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            SectionTitle("Daily notes",Modifier.weight(1f))
            Glyph("edit",Accent,17)
        }
        Text(info.note.ifBlank {"Add a note"},Modifier.padding(top=4.dp),color=Mist,maxLines=if(compact)1 else 5,
            overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis,fontSize=14.sp)
    }
}

@Composable fun WeekCard(week:WeekSummary,compact:Boolean,today:java.time.LocalDate,click:()->Unit) {
    Column(Modifier.fillMaxWidth().panel().clickable(onClick=click).padding(17.dp),verticalArrangement=Arrangement.spacedBy(9.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            SectionTitle("Weekly budget",Modifier.weight(1f))
            Note(week.start.fmt("d MMM")+" – "+week.end.fmt("d MMM"),size=12)
        }
        val limit=week.budget
        Title(if(limit==null)week.total.kcal.energy()+" kcal logged" else week.budgetText(week.bank(today)?.days==0),24,Accent)
        if(limit!=null) {
            Box(Modifier.fillMaxWidth().height(7.dp).clip(CircleShape).background(Raised)) {
                Spacer(Modifier.fillMaxHeight().fillMaxWidth((week.total.kcal/limit).coerceIn(0.0,1.0).toFloat()).background(Accent))
            }
            Note(week.total.kcal.display(0)+" of "+limit.display(0)+" kcal",size=13)
        } else Note("Set a weekly budget in Daily goals.",size=13)
        if(!compact) {
            val peak=maxOf(week.daily.maxOf { it?.kcal ?: 0.0 },week.targets.maxOf {it.kcal},1.0)
            Row(horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                week.daily.forEachIndexed { i,day ->
                    Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally) {
                        Box(Modifier.fillMaxWidth().height(60.dp),contentAlignment=Alignment.BottomCenter) {
                            val fraction by motionFraction(((day?.kcal?:0.0)/peak).toFloat(),300,"Week")
                            Spacer(Modifier.fillMaxWidth(.8f).height(maxOf(3f,fraction*58).dp)
                                .background(if(day==null) Raised else if(week.completed[i]) Mint else Accent,RoundedCornerShape(6.dp)))
                        }
                        Note(week.start.plusDays(i.toLong()).fmt("EEE"),size=11)
                    }
                }
            }
        }
    }
}

@Composable fun Shortcuts(vm:DiaryModel,book:Book,compact:Boolean) {
    val day=vm.nav.day
    var meal by rememberSaveable {mutableIntStateOf(mealNow())}
    val pulse=feedback()
    val options=remember(book,meal,day) {
        (book.sortedFoods().filter {it.id in book.favourites}+book.suggestions(meal,day))
            .distinctBy { it.identity() }
    }
    Column(verticalArrangement=Arrangement.spacedBy(9.dp)) {
        SectionTitle("Food shortcuts")
        MealChoices(book,meal) {meal=it}
        if(options.isEmpty()) Note("Star a saved food or log something for this meal to add shortcuts.",size=13)
        else androidx.compose.foundation.lazy.LazyRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            items(options.size) { i ->
                val f=options[i]
                val entry=Entry(day,meal,f,book.lastPortion(f))
                Column(Modifier.widthIn(max=195.dp).panel(17).clickable {
                    vm.commitBatch(book,listOf(entry),"Added "+f.name,pulse)
                }.semantics {contentDescription="Quick log "+f.name}.padding(13.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Glyph(if(f.id in book.favourites)"pinned" else "add",Accent,15)
                        Text(f.name,Modifier.padding(start=6.dp),maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                    Note(entry.portion + if(compact) "" else "  ·  "+entry.total.kcal.display(0)+" kcal",size=12)
                }
            }
        }
    }
}
