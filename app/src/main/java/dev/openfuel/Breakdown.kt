package dev.openfuel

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlin.math.abs
import androidx.compose.ui.geometry.*
import androidx.compose.ui.text.style.TextOverflow

@Composable fun QuickReadings(a:DeepReport,p:DeepReport,t:Trace,only:Boolean,open:(Trace)->Unit) {
    val measures=remember(a,t){
        val order=listOf(0,1,5,4,2,3).map {coreMeasures[it]}.filter {it!=t}
        order.sortedByDescending {trace->a.days.any {trace.value(it)!=null}}.take(3)
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        for(trace in measures) {
            val tint=metricTint(trace)
            val readings=remember(a,trace,only){a.readings(trace,only)}
            val avg=remember(readings){readings.filterNotNull().mean()}
            val change=remember(p,avg,trace,only){trace.changeLabel(avg,p.readings(trace,only).filterNotNull().mean())}
            Column(Modifier.weight(1f).panel(18).clickable {open(trace)}.padding(horizontal=11.dp,vertical=12.dp),
                verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Text(trace.label+" · "+readings.count {it!=null}+"d",color=Mist,fontSize=12.sp)
                Text(trace.fmt(avg),color=Snow,fontWeight=FontWeight.Bold,fontFamily=Display,maxLines=1,
                    autoSize=TextAutoSize.StepBased(11.sp,18.sp))
                if(avg!=null){
                    Spark(if(readings.size>14)remember(a,trace,readings){a.smoothed(trace,readings)} else readings,tint)
                    Text(if(change=="—")"No baseline" else change,color=tint,fontSize=12.sp)
                } else Note("No readings",size=12)
            }
        }
    }
}

private fun Contrast.headline():Pair<String,String> {
    if(active.isEmpty())return "Nothing logged yet" to "Choose dates with readings to see a comparison."
    val largest=meals.firstOrNull()
    val shift=change
    if(shift==null && largest!=null && avg!=null && avg>0) {
        val share=(largest.current*100/avg).display(0)
        return "${largest.name} supplied $share% of "+t.label.lowercase() to
            t.fmt(largest.current)+" per recorded day. Tap for the food split."
    }
    if(shift!=null && largest!=null && largest.impact.display(t.digits)!="0") {
        val sameDirection=meals.firstOrNull {it.impact*shift>0 && it.impact.display(t.digits)!="0"}
        val pick=if(shift.display(t.digits)=="0")largest else sameDirection ?: largest
        val word=if(pick.impact>0)"rose" else "fell"
        val opposite=meals.firstOrNull {it.impact*pick.impact<0 && it.impact.display(t.digits)!="0"}
        val note=if(opposite==null)direction()+" overall."
            else opposite.name+" moved the other way ("+t.signed(opposite.impact)+"/day)."
        return "${pick.name} $word by "+t.fmt(abs(pick.impact))+"/day" to note
    }
    if(t.code==5 && weeklyTrend!=null) {
        return "Fitted weight trend   "+t.signed(weeklyTrend)+"/week" to "Based on ${active.size} weigh-ins. "+direction()+"."
    }
    if(shift!=null && !t.dietary)return direction() to "The median was "+t.fmt(median)+" across ${active.size} days."
    if(band.size>0) return "${band.near} of ${band.size} days near target" to
        "Completed days within 10% of your ${t.label.lowercase()} goal. ${band.below} below that range and ${band.above} above."
    if(max!=null) {
        val i=max!!
        val article=if(active.size==1)"Only reading" else "Highest "+t.label.lowercase()
        return article+"   ·   "+t.fmt(now[i]) to a.days[i].date.fmt("EEEE, d MMM")+
            if(prior==null)". Choose an earlier range with data to compare." else ". "+direction()+"."
    }
    return direction() to ""
}
@Composable fun Headline(c:Contrast,details:()->Unit) {
    val (title,note)=remember(c){c.headline()}
    val tint=metricTint(c.t)
    Column(Modifier.fillMaxWidth().panel(19).clickable(onClickLabel="View breakdown",onClick=details).padding(horizontal=14.dp,vertical=11.dp),
        verticalArrangement=Arrangement.spacedBy(7.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).background(tint.copy(alpha=.14f),CircleShape),contentAlignment=Alignment.Center){Glyph("Trends",tint,17)}
            Title(title,17,modifier=Modifier.weight(1f).padding(horizontal=10.dp))
            Glyph("next",Mist,16)
        }
        Note(note,size=13)
        HorizontalDivider(color=Raised)
        Row(verticalAlignment=Alignment.CenterVertically) {
            Note(if(c.base.isEmpty())"${c.active.size} of ${c.now.size} days recorded" else "Days used   ${c.active.size}/${c.now.size}  vs  ${c.base.size}/${c.past.size}",Modifier.weight(1f),size=12)
            Text("Breakdown",fontSize=13.sp,color=Accent,fontWeight=FontWeight.Medium)
        }
    }
}

