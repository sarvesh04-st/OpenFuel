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

import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.ExperimentalTextApi

val macroNames = listOf("Protein", "Carbs", "Fat")

@OptIn(ExperimentalTextApi::class)
val Display = FontFamily(
    Font(R.font.space, FontWeight.Bold, variationSettings=FontVariation.Settings(FontVariation.weight(700))),
    Font(R.font.space, FontWeight.Medium, variationSettings=FontVariation.Settings(FontVariation.weight(530)))
)
@Composable fun Title(s:String, size:Int=23, color:Color=Snow, modifier:Modifier=Modifier) {
    Text(s, modifier, color, fontSize=size.sp, fontFamily=Display, fontWeight=FontWeight.Bold, letterSpacing=(-0.5).sp, lineHeight=(size+4).sp)
}
@Composable fun SectionTitle(text:String,modifier:Modifier=Modifier) {
    Text(text,modifier,color=Snow,fontFamily=Display,fontWeight=FontWeight.Bold,letterSpacing=(-.4).sp,
        maxLines=1,autoSize=androidx.compose.foundation.text.TextAutoSize.StepBased(14.sp,20.sp))
}
@Composable fun Note(s:String, modifier:Modifier=Modifier, color:Color=Mist, size:Int=14) {
    Text(s,modifier,color,fontSize=size.sp,lineHeight=(size+6).sp)
}

