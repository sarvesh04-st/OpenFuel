package dev.openfuel

import android.Manifest
import android.app.*
import android.content.Intent
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.*

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk=[34],qualifiers="w360dp-h740dp-xhdpi")
class IntegrationTest {
    @get:Rule val ui=createAndroidComposeRule<MainActivity>()
    private val app get()=ui.activity.application
    private val vm get()=ui.activity.vm
    private val day=LocalDate.now()
    private val b=recoveryFixture(day)
    private fun saved() {
        ui.waitUntil(10000){ui.runOnIdle {!vm.busy}}
        ui.waitForIdle()
    }
    @Before fun start() {
        saved()
        ui.runOnIdle {vm.introduced();vm.update(b)}
        saved()
    }
    @Test fun simulatedRebootAndClockChangesKeepOneMealAlarm() {
        val prefs=app.privateSettings()
        prefs.edit().putBoolean("enabled2",true).putInt("time2",1080).commit()
        val alarms=shadowOf(app.getSystemService(AlarmManager::class.java)!!)
        fun dinnerTime():Long {
            val token=PendingIntent.getBroadcast(app,102,Intent(app,ReminderReceiver::class.java)
                .setAction("dev.openfuel.remind"),PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
            return token?.let {shadowOf(it).savedIntent.getLongExtra("due",0L)} ?: 0L
        }
        fun matching(time:Long)=alarms.scheduledAlarms.count {it.triggerAtMs==time}
        var active=0L
        for(action in listOf(Intent.ACTION_BOOT_COMPLETED,Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED,Intent.ACTION_MY_PACKAGE_REPLACED,Intent.ACTION_DATE_CHANGED)) {
            ui.runOnIdle {ReminderReceiver().onReceive(app,Intent(action))}
            active=dinnerTime()
            assertTrue(active>0L)
            assertEquals(1,matching(active))
        }
        prefs.edit().putBoolean("enabled2",false).commit()
        scheduleReminder(app,2)
        assertEquals(0,matching(active))
    }

    @Test fun notificationsRespectDenialDuplicateDeliveryDisableAndLock() {
        val prefs=app.privateSettings()
        prefs.edit().putBoolean("enabled1",true).putInt("time1",960).commit()
        val manager=app.getSystemService(NotificationManager::class.java)!!
        val notifications=shadowOf(manager)
        val now=day.atTime(16,0).atZone(ZoneId.systemDefault())
        val due=now.toInstant().toEpochMilli()
        fun send() {
            postReminder(app,1,due,now)
            postDoses(app,b.gym,due,now)
        }
        fun silent() {
            assertNull(notifications.getNotification(101))
            assertNull(notifications.getNotification(521))
        }
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        send()
        silent()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        prefs.edit().putBoolean("locked",true).commit()
        send()
        val meal=checkNotNull(notifications.getNotification(101))
        val dose=checkNotNull(notifications.getNotification(521))
        assertEquals("dev.openfuel.meal1",shadowOf(meal.contentIntent).savedIntent.action)
        assertEquals("dev.openfuel.supplements",shadowOf(dose.contentIntent).savedIntent.action)
        assertEquals("Check your diary",dose.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertFalse(meal.extras.getCharSequence(Notification.EXTRA_TEXT).toString().contains("Lunch"))
        manager.cancelAll()
        send()
        silent()
        prefs.edit().putBoolean("enabled1",false).remove("postedDose").remove("postedReminder1").commit()
        postReminder(app,1,due,now)
        postDoses(app,b.gym.copy(supplements=false),due,now)
        silent()
    }

    @Test fun reminderShortcutPreservesUnfinishedEditAndUndoRestoresStock() {
        ui.runOnIdle {vm.shortcut("meal1")}
        assertEquals(1,vm.nav.quickMeal)
        ui.runOnIdle {vm.nav.close();vm.nav.add(1)}
        ui.onNodeWithText("Food name (optional)").performTextReplacement("Still editing")
        ui.runOnIdle {vm.shortcut("supplements")}
        ui.onNodeWithText("Food name (optional)").assertTextContains("Still editing")
        ui.runOnIdle {vm.nav.close();vm.shortcut("supplements")}
        ui.onAllNodesWithText("Example").onLast().performClick()
        saved()
        assertEquals(45.0,vm.book!!.gym.items.single().left!!,0.0)
        assertEquals(b.on(day).total(),vm.book!!.on(day).total())
        ui.runOnIdle {vm.revert(checkNotNull(vm.undo))}
        saved()
        assertEquals(b,vm.book)
        assertEquals(b,decode(File(app.filesDir,"diary.json").readText()))
        ui.runOnIdle {vm.nav.day=day.plusDays(1)}
        ui.onAllNodesWithText("Example").onFirst().assertIsNotEnabled()
        ui.onNodeWithText("Missed",substring=true).assertDoesNotExist()
    }

    @Test fun widgetTracksEditUndoAndMidnightThenRedactsOnLock() {
        fun energy(date:LocalDate)=ui.runOnIdle {
            val view=progressViews(ui.activity,vm.book,date).apply(ui.activity,FrameLayout(ui.activity))
            view.findViewById<TextView>(R.id.widget_energy).text.toString()
        }
        val original=energy(day)
        assertTrue(original.contains("262"))
        ui.runOnIdle {vm.update(b.log(b.entries.single().copy(amount=2.0)),"edited")}
        saved()
        assertNotEquals(original,energy(day))
        ui.runOnIdle {vm.revert(checkNotNull(vm.undo))}
        saved()
        assertEquals(original,energy(day))
        assertTrue(energy(day.plusDays(1)).startsWith("0 "))
        app.privateSettings().edit().putBoolean("locked",true).commit()
        assertEquals("Open diary",energy(day))
    }

    @Test fun backgroundLockHidesContentAndReturnsToDraftAfterUnlock() {
        ui.runOnIdle {vm.nav.add(1)}
        ui.onNodeWithText("Food name (optional)").performTextReplacement("Draft")
        ui.runOnIdle {
            app.privateSettings().edit().putBoolean("locked",true).apply()
            ui.activity.secureWindow(true)
        }
        ui.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        ui.onNodeWithText("MacroFitt is locked").assertExists()
        ui.onNodeWithText("Draft").assertDoesNotExist()
        assertTrue(ui.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE !=0)
        ui.runOnIdle {ui.activity.locked=false}
        ui.onNodeWithText("Food name (optional)").assertTextContains("Draft")
    }

    @Test fun healthReviewRequiresConfirmationAndKeepsWater() {
        var show by androidx.compose.runtime.mutableStateOf(true)
        val model=vm
        ui.runOnIdle {ui.activity.setContent {
            FuelTheme(model.preferences.look) {
                if(show)ReviewWeight(model,b,day,72.5,{show=false}){show=false}
            }
        }}
        ui.onNodeWithText("Cancel").performClick()
        assertEquals(b,model.book)
        ui.runOnIdle {show=true}
        ui.onNodeWithText("Save weight").performClick()
        saved()
        assertEquals(Metrics(500,72.5),model.book!!.stats(day))
        assertEquals(b.entries,model.book!!.entries)
    }
}
