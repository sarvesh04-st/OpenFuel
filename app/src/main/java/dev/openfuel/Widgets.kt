package dev.openfuel

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import java.time.LocalDate
import java.io.File
import java.util.concurrent.Executors

fun openAction(context:Context,name:String) = PendingIntent.getActivity(context,name.hashCode(),
    Intent(context,MainActivity::class.java).setAction("dev.openfuel.$name").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

private val widgetQueue=Executors.newSingleThreadExecutor()

class AddWidget:AppWidgetProvider() {
    override fun onUpdate(c:Context,m:AppWidgetManager,ids:IntArray) {
        val views=RemoteViews(c.packageName,R.layout.widget_add)
        views.setOnClickPendingIntent(R.id.quick_action,openAction(c,"quick"))
        m.updateAppWidget(ids,views)
    }
}

class ProgressWidget:AppWidgetProvider() {
    override fun onUpdate(c:Context,m:AppWidgetManager,ids:IntArray) {
        val pending=goAsync()
        val app=c.applicationContext
        widgetQueue.execute {
            try {
                val source=File(app.filesDir,"diary.json")
                val book=if(app.privateSettings().getBoolean("locked",false)) null else runCatching {
                    if(source.exists()) decode(source.readText()) else Book()
                }.getOrNull()
                refreshWidgets(app,book)
            } finally {pending?.finish()}
        }
    }
}

fun Context.privateSettings()=getSharedPreferences("phone",Context.MODE_PRIVATE)

fun progressViews(context:Context,book:Book?,day:LocalDate=LocalDate.now()):RemoteViews {
    val views=RemoteViews(context.packageName,R.layout.widget_progress)
    val visible=book?.takeUnless {context.privateSettings().getBoolean("locked",false)}
    val total=visible?.on(day)?.total()
    val goal=visible?.target(day)
    val budget=goal?.kcal ?: 0.0
    val text=if(total==null) "Open diary" else total.kcal.energy()+(if(budget>0)" / "+budget.energy() else "")+" kcal"
    views.setTextViewText(R.id.widget_energy,text)
    val macros=if(total==null || goal==null) "" else listOf("P","C","F").mapIndexed { i,label ->
        val target=goal.values[i+1]
        label+" "+total.amountText(i+1)+(if(target>0 && !total.incomplete(i+1)) "/"+target.display(Measure.entries[i+1].places) else "")+if(total.unknown(i+1))"" else "g"
    }.joinToString("   ")
    views.setTextViewText(R.id.widget_macros,macros)
    views.setViewVisibility(R.id.widget_progress,if(budget>0) View.VISIBLE else View.GONE)
    if(budget>0) views.setProgressBar(R.id.widget_progress,100,((total?.kcal ?: 0.0)*100/budget).coerceIn(0.0,100.0).display(0).toInt(),false)
    views.setOnClickPendingIntent(R.id.quick_action,openAction(context,"quick"))
    views.setOnClickPendingIntent(R.id.widget_open,openAction(context,"diary"))
    return views
}

@Synchronized fun refreshWidgets(context:Context,book:Book?) {
    runCatching {
        if(book!=null) {
            val prefs=context.privateSettings()
            val labels=prefs.edit()
            book.slots.forEach { labels.putString("meal"+it.id,it.label) }
            labels.apply()
        }
        val manager=AppWidgetManager.getInstance(context)
        val ids=manager.getAppWidgetIds(ComponentName(context,ProgressWidget::class.java))
        if(ids.isNotEmpty()) manager.updateAppWidget(ids,progressViews(context,book))
    }
}
