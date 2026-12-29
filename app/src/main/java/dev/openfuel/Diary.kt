package dev.openfuel

import java.time.LocalDate
import java.util.UUID

val meals = listOf("Breakfast", "Lunch", "Dinner", "Snacks")
fun uid() = UUID.randomUUID().toString()
fun Double.field() = if (this == 0.0) "" else display(3)

// One bit each for protein, carbs and fat. A missing value has no observations.
// A partial value is a known subtotal plus at least one unknown contribution.
private fun macroBit(index:Int) = if(index in 1..3) 1 shl (index-1) else 0

data class Nutrition(
    val kcal:Double=0.0, val protein:Double=0.0, val carbs:Double=0.0, val fat:Double=0.0,
    val extra:Map<String,Double> = emptyMap(),
    val missing:Int=0, val partial:Int=0
) {
    val values get() = listOf(kcal,protein,carbs,fat)
    fun unknown(index:Int) = missing and macroBit(index) != 0
    fun incomplete(index:Int) = (missing or partial) and macroBit(index) != 0
    fun reading(index:Int):Double? = if(incomplete(index)) null else when(index) {
        0->kcal
        1->protein
        2->carbs
        3->fat
        else->null
    }
    fun amountText(index:Int,unit:String=""):String {
        if(unknown(index))return "—"
        return (if(incomplete(index))"≥" else "")+values[index].display(Measure.entries[index].places)+unit
    }
    operator fun plus(n:Nutrition):Nutrition {
        val absent=missing and n.missing
        val gaps=missing or partial or n.missing or n.partial
        return Nutrition(kcal+n.kcal,protein+n.protein,carbs+n.carbs,fat+n.fat,
            if(extra.isEmpty()) n.extra else if(n.extra.isEmpty()) extra else
                (extra.keys+n.extra.keys).associateWith {(extra[it] ?: 0.0)+(n.extra[it] ?: 0.0)},
            absent,gaps and absent.inv())
    }
    operator fun times(q:Double) = Nutrition(kcal*q,protein*q,carbs*q,fat*q,
        if(extra.isEmpty())emptyMap() else extra.mapValues {it.value*q},missing,partial)
    fun valid():Boolean {
        return missing in 0..7 && partial in 0..7 && (missing and partial)==0 &&
            kcal in 0.0..99999.0 && protein in 0.0..99999.0 && carbs in 0.0..99999.0 && fat in 0.0..99999.0 &&
            (!unknown(1) || protein==0.0) && (!unknown(2) || carbs==0.0) && (!unknown(3) || fat==0.0) &&
            extra.validAmounts()
    }
}

// Use only fully recorded days for each macro. The calorie denominator is all food days.
fun List<Nutrition>.dailyAverage():Nutrition? {
    if(isEmpty())return null
    var absent=0
    fun mean(i:Int):Double {
        val known=mapNotNull {it.reading(i)}
        if(known.isEmpty()){absent=absent or macroBit(i);return 0.0}
        return known.average()
    }
    val p=mean(1)
    val c=mean(2)
    val f=mean(3)
    return Nutrition(sumOf {it.kcal}/size,p,c,f,missing=absent)
}

private fun macroEnergy(p:Double,c:Double,f:Double) = p*4+c*4+f*9

fun Nutrition.fullMacroEstimate():Double? =
    if(missing==0 && partial==0) macroEnergy(protein,carbs,fat) else null

fun nutrition(fields:List<String>, estimate:Boolean=true, source:Nutrition?=null):Nutrition? {
    if(fields.size!=4)return null
    var missing=0
    var partial=0
    val original=source?.values
    val n=fields.mapIndexed {i,raw->
        if(raw.isBlank()) {
            if(estimate)missing=missing or macroBit(i)
            0.0
        } else if(source!=null && !source.unknown(i) && raw==original!![i].display(3)) {
            // An unrelated edit must not round a stored recipe or discard a partial flag.
            partial=partial or (source.partial and macroBit(i))
            original[i]
        } else raw.number() ?: return null
    }
    val kcal=if(estimate && fields[0].isBlank())macroEnergy(n[1],n[2],n[3]) else n[0]
    return Nutrition(kcal,n[1],n[2],n[3],missing=missing,partial=partial).takeIf {it.valid()}
}

data class Food(val name: String, val nutrients: Nutrition, val per100: Boolean = false, val id: String = uid(), val estimate: Boolean = false, val serving: String = "serving") {
    fun valid() = id.length in 1..64 && name.isNotBlank() && name.length <= 80 && nutrients.valid() &&
        serving.isNotBlank() && serving.length <= 20 && !serving.contains('\n')
    fun fields() = nutrients.values.mapIndexed { i,v ->
        if(nutrients.unknown(i) || (i==0 && estimate)) "" else v.display(3)
    }
    val unit get() = if (per100) "100 g" else serving
    val defaultAmount get() = if (per100) 100.0 else 1.0
}
fun Double.portionText(per100:Boolean,unit:String) = display(3)+" "+when {
    per100 -> "g"
    unit.isNotBlank() && unit!="serving" -> unit
    display(3)=="1" -> "serving"
    else -> "servings"
}

