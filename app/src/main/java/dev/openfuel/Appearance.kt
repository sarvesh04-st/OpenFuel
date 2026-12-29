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

import android.content.Context
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity

enum class Tint(val label:String, val accent:Color, val ink:Color) {
    LAVENDER("Lavender",Color(0xFFC9B5FF),Color(0xFF291B43)),
    MINT("Mint",Color(0xFF91E5C4),Color(0xFF102F2D)),
    ORANGE("Orange",Color(0xFFFFB17C),Color(0xFF41200F)),
    BLUE("Blue",Color(0xFF9ACDFF),Color(0xFF122D48)),
    MONO("Mono",Color(0xFFE1E1E1),Color(0xFF161616))
}

enum class Block(val label:String,val icon:String) {
    ENERGY("Calories & macros","flame"), MEALS("Meals","Lunch"), METRICS("Daily check-in","water"),
    QUICK("Food shortcuts","bolt"), WEEK("Weekly budget","Trends"),
    STREAK("Food streak","flame"), NOTES("Daily notes","Diary"),
    MACROS("Separate macros","stack"), WEIGHT("Separate weight","weight"), SUMMARY("Daily summary","Diary")
}

val optionalBlocks = Block.entries.drop(3).toSet()
val tabNames = listOf("Diary","Analytics","Foods","Settings")

data class Look(
    val tint:Tint=Tint.LAVENDER,
    val black:Boolean=false,
    val haptics:Boolean=true,
    val order:List<Block> = Block.entries.toList(),
    val hidden:Set<Block> = optionalBlocks,
    val compactBlocks:Set<Block> = emptySet(),
    val light:Boolean=false,
    val custom:Int?=null,
    val scale:Int=1,
    val compact:Boolean=false,
    val glass:Int=250,
    val tabs:List<Int> = tabNames.indices.toList(),
    val tabLabels:Boolean=true,
    val minimal:Boolean=false,
    val remaining:Boolean=false,
    val layout:Int=0,val reduced:Boolean=false
) {
    val visible get()=order.filterNot { it in hidden }
    fun move(block:Block, delta:Int):Look {
        val i=order.indexOf(block)
        if (i+delta !in order.indices) return this
        return copy(order=order.toMutableList().apply { removeAt(i); add(i+delta,block) })
    }
    fun toggle(block:Block):Look = when {
        block in hidden -> copy(hidden=hidden-block)
        visible.size>1 -> copy(hidden=hidden+block)
        else -> this
    }
}

// Visual preferences stay independent of the user's diary and its backup format.
class Preferences(context:Context) {
    private val prefs=context.getSharedPreferences("appearance",Context.MODE_PRIVATE)
    private fun initial():Look {
        val names=prefs.getString("order","").orEmpty().split(",")
        val order=names.mapNotNull { name -> Block.entries.find { it.name==name } }
        val hidden=prefs.getStringSet("hidden",emptySet()).orEmpty()
        return Look(
            tint=Tint.entries.find { it.name==prefs.getString("accent","") } ?: Tint.LAVENDER,
            black=prefs.getBoolean("amoled",false),
            haptics=prefs.getBoolean("haptics",true),
            order=(order+Block.entries).distinct(),
            hidden=Block.entries.filter { it.name in hidden || (it in optionalBlocks && it.name !in names) }
                .toSet().takeIf { it.size<Block.entries.size } ?: optionalBlocks,
            compactBlocks=Block.entries.filter { it.name in prefs.getStringSet("small",emptySet()).orEmpty() }.toSet(),
            light=prefs.getBoolean("light",false),
            custom=if(prefs.contains("rgb")) prefs.getInt("rgb",0) else null,
            scale=prefs.getInt("scale",1).coerceIn(0,2),
            compact=prefs.getBoolean("compact",false),
            glass=prefs.getInt("glass",250).coerceIn(1,5000),
            tabs=prefs.getString("tabs","").orEmpty().split(",").mapNotNull { it.toIntOrNull() }
                .takeIf { it.sorted()==tabNames.indices.toList() } ?: tabNames.indices.toList(),
            tabLabels=prefs.getBoolean("labels",true),
            minimal=prefs.getBoolean("minimal",false),
            remaining=prefs.getBoolean("remaining",false),layout=prefs.getInt("energy",0).coerceIn(0,2),reduced=prefs.getBoolean("reduced",false)
        )
    }
    var look by mutableStateOf(initial())
        private set
    fun set(value:Look) {
        val old=look
        if(value==old) return
        look=value
        // Publish once, then enqueue only the changed keys. The order doubles as
        // the list of known sections when reading preferences from older builds.
        val edit=prefs.edit()
        if(old.tint!=value.tint) edit.putString("accent",value.tint.name)
        if(old.black!=value.black) edit.putBoolean("amoled",value.black)
        if(old.haptics!=value.haptics) edit.putBoolean("haptics",value.haptics)
        if(old.order!=value.order || old.hidden!=value.hidden) {
            edit.putString("order",value.order.joinToString(","){it.name})
            edit.putStringSet("hidden",value.hidden.map {it.name}.toSet())
        }
        if(old.compactBlocks!=value.compactBlocks) edit.putStringSet("small",value.compactBlocks.map {it.name}.toSet())
        if(old.light!=value.light) edit.putBoolean("light",value.light)
        if(old.scale!=value.scale) edit.putInt("scale",value.scale)
        if(old.compact!=value.compact) edit.putBoolean("compact",value.compact)
        if(old.glass!=value.glass) edit.putInt("glass",value.glass)
        if(old.tabs!=value.tabs) edit.putString("tabs",value.tabs.joinToString(","))
        if(old.tabLabels!=value.tabLabels) edit.putBoolean("labels",value.tabLabels)
        if(old.layout!=value.layout) edit.putInt("energy",value.layout)
        if(old.reduced!=value.reduced) edit.putBoolean("reduced",value.reduced)
        if(old.minimal!=value.minimal) edit.putBoolean("minimal",value.minimal)
        if(old.remaining!=value.remaining) edit.putBoolean("remaining",value.remaining)
        if(old.custom!=value.custom) {
            if(value.custom==null) edit.remove("rgb") else edit.putInt("rgb",value.custom)
        }
        edit.apply()
    }
}

