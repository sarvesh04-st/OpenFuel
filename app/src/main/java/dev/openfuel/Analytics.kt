package dev.openfuel

import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.*
import kotlinx.coroutines.*
import android.app.DatePickerDialog
import java.time.ZoneId

@Composable fun AnalysisPanel(title:String,content:@Composable ColumnScope.()->Unit) {
    Column(Modifier.fillMaxWidth().panel().padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp)) {
        Title(title,19)
        content()
    }
}

@Composable fun ValueLine(label:String,value:String,tint:Color=Snow) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Note(label,Modifier.weight(1f),size=13)
        Spacer(Modifier.width(8.dp))
        Text(value,color=tint,fontSize=14.sp,fontWeight=FontWeight.Medium,modifier=Modifier.widthIn(max=193.dp))
    }
}
@Composable fun Filters(labels:List<String>,choice:Int,choose:(Int)->Unit) {
    val pos=rememberScrollState()
    Row(Modifier.fillMaxWidth().horizontalScroll(pos),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
        labels.forEachIndexed {i,label -> FilterChip(i==choice,{choose(i)},{Text(label)})}
    }
}

@Composable private fun RangeSelect(name:String,s:Span,set:(Span)->Unit) {
    val ctx=LocalContext.current
    Row(verticalAlignment=Alignment.CenterVertically) {
        Note(name,Modifier.weight(1f),size=13)
        listOf(s.first,s.last).forEachIndexed {i,d->
            TextButton({
                val dialog=DatePickerDialog(ctx,{_,y,m,n ->
                    val picked=LocalDate.of(y,m+1,n)
                    if(i==0)set(Span(picked,s.last.coerceIn(picked,minOf(picked.plusDays(3659),LocalDate.of(2200,12,31)))))
                    else set(Span(s.first.coerceIn(maxOf(earliestDay,picked.minusDays(3659)),picked),picked))
                },d.year,d.monthValue-1,d.dayOfMonth)
                fun ms(v:LocalDate)=v.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                dialog.datePicker.minDate=ms(earliestDay)
                dialog.datePicker.maxDate=ms(LocalDate.of(2200,12,31))
                dialog.show()
            },Modifier.semantics {contentDescription=name+if(i==0)" start" else " end"}) {Text(d.fmt("d MMM yy"))}
            if(i==0)Note("–")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun Analytics(vm:DiaryModel,book:Book,embedded:Boolean=false) {
    val nav=vm.nav
    var end by rememberSaveable {mutableLongStateOf(nav.day.toEpochDay())}
    var start by rememberSaveable {mutableLongStateOf(maxOf(earliestDay.toEpochDay(),end-29))}
    var oldFrom by rememberSaveable {mutableStateOf<Long?>(null)}
    var oldTo by rememberSaveable {mutableStateOf<Long?>(null)}
    var page by rememberSaveable {mutableStateOf("Overview")}
    var sheet by rememberSaveable {mutableStateOf("")}
    var metric by rememberSaveable {mutableStateOf("Calories")}
    var completeOnly by rememberSaveable {mutableStateOf(false)}
    val span=Span(LocalDate.ofEpochDay(start),LocalDate.ofEpochDay(end))
    val other=if(oldFrom==null)span.previous() else Span(LocalDate.ofEpochDay(oldFrom!!),LocalDate.ofEpochDay(oldTo!!))
    val measures=remember(book){traces(book)}
    val active=measures.firstOrNull {it.label==metric} ?: measures.first()
    fun choose(s:Span){start=s.first.toEpochDay();end=s.last.toEpochDay()}
    fun preset(days:Int){choose(Span(maxOf(earliestDay,span.last.minusDays(days-1L)),span.last))}
    fun go(name:String) {sheet="";page=name}
    fun openMetric(t:Trace){metric=t.label;go("Overview")}
    fun home(){go("Overview")}
    fun diary(date:LocalDate){nav.day=date;nav.tab=0;nav.close()}
    val root=page=="Overview"
    val separate=page in listOf("Weekly","Month & year","Daily trends","Calendar") || nav.weekly
    val scoped=remember(book,completeOnly,separate){if(separate)book.reportBook(completeOnly) else book}
    if(nav.weekly && page!="Daily trends"){
        BackHandler {nav.weekly=false}
        WeeklyView(scoped,nav.day,nav.today,{nav.weekly=false},completeOnly){nav.weekly=false;diary(it)}
        return
    }
    BackHandler(!root){home()}
    when(page) {
        "Daily trends" -> { Trends(vm,scoped,span.last,::home,completeOnly);return }
        "Weekly" -> { WeeklyView(scoped,span.last,nav.today,::home,completeOnly,::diary);return }
        "Calendar" -> {
            val index=remember(scoped){ReportIndex(scoped)}
            LogCalendar(index,span.last,nav.today,::home,::diary,completeOnly) {
                end=it.toEpochDay();start=maxOf(earliestDay.toEpochDay(),end-span.size+1)
                home()
            }
            return
        }
        "Month & year" -> {Insights(vm,scoped,span.last,::home,completeOnly);return}
    }
    val today=nav.today
    val pair by produceState<Pair<DeepReport,DeepReport>?>(null,book,span,other,today,completeOnly) {
        value=withContext(Dispatchers.Default) {DeepReport(book,span,today,completeOnly) to DeepReport(book,other,today,completeOnly)}
    }
    val a=pair?.first
    val p=pair?.second
    val scroll=rememberScrollState()
    LaunchedEffect(page,span,metric){scroll.scrollTo(0)}
    val current=if(a!=null && p!=null && a.span==span && p.span==other && a.completeOnly==completeOnly && a.today==today && a.b==book)
        remember(a,p,active,completeOnly){Contrast(a,p,active,completeOnly)} else null
    Column(Modifier.fillMaxSize().padding(horizontal=16.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical=5.dp),verticalAlignment=Alignment.CenterVertically) {
            if(!embedded || !root)RoundButton("back","Back",Snow,Panel){if(root)nav.close() else home()}
            Text(if(root)"Analytics" else page,fontFamily=Display,fontWeight=FontWeight.Bold,
                autoSize=TextAutoSize.StepBased(15.sp,26.sp),maxLines=1,
                modifier=Modifier.weight(1f).padding(start=if(!embedded || !root)6.dp else 0.dp,end=5.dp))
            Row(Modifier.clip(CircleShape).background(Raised).clickable {sheet="Reports"}.height(39.dp).padding(horizontal=12.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                Glyph("layout",Accent,17)
                Text("Reports",color=Snow,fontSize=13.sp,fontWeight=FontWeight.Medium)
            }
            if(page!="Export")IconButton({go("Export")},Modifier.semantics {contentDescription="Export analytics"}){Glyph("export",Accent,21)}
        }
        Row(Modifier.fillMaxWidth().padding(bottom=8.dp),verticalAlignment=Alignment.CenterVertically) {
            IconButton({span.shift(-1)?.let(::choose)},Modifier.size(38.dp).semantics {contentDescription="Earlier dates"},enabled=span.shift(-1)!=null) {
                Glyph("back",Mist,17)
            }
            Row(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable {sheet="Dates"}.heightIn(min=40.dp)
                .semantics {contentDescription="Set dates and comparison"},verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.Center) {
                Text(span.shortLabel(),color=Snow,modifier=Modifier.weight(1f,false),fontWeight=FontWeight.Medium,maxLines=1,
                    autoSize=TextAutoSize.StepBased(11.sp,15.sp))
                Glyph("down",Accent,15,Modifier.padding(start=4.dp))
            }
            IconButton({span.shift(1)?.let(::choose)},Modifier.size(38.dp).semantics {contentDescription="Later dates"},enabled=span.shift(1)!=null) {
                Glyph("next",Mist,17)
            }
            Row(Modifier.clip(RoundedCornerShape(12.dp)).background(Accent.copy(alpha=.13f)).clickable {sheet="Dates"}
                .height(37.dp).padding(horizontal=10.dp).semantics {contentDescription="Compare periods"},
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                Glyph("repeat",Accent,16)
                Text("Compare",color=Accent,fontSize=12.sp,fontWeight=FontWeight.Medium)
            }
        }
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll).padding(bottom=22.dp),
            verticalArrangement=Arrangement.spacedBy(12.dp)) {
            if(root)Periods(span.size,::preset)
            if(a==null || p==null || current==null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else key(span,other,page) {
                CompositionLocalProvider(LocalComparison provides p) {
                    if(!root && page!="Logging") {
                        val label=when(page) {
                            "Body","Supplements","Hydration"->"All dates · Independent of the food filter"
                            "Phases","Comparison","Breakdown"->foodMode(completeOnly)
                            else->a.scopeLabel()
                        }
                        Note(label,color=Accent,size=13)
                        if(page=="Export")Note(a.comparedWith(p),size=12)
                    }
                    when(page) {
                        "Overview" -> {
                            TrendHero(vm,current,{sheet="Metric"})
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                Text(when {
                                    current.active.isEmpty()->"Other metrics"
                                    current.prior==null->"Period summary"
                                    else->"What changed"
                                },fontSize=20.sp,fontFamily=Display,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
                                TextButton({go("Comparison")}){Text("All metrics")}
                            }
                            if(current.active.isNotEmpty())Headline(current){go("Breakdown")}
                            QuickReadings(a,p,active,completeOnly,::openMetric)
                            SwitchRow("Completed food days only",completeOnly){completeOnly=it}
                            Note("Applies to food reports and summary exports. Water, weight, body measurements and supplements keep their own dates.",size=12)
                        }
                        "Breakdown" -> Details(vm,current)
                        "Comparison" -> ComparisonTable(a,p,completeOnly,::openMetric)
                        "Calories" -> CaloriesPanel(vm,a)
                        "Macros" -> MacroReport(vm,a)
                        "Training" -> TrainingPanel(a)
                        "Body" -> BodyPanel(vm,a)
                        "Foods" -> FoodPanel(a)
                        "Hydration" -> HydrationPanel(vm,a)
                        "Supplements" -> DosePanel(vm,a)
                        "Nutrients" -> MicroPanel(vm,a)
                        "Phases" -> PhasePanel(a){choose(it);oldFrom=null;oldTo=null;home()}
                        "Logging" -> Coverage(vm,a)
                        "Export" -> ReportExport(vm,a,p)
                    }
                }
            }
        }
    }
    if(sheet.isNotEmpty()) {
        ModalBottomSheet(onDismissRequest={sheet=""},sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),
            containerColor=Panel,contentColor=Snow) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start=18.dp,end=18.dp,bottom=26.dp),
                verticalArrangement=Arrangement.spacedBy(11.dp)) {
                Title(when(sheet){"Metric"->"Chart metric";"Reports"->"All reports";else->"Compare periods"},22)
                when(sheet) {
                    "Metric"-> {
                        Note("Tap a reading to change the main chart.",size=13)
                        Matrix(measures.map {it.label},metric){name->openMetric(measures.first {it.label==name})}
                    }
                    "Reports"-> {
                        val labels=buildList {
                            addAll(listOf("Overview","Comparison","Calories","Macros","Body","Foods","Training","Hydration"))
                            if(book.gym.supplements)add("Supplements")
                            if(book.tracking.visible.isNotEmpty())add("Nutrients")
                            addAll(listOf("Phases","Logging","Weekly","Month & year","Calendar","Daily trends","Export"))
                        }
                        Matrix(labels,page,"Report",::go)
                    }
                    else -> DateControls(span,other,oldFrom!=null,nav.today){s,ref->
                        choose(s);oldFrom=ref?.first?.toEpochDay();oldTo=ref?.last?.toEpochDay();sheet=""
                    }
                }
            }
        }
    }
}

