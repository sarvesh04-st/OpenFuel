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

@Composable fun MealChoices(book:Book, selected:Int, change:(Int)->Unit) {
    Choices(book.slots.map {it.label},book.slots.indexOfFirst {it.id==selected}) {change(book.slots[it].id)}
}

@Composable fun MealSetup(vm: DiaryModel, book: Book) {
    var names by rememberSaveable { mutableStateOf(meals.indices.map { book.slot(it).label }) }
    var icons by rememberSaveable { mutableStateOf(meals.indices.map { book.slot(it).icon }) }
    var order by rememberSaveable { mutableStateOf(book.slots.map { it.id }) }
    var editing by rememberSaveable { mutableIntStateOf(-1) }
    val slots = order.map { MealSlot(it,names[it].trim(),icons[it]) }
    Form(vm,"Customize meals","Save meals",slots.validSlots(),{
        vm.update(book.copy(slots=slots),"Meals updated") {vm.nav.close()}
    }) {
        Note("Tap an icon to change it. Renaming a meal updates the label everywhere, including past entries.")
        order.forEachIndexed { position,id ->
            key(id) {
                Column(Modifier.fillMaxWidth().panel().padding(horizontal=10.dp,vertical=12.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        RoundButton(icons[id],"Meal icon "+(id+1),mealColors[id]) {editing=if(editing==id) -1 else id}
                        Input("Meal "+(id+1),names[id],Modifier.weight(1f),numeric=false) { value ->
                            if(value.length<=22) names=names.toMutableList().apply {set(id,value)}
                        }
                        for(step in listOf(-1,1)) {
                            val target=position+step
                            IconButton({
                                order=order.toMutableList().apply {add(target,removeAt(position))}
                            },Modifier.width(38.dp).semantics { contentDescription="Move meal "+(id+1)+if(step<0)" up" else " down" },
                                enabled=target in order.indices) {
                                Glyph(if(step<0)"raise" else "lower",if(target in order.indices) Accent else Raised,18)
                            }
                        }
                    }
                    if(editing==id) mealIcons.chunked(6).forEach { line ->
                        Row(Modifier.fillMaxWidth()) {
                            line.forEach { icon ->
                                IconButton({icons=icons.toMutableList().apply {set(id,icon)};editing=-1},
                                    Modifier.weight(1f).semantics {contentDescription="Choose "+icon}) {
                                    Glyph(icon,if(icon==icons[id]) Accent else Mist,21,cut=Panel)
                                }
                            }
                        }
                    }
                }
            }
        }
        if(!slots.validSlots()) Note("Use four different names, up to 22 characters each.",color=Pink)
        TextButton({names=meals; icons=meals; order=meals.indices.toList(); editing=-1}) { Text("Use default names and order") }
    }
}