private val LocalLook=compositionLocalOf { Look() }
val currentLook @Composable get()=LocalLook.current
val Accent @Composable get()=MaterialTheme.colorScheme.primary
val Ink @Composable get()=MaterialTheme.colorScheme.onPrimary
val Night @Composable get()=MaterialTheme.colorScheme.background
val Panel @Composable get()=MaterialTheme.colorScheme.surface
val Raised @Composable get()=MaterialTheme.colorScheme.surfaceContainer
val Mono @Composable get()=currentLook.tint==Tint.MONO && currentLook.custom==null
val Pink @Composable get()=if(Mono) Accent else if(currentLook.light) Color(0xFFA62951) else Color(0xFFFFAFC7)
val Mint @Composable get()=if(Mono) Accent else if(currentLook.light) Color(0xFF00654F) else Color(0xFF92E1C0)
val Peach @Composable get()=if(Mono) Accent else if(currentLook.light) Color(0xFFA2430B) else Color(0xFFFFB689)
val Blue @Composable get()=if(Mono) Accent else if(currentLook.light) Color(0xFF1D559E) else Color(0xFF91CDFF)
val Snow @Composable get()=MaterialTheme.colorScheme.onBackground
val Mist @Composable get()=MaterialTheme.colorScheme.onSurfaceVariant
val mealColors @Composable get() = listOf(Peach, Mint, if(Mono) Accent else if(currentLook.light) Color(0xFF6643A7) else Tint.LAVENDER.accent, Pink)
val macroColors @Composable get() = if(Mono || currentLook.light || currentLook.custom!=null) listOf(Ink,Ink,Ink) else
    listOf(Color(0xFF613BC3), Color(0xFF006452), Color(0xFF9B391B))

@Composable fun FuelTheme(look:Look, content:@Composable ()->Unit) {
    val mono=look.tint==Tint.MONO && look.custom==null
    val chosen=look.custom?.let { Color(it) } ?: look.tint.accent
    // Keep text and icons legible across user-selected hues.
    val safe=remember(chosen,look.light) {
        var c=chosen
        if(look.light) {
            while(c.luminance()>.15f) c=lerp(c,Color.Black,.06f)
        } else {
            while(c.luminance()<.38f) c=lerp(c,Color.White,.06f)
        }
        c
    }
    val accent=safe
    val ink=(if(look.light) Color.White else if(look.custom!=null) Color(0xFF101018) else look.tint.ink)
    val canvas=(when {
        look.light -> lerp(Color.White,safe,.045f)
        look.black -> Color.Black
        mono -> Color(0xFF101010)
        else -> lerp(Color(0xFF0A0A0E),safe,.033f)
    })
    val neutral=if(look.light) Color(0xFF1B1922) else if(mono) Color(0xFFF7F7F7) else Color(0xFFF7F5FC)
    val muted=if(look.light) Color(0xFF56515F) else if(mono) Color(0xFFB9B9B9) else Color(0xFFB6B2C2)
    // A light accent overlay keeps the card edges distinct even on pure black.
    val panel=if(look.light) Color.White else accent.copy(alpha=if(look.black) .10f else .073f).compositeOver(canvas)
    val raised=accent.copy(alpha=.09f).compositeOver(panel)
    val scheme=(if(look.light) lightColorScheme() else darkColorScheme()).copy(primary=accent, onPrimary=ink, secondary=accent, onSecondary=ink,
        surface=panel, background=canvas,onBackground=neutral,onSurface=neutral,onSurfaceVariant=muted,
        surfaceVariant=raised, surfaceContainer=raised,surfaceContainerHigh=raised,
        surfaceContainerHighest=raised,outline=muted,outlineVariant=lerp(raised,muted,.38f),
        primaryContainer=raised,onPrimaryContainer=neutral,error=if(mono) neutral else if(look.light) Color(0xFF9A2741) else Color(0xFFFFAFC7))
    val density=LocalDensity.current
    val fontScale=listOf(.9f,1f,1.14f)[look.scale]
    val factor=if(look.compact) .95f else 1f
    val adjusted=remember(density,fontScale,factor) { Density(density.density*factor,density.fontScale*fontScale) }
    CompositionLocalProvider(LocalLook provides look, LocalDensity provides adjusted) {
        MaterialTheme(colorScheme=scheme) {
            Surface(color=canvas,contentColor=neutral) { content() }
        }
    }
}

@Composable fun feedback(): (Boolean)->Unit {
    val view=LocalView.current
    val enabled by rememberUpdatedState(LocalLook.current.haptics)
    return remember(view) {
        { goalReached:Boolean ->
            if (enabled) {
                val event=when {
                    goalReached && Build.VERSION.SDK_INT>=30 -> HapticFeedbackConstants.CONFIRM
                    Build.VERSION.SDK_INT>=27 -> HapticFeedbackConstants.KEYBOARD_TAP
                    else -> HapticFeedbackConstants.VIRTUAL_KEY
                }
                view.performHapticFeedback(event)
            }
            Unit
        }
    }
}

fun goalCrossed(before:Nutrition,after:Nutrition,goals:Nutrition):Boolean =
    goals.values.withIndex().any { (i,target) ->
        target>0 && !after.incomplete(i) && before.values[i]<target && after.values[i]>=target
    }
