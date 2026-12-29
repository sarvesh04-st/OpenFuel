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
import java.time.format.DateTimeFormatter
import java.util.Locale

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.zIndex

@Composable fun Customize(vm:DiaryModel) {
    val prefs=vm.preferences
    val look=prefs.look
    val pulse=feedback()
    val book=vm.book ?: return
    val day=vm.nav.day
    val total=remember(book,day){book.on(day).total()}
    Column(Modifier.fillMaxSize().padding(horizontal=18.dp)) {
        Row(Modifier.padding(vertical=9.dp),verticalAlignment=Alignment.CenterVertically) {
            RoundButton("back","Back",Snow,Panel) { vm.nav.close() }
            Title("Personalize",25,modifier=Modifier.weight(1f).padding(start=7.dp))
            TextButton({ vm.nav.close() }) { Text("Done") }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top=6.dp,bottom=26.dp),
            verticalArrangement=Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(cardBrush())
                .padding(horizontal=18.dp,vertical=15.dp),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    Text(day.fmt("EEE, d MMM"),color=Ink,fontWeight=FontWeight.Medium,fontSize=14.sp)
                    Text("%,.0f kcal".format(Locale.US,total.kcal),color=Ink,fontFamily=Display,fontWeight=FontWeight.Bold,
                        maxLines=1,autoSize=TextAutoSize.StepBased(16.sp,32.sp))
                    Text(total.summary(),color=Ink,maxLines=1,autoSize=TextAutoSize.StepBased(9.sp,13.sp))
                }
                Spacer(Modifier.width(8.dp))
                Dial(total.kcal, book.target(day).kcal)
            }
            Title("Accent colour",20)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                Tint.entries.forEach { item ->
                    val active=look.tint==item && look.custom==null
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(15.dp)).clickable(role=Role.RadioButton) {
                        if(!active) { prefs.set(look.copy(tint=item,custom=null)); pulse(false) }
                    }.semantics { selected=active }.padding(vertical=3.dp),
                        horizontalAlignment=Alignment.CenterHorizontally, verticalArrangement=Arrangement.spacedBy(6.dp)) {
                        val scale by motionFraction(if(active) 1f else .88f,145,"Swatch")
                        Box(Modifier.size(48.dp).scale(scale).border(1.5.dp,if(active) item.accent else Color.Transparent,CircleShape)
                            .padding(4.dp).background(item.accent,CircleShape),contentAlignment=Alignment.Center) {
                            if(active) Glyph("check",item.ink,23)
                        }
                        Text(item.label,color=if(active) Snow else Mist,fontWeight=FontWeight.Medium,maxLines=1,
                            autoSize=TextAutoSize.StepBased(10.sp,13.sp))
                    }
                }
            }
            Title("Calorie display",19)
            Choices(listOf("Ring","Bar","Minimal"),look.layout) {prefs.set(look.copy(layout=it))}
            SwitchRow("Reduce motion",look.reduced) {prefs.set(look.copy(reduced=it))}
            CustomAccent(prefs)
            Column(Modifier.fillMaxWidth().panel().padding(horizontal=16.dp)) {
                Option("Dinner","AMOLED black","Pure black background",look.black) {
                    prefs.set(look.copy(black=it,light=if(it) false else look.light)); pulse(false)
                }
                HorizontalDivider(color=Raised)
                Option("Lunch","Light theme","Bright surfaces and dark text",look.light) {
                    prefs.set(look.copy(light=it,black=if(it) false else look.black))
                }
                HorizontalDivider(color=Raised)
                Option("vibrate","Haptics","Gestures, logging and goals",look.haptics) {
                    prefs.set(look.copy(haptics=it))
                }
            }
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Title("Diary layout",20,modifier=Modifier.weight(1f))
                TextButton({ prefs.set(look.copy(order=Block.entries.toList(),hidden=optionalBlocks,compactBlocks=emptySet())) },
                    enabled=look.order!=Block.entries || look.hidden!=optionalBlocks || look.compactBlocks.isNotEmpty()) { Text("Reset layout") }
            }
            Note("Tap a section name for a compact or detailed view. Drag the grip to reorder, or use the arrows.",size=13)
            val drag=remember(look.order) {LayoutDrag(look.order)}
            Column(Modifier.fillMaxWidth().panel().padding(vertical=4.dp)) {
                look.order.forEachIndexed { index, block ->
                    key(block) {
                        if(index>0) HorizontalDivider(Modifier.padding(horizontal=14.dp),color=Raised)
                        val shown=block !in look.hidden
                        val moving=drag.active==block
                        Row(Modifier.fillMaxWidth().onSizeChanged {drag.measure(block,it.height)}
                            .zIndex(if(moving) 1f else 0f).offset {IntOffset(0,drag.shift(block))}
                            .background(if(moving) Raised else Color.Transparent)
                            .padding(horizontal=6.dp,vertical=6.dp),
                            verticalAlignment=Alignment.CenterVertically) {
                            DragGrip(prefs,block,drag)
                            val small = block in look.compactBlocks
                            Column(Modifier.weight(1f).clickable(enabled=shown) {
                                val set=if(small) look.compactBlocks-block else look.compactBlocks+block
                                prefs.set(look.copy(compactBlocks=set))
                            }.padding(start=6.dp,top=4.dp,bottom=4.dp)) {
                                Text(block.label,color=if(shown) Snow else Mist,
                                    fontWeight=FontWeight.Medium,fontSize=15.sp,lineHeight=19.sp)
                                if(shown) Note(if(small) "Compact" else "Detailed",color=Accent,size=12)
                            }
                            listOf(-1,1).forEach { delta ->
                                val allowed=index+delta in look.order.indices
                                val direction=if(delta<0) "up" else "down"
                                IconButton({
                                    prefs.set(look.move(block,delta))
                                    pulse(false)
                                },Modifier.semantics { contentDescription="Move "+block.label+" "+direction },enabled=allowed) {
                                    Glyph(if(delta<0) "raise" else "lower",if(allowed) Accent else Mist.copy(alpha=.2f),19)
                                }
                            }
                            FuelSwitch(shown,{ prefs.set(look.toggle(block)) },
                                Modifier.semantics { contentDescription="Show "+block.label },
                                enabled=!shown || look.visible.size>1)
                        }
                    }
                }
            }
            Note("Keep at least one section visible. Hiding a section keeps its data.",size=13)
            SwitchRow("Minimal mode",look.minimal) { prefs.set(look.copy(minimal=it)) }
            Note("Show just calories, macros and meals without changing your layout.",size=13)
            SavedThemes(vm)
            InterfaceOptions(prefs)
            Title("Diary gestures",20)
            Note("Swipe left or right to change the day. Expand a meal and swipe a food right to edit or left to review a deletion.",size=14)
        }
    }
}
@Composable private fun Option(icon:String,title:String,detail:String,on:Boolean,toggle:(Boolean)->Unit) {
    Row(Modifier.fillMaxWidth().toggleable(on,role=Role.Switch,onValueChange=toggle).padding(vertical=14.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Glyph(icon,Accent,22,cut=Panel)
        Column(Modifier.weight(1f).padding(horizontal=12.dp)) {
            Text(title,fontWeight=FontWeight.Medium,fontSize=16.sp)
            Note(detail,size=13)
        }
        FuelSwitch(on,null)
    }
}

@Composable private fun CustomAccent(prefs: Preferences) {
    val look = prefs.look
    var open by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().panel(16).clickable { open=!open }.padding(13.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Spacer(Modifier.size(21.dp).background(Accent,CircleShape))
        Text("Custom colour",Modifier.weight(1f).padding(start=10.dp))
        Glyph(if(open) "down" else "next",Mist,18)
    }
    if(open) {
        val rgb = look.custom ?: look.tint.accent.toArgb()
        Column(Modifier.fillMaxWidth().panel().padding(16.dp)) {
            listOf("Red","Green","Blue channel").forEachIndexed { i,name ->
                val shift=16-8*i
                val value=(rgb shr shift) and 255
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Note(name,Modifier.width(78.dp),size=12)
                    Slider(value.toFloat(),{
                        val bits=(rgb and (255 shl shift).inv()) or (it.toInt() shl shift)
                        prefs.set(look.copy(custom=bits))
                    },Modifier.weight(1f).semantics {contentDescription=name},valueRange=0f..255f)
                    Text(value.toString(),fontSize=13.sp)
                }
            }
            Note("Colour adjusts for contrast. Select a swatch to reset.",size=12)
        }
    }
}

