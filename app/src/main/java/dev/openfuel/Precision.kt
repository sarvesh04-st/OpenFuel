package dev.openfuel

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

// Only the display is rounded. File and portion values retain their source precision.
private val decimalInput = Regex("""(?:[0-9]{1,7}(?:[.,][0-9]{0,3})?|[.,][0-9]{1,3})""")
private val groupedOrDecimal = Regex("""[1-9][0-9]{0,2},[0-9]{3}""")
data class NumberChoices(val decimal:String,val grouped:String)

fun String.numberChoices():NumberChoices? {
    if (!groupedOrDecimal.matches(this)) return null
    val asDecimal=BigDecimal(replace(',', '.')).stripTrailingZeros().toPlainString()
    return NumberChoices(asDecimal,replace(",",""))
}

fun String.number():Double? {
    if (!decimalInput.matches(this) || groupedOrDecimal.matches(this)) return null
    return replace(',', '.').toDoubleOrNull()
}
// Form fields show three decimals. An untouched field must still use the stored quantity.
fun String.quantity(original:Double?=null):Double? =
    if(original!=null && this==original.display(3)) original else number()

fun String.wholeAmount(limit:Int=99999):Int? =
    if (isEmpty()) 0 else takeIf {all {c -> c in '0'..'9'}}?.toIntOrNull()?.takeIf {it<=limit}

fun Double.display(places:Int=1):String = BigDecimal.valueOf(this)
    .setScale(places,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

fun Double.energy(grouped:Boolean=false):String {
    val whole=display(Measure.CALORIES.places)
    return if(grouped) NumberFormat.getIntegerInstance(Locale.US).format(BigDecimal(whole)) else whole
}

// Reconcile the two displayed numbers so a fraction of a unit never becomes "0 over".
data class Balance(val left:Double,val places:Int) {
    val atGoal get()=left==0.0
    val over get()=left<0
    fun status(unit:String,remaining:String="left",grouped:Boolean=false):String {
        if(atGoal)return "At goal"
        val n=kotlin.math.abs(left)
        val amount=if(grouped && places==0)n.energy(true) else n.display(places)
        return amount+unit+" "+if(over)"over" else remaining
    }
}

fun Measure.balance(target:Double,consumed:Double):Balance {
    fun rounded(n:Double)=BigDecimal.valueOf(n).setScale(places,RoundingMode.HALF_UP)
    return Balance(rounded(target).subtract(rounded(consumed)).toDouble(),places)
}