@Composable private fun ComparisonDates(a:DeepReport,p:DeepReport) {
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        for((title,r) in listOf("Current" to a,"Comparison" to p)) {
            Column(Modifier.weight(1f).panel(15).padding(12.dp)) {
                Note(title,color=if(title=="Current")Accent else Mint,size=12)
                Text(r.span.shortLabel(),fontSize=13.sp,fontWeight=FontWeight.Medium)
                Note("${r.food.size}/${r.days.size} food days",size=12)
            }
        }
    }
    a.span.comparisonNote(p.span).takeIf {it.isNotEmpty()}?.let {Note(it,size=12)}
}

@Composable fun ComparisonTable(a:DeepReport,p:DeepReport,only:Boolean,open:(Trace)->Unit) {
    ComparisonDates(a,p)
    var percent by rememberSaveable {mutableStateOf(false)}
    Choices(listOf("Change in units","Change in %"),if(percent)1 else 0){percent=it==1}
    Column(Modifier.fillMaxWidth().panel(20).padding(14.dp)) {
        Row {
            Note("Metric",Modifier.weight(1.27f),size=12)
            Note("Current",Modifier.weight(.91f),size=12)
            Note("Compare",Modifier.weight(.94f),size=12)
            Note("Change",Modifier.weight(.81f),size=12)
        }
        for(t in remember(a){traces(a.b)}) {
            val first=remember(a,t,only){a.readings(t,only).filterNotNull()}
            val second=remember(p,t,only){p.readings(t,only).filterNotNull()}
            val avg=first.mean()
            val old=second.mean()
            val change=when {
                percent->t.changeLabel(avg,old)
                avg==null || old==null->"—"
                else->t.signed(avg-old).removeSuffix(" "+t.unit)
            }
            Row(Modifier.fillMaxWidth().clickable(onClickLabel="Chart "+t.label){open(t)}.padding(vertical=11.dp),
                verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1.27f)) {
                    Text(t.label,fontSize=13.sp,fontWeight=FontWeight.Medium)
                    Note(t.unit,size=11)
                }
                for((v,n) in listOf(avg to first.size,old to second.size).withIndex()) {
                    Column(Modifier.weight(if(v==0).91f else .94f)) {
                        Text(n.first.pretty(precision=t.digits),color=if(v==0)Snow else Mist,fontSize=14.sp)
                        Note("${n.second}d",size=11)
                    }
                }
                Text(change,Modifier.weight(.81f),color=metricTint(t),fontSize=13.sp)
            }
            HorizontalDivider(color=Raised)
        }
    }
    Note("Tap a metric to chart it. Counts show days used. Missing and partial macros are skipped."+
        (if(percent)" Changes use units for zero or a baseline smaller than one display increment." else "")+
        if(only)" Nutrition uses completed days only." else "",size=13)
}

@Composable private fun Movements(rows:List<Movement>,t:Trace,whole:Double?,select:((Movement)->Unit)?=null) {
    val limit=whole?.coerceAtLeast(.000001) ?: rows.maxOfOrNull {abs(it.impact)}?.coerceAtLeast(.000001) ?: 1.0
    val increase=if(whole==null)Mint else metricTint(t)
    val decrease=Peach
    val axis=Mist
    for(r in rows) {
        val color=if(r.impact<0)decrease else increase
        Column(Modifier.fillMaxWidth().then(if(select==null)Modifier else Modifier.clickable {select(r)}).padding(vertical=5.dp),
            verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(r.name,Modifier.weight(1f),fontWeight=FontWeight.Medium,maxLines=2,overflow=TextOverflow.Ellipsis)
                Text(if(whole==null)t.signed(r.delta) else t.fmt(r.current),color=color,fontWeight=FontWeight.SemiBold,fontSize=14.sp)
                if(select!=null)Glyph("next",Mist,14,Modifier.padding(start=6.dp))
            }
            Canvas(Modifier.fillMaxWidth().height(10.dp)) {
                val origin=if(whole==null) center.x else 0f
                val w=((size.width-origin)*r.impact/limit).toFloat()
                drawRoundRect(axis.copy(alpha=.12f),size=Size(size.width,size.height),cornerRadius=CornerRadius(size.height/2))
                drawRoundRect(color,Offset(origin+minOf(0f,w),0f),Size(abs(w),size.height),CornerRadius(size.height/2))
                if(whole==null)drawLine(axis,Offset(center.x,0f),Offset(center.x,size.height),1.dp.toPx())
            }
            if(whole==null)Note(t.fmt(r.previous)+" → "+t.fmt(r.current)+" per day",size=12)
            else if(whole>0)Note((100*r.current/whole).display(1)+"% of recorded "+t.label.lowercase(),size=12)
        }
    }
}

