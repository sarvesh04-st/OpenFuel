package dev.openfuel

import java.time.LocalDate

data class Nutrient(val key: String, val label: String, val unit: String, val micro: Boolean = true)
val nutrientsList = listOf(
    Nutrient("fibre","Fibre","g",false), Nutrient("sugar","Sugar","g",false),
    Nutrient("sodium","Sodium","mg",false), Nutrient("caffeine","Caffeine","mg",false), Nutrient("iron","Iron","mg"),
    Nutrient("calcium","Calcium","mg"), Nutrient("potassium","Potassium","mg"),
    Nutrient("magnesium","Magnesium","mg"), Nutrient("zinc","Zinc","mg"),
    Nutrient("a","Vitamin A","µg"), Nutrient("b1","Vitamin B1","mg"),
    Nutrient("b2","Vitamin B2","mg"), Nutrient("b3","Vitamin B3","mg"),
    Nutrient("b6","Vitamin B6","mg"), Nutrient("b9","Folate","µg"),
    Nutrient("b12","Vitamin B12","µg"), Nutrient("c","Vitamin C","mg"),
    Nutrient("d","Vitamin D","µg"), Nutrient("e","Vitamin E","mg"),
    Nutrient("k","Vitamin K","µg"), Nutrient("iodine","Iodine","µg"),
    Nutrient("selenium","Selenium","µg"), Nutrient("phosphorus","Phosphorus","mg")
)
val nutrientKeys=nutrientsList.map { it.key }.toSet()
val profilesList = listOf("Cut","Maintenance","Bulk")
val dimensions = listOf("Waist","Chest","Hips","Upper arm","Thigh","Calf","Shoulders","Neck")
fun Map<String, Double>.validAmounts() = all { (key,v) -> key in nutrientKeys && v in 0.0..9999999.0 }

data class Tracking(val micros: Boolean = false, val selected: Set<String> = emptySet(),
                    val targets: Map<String, Double> = emptyMap()) {
    val visible get() = nutrientsList.filter { (!it.micro || micros) && it.key in selected }
    fun valid() = selected.all { it in nutrientKeys } && targets.validAmounts()
}

// Ingredients are snapshots. Editing a saved food or recipe never rewrites a past entry.
data class Recipe(val name:String, val parts:List<Portion>, val servings:Double,
                  val unit:String="serving", val id:String=uid()) {
    val total get() = parts.sumNutrients()
    val food get() = Food(name,total*(1.0/servings),id=id,serving=unit)
    fun valid() = servings in 0.001..99999.0 && parts.isNotEmpty() && parts.all {it.valid()} && food.valid()
}

fun Book.saveRecipe(r:Recipe):Book {
    require(r.valid())
    return copy(recipes=recipes.filterNot {it.id==r.id}+r)
}
fun Book.queue(entry:Entry):Book {
    require(entry.valid())
    return copy(planned=planned.filterNot {it.id==entry.id}+entry)
}
fun Book.eat(entry:Entry):Book {
    require(entry in planned)
    return copy(planned=planned-entry).log(entry.copy(id=uid(),plannedEnergy=entry.total.kcal))
}

data class Bank(val available:Double,val days:Int,val pastOpen:Int) {
    val daily:Double? = if(days==0)null else available.coerceAtLeast(0.0)/days
    val allocation:String get() = when {
        days==0 -> if(pastOpen==0)"All seven days complete" else "No open days left"
        available<=0 -> "No budget left to allocate"
        else -> (daily!!.energy().takeUnless {it=="0"} ?: "<1")+
            " kcal per day · "+days+if(days==1)" open day" else " open days"
    }
    val gap:String? get() = when(pastOpen) {
        0 -> null
        1 -> "1 earlier day unfinished"
        else -> "$pastOpen earlier days unfinished"
    }
}

// The selected week and the actual current date are independent. Count all food
// exactly once, even on unclosed past days, but never allocate a share to them.
fun WeekSummary.bank(today:LocalDate):Bank? {
    val amount=remaining ?: return null
    val open=completed.indices.filterNot {completed[it]}
    val past=open.count {start.plusDays(it.toLong())<today}
    return Bank(amount,open.size-past,past)
}

fun WeekSummary.budgetText(closed:Boolean=false):String {
    val limit=budget ?: return "No budget"
    val balance=Measure.CALORIES.balance(limit,total.kcal)
    return when {
        balance.atGoal -> "At weekly budget"
        balance.over -> balance.status(" kcal")+" budget"
        closed -> balance.left.energy()+" kcal unused"
        else -> balance.status(" kcal")
    }
}

fun Map<String,String>.readAmounts(previous: Map<String,Double> = emptyMap()): Map<String,Double>? {
    val result=previous.toMutableMap()
    for((key,value) in this) {
        if(value.isBlank()) result.remove(key)
        else if(previous[key]?.display(3)!=value) result[key]=value.number() ?: return null
    }
    return result
}
fun Map<String,Double>.fieldsFor(items:List<Nutrient>) = items.associate {
    it.key to (get(it.key)?.display(3) ?: "")
}