data class Entry(val date: LocalDate, val meal: Int, val food: Food,
                 val amount: Double = food.defaultAmount, val id: String = uid(),
                 val minute:Int?=null,val workout:Int=0,val plannedEnergy:Double?=null) {
    val total get() = if(amount==food.defaultAmount) food.nutrients else food.nutrients * (amount / food.defaultAmount)
    val portion get() = amount.portionText(food.per100,food.serving)

    // A copied meal is independent of its source, including any plan it fulfilled.
    fun copyToDay(day:LocalDate,gym:Gym,keepDetails:Boolean=false) = Entry(day,meal,food,amount,
        minute=minute.takeIf {keepDetails && gym.times},
        workout=if(keepDetails && gym.tags) workout else 0)

    fun valid() = id.length in 1..64 && meal in meals.indices && food.valid() &&
        (minute==null || minute in 0..1439) && workout in 0..2 && (plannedEnergy==null || plannedEnergy in 0.0..99999.0) && amount in 0.001..99999.0 && total.valid() && date.year in 1900..2200
}
data class Metrics(val water: Int = 0, val weight: Double = 0.0)
data class Book(
    val entries: List<Entry> = emptyList(),
    val foods: List<Food> = emptyList(),
    val metrics: Map<LocalDate,Metrics> = emptyMap(),
    val goals: Nutrition = Nutrition(),
    val favourites: Set<String> = emptySet(),
    val presets: List<Preset> = emptyList(),
    val plans: List<GoalPlan> = emptyList(),
    val journal: Map<LocalDate, DayInfo> = emptyMap(),
    val slots: List<MealSlot> = defaultSlots,
    val tracking: Tracking = Tracking(),
    val recipes: List<Recipe> = emptyList(),
    val planned: List<Entry> = emptyList(),
    val measurements: Map<LocalDate,Map<String,Double>> = emptyMap(),
    val profiles: Map<String,GoalPlan> = emptyMap(),
    val banking: Boolean = false,
    val gym:Gym = Gym()
) {
    fun slot(i: Int) = slots.first { it.id == i }
    fun on(day: LocalDate) = byDate[day].orEmpty()
    fun stats(day: LocalDate) = metrics[day] ?: Metrics()
    fun log(entry: Entry, saveFood: Boolean = false): Book {
        require(entry.valid())
        if(saveFood) {
            // Link the two new snapshots without overwriting an existing library item.
            val saved=entry.food.copy(id=uid())
            return log(entry.copy(food=saved)).save(saved)
        }
        val previous=entries.firstOrNull { it.id==entry.id }
        return when {
            previous==entry -> this
            previous==null -> copy(entries=entries+entry).reopen(entry.date)
            else -> copy(entries=entries.map { if (it.id==entry.id) entry else it }).reopen(entry.date)
        }
    }
    fun save(food: Food): Book {
        require(food.valid())
        return copy(foods=foods.filterNot { it.id==food.id } + food)
    }
    fun togglePin(id:String):Book {
        require(foods.any { it.id==id })
        return copy(favourites=if(id in favourites) favourites-id else favourites+id)
    }
    fun withoutFood(id:String) = copy(foods=foods.filterNot { it.id==id },favourites=favourites-id)
    private val sorted by lazy { foods.asReversed().sortedByDescending { it.id in favourites } }
    private val byDate by lazy { entries.groupBy { it.date } }
    fun sortedFoods() = sorted

    // Older versions assigned different IDs to a saved food and its log entry.
    fun lastPortion(food:Food):Double {
        val entry=entries.lastOrNull {
            it.food.per100==food.per100 && it.food.serving==food.serving && (it.food.id==food.id ||
                (it.food.name.equals(food.name,true) && it.food.nutrients==food.nutrients))
        }
        return entry?.amount?.takeIf { Portion(food,it).valid() } ?: food.defaultAmount
    }
    fun savePreset(preset:Preset):Book {
        require(preset.valid())
        return copy(presets=presets.filterNot { it.id==preset.id }+preset)
    }
    fun append(items:List<Entry>):Book {
        require(items.isNotEmpty() && items.all { it.valid() })
        val ids=entries.mapTo(hashSetOf()) { it.id }
        require(items.all { ids.add(it.id) })
        return items.map { it.date }.distinct().fold(copy(entries=entries+items)) { b,d -> b.reopen(d) }
    }
    fun preview(day:LocalDate,change:Nutrition,replacing:String?=null) =
        on(day).filterNot { it.id==replacing }.fold(change) { sum,entry->sum+entry.total }

    fun previousDay(day:LocalDate,skipExisting:Boolean):List<Entry> {
        val yesterday=on(day.minusDays(1))
        if(!skipExisting) return yesterday
        // Match one occurrence at a time, including repeated identical servings.
        val counts=on(day).groupingBy {it.portionKey()}.eachCount().toMutableMap()
        return yesterday.filter { src ->
            val key=src.portionKey()
            val available=counts[key] ?: 0
            if(available>0) counts[key]=available-1
            available==0
        }
    }
    fun record(day: LocalDate, value: Metrics) = copy(metrics =
        if (value == Metrics()) metrics - day else metrics + (day to value))
}
fun List<Entry>.total() = asSequence().map {it.total}.reduceOrNull(Nutrition::plus) ?: Nutrition()
fun List<Entry>.asFood(name: String) = Food(name, total())

data class Portion(val food:Food,val amount:Double) {
    val total get()=food.nutrients*(amount/food.defaultAmount)
    fun valid()=food.valid() && amount in 0.001..99999.0 && total.valid()
    fun log(day:LocalDate,meal:Int)=Entry(day,meal,food,amount)
}
data class Preset(val name:String,val meal:Int,val parts:List<Portion>,val id:String=uid()) {
    fun valid()=name.isNotBlank() && name.length<=80 && meal in meals.indices &&
        id.length in 1..64 && parts.isNotEmpty() && parts.all { it.valid() }
    fun logs(day:LocalDate, target:Int=meal)=parts.map { it.log(day,target) }
}
fun List<Portion>.sumNutrients()=asSequence().map {it.total}.reduceOrNull(Nutrition::plus) ?: Nutrition()
fun List<Entry>.portions()=map { Portion(it.food,it.amount) }