@Composable private fun Matrix(labels:List<String>,active:String,kind:String="Metric",open:(String)->Unit) {
    val icons=mapOf("Comparison" to "repeat","Training" to "bolt","Body" to "weight","Hydration" to "water",
        "Foods" to "Foods","Calories" to "flame","Logging" to "Diary","Daily trends" to "Trends","Calendar" to "calendar",
        "Export" to "export","Phases" to "goal","Supplements" to "check","Macros" to "stack","Weekly" to "calendar","Month & year" to "calendar")
    for(pair in labels.chunked(2)) {
        Row(horizontalArrangement=Arrangement.spacedBy(9.dp)) {
            for(name in pair) {
                val selected=active==name
                Row(Modifier.weight(1f).clip(RoundedCornerShape(15.dp)).background(if(selected)Accent else Raised)
                    .clickable {open(name)}.semantics {contentDescription="$kind $name";this.selected=selected}.padding(horizontal=11.dp).heightIn(min=52.dp),
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Glyph(icons[name] ?: "Trends",if(selected)Ink else Accent,17)
                    Text(name,color=if(selected)Ink else Snow,fontWeight=FontWeight.Medium,fontSize=14.sp)
                }
            }
            if(pair.size==1)Spacer(Modifier.weight(1f))
        }
    }
}

