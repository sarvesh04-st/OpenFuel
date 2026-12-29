package dev.openfuel

import java.time.LocalDate
import java.time.LocalTime
import org.json.JSONObject
import org.json.JSONArray

val workoutLabels=listOf("None","Pre-workout","Post-workout")
fun Int.clockLabel()=LocalTime.of(this/60,this%60).toString()
fun minuteNow()=LocalTime.now().toSecondOfDay()/60

data class Dose(val date:LocalDate,val minute:Int)
data class Supplement(
    val name:String,val amount:Double,val unit:String,val times:List<Int>,val since:LocalDate,
    val stock:Double?=null,val low:Double=0.0,val reminder:Boolean=false,
    val taken:Set<Dose> = emptySet(),val until:LocalDate?=null,val id:String=uid()
) {
    fun active(day:LocalDate)=day>=since && (until==null || day<=until)
    fun valid()=name.isNotBlank() && name.length<=80 && id.matches(Regex("[a-zA-Z0-9-]{1,64}")) &&
        amount in .001..99999.0 && unit.isNotBlank() && unit.length<=20 && times.isNotEmpty() &&
        times==times.distinct().sorted() && times.all {it in 0..1439} && since.year in 1900..2200 &&
        (until==null || (until>=since && until.year<=2200)) && taken.all {it.minute in times && active(it.date) && it.date.year<=2200} &&
        (stock==null || stock in 0.0..1e10) && low in 0.0..99999.0
    val left get()=stock?.let {(it-amount*taken.size).coerceAtLeast(0.0)}
    fun toggle(day:LocalDate,minute:Int):Supplement {
        require(active(day) && minute in times)
        val dose=Dose(day,minute)
        return copy(taken=if(dose in taken) taken-dose else taken+dose)
    }
}

data class Gym(
    val times:Boolean=false,val tags:Boolean=false,val protein:Boolean=false,val supplements:Boolean=false,
    val water:Int=0,val weight:Double=0.0,val items:List<Supplement> = emptyList(),
    val phases:Map<LocalDate,String> = emptyMap()
) {
    fun valid()=water in 0..99999 && weight in 0.0..999.99 && items.all {it.valid()} &&
        items.distinctBy {it.id}.size==items.size && phases.all {(d,v)-> d.year in 1900..2200 && (v=="" || v in profilesList)}
    fun phase(day:LocalDate)=phases.entries.asSequence().filter {it.key<=day}.maxByOrNull {it.key}?.value?.ifBlank {null}
    fun change(item:Supplement):Gym {
        require(item.valid())
        return copy(items=if(items.any {it.id==item.id}) items.map {if(it.id==item.id) item else it} else items+item)
    }
    fun scheduled(day:LocalDate)=if(!supplements) emptyList() else items.filter {it.active(day)}
        .flatMap {item -> item.times.map {item to Dose(day,it)}}.sortedBy {it.second.minute}
    fun json()=JSONObject().put("times",times).put("tags",tags).put("protein",protein).put("supplements",supplements)
        .put("water",water).put("weight",weight).put("phases",JSONObject(phases.mapKeys {it.key.toString()}))
        .put("items",JSONArray(items.map {s-> JSONObject().put("id",s.id).put("name",s.name)
            .put("amount",s.amount).put("unit",s.unit).put("times",JSONArray(s.times))
            .put("since",s.since.toString()).put("until",s.until?.toString()).put("stock",s.stock)
            .put("low",s.low).put("reminder",s.reminder)
            .put("taken",JSONArray(s.taken.map {it.date.toString()+"/"+it.minute})) }))
}
fun readGym(o:JSONObject):Gym {
    val phases=o.getJSONObject("phases")
    val rows=o.getJSONArray("items")
    return Gym(o.getBoolean("times"),o.getBoolean("tags"),o.getBoolean("protein"),o.getBoolean("supplements"),
        o.getInt("water"),o.getDouble("weight"),List(rows.length()) { i ->
            val row=rows.getJSONObject(i)
            val clocks=row.getJSONArray("times")
            val history=row.getJSONArray("taken")
            Supplement(row.getString("name"),row.getDouble("amount"),row.getString("unit"),
                List(clocks.length()){clocks.getInt(it)},LocalDate.parse(row.getString("since")),
                if(row.isNull("stock")) null else row.getDouble("stock"),row.getDouble("low"),row.getBoolean("reminder"),
                List(history.length()){val s=history.getString(it);Dose(LocalDate.parse(s.substringBefore('/')),s.substringAfter('/').toInt())}.toSet(),
                if(row.isNull("until")) null else LocalDate.parse(row.getString("until")),row.getString("id"))
        },phases.keys().asSequence().associate { LocalDate.parse(it) to phases.getString(it) }).also {require(it.valid())}
}
