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
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.*
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.drawscope.DrawScope

@Composable fun metricTint(t:Trace)=when(t.code) {
    1->Mint;2->Blue;3->Peach;4->Blue;5->Peach;6->Mint;7->Pink;8->Mint;else->Accent
}
@Composable private fun comparisonTint(t:Trace)=when {
    Mono->Mist
    t.code in listOf(1,6,8)->Peach
    else->Mint
}
private fun DrawScope.graphPath(values:List<Double?>,tint:Color,scale:Scale,secondary:Boolean=false,spark:Boolean=false) {
    val dy=if(spark)1.dp.toPx() else 5.dp.toPx()
    val dx=if(spark)1.dp.toPx() else 4.dp.toPx()
    val step=(size.width-2*dx)/maxOf(1,values.size-1)
    fun point(i:Int,y:Double)=Offset(if(values.size>1)dx+step*i else center.x,dy+(size.height-2*dy)*scale.pos(y))
    val line=Path()
    val fill=Path()
    val dots=mutableListOf<Offset>()
    var last:Offset?=null
    var count=0
    fun endRun() {
        val p=last ?: return
        if(count==1)dots.add(p)
        fill.lineTo(p.x,size.height)
        fill.close()
        count=0
        last=null
    }
    for((i,v) in values.withIndex()) {
        if(v==null){endRun();continue}
        val p=point(i,v)
        if(last==null) {
            line.moveTo(p.x,p.y)
            fill.moveTo(p.x,size.height)
        } else line.lineTo(p.x,p.y)
        fill.lineTo(p.x,p.y)
        last=p;count++
        if(!secondary && !spark && values.size<=14)dots.add(p)
    }
    endRun()
    if(!secondary)drawPath(fill,Brush.verticalGradient(listOf(tint.copy(alpha=if(spark).19f else .28f),tint.copy(alpha=0f))))
    val dash=if(secondary)PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(),4.dp.toPx())) else null
    val stroke=if(spark)1.55f else if(secondary)1.6f else 2.55f
    drawPath(line,tint,style=Stroke(stroke.dp.toPx(),cap=StrokeCap.Round,join=StrokeJoin.Round,pathEffect=dash))
    dots.forEach {drawCircle(tint,(if(spark)1.6f else 3.0f).dp.toPx(),it)}
}

@Composable fun Spark(values:List<Double?>,tint:Color) {
    val scale=remember(values){plotScale(values,2)}
    Canvas(Modifier.fillMaxWidth().height(26.dp)) {graphPath(values,tint,scale,spark=true)}
}

internal fun SemanticsPropertyReceiver.chartActions(
    last:Int,mark:Int,selected:Boolean,choose:(Int)->Unit,open:(Int)->Unit
) {
    if(last>0) {
        progressBarRangeInfo=ProgressBarRangeInfo(mark.toFloat(),0f..last.toFloat(),last-1)
        setProgress {v->choose(v.roundToInt().coerceIn(0,last));true}
    }
    customActions=buildList {
        if(mark>0)add(CustomAccessibilityAction("Previous day"){choose(mark-1);true})
        if(mark<last)add(CustomAccessibilityAction("Next day"){choose(mark+1);true})
        if(selected)add(CustomAccessibilityAction("Reset selection"){choose(-1);true})
        add(CustomAccessibilityAction("Open diary date"){open(mark);true})
    }
}

internal fun Nutrition?.partialLabel(i:Int):String? =
    if(i in 1..3 && status(i)=="partial")"Partial · "+this!!.amountText(i," g") else null

