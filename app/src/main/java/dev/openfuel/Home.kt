package dev.openfuel

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import java.time.*

import android.app.DatePickerDialog
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.text.TextAutoSize
import kotlin.math.*
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState

@Composable fun Diary(vm:DiaryModel, book:Book) {
    val nav=vm.nav
    val day=nav.day
    var naming by rememberSaveable(day) { mutableIntStateOf(-1) }
    if(naming>=0) {
        val group=book.on(day).filter { it.meal==naming }
        NamePreset(vm,book,naming,group.portions(),{ naming=-1 }) { naming=-1 }
        return
    }
    val entries=remember(book.entries,day) { book.on(day) }
    val groups=remember(entries) {entries.groupBy {it.meal}}
    val total=remember(entries) {entries.total()}
    val target=book.target(day)
    val ctx=LocalContext.current
    val days=remember(book.entries) { book.entries.map { it.date }.toSet() }
    val start=day.minusDays(day.dayOfWeek.value-1L)
    val scroll=rememberScrollState()
    var viewport by remember {mutableStateOf<LayoutCoordinates?>(null)}
    val look=vm.preferences.look
    val sections=if(look.minimal) listOf(Block.ENERGY,Block.MEALS) else look.visible
    val pulse=feedback()
    val from=remember(day) { nav.previousTotal?.takeIf { it.first==day }?.second }
    LaunchedEffect(book.entries,day) {nav.previousTotal=null}
    Column(Modifier.fillMaxSize().daySwipe(nav).onGloballyPositioned {viewport=it}.verticalScroll(scroll).padding(horizontal=18.dp).padding(top=12.dp,bottom=28.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Glyph("flame",Accent,31)
            Spacer(Modifier.width(6.dp))
            Text("OpenFuel",Modifier.weight(1f),fontFamily=Display,fontWeight=FontWeight.Bold,maxLines=1,
                autoSize=TextAutoSize.StepBased(15.sp,26.sp))
            IconButton({ nav.journal=true },Modifier.semantics {contentDescription="Day details"}) {
                Glyph(if(book.foodDayComplete(day)) "check" else "Diary",Accent,20)
            }
            Row(Modifier.heightIn(min=46.dp).clip(CircleShape).clickable {
                DatePickerDialog(ctx,{ _,y,m,d -> nav.day=LocalDate.of(y,m+1,d) }, day.year,day.monthValue-1,day.dayOfMonth).apply {
                    datePicker.minDate=LocalDate.of(1900,1,1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    datePicker.maxDate=LocalDate.of(2200,12,31).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                }.show()
            }.padding(horizontal=4.dp).semantics { contentDescription="Choose date" },
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                Glyph("calendar",Accent,17)
                Text(if(day==nav.today) "Today" else day.fmt(if(day.year==nav.today.year)"d MMM" else "d MMM yy"),
                    fontSize=15.sp,fontWeight=FontWeight.Medium)
                Glyph("down",Mist,16)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().daySwipe(nav,7L),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
            repeat(7) { i ->
                val date=start.plusDays(i.toLong())
                val active=date==day
                val dayTint=if(active) Accent else Color.Transparent
                val dateColor=if(look.reduced) dayTint else animateColorAsState(dayTint,tween(145),label="Day").value
                Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                    .background(dateColor)
                    .clickable(enabled=date.year in 1900..2200) { if(nav.day!=date) pulse(false); nav.day=date }.semantics { contentDescription=date.fmt("EEEE, d MMMM"); selected=active }
                    .padding(vertical=7.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                    Text(date.fmt("EEE").take(1),fontSize=12.sp,color=if(active) Ink else Mist,fontWeight=FontWeight.Medium)
                    Text(date.dayOfMonth.toString(),fontFamily=Display,fontSize=18.sp,fontWeight=FontWeight.Bold,
                        color=if(active) Ink else if(date==nav.today) Accent else Snow)
                    Spacer(Modifier.size(4.dp).background(if(date in days) (if(active) Ink else Accent) else Color.Transparent,CircleShape))
                }
            }
        }
        Spacer(Modifier.height(15.dp))
        if(day!=nav.today) {
            TextButton({ nav.day=nav.today },Modifier.align(Alignment.End)) { Text("Back to today") }
        }
        if(book.plan(day).training!=null || book.foodDayComplete(day)) {
            Row(Modifier.fillMaxWidth().padding(bottom=12.dp).panel(16).clickable {nav.journal=true}
                .padding(horizontal=15.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
                Glyph(if(book.isTraining(day)) "bolt" else "calendar",Accent,19)
                val type=if(book.plan(day).training==null) "Daily plan" else if(book.isTraining(day)) "Training day" else "Rest day"
                Text(type,Modifier.weight(1f).padding(start=8.dp),fontWeight=FontWeight.Medium)
                Note(if(book.foodDayComplete(day)) "Complete" else "In progress",color=Accent,size=13)
                Glyph("next",Mist,16,Modifier.padding(start=6.dp))
            }
        }
        if(Block.MEALS !in sections) Row(Modifier.fillMaxWidth().padding(bottom=12.dp),horizontalArrangement=Arrangement.End) { DiaryActions(nav) }
        sections.forEachIndexed { index,block ->
            if(index>0) Spacer(Modifier.height(if(block==Block.MEALS) 13.dp else 21.dp))
            key(block) {
                val compact=look.minimal || block in look.compactBlocks
                when(block) {
                    Block.ENERGY -> Energy(total,target,from,compact,Block.MACROS !in sections,
                        {vm.preferences.set(look.copy(remaining=!look.remaining))}) { nav.goals=true }
                    Block.MACROS -> Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(cardBrush()).padding(17.dp)) {
                        MacroPanel(total,target,total,compact)
                    }
                    Block.WEEK -> WeekCard(remember(book,day){book.week(day)},compact,nav.today) { nav.weekly=true; nav.tab=1 }
                    Block.QUICK -> Shortcuts(vm,book,compact)
                    Block.STREAK -> StreakCard(book,nav.today,compact)
                    Block.NOTES -> NotesCard(nav,book.info(day),compact)
                    Block.WEIGHT -> WeightCard(nav,book.stats(day),compact)
                    Block.MEALS -> {
                        Row(Modifier.padding(bottom=5.dp).heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically) {
                            SectionTitle("Meals",Modifier.weight(1f))
                            DiaryActions(nav)

                        }
                        Column(Modifier.fillMaxWidth().panel(24)) {
                            book.slots.forEachIndexed { position,slot ->
                                val i=slot.id
                                val group=groups[i].orEmpty()
                                if(position>0) HorizontalDivider(Modifier.padding(start=70.dp,end=17.dp),color=Raised)
                                key(day,i) { MealRow(vm,slot,group,compact,scroll,{viewport}) { naming=i } }
                            }
                        }
                    }
                    Block.SUMMARY -> DaySummary(vm,book,entries,compact)
                    Block.METRICS -> CheckIn(vm,book,compact,Block.WEIGHT in sections)
                }
            }
        }
        if(!look.minimal && book.gym.supplements) {
            Spacer(Modifier.height(16.dp))
            SupplementCard(vm,book)
        }
        if(!look.minimal && book.tracking.visible.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            NutrientCard(vm,book,total)
        }
        if(!look.minimal) {
            Spacer(Modifier.height(14.dp))
            PlanBanner(vm,book)
            if(book.banking) BankCard(remember(book,day){book.week(day)},nav.today)
        }
        TextButton({nav.customize=true},Modifier.align(Alignment.CenterHorizontally).padding(top=14.dp)) {
            Glyph("layout",Mist,16)
            Spacer(Modifier.width(7.dp))
            Text("Customize diary",color=Mist)
        }
    }
}
@Composable fun MealRow(vm:DiaryModel,slot:MealSlot,group:List<Entry>,compact:Boolean,scroll:ScrollState,
    viewport:()->LayoutCoordinates?,savePreset:()->Unit) {
    val i=slot.id
    val meal=slot.label
    val nav=vm.nav
    var open by rememberSaveable {mutableStateOf(false)}
    val visible=remember {MutableTransitionState(false)}
    visible.targetState=open && group.isNotEmpty()
    val reduced=currentLook.reduced
    val speed=if(reduced)0 else 170
    val color=mealColors[i]
    val total=remember(group) {group.total()}
    val kcal=total.kcal.energy(true)+" kcal"
    val stacked=group.isNotEmpty() && (meal.length>13 || kcal.length>10 || LocalDensity.current.fontScale>1.25f)
    var bounds by remember {mutableStateOf<LayoutCoordinates?>(null)}
    LaunchedEffect(visible.currentState,visible.isIdle) {
        if(!visible.currentState || !visible.isIdle) return@LaunchedEffect
        withFrameNanos { }
        val outer=viewport() ?: return@LaunchedEffect
        val row=bounds ?: return@LaunchedEffect
        if(!row.isAttached || !outer.isAttached || scroll.isScrollInProgress) return@LaunchedEffect
        val top=outer.localPositionOf(row,Offset.Zero).y
        val overflow=top+row.size.height-outer.size.height
        // Reveal only what is needed. For a tall meal keep its heading above the first entry.
        val delta=if(top<0) top else overflow.coerceIn(0f,top)
        if(abs(delta)>1f) {
            if(reduced) scroll.scrollBy(delta) else scroll.animateScrollBy(delta,tween(180))
        }
    }
    Column(Modifier.fillMaxWidth().onGloballyPositioned {bounds=it}) {
        Row(Modifier.fillMaxWidth().clickable(onClickLabel=if(group.isEmpty()) "Add food" else if(open) "Collapse" else "Expand") {
            if(group.isEmpty()) nav.add(i) else open=!open
        }.semantics {
            if(group.isNotEmpty()) stateDescription=if(open) "Expanded" else "Collapsed"
        }.padding(start=14.dp,end=6.dp,top=if(compact) 2.dp else 8.dp,bottom=if(compact) 2.dp else 8.dp),
            verticalAlignment=Alignment.CenterVertically) {
            Box(Modifier.size(if(compact) 36.dp else 40.dp).background(color.copy(alpha=.12f),RoundedCornerShape(14.dp)),
                contentAlignment=Alignment.Center) {Glyph(slot.icon,color,21,cut=Panel)}
            Column(Modifier.weight(1f).padding(start=11.dp,end=3.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.weight(1f),verticalAlignment=Alignment.CenterVertically) {
                        Text(meal,Modifier.weight(1f,false),fontSize=16.sp,lineHeight=20.sp,fontWeight=FontWeight.Medium)
                        if(group.isNotEmpty()) Glyph("down",Mist,15,Modifier.padding(start=4.dp).rotate(if(open) 180f else 0f))
                    }
                    if(!stacked && group.isNotEmpty()) {
                        Text(kcal,fontSize=14.sp,fontWeight=FontWeight.Medium)
                    }
                }
                if(stacked) Text(kcal,fontSize=14.sp,fontWeight=FontWeight.Medium)
                if(!compact && group.isEmpty()) Note("Tap to add food",size=12)
                if(vm.book!!.gym.protein && group.isNotEmpty()) Note(total.amountText(1," g")+" protein",color=Accent,size=12)
                if(!compact && group.isNotEmpty()) Text(if(open) {
                    if(group.size==1) "1 entry" else "${group.size} entries"
                } else group.joinToString(" · ") { it.food.name },
                    fontSize=13.sp,lineHeight=18.sp,color=Mist,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            RoundButton("add","Add to $meal",Snow) {nav.add(i)}
        }
        AnimatedVisibility(visibleState=visible,
            enter=androidx.compose.animation.expandVertically(tween(speed),expandFrom=Alignment.Top),
            exit=androidx.compose.animation.shrinkVertically(tween(speed),shrinkTowards=Alignment.Top)) {
            Column {
                group.forEach { entry -> key(entry.id) { EntryActions(vm,entry) } }
                Row(Modifier.fillMaxWidth().padding(horizontal=10.dp),verticalAlignment=Alignment.CenterVertically) {
                    TextButton(savePreset) { Text("Save preset") }
                    if(group.size>1 && total.valid()) TextButton({nav.draft=Draft(i,food=group.asFood(""),library=true)}) {
                        Text("Save as one food")
                    }
                }
            }
        }
    }
}
@Composable fun cardBrush():Brush = Brush.linearGradient(listOf(lerp(Accent,if(currentLook.light) Color.Black else Color.White,if(currentLook.light) .16f else .38f),Accent))

// Round once for the displayed balance. Reserve 100% for an actual displayed match.
fun Measure.goalPercent(value:Double,target:Double):String {
    if(target<=0.0) return "—"
    val balance=balance(target,value)
    val percent=100*value/target
    val rounded=percent.display(0)
    return when {
        balance.atGoal -> "100%"
        percent>=1000 -> "999%+"
        percent>0 && percent<1 -> "<1%"
        rounded=="100" -> if(balance.over) ">100%" else "<100%"
        else -> rounded+"%"
    }
}

@Composable fun Energy(n:Nutrition,goal:Nutrition,from:Nutrition?,compact:Boolean,macros:Boolean,flip:()->Unit,edit:()->Unit) {
    val look=currentLook
    val balance=Measure.CALORIES.balance(goal.kcal,n.kcal)
    val remaining=look.remaining && goal.kcal>0
    val heading=when {
        !remaining -> "Calories eaten"
        balance.atGoal -> "At goal"
        balance.over -> "Calories over"
        else -> "Calories left"
    }
    val caption=when {
        remaining -> n.kcal.energy(true)+" kcal eaten"
        goal.kcal==0.0 -> "Set daily goals"
        else -> balance.status(" kcal",grouped=true)
    }
    val number=(if(remaining) abs(balance.left) else n.kcal).energy(true)
    val ring=!compact && look.layout==0
    val bar=!compact && look.layout==1 && goal.kcal>0
    val tint=lerp(Ink,Accent,.13f)
    var ready by remember {mutableStateOf(from==null)}
    LaunchedEffect(Unit) {ready=true}
    val graphic=if(ready || look.reduced) n else from ?: n
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(cardBrush())
        .clickable(onClickLabel="Edit daily goals",onClick=edit)
        .padding(horizontal=18.dp,vertical=if(compact) 12.dp else 16.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            Row(Modifier.weight(1f).heightIn(min=32.dp).clip(RoundedCornerShape(9.dp))
                .clickable(enabled=goal.kcal>0,onClickLabel="Switch calorie view",onClick=flip),
                verticalAlignment=Alignment.CenterVertically) {
                Text(heading,Modifier.weight(1f,false),color=Ink,fontWeight=FontWeight.SemiBold,
                    maxLines=2,autoSize=TextAutoSize.StepBased(12.sp,15.sp))
                if(goal.kcal>0) Glyph("repeat",tint,15,Modifier.padding(start=6.dp))
            }
            if(goal.kcal>0) {
                Row(Modifier.weight(1f,false).background(Ink.copy(alpha=.09f),RoundedCornerShape(12.dp))
                    .padding(horizontal=9.dp,vertical=5.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text("Goal "+goal.kcal.energy(true)+" kcal",Modifier.weight(1f,false),
                        color=Ink,maxLines=1,autoSize=TextAutoSize.StepBased(10.sp,13.sp),fontWeight=FontWeight.Medium)
                    Glyph("edit",tint,13,Modifier.padding(start=5.dp))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top=4.dp),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text(number,Modifier.weight(1f,false).alignByBaseline(),color=Ink,
                        autoSize=TextAutoSize.StepBased(14.sp,if(compact) 36.sp else 52.sp,1.sp),
                        fontFamily=Display,fontWeight=FontWeight.Bold,letterSpacing=(-1.2).sp,maxLines=1)
                    Text("kcal",Modifier.alignByBaseline(),fontSize=15.sp,color=tint,fontWeight=FontWeight.Medium)
                }
                Row(Modifier.clickable(onClickLabel="Edit daily goals",onClick=edit).padding(vertical=3.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Text(caption,Modifier.weight(1f,false),color=Ink,fontSize=14.sp,lineHeight=18.sp,fontWeight=FontWeight.SemiBold)
                    if(goal.kcal==0.0) Glyph("up",tint,15,Modifier.padding(start=6.dp))
                }
            }
            if(ring) Dial(graphic.kcal,goal.kcal,n.kcal)
            else if(goal.kcal>0) Text(Measure.CALORIES.goalPercent(n.kcal,goal.kcal),
                color=Ink,fontFamily=Display,fontWeight=FontWeight.Bold,fontSize=20.sp)
        }
        if(bar) EnergyBar(graphic.kcal,goal.kcal)
        if(macros) {
            HorizontalDivider(Modifier.padding(vertical=if(compact) 9.dp else 13.dp),color=Ink.copy(alpha=.16f))
            MacroPanel(n,goal,graphic,compact)
        }
    }
}

@Composable fun MacroPanel(n:Nutrition,goal:Nutrition,graphic:Nutrition,compact:Boolean) {
    var active by rememberSaveable { mutableIntStateOf(-1) }
    val look=currentLook
    val tint=lerp(Ink,Accent,.12f)
    val detailed=!compact && look.layout!=2
    val tall=LocalDensity.current.fontScale>1.22f || (1..3).any {
        n.amountText(it,"g").length>7 || goal.values[it]>=10000 || n.values[it]>=10000
    }
    val colors=macroColors
    val cells:@Composable (Int,Modifier)->Unit={ i, modifier ->
        val index=i+1
        val target=goal.values[index]
        val value=n.values[index]
        val color=colors[i]
        val name=macroNames[i]
        val measure=Measure.entries[index]
        val known=!n.incomplete(index)
        val amount=n.amountText(index,"g")
        val status=when {
            n.unknown(index) -> "Unrecorded"
            !known -> "Partial"
            target<=0 -> ""
            else -> measure.balance(target,value).status("g")
        }
        val goalLabel=if(known && target>0) "of "+target.display()+"g  ·  "+measure.goalPercent(value,target) else ""
        val expanded=active==i
        Column(modifier.clip(RoundedCornerShape(9.dp)).clickable(onClickLabel="Toggle $name details") {
            active=if(expanded) -1 else i
        }.semantics {stateDescription=if(expanded) "Expanded" else "Collapsed"}) {
            val label:@Composable ()->Unit={
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                    Spacer(Modifier.size(7.dp).background(color,CircleShape))
                    Text(name,color=tint,fontSize=13.sp,fontWeight=FontWeight.SemiBold)
                }
            }
            if(tall) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
                    label()
                    Text(amount,color=Ink,fontFamily=Display,fontWeight=FontWeight.Bold,fontSize=17.sp)
                }
                if(detailed || !known) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                    if(goalLabel.isNotBlank()) Text(goalLabel,color=tint,fontSize=12.sp)
                    if(status.isNotBlank()) Text(status,color=Ink,fontSize=12.sp,fontWeight=FontWeight.Medium)
                }
            } else {
                label()
                Text(amount,color=Ink,fontFamily=Display,fontWeight=FontWeight.Bold,lineHeight=26.sp,
                    maxLines=1,autoSize=TextAutoSize.StepBased(12.sp,21.sp))
                if(detailed && goalLabel.isNotBlank()) {
                    Text(goalLabel,color=tint,lineHeight=17.sp,maxLines=1,autoSize=TextAutoSize.StepBased(9.sp,12.sp))
                }
                if((detailed && target>0 || !known) && status.isNotBlank()) {
                    Text(status,color=Ink,lineHeight=19.sp,fontWeight=FontWeight.Medium,
                        maxLines=1,autoSize=TextAutoSize.StepBased(10.sp,12.sp))
                }
            }
            if(detailed && known && target>0) {
                val fraction=(graphic.values[index]/target).coerceIn(0.0,1.0).toFloat()
                val progress=motionFraction(fraction,315,name)
                val track=Ink.copy(alpha=.15f)
                Canvas(Modifier.padding(top=6.dp).fillMaxWidth().height(5.dp).clip(CircleShape)) {
                    drawRect(track)
                    drawRoundRect(color,size=Size(progress.value*size.width,size.height),cornerRadius=CornerRadius(size.height/2))
                }
            }
        }
    }
    if(tall) Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
        repeat(3) {cells(it,Modifier.fillMaxWidth())}
    } else Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        repeat(3) { cells(it,Modifier.weight(1f)) }
    }
    if(active>=0) {
        val i=active+1
        val target=goal.values[i]
        val text=when {
            n.unknown(i) -> "No value recorded"
            n.incomplete(i) -> "Some entries have no value"
            target<=0 -> "No target set"
            else -> Measure.entries[i].balance(target,n.values[i]).status("g","remaining")
        }
        Text(macroNames[active]+"  ·  "+text,Modifier.padding(top=10.dp),color=Ink,fontSize=14.sp,fontWeight=FontWeight.Medium)
    }
}