val paths=mapOf(
    "export" to "M12 2V15M7 10L12 15L17 10M3 15V20Q3 21 4 21H20Q21 21 21 20V15",
    "bolt" to "M14 2L4 14H11L10 22L20 10H13Z",
    "star" to "M12 2L15.1 8.5L22 9.4L17 14.4L18.2 21.2L12 17.9L5.8 21.2L7 14.4L2 9.4L8.9 8.5Z",
    "repeat" to "M3 12Q3 4 11 4H20M16 1L20 4L16 8M21 12Q21 20 13 20H4M8 16L4 20L8 23",
    "stack" to "M2 7L12 2L22 7L12 12ZM2 12L12 17L22 12M2 17L12 22L22 17",
    "check" to "M4 13L9 18L20 6",
    "trash" to "M3 6H21M9 6V3H15V6M5 6L6 21H18L19 6M10 10V17M14 10V17",
    "raise" to "M12 20V4M5 11L12 4L19 11",
    "lower" to "M12 4V20M5 13L12 20L19 13",
    "layout" to "M3 3H21V11H3ZM3 15H10V21H3ZM14 15H21V21H14Z",
    "brush" to "M10 14L18 3Q20 1 22 4L13 16ZM10 14Q5 13 5 17Q5 20 2 21Q13 23 13 16Z",
    "vibrate" to "M8 4H16V20H8ZM4 7V17M1 10V14M20 7V17M23 10V14",
    "eye" to "M2 12Q12 -3 22 12Q12 27 2 12ZM9 12A3 3 0 1 0 15 12A3 3 0 1 0 9 12",
    "Diary" to "M5 21Q3 21 3 19V5Q3 3 5 3H18Q20 3 20 5V19Q20 21 18 21ZM8 3V21M12 8H16M12 12H15",
    "Trends" to "M3 19V14M9 19V10M15 19V13M21 19V5M3 9L9 4L15 7L20 2",
    "Foods" to "M4 4Q4 2 6 2H18Q20 2 20 4V22L12 17L4 22ZM9 8H15M12 5V11",
    "Settings" to "M3 6H6M12 6H21M3 17H12M18 17H21M6 6A3 3 0 1 0 12 6A3 3 0 1 0 6 6M12 17A3 3 0 1 0 18 17A3 3 0 1 0 12 17",
    "Breakfast" to "M2 17H22M6 21H18M6 17A6 6 0 0 1 18 17M12 3V7M4 7L6 9M20 7L18 9M2 12L3 12M22 12L21 12",
    "Lunch" to "M7 12A5 5 0 1 0 17 12A5 5 0 1 0 7 12M12 1V4M12 20V23M1 12H4M20 12H23M4 4L6 6M18 18L20 20M4 20L6 18M18 6L20 4",
    "Dinner" to "M10 3A9 9 0 1 0 21 14Q9 17 10 3ZM18 2V8M15 5H21",
    "Snacks" to "M12 8Q2 3 3 14Q5 24 12 21Q19 24 21 14Q22 3 12 8ZM12 8Q12 2 7 2M13 5Q14 1 18 2Q17 5 13 5",
    "add" to "M4 12H20M12 4V20", "minus" to "M4 12H20",
    "back" to "M20 12H4M11 5L4 12L11 19", "next" to "M9 6L15 12L9 18",
    "down" to "M6 9L12 15L18 9", "close" to "M5 5L19 19M19 5L5 19",
    "edit" to "M4 16L17 3Q18 2 19 3L21 5Q22 6 21 7L8 20L3 21ZM14 6L18 10",
    "water" to "M12 2Q5 11 5 15A7 7 0 0 0 19 15Q19 11 12 2ZM9 15Q9 17 11 18",
    "weight" to "M6 3H18Q21 3 21 6V18Q21 21 18 21H6Q3 21 3 18V6Q3 3 6 3ZM7 9Q12 5 17 9M12 12L14 8",
    "calendar" to "M5 5H19Q21 5 21 7V19Q21 21 19 21H5Q3 21 3 19V7Q3 5 5 5ZM7 3V7M17 3V7M3 10H21M8 14H10M14 14H16M8 17H10",
    "up" to "M5 19L19 5M6 5H19V18", "copy" to "M4 15V4H15M8 8H20V20H8Z",
    "search" to "M3 10A7 7 0 1 1 17 10A7 7 0 1 1 3 10M15 15L21 21",
    "goal" to "M3 12A9 9 0 1 0 21 12A9 9 0 1 0 3 12M8 12A4 4 0 1 0 16 12A4 4 0 1 0 8 12",
    "flame" to "M12 0C14 7 22 8 21 16C20 26 3 27 3 15Q3 11 6 8Q6 12 9 13C7 8 12 4 12 0Z",
    "spark" to "M13 7Q13 13 19 15Q13 15 12 21Q11 15 5 14Q11 14 13 7Z"
)
@Composable fun Glyph(name:String, color:Color=Snow, size:Int=23, modifier:Modifier=Modifier, cut:Color=Night) {
    val p=remember(name) { PathParser().parsePathString(paths.getValue(when(name){"pinned"->"star";"Analytics"->"Trends";else->name})).toPath() }
    val star=remember { PathParser().parsePathString(paths.getValue("spark")).toPath() }
    Canvas(modifier.size(size.dp)) {
        scale(this.size.width/24f,pivot=Offset.Zero) {
            if (name=="flame") {
                drawPath(p,color)
                drawPath(star,cut)
            } else if(name=="pinned") drawPath(p,color)
            else drawPath(p,color,style=Stroke(if (name=="add") 2.2f else 1.8f,cap=StrokeCap.Round,join=StrokeJoin.Round))
        }
    }
}
@Composable fun RoundButton(icon:String, label:String, color:Color=Accent, bg:Color=Raised, action:()->Unit) {
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(role=Role.Button,onClick=action)
        .semantics { contentDescription=label },contentAlignment=Alignment.Center) {
        Box(Modifier.size(36.dp).background(bg,CircleShape),contentAlignment=Alignment.Center) { Glyph(icon,color,19) }
    }
}
@Composable fun Primary(label:String, enabled:Boolean=true, click:()->Unit) {
    Button(click,Modifier.fillMaxWidth().heightIn(min=54.dp),enabled=enabled,shape=RoundedCornerShape(18.dp)) {
        Text(label,fontSize=16.sp,fontWeight=FontWeight.Bold)
    }
}
@Composable fun Modifier.panel(radius:Int=22) = clip(RoundedCornerShape(radius.dp)).background(Panel)
fun LocalDate.fmt(pattern:String) = format(DateTimeFormatter.ofPattern(pattern,Locale.ENGLISH))
@Composable fun Confirm(title:String, description:String, ok:String, close:()->Unit, confirm:()->Unit) {
    AlertDialog(onDismissRequest=close, title={ Title(title,21) },text={ Note(description) },
        confirmButton={ TextButton(confirm) { Text(ok) } }, dismissButton={ TextButton(close) { Text("Cancel") } })
}
