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

import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.io.File
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.lazy.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.selection.toggleable
import kotlinx.coroutines.*

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex

@Composable fun motionFraction(value:Float,duration:Int,label:String):State<Float> =
    if(currentLook.reduced) rememberUpdatedState(value)
    else animateFloatAsState(value,tween(duration),label=label)

@Composable fun FuelSwitch(checked:Boolean,change:((Boolean)->Unit)?,modifier:Modifier=Modifier,enabled:Boolean=true) {
    val on=Accent
    val off=Raised
    val thumb=Mist
    val fill=Ink
    val reduced=currentLook.reduced
    val target=if(checked) 1f else 0f
    val position=if(reduced) rememberUpdatedState(target) else
        animateFloatAsState(target,tween(112,easing=LinearOutSlowInEasing),label="Switch position")
    val m=if(change==null) modifier else modifier.toggleable(checked,enabled,Role.Switch,onValueChange=change)
    Canvas(m.size(52.dp,48.dp)) {
        val t=position.value
        val h=28.dp.toPx()
        val top=Offset(0f,center.y-h/2)
        val box=Size(size.width,h)
        val r=CornerRadius(h/2)
        // Make the state visible on the first redraw, even before the thumb moves.
        drawRoundRect(lerp(off,on,target*.3f+t*.7f),top,box,r,alpha=if(enabled)1f else .52f)
        drawRoundRect(thumb,top,box,r,alpha=.56f*(1-t),style=Stroke(1.2.dp.toPx()))
        drawCircle(lerp(thumb,fill,t),(8+2*t).dp.toPx(),Offset(h/2+(size.width-h)*t,center.y))
    }
}

@Composable fun EnergyBar(current:Double,target:Double) {
    val scale=if(target>0)(current/target).toFloat().coerceIn(0f,1f) else 0f
    val progress=motionFraction(scale,340,"Calorie bar")
    val color=Ink
    Canvas(Modifier.fillMaxWidth().padding(top=10.dp).height(8.dp).semantics {
        contentDescription="Calorie bar"
        progressBarRangeInfo=ProgressBarRangeInfo(progress.value,0f..1f)
    }.clip(CircleShape)) {
        drawRect(color.copy(alpha=.14f))
        drawRoundRect(color,size=Size(progress.value*size.width,size.height),cornerRadius=CornerRadius(size.height/2))
    }
}

// Keep the published order stable while a finger is down. Rows can have
// different heights when text is enlarged or a section is hidden.
class LayoutDrag(private val order:List<Block>) {
    private val heights=mutableMapOf<Block,Int>()
    var active by mutableStateOf<Block?>(null)
        private set
    private var distance by mutableFloatStateOf(0f)
    private var target by mutableIntStateOf(-1)
    fun measure(block:Block,height:Int) {heights[block]=height}
    fun start(block:Block) {
        active=block
        distance=0f
        target=order.indexOf(block)
    }
    fun drag(dy:Float) {
        val origin=order.indexOf(active ?: return)
        val direction=if(distance+dy<0) -1 else 1
        val magnitude=abs(distance+dy)
        var passed=0f
        target=origin
        var index=origin+direction
        while(index in order.indices) {
            val extent=heights[order[index]] ?: break
            if(magnitude>=passed+extent*.5f) target=index
            passed+=extent
            index+=direction
        }
        distance=direction*magnitude.coerceAtMost(passed)
    }
    fun shift(block:Block):Int {
        val moving=active ?: return 0
        if(moving==block) return distance.toInt()
        val origin=order.indexOf(moving)
        val index=order.indexOf(block)
        val size=heights[moving] ?: return 0
        return when {
            index>origin && index<=target -> -size
            index<origin && index>=target -> size
            else -> 0
        }
    }
    fun cancel() {active=null;distance=0f;target=-1}
    fun finish(prefs:Preferences) {
        val block=active ?: return
        val delta=target-order.indexOf(block)
        cancel()
        if(delta!=0 && prefs.look.order==order) prefs.set(prefs.look.move(block,delta))
    }
}

@Composable fun DragGrip(prefs:Preferences,block:Block,drag:LayoutDrag) {
    val color=if(drag.active==block) Accent else Mist
    Canvas(Modifier.size(44.dp,48.dp).semantics {contentDescription="Drag "+block.label}
        .pointerInput(block,drag) {
            detectVerticalDragGestures(onDragStart={drag.start(block)},
                onDragEnd={drag.finish(prefs)},onDragCancel=drag::cancel) {change,dy ->
                change.consume()
                drag.drag(dy)
            }
        }) {
        for(i in -1..1) for(j in listOf(-1,1)) drawCircle(color,1.6.dp.toPx(),center+Offset(j*3.5.dp.toPx(),i*7.dp.toPx()))
    }
}

@Composable fun DaySummary(vm:DiaryModel,book:Book,rows:List<Entry>,compact:Boolean) {
    val day=vm.nav.day
    val n=remember(rows) {rows.total()}
    val stats=book.stats(day)
    val todo=book.gym.scheduled(day)
    Column(Modifier.fillMaxWidth().panel().clickable(onClickLabel="View analytics") {vm.nav.page=Page.ANALYTICS}
        .padding(if(compact) 14.dp else 17.dp),verticalArrangement=Arrangement.spacedBy(if(compact) 6.dp else 10.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            SectionTitle("Daily summary",Modifier.weight(1f))
            if(!compact) Note(if(book.foodDayComplete(day)) "Complete" else "In progress",color=Accent,size=13)
            Glyph("next",Accent,17,Modifier.padding(start=6.dp))
        }
        if(rows.isEmpty()) Note("No food logged for this day.") else {
            Title(n.kcal.energy(true)+" kcal eaten",if(compact) 18 else 23,Accent)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                macroNames.forEachIndexed { i,label ->
                    Column(Modifier.weight(1f)) {
                        Note(label,size=13)
                        Text(n.amountText(i+1,"g"),fontWeight=FontWeight.SemiBold,
                            maxLines=1,autoSize=TextAutoSize.StepBased(10.sp,16.sp))
                    }
                }
            }
        }
        HorizontalDivider(color=Raised)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Note("Water  "+if(stats.water==0) "—" else "${stats.water} ml",Modifier.weight(1f),size=13)
            Note("Weight  "+if(stats.weight==0.0) "—" else stats.weight.display(2)+" kg",Modifier.weight(1f),size=13)
        }
        if(todo.isNotEmpty()) Note("Supplements  ·  "+todo.count {it.second in it.first.taken}+"/"+todo.size)
        if(!compact) book.gym.phase(day)?.let {Note(it,color=Accent)}
    }
}

fun Entry.details(gym:Gym)=listOfNotNull(
    minute?.takeIf {gym.times}?.clockLabel(),workoutLabels[workout].takeIf {workout>0 && gym.tags}
).joinToString("  ·  ")

@Composable fun MealDetails(gym:Gym,minute:Int?,tag:Int,setMinute:(Int?)->Unit,setTag:(Int)->Unit) {
    val context=LocalContext.current
    if(gym.times) Row(verticalAlignment=Alignment.CenterVertically) {
        Text("Meal time",Modifier.weight(1f))
        TextButton({
            val m=minute ?: minuteNow()
            android.app.TimePickerDialog(context,{_,h,n ->setMinute(h*60+n)},m/60,m%60,true).show()
        }) {Text(minute?.clockLabel() ?: "Set time")}
        if(minute!=null) TextButton({setMinute(null)}){Text("Clear")}
    }
    if(gym.tags) {
        Note("Workout timing")
        Choices(workoutLabels,tag,setTag)
    }
}
