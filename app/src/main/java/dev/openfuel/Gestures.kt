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

import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import kotlin.math.abs

// Resolve the axis once, before consuming movement. A nested entry or week strip
// owns its swipe. Diagonal and multi-touch releases never commit an action.
private fun Modifier.horizontalSwipe(key:Any,travel:(Float)->Unit,finish:(Float)->Unit) =
    pointerInput(key) {
        awaitEachGesture {
            val start=awaitFirstDown(requireUnconsumed=false)
            var claimed=false
            try {
                while(true) {
                    val event=awaitPointerEvent()
                    val change=event.changes.singleOrNull() ?: break
                    if(change.id!=start.id || change.isConsumed) break
                    val delta=change.position-start.position
                    val horizontal=abs(delta.x)>abs(delta.y)*1.25f
                    if(!change.pressed) {
                        if(claimed && horizontal) finish(delta.x)
                        break
                    }
                    if(!claimed) {
                        if(delta.getDistance()<viewConfiguration.touchSlop) continue
                        if(!horizontal) break
                        claimed=true
                    }
                    change.consume()
                    travel(delta.x)
                }
            } finally {
                if(claimed) travel(0f)
            }
        }
    }

@Composable fun Modifier.daySwipe(nav:Navigation,step:Long=1L):Modifier {
    val pulse=feedback()
    val threshold=with(LocalDensity.current) {68.dp.toPx()}
    val reduced=currentLook.reduced
    var distance by remember {mutableFloatStateOf(0f)}
    val slide=animateFloatAsState(distance.coerceIn(-threshold,threshold)*.18f,
        if(reduced || distance!=0f) snap() else spring(stiffness=540f),label="Day swipe")
    return horizontalSwipe(Triple(nav,step,threshold),{distance=it}) { dx ->
        if(abs(dx)>=threshold) {
            val next=nav.day.plusDays(if(dx<0) step else -step)
            if(next.year in 1900..2200) {
                nav.day=next
                pulse(false)
            }
        }
    }.graphicsLayer {translationX=if(reduced) 0f else slide.value}
}

@Composable fun EntryActions(vm:DiaryModel,entry:Entry) {
    val nav=vm.nav
    var confirm by rememberSaveable(entry.id) { mutableStateOf(false) }
    var offset by remember { mutableFloatStateOf(0f) }
    val reduced=currentLook.reduced
    val pulse=feedback()
    val threshold=with(LocalDensity.current) { 74.dp.toPx() }
    val position=if(reduced) offset else animateFloatAsState(offset,if(offset!=0f) snap() else spring(stiffness=620f),label="Entry drag").value
    val edit={ nav.draft=Draft(entry.meal,entry) }
    if(confirm) {
        Confirm("Delete this entry?",entry.food.name+" • "+entry.portion+" • "+entry.date.fmt("d MMM"),
            "Delete",{confirm=false}) {
            vm.book?.let { data ->
                vm.update(data.copy(entries=data.entries.filterNot { it.id==entry.id }).reopen(entry.date),"Entry deleted") {
                    confirm=false
                    pulse(false)
                }
            }
        }
    }
    val background=Panel
    Box(Modifier.fillMaxWidth().clipToBounds().horizontalSwipe(entry to threshold,{dx ->
        if(abs(dx)>=threshold && abs(offset)<threshold) pulse(false)
        offset=dx.coerceIn(-threshold*1.45f,threshold*1.45f)
    }) {shift ->
        when {
            shift>=threshold -> edit()
            shift<=-threshold -> confirm=true
        }
    }) {
        if(abs(position)>0.5f) {
            val right=position>0f
            val color=if(right) Accent else Pink
            Box(Modifier.matchParentSize().background(color.copy(alpha=if(abs(position)>=threshold) .25f else .12f))
                .padding(horizontal=23.dp),contentAlignment=if(right) Alignment.CenterStart else Alignment.CenterEnd) {
                Glyph(if(right) "edit" else "trash",color,22)
            }
        }
        Row(Modifier.fillMaxWidth().graphicsLayer { translationX=position }.background(background)
            .clickable(onClickLabel="Edit entry",onClick=edit).semantics {
                customActions=listOf(CustomAccessibilityAction("Delete entry") { confirm=true; true })
            }.padding(horizontal=20.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(entry.food.name)
                val info=entry.details(vm.book!!.gym)
                if(info.isNotEmpty()) Note(info,color=Accent,size=12)
                Note(entry.portion+"  ·  "+entry.total.kcal.display(0)+" kcal",size=13)
            }
            Glyph("edit",Accent,18)
        }
    }
}
