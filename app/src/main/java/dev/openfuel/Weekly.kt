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

import android.app.DatePickerDialog
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.drawscope.Stroke
import java.time.ZoneId

@Composable fun WeeklyView(book:Book,initial:LocalDate,today:LocalDate,close:()->Unit,completeOnly:Boolean=false,open:(LocalDate)->Unit) {
    var a by rememberSaveable {mutableStateOf(initial.monday().toEpochDay())}
    var b by rememberSaveable {mutableStateOf(maxOf(initial.monday().minusDays(7),earliestDay).toEpochDay())}
    val first = remember(book,a){book.week(LocalDate.ofEpochDay(a))}
    val second = remember(book,b){book.week(LocalDate.ofEpochDay(b))}
    var pickFirst by rememberSaveable {mutableStateOf<Boolean?>(null)}
    pickFirst?.let { choosingA ->
        val current=if(choosingA) first else second
        val update:(LocalDate)->Unit={date ->
            if(choosingA) a=date.monday().toEpochDay() else b=date.monday().toEpochDay()
            pickFirst=null
        }
        val context=LocalContext.current
        DisposableEffect(choosingA) {
            val dialog=DatePickerDialog(context,{ _,y,m,d -> update(LocalDate.of(y,m+1,d)) },
                current.start.year,current.start.monthValue-1,current.start.dayOfMonth)
            dialog.datePicker.minDate=earliestDay.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            dialog.datePicker.maxDate=LocalDate.of(2200,12,31).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            dialog.setOnDismissListener {pickFirst=null}
            dialog.show()
            onDispose {dialog.setOnDismissListener(null);dialog.dismiss()}
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=18.dp)
        .padding(top=12.dp,bottom=28.dp),verticalArrangement=Arrangement.spacedBy(13.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            RoundButton("back","Back to trends",Snow,Panel,close)
            Title("Weekly summary",23,modifier=Modifier.padding(start=8.dp))
        }
        Row(horizontalArrangement=Arrangement.spacedBy(9.dp)) {
            for((i,w) in listOf(first,second).withIndex()) {
                Column(Modifier.weight(1f).panel(17).clickable {pickFirst=i==0}.padding(13.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Note(if(i==0)"Week A" else "Week B",Modifier.weight(1f),if(i==0) Accent else Mist,size=13)
                        Glyph("calendar",Accent,16)
                    }
                    Title(w.start.fmt("d MMM yy")+" – "+w.end.fmt("d MMM"),15)
                }
            }
        }
        Note(foodMode(completeOnly),color=Accent,size=13)
        if(!completeOnly)WeekCard(first,false,today) {pickFirst=true}
        else Note("Weekly budgets include open days. Switch to all food days to see the budget.",size=12)
        Column(Modifier.fillMaxWidth().panel().padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Title("Daily averages",19)
            Note("Averages use logged days with a full value for that nutrient.",size=13)
            Row {
                Note("Logged",Modifier.weight(1.15f))
                Note("A  ·  ${first.count}/7",Modifier.weight(1f),Accent)
                Note("B  ·  ${second.count}/7",Modifier.weight(1f))
            }
            Measure.entries.take(4).forEach { m ->
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(m.label,Modifier.weight(1.15f),fontSize=14.sp)
                    for ((i,w) in listOf(first,second).withIndex()) {
                        Column(Modifier.weight(1f)) {
                            Text(w.average?.let { m.foodValue(it) }?.let(m::format) ?: "—",
                                color=if(i==0) Accent else Mist,autoSize=TextAutoSize.StepBased(10.sp,15.sp),maxLines=1)
                            Note(w.daily.count {it!=null && m.foodValue(it)!=null}.daysLabel(),size=11)
                        }
                    }
                }
            }
            HorizontalDivider(color=Raised)
            Title("Goal consistency",18)
            Note("Completed days within 10% of their calorie target. Days without a target are excluded.",size=13)
            Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                for ((i,w) in listOf(first,second).withIndex()) {
                    val value=if(w.eligible.isEmpty()) "—" else "${w.within} of ${w.eligible.size}"
                    Title((if(i==0) "A   " else "B   ")+value,18,if(i==0) Accent else Mist,Modifier.weight(1f))
                }
            }
        }
        Donut(first.total)
        Title("Week A  ·  Daily logs",20)
        first.daily.forEachIndexed { i,n ->
            val date=first.start.plusDays(i.toLong())
            if(date.year in 1900..2200) Row(Modifier.fillMaxWidth().panel(16).clickable {open(date)}.padding(14.dp),
                verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(date.fmt("EEE, d MMM"))
                    Note(if(first.completed[i]) "Complete" else if(n==null) "No food" else "In progress",size=12)
                }
                val goal=first.targets[i].kcal
                Text((n?.kcal?.display(0) ?: "—") + (if(goal>0) " / "+goal.display(0) else "") + " kcal",color=Accent,fontSize=14.sp)
                Glyph("next",Mist,16,Modifier.padding(start=8.dp))
            }
        }
    }
}

fun Nutrition.macroEnergy() = listOf(protein*4,carbs*4,fat*9)

@Composable private fun Donut(n:Nutrition) {
    val energy=n.macroEnergy()
    val total=energy.sum()
    val colors=if(Mono) listOf(Accent,Mist,lerp(Mist,Panel,.48f)) else listOf(Mint,Blue,Peach)
    val track=Raised
    Column(Modifier.fillMaxWidth().panel().padding(17.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Title("Week A  ·  Macro split",19)
        if(n.missing!=0 || n.partial!=0)Note("Split uses only recorded grams. Some values are missing.",size=12)
        if(total<=0) Note("Log protein, carbs or fat to see the split.")
        else {
            var ready by remember(n) { mutableStateOf(false) }
            LaunchedEffect(n) {ready=true}
            val amount by animateFloatAsState(if(ready) 1f else 0f,tween(410),label="Macro split")
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(19.dp)) {
                Box(Modifier.size(112.dp),contentAlignment=Alignment.Center) {
                    Canvas(Modifier.fillMaxSize().padding(9.dp)) {
                        val stroke=Stroke(15.dp.toPx())
                        drawCircle(track,style=stroke)
                        var start=-90f
                        energy.forEachIndexed { i,kcal ->
                            val sweep=(360*kcal/total).toFloat()
                            if(sweep>0) drawArc(colors[i],start,amount*(sweep-minOf(sweep*.1f,2f)),false,style=stroke)
                            start+=sweep
                        }
                    }
                    Glyph("flame",Accent,30,cut=Panel)
                }
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(9.dp)) {
                    macroNames.forEachIndexed { i,name ->
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Spacer(Modifier.size(8.dp).background(colors[i],CircleShape))
                            Text(name,Modifier.weight(1f).padding(start=6.dp),fontSize=13.sp)
                            Text((100*energy[i]/total).display(0)+"%",fontWeight=FontWeight.Medium)
                        }
                    }
                }
            }
            Note("Share of energy from logged macros. Manually entered calories can differ.",size=12)
        }
    }
}