@Composable private fun InterfaceOptions(prefs: Preferences) {
    val look=prefs.look
    Title("Display",20)
    Choices(listOf("Small text","Default","Large text"),look.scale) { prefs.set(look.copy(scale=it)) }
    Choices(listOf("Comfortable","Compact"),if(look.compact) 1 else 0) { prefs.set(look.copy(compact=it==1)) }
    Title("Water glass",20)
    var glass by rememberSaveable { mutableStateOf(look.glass.toString()) }
    Row(verticalAlignment=Alignment.CenterVertically) {
        Input("Glass size (ml)",glass,Modifier.weight(1f),whole=true) {glass=it}
        val amount=glass.toIntOrNull()
        TextButton({ prefs.set(look.copy(glass=amount!!)) },enabled=amount!=null && amount in 1..5000 && amount!=look.glass) {
            Text("Apply")
        }
    }
    Note("Current glass  ·  ${look.glass} ml. Choose 1 to 5000 ml.",size=13)
    Title("Bottom navigation",20)
    SwitchRow("Show tab labels",look.tabLabels) {prefs.set(look.copy(tabLabels=it))}
    Column(Modifier.fillMaxWidth().panel().padding(10.dp)) {
        look.tabs.forEachIndexed { position,i ->
            Row(verticalAlignment=Alignment.CenterVertically) {
                Glyph(tabNames[i],Accent,19)
                Text(tabNames[i],Modifier.weight(1f).padding(start=8.dp))
                for (step in listOf(-1,1)) {
                    val target=position+step
                    IconButton({
                        val order=look.tabs.toMutableList().apply { add(target,removeAt(position)) }
                        prefs.set(look.copy(tabs=order))
                    },Modifier.semantics { contentDescription="Move "+tabNames[i]+if(step<0)" left" else " right" },
                        enabled=target in look.tabs.indices) {
                        Glyph("next",if(target in look.tabs.indices) Accent else Raised,19,Modifier.rotate(if(step<0)180f else 0f))
                    }
                }
            }
        }
    }
}