@Composable fun Details(vm:DiaryModel,c:Contrast) {
    val t=c.t
    val a=c.a
    val b=c.p
    ComparisonDates(a,b)
    AnalysisPanel(t.label+" per recorded day") {
        ValueLine("Current   ·   "+c.active.size.daysLabel(),t.fmt(c.avg),metricTint(t))
        ValueLine("Comparison   ·   "+c.base.size.daysLabel(),t.fmt(c.prior))
        ValueLine("Difference",t.signed(c.change))
        if(t.dietary) {
            val unfinished=c.active.count {!a.days[it].completed}
            val earlier=c.base.count {!b.days[it].completed}
            if(c.completeOnly) Note("Completed days only.",size=12)
            else if(unfinished+earlier>0)Note("Unfinished days included   ·   $unfinished current, $earlier previous. Partial logs can lower the average.",size=12)
        }
        if(t.code in 1..3) {
            Note("Current · "+a.food.map {it.n!!}.coverage(t.code),size=12)
            Note("Comparison · "+b.food.map {it.n!!}.coverage(t.code),size=12)
        }
        if(c.weeklyTrend!=null)ValueLine("Fitted trend per week",t.signed(c.weeklyTrend))
        if(c.dailySpread!=null)ValueLine("Mean distance from average",t.fmt(c.dailySpread))
    }
    if(t.dietary && c.meals.isNotEmpty()) {
        var meal by rememberSaveable {mutableIntStateOf(-1)}
        var count by remember {mutableIntStateOf(5)}
        val whole=if(c.prior==null)c.avg else null
        AnalysisPanel(if(whole!=null)"Average by meal" else "Change by meal") {
            Note(if(whole!=null)"Tap a meal to see the foods it includes." else "Left means less per day, right means more. Tap a meal to see which foods changed.",size=13)
            Note("Each meal total is divided by all days with a full reading for this metric, including days without that meal.",size=12)
            Movements(c.meals,t,whole){r->
                val id=a.b.slots.first {it.label==r.name}.id
                meal=if(meal==id)-1 else id
                count=5
            }
        }
        AnalysisPanel(when { meal>=0->a.b.slot(meal).label+" foods";whole!=null->"Average by food";else->"Change by food" }) {
            if(meal>=0) TextButton({meal=-1;count=5}){Text("Show all meals")}
            val rows=remember(c,meal){if(meal<0)c.foods else c.foodsIn(meal)}
            Movements(rows.take(count),t,whole)
            if(rows.size>count)TextButton({count+=10}){Text("More foods")}
            Note("Each food’s total is divided by the same number of recorded days as the overall average. Food names are grouped without regard to case.",size=12)
        }
    }
    if(c.band.size>0 && t.dietary)AnalysisPanel("Target consistency") {
        val k=c.band
        val colors=listOf(Peach,Mint,Blue)
        val counts=listOf(k.below,k.near,k.above)
        Row(Modifier.fillMaxWidth().height(11.dp).clip(CircleShape),horizontalArrangement=Arrangement.spacedBy(3.dp)){
            counts.forEachIndexed {i,n->if(n>0)Spacer(Modifier.weight(n.toFloat()).fillMaxHeight().background(colors[i]))}
        }
        listOf("Below range","Within 10%","Above range").forEachIndexed {i,s->
            ValueLine(s,"${counts[i]} / ${k.size}",colors[i])
        }
        Note("Uses completed days with a goal.",size=12)
    }
    if(c.active.isNotEmpty()) {
        AnalysisPanel("Day of the week") {
            Note("Current vs comparison   ·   "+t.unit+"/day",size=12)
            for(i in 1..7) {
                val (v,n)=c.byWeekday(i)
                val prev=c.byWeekday(i,true)
                val name=java.time.DayOfWeek.of(i).getDisplayName(java.time.format.TextStyle.SHORT,java.util.Locale.ENGLISH)
                ValueLine("$name  ·  $n vs ${prev.second} days",v.pretty(precision=t.digits)+"  /  "+prev.first.pretty(precision=t.digits))
            }
        }
        AnalysisPanel("Daily readings") {
            val focus=remember(c){c.active.sortedByDescending {i->abs(c.now[i]!!-c.avg!!)}}
            var expanded by remember {mutableIntStateOf(5)}
            Note("Farthest from the average first. Tap a date to inspect your diary.",size=12)
            for(i in focus.take(expanded)) {
                val d=a.days[i].date
                Row(Modifier.fillMaxWidth().clickable {vm.nav.day=d;vm.nav.tab=0;vm.nav.close()}.padding(vertical=10.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Text(d.fmt("EEE d MMM yy"),Modifier.weight(1f),fontSize=14.sp)
                    Text(t.fmt(c.now[i]),fontWeight=FontWeight.Bold)
                    Glyph("next",Mist,16,Modifier.padding(start=8.dp))
                }
            }
            if(expanded<focus.size)TextButton({expanded+=14}){Text("More dates")}
        }
    }
}
