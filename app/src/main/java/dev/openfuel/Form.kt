package dev.openfuel

import androidx.compose.foundation.*
import androidx.compose.foundation.selection.toggleable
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

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.TextAutoSize

// Explicit links skip the meal chips, switches and quantity buttons on IME Next.
class InputStep(val focus:FocusRequester,val next:FocusRequester?)
@Composable fun inputSteps(count:Int) = remember(count) {
    val focus=List(count){FocusRequester()}
    focus.mapIndexed {i,item -> InputStep(item,focus.getOrNull(i+1))}
}

@Composable fun Form(vm:DiaryModel, title:String, action:String, valid:Boolean, save:()->Unit, back:()->Unit=vm.nav::close,
                     dirty:Boolean=false, summary:(@Composable ()->Unit)?=null,
                     children:@Composable ColumnScope.()->Unit) {
    var discarding by rememberSaveable {mutableStateOf(false)}
    fun leave() {if(dirty) discarding=true else back()}
    BackHandler(enabled=dirty) {leave()}
    if(discarding) Confirm("Discard changes?","Cancel to keep editing. Discarding removes your unsaved changes.",
        "Discard",{discarding=false}) {discarding=false;back()}
    Column(Modifier.fillMaxSize().imePadding().padding(horizontal=18.dp)) {
        Row(Modifier.padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
            RoundButton("back","Back",Snow,Panel,::leave)
            Spacer(Modifier.width(8.dp))
            Title(title,24)
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical=8.dp),
            verticalArrangement=Arrangement.spacedBy(15.dp),content=children)
        summary?.invoke()
        Spacer(Modifier.height(8.dp))
        Primary(action,valid && !vm.busy,save)
        Spacer(Modifier.height(12.dp))
    }
}
@Composable fun Input(label:String,text:String,modifier:Modifier=Modifier,numeric:Boolean=true,
                      hint:String="",digits:Int=5,whole:Boolean=false,unitHint:String="",
                      step:InputStep?=null,issue:String?=null,onChange:(String)->Unit) {
    val focus=LocalFocusManager.current
    val keyboard=LocalSoftwareKeyboardController.current
    val action=if(step!=null && step.next==null) ImeAction.Done else ImeAction.Next
    val choices=if(numeric)text.numberChoices() else null
    val problem=when {
        choices!=null -> null
        numeric && text.isNotEmpty() && whole && text.wholeAmount()==null -> "Enter a whole number up to 99,999"
        numeric && text.isNotEmpty() && !whole && text.number()==null -> "Use a number with up to 3 decimals"
        numeric && !whole && digits==7 && (text.number() ?: 0.0)>9999999.0 -> "Maximum 9,999,999"
        numeric && !whole && digits==5 && (text.number() ?: 0.0)>99999.0 -> "Maximum 99,999"
        else -> issue
    }
    val unit=when {
        unitHint.isNotBlank()->unitHint
        label.startsWith("Copies to keep")->"copies"
        label.endsWith(")") && !label.endsWith("(optional)")->label.substringAfterLast('(').dropLast(1)
        label.startsWith("Weekly calories")->"kcal"
        label in dimensions->"cm"
        label=="Grams"->"g"
        label=="Servings"->"servings"
        else->""
    }
    Column(modifier.fillMaxWidth()) {
        OutlinedTextField(text,{ new ->
            if(!numeric) {
                if(new.length<=80)onChange(new.replace("\n"," "))
            } else {
                // Keep invalid edits visible so Save cannot silently commit the last valid value.
                val cleaned=new.trim()
                onChange(if(cleaned.length<=32)cleaned else cleaned.take(31)+"…")
            }
        },if(step==null) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().focusRequester(step.focus),
            label={ Text(label,maxLines=1,fontSize=14.sp,overflow=TextOverflow.Ellipsis) },
            isError=problem!=null || choices!=null,
            supportingText=if(problem==null) null else ({Text(problem,fontSize=12.sp,color=Pink)}),
            placeholder={ if(hint.isNotEmpty()) Text(hint,color=Mist,fontSize=14.sp) },singleLine=true,
            keyboardOptions=if(numeric) KeyboardOptions(keyboardType=if(whole)KeyboardType.Number else KeyboardType.Decimal,imeAction=action)
                else KeyboardOptions(capitalization=KeyboardCapitalization.Sentences,imeAction=action),
            keyboardActions=if(step==null) KeyboardActions.Default else KeyboardActions(
                onNext={step.next?.requestFocus()},
                onDone={focus.clearFocus();keyboard?.hide()}),
            colors=OutlinedTextFieldDefaults.colors(unfocusedBorderColor=MaterialTheme.colorScheme.outlineVariant,
                unfocusedContainerColor=Panel,focusedContainerColor=Panel),
            shape=RoundedCornerShape(16.dp))
        if(choices!=null) {
            Note(if(whole)"Use a whole number" else "Choose a value",color=Accent,size=12)
            for(value in listOf(choices.decimal,choices.grouped)) {
                val allowed=if(whole)value.wholeAmount()!=null else value.substringBefore('.').length<=digits
                TextButton({onChange(value)},enabled=allowed,contentPadding=PaddingValues(horizontal=3.dp)) {
                    Text("Use "+value+if(unit.isEmpty())"" else " "+unit,fontSize=13.sp)
                }
            }
        }
    }
}
@Composable fun Choices(options:List<String>, choice:Int, change:(Int)->Unit) {
    Row(Modifier.fillMaxWidth().panel(17).padding(4.dp),horizontalArrangement=Arrangement.spacedBy(2.dp)) {
        options.forEachIndexed { i,label ->
            val active=choice==i
            Box(Modifier.weight(1f).heightIn(min=43.dp).clip(RoundedCornerShape(13.dp))
                .background(if(active) Accent else Color.Transparent).clickable {change(i)}
                .semantics { selected=active }.padding(horizontal=2.dp),contentAlignment=Alignment.Center) {
                Text(label,color=if(active) Ink else Mist,fontWeight=FontWeight.SemiBold,
                    maxLines=1,autoSize=TextAutoSize.StepBased(9.sp,14.sp))
            }
        }
    }
}
fun portionIssue(value:String,amount:Double?,total:Nutrition?):String? = when {
    value.isBlank() || amount!=null && amount<0.001 -> "Enter at least 0.001"
    total!=null && !total.valid() -> "Reduce this portion to fit the nutrient limits"
    else -> null
}

