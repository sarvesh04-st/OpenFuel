package dev.openfuel

import android.app.*
import android.appwidget.*
import android.content.*
import android.os.*
import android.view.*
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.*
import android.hardware.biometrics.BiometricManager
import android.health.connect.HealthConnectManager
import java.io.*
import java.time.LocalDate
import java.util.concurrent.CopyOnWriteArrayList

// This instrumentation is present only in the isolated dev.openfuel.probe build.
class PhoneChecks:Instrumentation() {
    private var dataset:String?=null
    override fun onCreate(arguments:Bundle?) {
        super.onCreate(arguments)
        dataset=arguments?.getString("profile")
        start()
    }
    private fun report(label:String) {
        sendStatus(0,Bundle().apply {putString("stream","\n"+label+"\n")})
    }
    private fun await(test:()->Boolean):Boolean {
        repeat(100) {
            var ok=false
            runOnMainSync {ok=test()}
            if(ok)return true
            Thread.sleep(50)
        }
        return false
    }
    override fun onStart() {
        val c=targetContext
        check(c.packageName=="dev.openfuel.probe")
        val data=Book(goals=Nutrition(2100.0,90.0,230.0,65.0),gym=Gym(times=true,supplements=true))
            .log(Entry(LocalDate.now(),0,Food("Test oats",Nutrition(430.0,22.0,63.0,10.0))))
        try {
            val diary=File(c.filesDir,"diary.json")
            check(!diary.exists() && !File(c.filesDir,"snapshots").exists()) {
                "Use a fresh disposable probe. Existing data was left untouched."
            }
            dataset?.let {
                require(it=="sparse" || it=="large")
                profile(it)
                finish(Activity.RESULT_OK,Bundle().apply {putString("stream","Profile complete\n")})
                return
            }
            val prefs=c.privateSettings()
            prefs.edit().putBoolean("locked",false).commit()
            diary.writeText(data.encode())
            val activity=startActivitySync(Intent(c,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
            check(await {activity.vm.book==data})
            waitForIdleSync()
            report("Diary loaded with synthetic data")
            val wm=AppWidgetManager.getInstance(c)
            val providers=wm.getInstalledProvidersForPackage(c.packageName,android.os.Process.myUserHandle())
            report("Widget providers registered: "+providers.size+" pin support: "+wm.isRequestPinAppWidgetSupported)
            runOnMainSync {
                val host=FrameLayout(activity)
                val view=progressViews(activity,data).apply(activity,host)
                check(view.findViewById<TextView>(R.id.widget_energy).text.contains("430"))
                prefs.edit().putBoolean("locked",true).apply()
                val hidden=progressViews(activity,data).apply(activity,host)
                check(hidden.findViewById<TextView>(R.id.widget_energy).text=="Open diary")
                prefs.edit().putBoolean("locked",false).apply()
                val quick=RemoteViews(c.packageName,R.layout.widget_add)
                quick.setOnClickPendingIntent(R.id.quick_action,openAction(activity,"quick"))
                quick.apply(activity,host).findViewById<View>(R.id.quick_action).performClick()
            }
            report("Widget totals and privacy checked, quick action opened: "+await {activity.vm.nav.fast==FastPage.QUICK})
            runOnMainSync {activity.vm.nav.close();activity.vm.nav.page=Page.ANDROID}
            waitForIdleSync()
            if(Build.VERSION.SDK_INT>=34) report("Health Connect manager available: "+
                (c.getSystemService(HealthConnectManager::class.java)!=null)+" weight access withheld: "+
                (c.checkSelfPermission("android.permission.health.READ_WEIGHT")!=0))
            if(Build.VERSION.SDK_INT>=30) {
                val auth=BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
                report("Device authentication supported: "+(c.getSystemService(BiometricManager::class.java)?.canAuthenticate(auth)==0))
            }
            prefs.edit().putBoolean("enabled4",true).putInt("time4",(minuteNow()+30)%1440).commit()
            scheduleReminder(c,4)
            scheduleDoses(c,data.gym.change(Supplement("Test",1.0,"unit",listOf((minuteNow()+35)%1440),LocalDate.now(),reminder=true)))
            val op=PendingIntent.getBroadcast(c,104,Intent(c,ReminderReceiver::class.java).setAction("dev.openfuel.remind"),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
            check(op!=null)
            val channel="device_test"
            val nm=c.getSystemService(NotificationManager::class.java)!!
            nm.createNotificationChannel(NotificationChannel(channel,"MacroFitt test",NotificationManager.IMPORTANCE_LOW))
            report("Reminder alarms scheduled, channel created: "+(nm.getNotificationChannel(channel)!=null)+" notifications allowed: "+notificationsAllowed(c))
            val temp=ByteArrayOutputStream()
            val key="throwaway test data".toCharArray()
            writeVault(c,data,false,key,temp)
            val v=inspectVault(c,temp.toByteArray().inputStream(),key)
            check(v.book==data);v.discard()
            report("Encrypted backup round trip passed")
            val frames=CopyOnWriteArrayList<Long>()
            val listener=Window.OnFrameMetricsAvailableListener {_,metrics,_ ->
                frames+=metrics.getMetric(FrameMetrics.TOTAL_DURATION)/1000000
            }
            runOnMainSync {activity.vm.nav.page=Page.NUTRITION}
            waitForIdleSync()
            Thread.sleep(550)
            runOnMainSync {activity.window.addOnFrameMetricsAvailableListener(listener,Handler(Looper.getMainLooper()))}
            var hits=0
            try {
                repeat(8) {
                    val row=checkNotNull(nutritionSwitch()) {"Micronutrient switch unavailable"}
                    val before=row.isChecked
                    check(row.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {"Switch click rejected"}
                    Thread.sleep(300)
                    check(nutritionSwitch()?.isChecked==!before) {"Switch did not change state"}
                    hits++
                }
            } finally {
                runOnMainSync {activity.window.removeOnFrameMetricsAvailableListener(listener)}
            }
            val ordered=frames.sorted()
            report("Nutrition toggles: $hits frames: ${ordered.size} median ms: ${ordered.getOrNull(ordered.size/2)} p95 ms: ${ordered.getOrNull(ordered.size*95/100)}")
            runOnMainSync {
                prefs.edit().putBoolean("locked",true).apply()
                activity.secureWindow(true)
                activity.locked=true
            }
            waitForIdleSync()
            Thread.sleep(450)
            check(await {activity.locked && (activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE)!=0})
            report("Lock screen state and secure window checked")
            runOnMainSync {activity.finish()}
            finish(Activity.RESULT_OK,Bundle().apply {putString("stream","Device probe completed\n")})
        } catch(t:Throwable){
            finish(Activity.RESULT_CANCELED,Bundle().apply {putString("stream",t.stackTraceToString().take(1400))})
        }
    }
    private fun nutritionSwitch():AccessibilityNodeInfo? {
        // A compact screen can place the switch below the first lazy list viewport.
        // Inspect only the probe's own window and never send global taps.
        fun locate(node:AccessibilityNodeInfo,predicate:(AccessibilityNodeInfo)->Boolean):AccessibilityNodeInfo? {
            if(predicate(node))return node
            for(i in 0 until node.childCount) {
                val child=node.getChild(i) ?: continue
                locate(child,predicate)?.let {return it}
            }
            return null
        }
        repeat(6) {attempt->
            val root=uiAutomation.rootInActiveWindow
            if(root!=null && root.packageName==targetContext.packageName) {
                var row=locate(root){it.text?.toString()=="Micronutrient tracking" && it.isVisibleToUser}
                while(row!=null) {
                    if(row.isClickable && row.isCheckable)return row
                    row=row.parent
                }
                if(attempt==1 || attempt==3) {
                    locate(root){it.isScrollable}?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                }
            }
            Thread.sleep(240)
        }
        return null
    }
    // Optional instrumentation on a clean, disposable installation only.
    // Host test clocks cannot supply compositor timings or process PSS.
    private fun profile(dataset:String) {
        val app=targetContext
        val end=LocalDate.now()
        val sparse=dataset=="sparse"
        val foods=List(if(sparse)120 else 10000){i->
            Food("Test food $i",Nutrition(100.0+i%150,12.0,18.0,4.0),id="f$i")
        }
        val entries=List(if(sparse)120 else 15000){i->
            Entry(end.minusDays(if(sparse)i*30L else i%365L),i%4,foods[i%foods.size],id="e$i")
        }
        val book=Book(foods=foods,entries=entries,goals=Nutrition(2100.0,120.0,220.0,80.0))
        val source=File(app.filesDir,"diary.json")
        check(source.createNewFile())
        source.writeText(book.encode())
        val intent=Intent(app,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        fun summary(name:String,samples:List<Long>) {
            val sorted=samples.sorted()
            report("$name $samples median=${sorted[sorted.size/2]} worst=${sorted.last()}")
        }
        fun times(name:String,after:()->Unit={},block:(Int)->Unit) {
            summary("$name ms",List(5){i->
                val start=SystemClock.elapsedRealtime()
                block(i)
                (SystemClock.elapsedRealtime()-start).also {after()}
            })
        }
        var activity:MainActivity?=null
        var starts=0
        times("$dataset activity start and load",after={
            val current=checkNotNull(activity)
            if(++starts<5) {
                runOnMainSync {current.finish()}
                check(await {current.isDestroyed})
            }
        }){_->
            val launched=startActivitySync(intent) as MainActivity
            check(await {launched.vm.book!=null && !launched.vm.busy})
            waitForIdleSync()
            activity=launched
        }
        val a=checkNotNull(activity)
        val frames=CopyOnWriteArrayList<Long>()
        val lost=java.util.concurrent.atomic.AtomicInteger()
        val listener=Window.OnFrameMetricsAvailableListener {_,metrics,count->
            lost.addAndGet(count)
            frames+=metrics.getMetric(FrameMetrics.TOTAL_DURATION)
        }
        val memory=mutableListOf<Long>()
        var hz=60f
        runOnMainSync {
            hz=checkNotNull(a.window.decorView.display).refreshRate
            a.window.addOnFrameMetricsAvailableListener(listener,Handler(Looper.getMainLooper()))
        }
        try {
            times("navigation",after={memory+=Debug.getPss().toLong()}){_->
                for(tab in listOf(2,3,0)) {
                    runOnMainSync {a.vm.nav.tab=tab}
                    waitForIdleSync()
                }
            }
            summary("navigation PSS KiB",memory)
            times("save and snapshot"){i->
                val revision=book.withInfo(end,DayInfo("revision $i"))
                runOnMainSync {a.vm.update(revision)}
                check(await {!a.vm.busy && a.vm.book===revision})
            }
            val dates=Span(end.minusDays(if(sparse)3659L else 364L),end)
            times("analytics"){_->
                val pair=Contrast(DeepReport(book,dates,end),DeepReport(book,dates.previous(),end),coreMeasures[0])
                check(pair.meals.isNotEmpty() && pair.avg!=null)
            }
        } finally {
            runOnMainSync {a.window.removeOnFrameMetricsAvailableListener(listener)}
        }
        report("Hz=$hz frames=${frames.size} over one refresh interval=${frames.count {it>1e9/hz}} lost metric callbacks=${lost.get()}")
        runOnMainSync {check(a.moveTaskToBack(true))}
        check(await {!a.hasWindowFocus()})
        val startCpu=android.os.Process.getElapsedCpuTime()
        val stamp=source.lastModified()
        val start=SystemClock.elapsedRealtime()
        SystemClock.sleep(60000)
        report("Background ms=${SystemClock.elapsedRealtime()-start} process CPU ms=${android.os.Process.getElapsedCpuTime()-startCpu} diary modified=${source.lastModified()!=stamp}")
        runOnMainSync {a.finish()}
    }
}