@Composable private fun Periods(days:Int,change:(Int)->Unit) {
    Row(Modifier.fillMaxWidth().panel(16).padding(4.dp)) {
        for(n in listOf(7,14,30,90,180,365)) {
            val selected=n==days
            Box(Modifier.weight(1f).height(35.dp).clip(RoundedCornerShape(12.dp))
                .background(if(selected)Accent else Color.Transparent).clickable {change(n)}.semantics {this.selected=selected},
                contentAlignment=Alignment.Center) {
                Text(n.toString()+"d",color=if(selected)Ink else Mist,fontWeight=FontWeight.SemiBold,fontSize=13.sp)
            }
        }
    }
}

@Composable private fun DateControls(initial:Span,comparison:Span,custom:Boolean,today:LocalDate,apply:(Span,Span?)->Unit) {
    var first by rememberSaveable {mutableLongStateOf(initial.first.toEpochDay())}
    var last by rememberSaveable {mutableLongStateOf(initial.last.toEpochDay())}
    var a by rememberSaveable {mutableLongStateOf(comparison.first.toEpochDay())}
    var b by rememberSaveable {mutableLongStateOf(comparison.last.toEpochDay())}
    var manual by rememberSaveable {mutableStateOf(custom)}
    val range=Span(LocalDate.ofEpochDay(first),LocalDate.ofEpochDay(last))
    val ref=if(manual)Span(LocalDate.ofEpochDay(a),LocalDate.ofEpochDay(b)) else range.previous()
    fun update(s:Span){first=s.first.toEpochDay();last=s.last.toEpochDay()}
    Note("Tap either date to adjust it. Each range may span up to 3,660 days.",size=13)
    Periods(range.size){update(Span(maxOf(earliestDay,range.last.minusDays(it-1L)),range.last))}
    RangeSelect("Current",range,::update)
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        TextButton({update(Span(maxOf(earliestDay,today.minusDays(range.size-1L)),today))}){Text("End today")}
        TextButton({update(Span(today.withDayOfMonth(1),today))}){Text("Month to date")}
    }
    Choices(listOf("Previous period","Custom dates"),if(manual)1 else 0) {i->
        if(!manual){a=maxOf(earliestDay,ref.first).toEpochDay();b=maxOf(earliestDay,ref.last).toEpochDay()}
        manual=i==1
    }
    if(manual)RangeSelect("Compare",ref){a=it.first.toEpochDay();b=it.last.toEpochDay()}
    else Note(ref.shortLabel(),color=Accent)
    if(range.size!=ref.size)Note("These ranges have different lengths. The chart uses the comparison period’s daily average.",size=13)
    if(ref.first<=range.last && range.first<=ref.last)Note("These periods overlap.",color=Peach,size=13)
    Primary("Apply dates"){apply(range,if(manual)ref else null)}
}

