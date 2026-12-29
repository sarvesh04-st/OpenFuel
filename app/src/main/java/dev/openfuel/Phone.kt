package dev.openfuel

import androidx.activity.compose.BackHandler
import androidx.core.content.edit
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

import android.Manifest
import android.app.*
import android.appwidget.AppWidgetManager
import android.content.*
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.view.WindowManager
import androidx.annotation.RequiresApi
import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime

fun DiaryModel.shortcut(name:String) {
    if(nav.inForm) {message="Finish the current edit first.";return}
    val slot=if(name.startsWith("meal")) name.removePrefix("meal").toIntOrNull()?.takeIf {it in meals.indices} else null
    if(slot==null && name !in listOf("quick","water","planner","diary","log","supplements")) return
    nav.refresh()
    nav.tab=0
    nav.day=nav.today
    nav.weekly=false
    nav.quickMeal=slot
    when(if(slot!=null) "quick" else name) {
        "quick" -> nav.fast=FastPage.QUICK
        "water" -> nav.metrics=true
        "planner" -> nav.page=Page.PLANNER
        "supplements" -> if(book?.gym?.supplements==true) nav.page=Page.SUPPLEMENTS
        "log" -> nav.add()
    }
}

fun Activity.secureWindow(enabled:Boolean) {
    val flag=WindowManager.LayoutParams.FLAG_SECURE
    if(enabled) window.addFlags(flag) else window.clearFlags(flag)
}

@RequiresApi(30)
private fun authenticate(activity:MainActivity,done:(Boolean)->Unit) {
    val flags=BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
    val manager=activity.getSystemService(BiometricManager::class.java)
    if(manager==null || manager.canAuthenticate(flags)!=BiometricManager.BIOMETRIC_SUCCESS) {
        done(false);return
    }
    val prompt=BiometricPrompt.Builder(activity).setTitle("Unlock $APP_NAME")
        .setSubtitle("Use biometrics or your device screen lock").setAllowedAuthenticators(flags).build()
    prompt.authenticate(CancellationSignal(),activity.mainExecutor,object:BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result:BiometricPrompt.AuthenticationResult) {done(true)}
        override fun onAuthenticationError(errorCode:Int,errString:CharSequence) {done(false)}
    })
}

@Composable fun LockScreen(activity:MainActivity) {
    var error by remember {mutableStateOf(false)}
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(28.dp),verticalArrangement=Arrangement.Center,
        horizontalAlignment=Alignment.CenterHorizontally) {
        Glyph("flame",Accent,55)
        Title("$APP_NAME is locked",24,modifier=Modifier.padding(vertical=18.dp))
        Primary("Unlock",Build.VERSION.SDK_INT>=30) {
            if(Build.VERSION.SDK_INT>=30) authenticate(activity) { ok ->
                if(ok) activity.locked=false else error=true
            }
        }
        if(error) Note("Unlock with a screen lock or supported biometric. If needed, check your phone’s security settings.")
    }
}

val reminderLabels=listOf("Breakfast","Lunch","Dinner","Snacks","Water")
private val defaultMinutes=listOf(480,780,1200,990,900)
private const val channel="diary_reminders"
fun nextReminder(time:ZonedDateTime,minutes:Int):ZonedDateTime {
    val next=reminderAt(time.toLocalDate(),minutes,time.zone)
    return if(next>time)next else reminderAt(time.toLocalDate().plusDays(1),minutes,time.zone)
}