@Composable fun NutrientFields(fields:List<String>,estimate:Boolean,steps:List<InputStep> = emptyList(),change:(List<String>)->Unit) {
    val labels=listOf("Calories (kcal)","Protein (g)","Carbs (g)","Fat (g)")
    val tooHigh=estimate && fields[0].isBlank() &&
        fields.drop(1).all {it.isBlank() || it.number()!=null} && nutrition(fields)==null
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
        repeat(2) { r -> Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            repeat(2) { c ->
                val i=2*r+c
                val hint=if(i==0 && estimate) "Auto" else ""
                Input(labels[i],fields[i],Modifier.weight(1f),hint=hint,step=steps.getOrNull(i),
                    issue=if(i==0 && tooHigh) "Estimate exceeds 99,999 kcal" else null) { s ->
                    change(fields.toMutableList().apply { set(i,s) })
                }
            }
        } }
    }
}
@Composable fun SwitchRow(label:String, checked:Boolean, enabled:Boolean=true, set:(Boolean)->Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp).toggleable(checked,enabled=enabled,role=Role.Switch,onValueChange=set),verticalAlignment=Alignment.CenterVertically) {
        Text(label,Modifier.weight(1f),fontSize=15.sp)
        FuelSwitch(checked,null,enabled=enabled)
    }
}
@Composable fun MetricsEditor(vm:DiaryModel,book:Book) {
    val day=vm.nav.day
    val m=book.stats(day)
    var water by rememberSaveable { mutableStateOf(if(m.water==0) "" else m.water.toString()) }
    var weight by rememberSaveable { mutableStateOf(m.weight.field()) }
    val ml=water.wholeAmount()
    val kg=if(weight.isEmpty()) 0.0 else weight.number()
    Form(vm,"Daily check-in","Save check-in",ml!=null && kg!=null && kg<=999.99,{
        vm.update(book.record(day, Metrics(ml!!,kg!!))) { vm.nav.close() }
    }) {
        Note(day.fmt("EEEE, d MMMM yyyy"))
        Input("Water (ml)",water,whole=true) {water=it}
        val glass = vm.preferences.look.glass
        Row(horizontalArrangement=Arrangement.spacedBy(9.dp)) {
            listOf(-glass,glass,glass * 2).forEach { delta ->
                OutlinedButton({ water=((ml?:0)+delta).coerceIn(0,99999).toString() },Modifier.weight(1f),contentPadding=PaddingValues(4.dp)) {
                    Text(if(delta>0) "+$delta ml" else "$delta ml")
                }
            }
        }
        Input("Weight (kg)",weight) {weight=it}
        Note("Clear a field to remove its entry for this day.")
    }
}
