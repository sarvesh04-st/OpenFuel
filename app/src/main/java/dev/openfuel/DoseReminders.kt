package dev.openfuel

import android.app.*
import androidx.core.content.edit
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.Executors

private val doseQueue=Executors.newSingleThreadExecutor()
internal fun notificationsAllowed(c:Context)=Build.VERSION.SDK_INT<33 ||
    c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED

internal fun reminderAt(day:LocalDate,minute:Int,zone:ZoneId)=day.atTime(minute/60,minute%60).atZone(zone)

internal fun Gym.nextDose(now:ZonedDateTime):ZonedDateTime? {
    if(!supplements)return null
    return items.filter {it.reminder}.flatMap {s->
        s.times.mapNotNull {m->
            var date=maxOf(s.since,nextReminder(now,m).toLocalDate())
            while(s.active(date) && Dose(date,m) in s.taken)date=date.plusDays(1)
            if(s.active(date))reminderAt(date,m,now.zone) else null
        }
    }.minOrNull()
}

// A nonexistent local time is shifted through the gap. In an overlap only the
// first occurrence fires. Match the instant without changing the diary's minute.
internal fun Gym.dueDoses(due:Long,now:ZonedDateTime):List<Pair<Supplement,Dose>> {
    val whenDue=Instant.ofEpochMilli(due).atZone(now.zone)
    if(due<=0L || whenDue>now || whenDue.toLocalDate()!=now.toLocalDate())return emptyList()
    return scheduled(whenDue.toLocalDate()).filter {(s,d)->
        s.reminder && d !in s.taken && reminderAt(d.date,d.minute,now.zone)==whenDue
    }
}

fun scheduleDoses(context:Context,gym:Gym) {
    val alarm=context.getSystemService(AlarmManager::class.java) ?: return
    val soon=gym.nextDose(ZonedDateTime.now())
    val intent=Intent(context,DoseReceiver::class.java).putExtra("due",soon?.toInstant()?.toEpochMilli() ?: 0L)
    val op=PendingIntent.getBroadcast(context,521,intent,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    if(soon==null) alarm.cancel(op) else alarm.set(AlarmManager.RTC_WAKEUP,soon.toInstant().toEpochMilli(),op)
}

internal fun postDoses(app:Context,gym:Gym,due:Long,now:ZonedDateTime) {
    if(!notificationsAllowed(app))return
    val todo=gym.dueDoses(due,now)
    val prefs=app.privateSettings()
    if(todo.isEmpty() || prefs.getLong("postedDose",0L)==due)return
    val nm=app.getSystemService(NotificationManager::class.java) ?: return
    val channel="supplements"
    nm.createNotificationChannel(NotificationChannel(channel,"Supplements",NotificationManager.IMPORTANCE_DEFAULT))
    val title=if(prefs.getBoolean("locked",false)) "Check your diary"
        else todo.map {it.first.name}.distinct().joinToString(" · ")
    val note=Notification.Builder(app,channel).setSmallIcon(R.drawable.flame_layer)
        .setContentTitle("OpenFuel").setContentText(title).setVisibility(Notification.VISIBILITY_PRIVATE)
        .setContentIntent(openAction(app,"supplements")).setAutoCancel(true).build()
    nm.notify(521,note)
    prefs.edit {putLong("postedDose",due)}
}

internal fun rescheduleDoses(c:Context,pending:BroadcastReceiver.PendingResult?,notify:Boolean,due:Long=0,
                             refreshOnly:Boolean=false) {
    val app=c.applicationContext
    doseQueue.execute {
        try {
            val f=File(app.filesDir,"diary.json")
            val book=if(f.isFile)decode(f.readText()) else Book()
            if(!notify)refreshWidgets(app,book)
            if(!refreshOnly)scheduleDoses(app,book.gym)
            if(notify)postDoses(app,book.gym,due,ZonedDateTime.now())
        } catch(_:Exception) {
            if(!notify)refreshWidgets(app,null)
        } finally {pending?.finish()}
    }
}
class DoseReceiver:BroadcastReceiver() {
    override fun onReceive(context:Context,intent:Intent) {
        rescheduleDoses(context,goAsync(),true,intent.getLongExtra("due",0))
    }
}