@Composable fun ChartPlot(c:Contrast,line:List<Double?>,comparison:List<Double?>,highlight:Int,open:(Int)->Unit,set:(Int)->Unit) {
    val scale=remember(line,comparison){plotScale(line+comparison,c.t.digits)}
    val tint=metricTint(c.t)
    val other=comparisonTint(c.t)
    val grid=Mist
    val dates=c.a.days
    val label=if(c.a.span.size>170)"MMM yy" else "d MMM"
    val mark=highlight.takeIf {it in line.indices} ?: c.active.lastOrNull() ?: 0
    Row(Modifier.fillMaxWidth().height(152.dp)) {
        Column(Modifier.weight(1f)) {
            Canvas(Modifier.fillMaxWidth().weight(1f)
                .semantics {
                    contentDescription=c.t.label+" history"
                    val raw=dates[mark].n.partialLabel(c.t.code) ?: c.now[mark]?.let {c.t.fmt(it)} ?: "No reading"
                    stateDescription=dates[mark].date.fmt("d MMM yyyy")+", "+raw+
                        (if(line===c.currentRoll && line[mark]!=null)", 7-day average "+c.t.fmt(line[mark]) else "")+
                        (if(comparison===c.goals && c.goals[mark]!=null)", goal "+c.t.fmt(c.goals[mark]) else "")
                    chartActions(line.lastIndex,mark,highlight>=0,set,open)
                }.pointerInput(line.size) {
                    fun locate(px:Float):Int {
                        val pad=4.dp.toPx()
                        return (((px-pad)/(size.width-2*pad))*line.lastIndex).roundToInt().coerceIn(line.indices)
                    }
                    awaitEachGesture {
                        val down=awaitFirstDown(false)
                        var dragging=false
                        val moved=awaitHorizontalTouchSlopOrCancellation(down.id){p,_->
                            p.consume();dragging=true;set(locate(p.position.x))
                        }
                        if(moved!=null)horizontalDrag(moved.id){p->p.consume();set(locate(p.position.x))}
                        else if(!dragging && currentEvent.changes.none {it.isConsumed || it.pressed})set(locate(down.position.x))
                    }
                }) {
                val dy=5.dp.toPx()
                for(i in 0..2) {
                    val y=dy+(size.height-2*dy)*i/2
                    drawLine(grid.copy(alpha=.18f),Offset(0f,y),Offset(size.width,y),1.dp.toPx())
                }
                if(comparison.isNotEmpty())graphPath(comparison,other.copy(alpha=.84f),scale,true)
                graphPath(line,tint,scale)
                val idx=mark
                if(idx>=0) {
                    val x=if(line.size==1)center.x else 4.dp.toPx()+(size.width-8.dp.toPx())*idx/line.lastIndex
                    if(highlight>=0)drawLine(grid.copy(alpha=.65f),Offset(x,0f),Offset(x,size.height),1.dp.toPx())
                    line[idx]?.let {
                        val center=Offset(x,dy+(size.height-2*dy)*scale.pos(it))
                        drawCircle(tint.copy(alpha=.26f),7.dp.toPx(),center)
                        drawCircle(tint,3.6.dp.toPx(),center)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top=5.dp),horizontalArrangement=Arrangement.SpaceBetween) {
                val indexes=when {
                    dates.size==1 -> listOf(0)
                    dates.size<5->listOf(0,dates.lastIndex)
                    else->listOf(0,dates.lastIndex/3,2*dates.lastIndex/3,dates.lastIndex)
                }
                for(i in indexes) Text(dates[i].date.fmt(label),color=Mist,fontSize=10.sp,maxLines=1)
            }
        }
        Column(Modifier.fillMaxHeight().padding(start=8.dp,bottom=18.dp),verticalArrangement=Arrangement.SpaceBetween,horizontalAlignment=Alignment.End) {
            listOf(scale.top,scale.mid,scale.bottom).forEach {v->
                Text(v.display(scale.precision),fontSize=11.sp,color=Mist,maxLines=1)
            }
        }
    }
}

@Composable fun PlotLegend(t:Trace,first:String,second:String?) {
    val color=metricTint(t)
    val alt=comparisonTint(t)
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        Spacer(Modifier.size(8.dp).background(color,CircleShape))
        Text(first,color=Mist,fontSize=12.sp)
        if(second!=null) {
            Spacer(Modifier.width(4.dp))
            Canvas(Modifier.size(17.dp,8.dp)){
                drawLine(alt,Offset(0f,center.y),Offset(size.width,center.y),2.dp.toPx(),
                    pathEffect=PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(),3.dp.toPx())))
            }
            Text(second,color=Mist,fontSize=12.sp,modifier=Modifier.weight(1f))
        }
    }
}