@Composable private fun Coverage(vm:DiaryModel,a:DeepReport) {
    val started=a.days.count {it.excluded || it.n!=null}
    AnalysisPanel("Log completion") {
        Note("Logging status includes all diary dates, even when food averages are filtered.",size=12)
        ValueLine("Days with food",started.toString()+" / "+a.days.size)
        ValueLine("Complete",a.finished.size.toString(),Mint)
        ValueLine("Started", (started-a.finished.size).toString(),Accent)
        ValueLine("Missing", (a.days.size-started).toString())
    }
    AnalysisPanel("Logging heatmap") {
        var chosen by remember {mutableIntStateOf(a.days.lastIndex)}
        val cols=if(a.days.size>60) 21 else 7
        val bright=Accent
        val empty=Raised
        val rows=(a.days.size+cols-1)/cols
        val cell=if(cols==7)32 else if(rows<22)14 else 7
        Canvas(Modifier.fillMaxWidth().height((rows*cell).dp).pointerInput(a.days.size) {
            detectTapGestures {p->chosen=((p.y/size.height*rows).toInt()*cols+(p.x/size.width*cols).toInt()).coerceIn(a.days.indices)}
        }) {
            val w=size.width/cols
            val h=size.height/rows
            a.days.forEachIndexed {i,d ->
                val top=Offset((i%cols)*w+2,(i/cols)*h+2)
                val box=Size(w-4,h-4)
                val r=CornerRadius(minOf(w,h)*.2f)
                drawRoundRect(if(d.completed)bright else if(d.n!=null || d.excluded)bright.copy(alpha=.4f) else empty,top,box,r)
                if(i==chosen)drawRoundRect(bright,top,box,r,style=Stroke(2.dp.toPx()))
            }
        }
        Note("Left to right from "+a.span.first.fmt("d MMM")+". Bright days are complete. Tinted days are in progress.",size=12)
        val selected=a.days[chosen]
        TextButton({vm.nav.day=selected.date;vm.nav.tab=0;vm.nav.close()}){Text(selected.date.fmt("d MMM yyyy")+"  ·  "+(if(selected.excluded)"In progress" else selected.n?.kcal.pretty(" kcal",0))+"  ·  Open")}
    }
}
