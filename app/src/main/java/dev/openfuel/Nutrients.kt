package dev.openfuel

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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

@Composable fun ExtraFields(items:List<Nutrient>, fields:Map<String,String>, steps:List<InputStep>, onChange:(Map<String,String>)->Unit) {
    items.chunked(2).forEachIndexed { r,row ->
        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            row.forEachIndexed { c,n ->
                Input(n.label+" ("+n.unit+")", fields[n.key].orEmpty(),Modifier.weight(1f),digits=7,step=steps[2*r+c]) {
                    onChange(fields+(n.key to it))
                }
            }
            if(row.size==1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable fun ExtraSummary(tracking:Tracking, total:Nutrition) {
    tracking.visible.forEach { n ->
        val target=tracking.targets[n.key]
        val v=total.extra[n.key]
        Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
            Note(n.label,Modifier.weight(1f))
            Text((v?.display(3) ?: "—")+(if(target!=null && target>0) " / "+target.display(3) else "")+" "+n.unit,
                color=if(v==null) Mist else Accent,fontWeight=FontWeight.Medium,fontSize=14.sp)
        }
        if(target!=null && target>0) {
            Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Raised)) {
                Spacer(Modifier.fillMaxHeight().fillMaxWidth(((v?:0.0)/target).coerceIn(0.0,1.0).toFloat()).background(Accent))
            }
        }
    }
}

@Composable fun NutrientSettings(vm:DiaryModel,book:Book) {
    val current=book.tracking
    var master by rememberSaveable {mutableStateOf(current.micros)}
    var selected by rememberSaveable {mutableStateOf(current.selected.toList())}
    var fields by rememberSaveable {mutableStateOf(current.targets.fieldsFor(nutrientsList))}
    val tracker=Tracking(master,selected.toSet())
    val visible=tracker.visible.mapTo(hashSetOf()) {it.key}
    val amounts=fields.filterKeys {it in visible}.readAmounts(current.targets)?.takeIf {it.validAmounts()}
    Column(Modifier.fillMaxSize().padding(horizontal=18.dp)) {
        Row(Modifier.padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
            RoundButton("back","Back",Snow,Panel,vm.nav::close)
            Title("Nutrition",24,modifier=Modifier.padding(start=8.dp))
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f),contentPadding=PaddingValues(vertical=7.dp),
            verticalArrangement=Arrangement.spacedBy(7.dp)) {
            item {
                Column(Modifier.fillMaxWidth().panel().padding(16.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Glyph("check",Mint,19)
                        Title("Calories & macros",18,modifier=Modifier.padding(start=8.dp))
                    }
                    Note("Always on. Select extra nutrients below. Each daily target is optional.",size=13)
                }
            }
            item {Title("Optional tracking",19,modifier=Modifier.padding(vertical=6.dp))}
            fun androidx.compose.foundation.lazy.LazyListScope.options(micro:Boolean) {
                items(nutrientsList.filter {it.micro==micro},key={it.key}) {n->
                    val checked=n.key in selected
                    Column(Modifier.fillMaxWidth().panel(16).padding(horizontal=14.dp,vertical=3.dp)){
                        SwitchRow(n.label,checked) {enabled->selected=if(enabled) selected+n.key else selected-n.key}
                        if(checked) {
                            Input(n.label+" ("+n.unit+")",fields[n.key].orEmpty(),hint="Daily target",digits=7){fields=fields+(n.key to it)}
                            Spacer(Modifier.height(9.dp))
                        }
                    }
                }
            }
            options(false)
            item(key="master") {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Accent.copy(alpha=.12f)).padding(horizontal=14.dp,vertical=8.dp)) {
                    SwitchRow("Micronutrient tracking",master) {master=it}
                    Note("Hiding vitamins and minerals keeps their values and targets.",size=13)
                }
            }
            if(master)options(true)
        }
        if(amounts==null)Note("Check your targets.",color=Pink)
        Spacer(Modifier.height(8.dp))
        Primary("Save nutrition",amounts!=null && !vm.busy) {
            vm.update(book.copy(tracking=tracker.copy(targets=amounts!!.filterValues {it>0})), "Nutrition updated") { vm.nav.close() }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable fun NutrientCard(vm:DiaryModel,book:Book,total:Nutrition) {
    Column(Modifier.fillMaxWidth().panel().clickable {vm.nav.page=Page.NUTRITION}.padding(17.dp),
        verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Title("Daily nutrients",19,modifier=Modifier.weight(1f))
            Glyph("Settings",Accent,18)
        }
        ExtraSummary(book.tracking,total)
        Note("Totals include only recorded values.",size=12)
    }
}