@Composable fun TrendHero(vm:DiaryModel,c:Contrast,chooseMetric:(()->Unit)?=null,title:String=c.t.label) {
    var focus by rememberSaveable(c.a.span,c.t,c.completeOnly){mutableIntStateOf(-1)}
    var mode by rememberSaveable(c.t,c.a.span){mutableIntStateOf(if(c.now.size>=14 && c.active.size>=5)1 else 0)}
    val tint=metricTint(c.t)
    val smoothed=mode==1
    val line=if(smoothed)c.currentRoll else c.now
    val versusGoal=mode==2 && c.goals.any {it!=null}
    val baseline=when {
        versusGoal->c.goals
        c.prior==null->emptyList()
        !c.same->List(line.size){c.prior}
        smoothed->c.pastRoll
        else->c.past
    }
    val legend=when {
        versusGoal->"Target"
        c.prior==null->null
        !c.same->"Comparison average"
        else->"Comparison"
    }
    fun open(index:Int){vm.nav.day=c.a.days[index].date;vm.nav.tab=0;vm.nav.close()}
    val selected=focus in line.indices
    val coverage=when {
        c.t.code in 1..3->c.a.food.map {it.n!!}.coverage(c.t.code)
        c.t.code==6->"${c.active.size}/${c.a.food.size} food days with a value"
        c.t.code==8->"${c.active.size} scheduled days through today"
        else->"${c.active.size}/${line.size} days"
    }
    val currentLabel=when {
        c.completeOnly && c.t.dietary->"Completed only"
        else->"Current"
    }
    val tag=when {
        selected -> c.a.days[focus].date.fmt("EEE, d MMM yyyy")
        versusGoal && c.paired.isNotEmpty() && c.paired.size!=c.active.size -> "Avg on goal days"
        else -> if(c.t.code==5)"Weigh-in average" else "Daily average"
    }
    val reading=when {
        selected -> line[focus]
        versusGoal && c.paired.isNotEmpty()->c.paired.map {c.now[it]!!}.average()
        else -> c.avg
    }
    val reference=when {
        selected && versusGoal->c.goals[focus]
        selected && c.same->baseline.getOrNull(focus)
        versusGoal->c.goalAvg
        else->c.prior
    }
    val delta=if(reading==null || reference==null)null else if(!selected && versusGoal)c.goalGap else reading-reference
    val base=Panel
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(25.dp))
        .background(Brush.verticalGradient(listOf(tint.copy(alpha=.115f).compositeOver(base),base)))
        .padding(horizontal=16.dp,vertical=14.dp),verticalArrangement=Arrangement.spacedBy(9.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Row(Modifier.weight(1f).then(if(chooseMetric!=null)Modifier.clip(RoundedCornerShape(10.dp)).clickable(
                onClickLabel="Choose metric",onClick=chooseMetric).semantics {contentDescription="Choose metric"} else Modifier)
                .heightIn(min=38.dp),verticalAlignment=Alignment.CenterVertically) {
                Title(title,19,modifier=Modifier.weight(1f,false))
                if(chooseMetric!=null)Glyph("down",tint,16,Modifier.padding(start=5.dp))
            }
            if(c.avg!=null) {
                val labels=buildList {
                    add("Daily")
                    if(c.now.size>=7)add("7d avg")
                    if(c.goals.any {it!=null})add("Target")
                }
                if(labels.size>1) Row(Modifier.clip(RoundedCornerShape(14.dp)).background(Night.copy(alpha=.58f)).padding(3.dp)) {
                    for(name in labels) {
                        val index=when(name){"Daily"->0;"7d avg"->1;else->2}
                        val active=mode==index
                        Box(Modifier.height(32.dp).clip(RoundedCornerShape(11.dp)).background(if(active)tint else Color.Transparent)
                            .clickable {mode=index;focus=-1}.semantics {this.selected=active}.padding(horizontal=9.dp),
                            contentAlignment=Alignment.Center){Text(name,fontSize=12.sp,fontWeight=FontWeight.Medium,color=if(active)Ink else Mist)}
                    }
                }
            }
        }
        if(c.avg==null) {
            Title("No readings yet",24)
            Note(if(c.completeOnly && c.t.dietary)"No readings on completed days in this period. Switch to all logs or mark a day complete in the diary."
                else "Choose a different period or log "+c.t.label.lowercase()+" in your diary.")
            TextButton({open(c.a.days.lastIndex)}){Text("Open diary")}
        } else {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tag,color=Mist,fontSize=12.sp)
                    Row(verticalAlignment=Alignment.Bottom) {
                        Text(reading?.display(c.t.digits) ?: "—",fontFamily=Display,fontWeight=FontWeight.Bold,color=Snow,
                            autoSize=TextAutoSize.StepBased(18.sp,38.sp),maxLines=1,modifier=Modifier.weight(1f,false))
                        Text(" "+c.t.unit,color=Mist,fontSize=14.sp,modifier=Modifier.padding(bottom=6.dp))
                    }
                }
                Column(Modifier.weight(1f),horizontalAlignment=Alignment.End) {
                    if(delta!=null) {
                        Text(c.t.signed(delta),color=tint,fontSize=16.sp,fontWeight=FontWeight.SemiBold,
                            modifier=Modifier.clip(RoundedCornerShape(10.dp)).background(tint.copy(alpha=.13f)).padding(horizontal=10.dp,vertical=4.dp))
                        val ref=when {
                            versusGoal->"vs goal "
                            selected && c.same->"vs "+c.p.days[focus].date.fmt("d MMM yy")+" · "
                            else->"vs avg "
                        }
                        Note(ref+c.t.fmt(reference),size=12)
                    } else Note(when {
                        reading==null && selected->c.a.days[focus].n.partialLabel(c.t.code)
                            ?: if(c.t.dietary && c.a.days[focus].excluded)"Open day excluded" else "No reading"
                        versusGoal->"No paired goal"
                        else->"No comparison"
                    },size=12)
                }
            }
            ChartPlot(c,line,baseline,focus,::open){focus=it}
            PlotLegend(c.t,when {smoothed->"7-day average";c.t.code==5->"Weigh-in";else->"Daily"},legend)
            if(selected) Row(verticalAlignment=Alignment.CenterVertically) {
                TextButton({focus=-1}){Text("Reset")}
                if(smoothed) Note("Raw · "+c.t.fmt(c.now[focus]),Modifier.weight(1f),size=12)
                else Spacer(Modifier.weight(1f))
                TextButton({open(focus)}){Text("Open day")}
            }
            if(smoothed && c.t.code==5)
                Note("Trailing week on weigh-in dates. May include earlier readings. The period average uses raw weights in range.",size=12)
            Note("$currentLabel · $coverage",size=12)
            if(versusGoal)Note("Goal comparison · "+c.paired.size.daysLabel()+" with a reading and goal",size=12)
            else {
                val note=c.a.span.comparisonNote(c.p.span)
                Note("vs "+c.p.span.shortLabel()+" · ${c.base.size}/${c.past.size} days"+
                    (if(note.isEmpty())"" else " · "+note),size=12)
            }
        }
        if(c.avg==null)Note("$currentLabel · $coverage",size=12)
    }
}

@Composable fun LinePlot(vm:DiaryModel,a:DeepReport,name:String) {
    val other=LocalComparison.current ?: return
    val t=remember(name,a.b){traces(a.b).firstOrNull {it.label==name || (name=="Daily calories" && it.code==0) ||
        (name=="Daily water" && it.code==4) || (name=="Supplement completion" && it.code==8)}
        ?: Trace(name,"cm",1,7,name)}
    val c=remember(a,other,t){Contrast(a,other,t)}
    TrendHero(vm,c,title=name)
}
val LocalComparison=staticCompositionLocalOf<DeepReport?> {null}