fun scheduleReminder(c:Context,i:Int) {
    val prefs=c.privateSettings()
    val alarm=c.getSystemService(AlarmManager::class.java) ?: return
    val intent=Intent(c,ReminderReceiver::class.java).setAction("dev.openfuel.remind").putExtra("index",i)
    val whenNext=nextReminder(ZonedDateTime.now(),prefs.getInt("time$i",defaultMinutes[i]))
    intent.putExtra("due",whenNext.toInstant().toEpochMilli())
    val action=PendingIntent.getBroadcast(c,100+i,intent,PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    if(!prefs.getBoolean("enabled$i",false)) {alarm.cancel(action);return}
    alarm.set(AlarmManager.RTC_WAKEUP,whenNext.toInstant().toEpochMilli(),action)
}

class ReminderReceiver:BroadcastReceiver() {
    override fun onReceive(context:Context,intent:Intent) {
        if(intent.action!="dev.openfuel.remind") {
            val onlyDate=intent.action==Intent.ACTION_DATE_CHANGED
            if(!onlyDate)reminderLabels.indices.forEach {scheduleReminder(context,it)}
            rescheduleDoses(context,goAsync(),false,refreshOnly=onlyDate)
            return
        }
        val i=intent.getIntExtra("index",-1)
        val due=intent.getLongExtra("due",0L)
        if(i !in reminderLabels.indices)return
        scheduleReminder(context,i)
        postReminder(context,i,due,ZonedDateTime.now())
    }
}

internal fun postReminder(context:Context,i:Int,due:Long,now:ZonedDateTime) {
    val prefs=context.privateSettings()
    if(!prefs.getBoolean("enabled$i",false) || !notificationsAllowed(context))return
    val date=Instant.ofEpochMilli(due).atZone(now.zone)
    val minutes=prefs.getInt("time$i",defaultMinutes[i])
    if(date>now || date.toLocalDate()!=now.toLocalDate() || reminderAt(now.toLocalDate(),minutes,now.zone)!=date ||
        prefs.getLong("postedReminder$i",0L)==due)return
    val manager=context.getSystemService(NotificationManager::class.java) ?: return
    manager.createNotificationChannel(NotificationChannel(channel,"Diary reminders",NotificationManager.IMPORTANCE_DEFAULT))
    val name=if(i==4) "Water" else context.privateSettings().getString("meal$i",reminderLabels[i])
    val text=if(context.privateSettings().getBoolean("locked",false)) "Time to check your diary" else "$name reminder"
    val notification=Notification.Builder(context,channel).setSmallIcon(R.drawable.flame_layer)
        .setContentTitle(APP_NAME).setContentText(text).setAutoCancel(true)
        .setVisibility(Notification.VISIBILITY_PRIVATE)
        .setContentIntent(openAction(context,if(i==4) "water" else "meal$i")).build()
    try {
        manager.notify(100+i,notification)
        prefs.edit {putLong("postedReminder$i",due)}
    } catch(_:SecurityException) {
        // Permission may be revoked between the check and posting.
    }
}

@Composable private fun ReminderOptions(vm:DiaryModel,book:Book) {
    val context=LocalContext.current
    val prefs=context.privateSettings()
    var tick by remember { mutableIntStateOf(0) }
    var requested by rememberSaveable { mutableIntStateOf(-1) }
    fun toggle(i:Int,on:Boolean) {
        prefs.edit().putBoolean("enabled$i",on).apply()
        scheduleReminder(context,i)
        if(!on) context.getSystemService(NotificationManager::class.java)?.cancel(100+i)
        tick++
    }
    val request=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if(granted && requested in reminderLabels.indices) toggle(requested,true)
        else vm.message="Notifications are off. You can enable them in Android settings."
        requested=-1
    }
    Title("Reminders",20)
    Note("Choose a daily time for each reminder. Android may delay delivery to save battery.",size=13)
    Column(Modifier.fillMaxWidth().panel().padding(14.dp)) {
        reminderLabels.indices.forEach { i ->
            val name=if(i==4)"Water" else book.slot(i).label
            val minutes=remember(tick,i) {prefs.getInt("time$i",defaultMinutes[i])}
            val enabled=remember(tick,i) {prefs.getBoolean("enabled$i",false)}
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(name,Modifier.weight(1f))
                TextButton({
                    TimePickerDialog(context,{_,h,m ->
                        prefs.edit().putInt("time$i",h*60+m).apply()
                        scheduleReminder(context,i);tick++
                    },minutes/60,minutes%60,true).show()
                },Modifier.semantics {contentDescription="Set reminder for $name"}) {
                    Text(LocalTime.of(minutes/60,minutes%60).toString())
                }
                FuelSwitch(enabled,{ value ->
                    if(value && Build.VERSION.SDK_INT>=33 &&
                        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) {
                        requested=i
                        request.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else toggle(i,value)
                },Modifier.semantics {contentDescription="$name reminder"})
            }
        }
    }
    TextButton({
        runCatching {context.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,context.packageName))}
            .onFailure {vm.message="Open notification controls in your phone settings."}
    }) {Text("Android notification controls")}
}

@Composable fun AndroidOptions(vm:DiaryModel,book:Book) {
    val activity=androidx.activity.compose.LocalActivity.current as MainActivity
    val prefs=activity.privateSettings()
    var locked by remember {mutableStateOf(prefs.getBoolean("locked",false))}
    val manager=remember {AppWidgetManager.getInstance(activity)}
    ToolScreen("Android & privacy",vm.nav::close) {
        Title("App lock",20)
        if(Build.VERSION.SDK_INT>=30) {
            Column(Modifier.fillMaxWidth().panel().padding(horizontal=15.dp,vertical=10.dp)) {
                SwitchRow("Biometrics or screen lock",locked) {enable ->
                    authenticate(activity) { ok ->
                        if(ok) {
                            prefs.edit().putBoolean("locked",enable).apply()
                            locked=enable
                            activity.secureWindow(enable)
                            refreshWidgets(activity,book)
                        } else vm.message="Lock unchanged. Check your phone’s screen lock and try again."
                    }
                }
                Note("Lock when the app leaves the foreground. Hide widget totals and screen previews. Keep a device lock configured.",size=13)
            }
        } else Note("Available on Android 11 and newer.")
        Title("Home screen",20)
        Note("Add a widget here or from your launcher. Long-press the app icon for quick actions.",size=13)
        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            listOf(ProgressWidget::class.java,AddWidget::class.java).forEachIndexed { i,provider ->
                OutlinedButton({
                    val pin=runCatching {manager!=null && manager.isRequestPinAppWidgetSupported &&
                        manager.requestPinAppWidget(ComponentName(activity,provider),null,null)}.getOrDefault(false)
                    if(!pin) vm.message="Use your home screen’s widget menu to add $APP_NAME."
                },Modifier.weight(1f)) {Text(if(i==0)"Daily totals" else "Quick add")}
            }
        }
        HealthImport(vm,book)
        ReminderOptions(vm,book)
    }
}