@Composable fun Dial(kcal:Double,target:Double,shown:Double=kcal) {
    val fraction=if(target>0) (kcal/target).coerceIn(0.0,1.0).toFloat() else 0f
    val progress=motionFraction(fraction,390,"Energy")
    val dialInk=Ink
    Box(Modifier.size(94.dp).semantics {
        contentDescription="Calorie ring"
        if(target>0) progressBarRangeInfo=ProgressBarRangeInfo(progress.value,0f..1f)
    },contentAlignment=Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r=size.width/2
            repeat(48) { i ->
                rotate(i*7.5f) {
                    val c=if (target==0.0) dialInk.copy(alpha=if(i%4==0) .68f else .25f)
                        else dialInk.copy(alpha=.17f+.83f*(progress.value*48-i).coerceIn(0f,1f))
                    drawLine(c,Offset(r,2.dp.toPx()),Offset(r,if(i%4==0) 13.dp.toPx() else 10.dp.toPx()),
                        2.8.dp.toPx(),StrokeCap.Round)
                }
            }
        }
        if(target==0.0) Glyph("flame",Ink,38,cut=Accent)
        else Column(Modifier.width(56.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            Glyph("flame",Ink,19,cut=Accent)
            Text(Measure.CALORIES.goalPercent(shown,target),color=Ink,fontFamily=Display,fontWeight=FontWeight.Bold,
                maxLines=1,autoSize=TextAutoSize.StepBased(10.sp,18.sp))
        }
    }
}
