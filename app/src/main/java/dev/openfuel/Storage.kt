package dev.openfuel

import android.app.Application
import android.net.Uri
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

private fun Nutrition.json() = JSONArray(values).apply { if(extra.isNotEmpty()) put(JSONObject(extra)) }
private fun JSONArray.nutrients() = Nutrition(getDouble(0),getDouble(1),getDouble(2),getDouble(3),if(length()>4) getJSONObject(4).amounts() else emptyMap())
private const val DIARY_FORMAT=6

// Keep the four numeric slots in place. Older diaries have no evidence of missing grams.
private fun JSONObject.withNutrition(n:Nutrition) = put("values",n.json())
    .put("missingMacros",n.missing).put("partialMacros",n.partial)

private fun JSONObject.readNutrition(version:Int):Nutrition {
    val n=getJSONArray("values").nutrients()
    if(version<6)return n
    fun mask(key:String):Int {
        val value=get(key)
        require(value is Int && value in 0..7) {"Invalid macro mask"}
        return value
    }
    return n.copy(missing=mask("missingMacros"),partial=mask("partialMacros")).also {require(it.valid())}
}

internal val editorSourceSaver=androidx.compose.runtime.saveable.Saver<Nutrition,String>(
    save={JSONObject().withNutrition(it).toString()},
    restore={JSONObject(it).readNutrition(DIARY_FORMAT)}
)
private fun Food.json() = JSONObject().put("id",id).put("name",name).put("per100g",per100).put("estimate",estimate).put("unit",serving).withNutrition(nutrients)
private fun JSONObject.food(version:Int) = Food(getString("name"),readNutrition(version),getBoolean("per100g"),getString("id"),optBoolean("estimate",false),optString("unit","serving"))
private fun <T> JSONArray.items(block: (JSONObject)->T) = List(length()) { block(getJSONObject(it)) }

private fun JSONObject.amounts() = keys().asSequence().associateWith {getDouble(it)}
private fun Entry.toJson() = JSONObject().put("date",date.toString()).put("meal",meal).put("id",id)
    .put("food",food.json()).put("amount",amount).put("minute",minute).put("workout",workout).put("plannedEnergy",plannedEnergy)
private fun JSONObject.toEntry(version:Int) = Entry(date(),getInt("meal"),getJSONObject("food").food(version),getDouble("amount"),getString("id"),if(isNull("minute"))null else getInt("minute"),optInt("workout",0),if(isNull("plannedEnergy"))null else getDouble("plannedEnergy"))
private fun GoalPlan.toJson()=JSONObject().put("date",start.toString()).put("rest",rest.json())
    .put("training",training?.json() ?: JSONObject.NULL).put("weekdays",JSONArray(weekdays))
    .put("weekly",weekly ?: JSONObject.NULL)
private fun JSONObject.toPlan()=GoalPlan(date(),getJSONArray("rest").nutrients(),
    if(isNull("training")) null else getJSONArray("training").nutrients(),getJSONArray("weekdays").numbers().toSet(),
    if(isNull("weekly")) null else getDouble("weekly"))
private fun JSONArray.numbers(): List<Int> = List(length()) { getInt(it) }
private fun JSONObject.date(key: String = "date") = LocalDate.parse(getString(key))
private fun Book.extras(root: JSONObject): JSONObject {
    val history = JSONArray()
    for (p in plans) history.put(p.toJson())
    val days = JSONArray()
    for ((date, info) in journal) days.put(JSONObject().put("date", date.toString())
        .put("note", info.note).put("complete", info.complete).put("training", info.training ?: JSONObject.NULL))
    val meals = JSONArray()
    for (slot in slots) meals.put(JSONObject().put("id", slot.id).put("label", slot.label).put("icon", slot.icon))
    val recipeArray=JSONArray()
    for (r in recipes) {
        val parts=JSONArray()
        for (p in r.parts) parts.put(JSONObject().put("food",p.food.json()).put("amount",p.amount))
        recipeArray.put(JSONObject().put("id",r.id).put("name",r.name).put("servings",r.servings)
            .put("unit",r.unit).put("parts",parts))
    }
    val body=JSONArray()
    for ((date,row) in measurements) body.put(JSONObject().put("date",date.toString()).put("cm",JSONObject(row)))
    val savedProfiles=JSONObject()
    profiles.forEach { (name,p) -> savedProfiles.put(name,p.toJson()) }
    root.put("gym",gym.json()).put("profiles",savedProfiles).put("banking",banking).put("body",body).put("recipes",recipeArray)
        .put("planned",JSONArray(planned.map { it.toJson() }))
        .put("tracking",JSONObject().put("micros",tracking.micros).put("selected",JSONArray(tracking.selected))
            .put("targets",JSONObject(tracking.targets)))
    return root.put("plans", history).put("journal", days).put("meals", meals)
}

fun Book.encode(): String {
    val logs = JSONArray()
    entries.forEach { logs.put(it.toJson()) }
    val saved = JSONArray()
    foods.forEach { saved.put(it.json()) }
    val notes = JSONArray()
    metrics.forEach { (d,m) -> notes.put(JSONObject().put("date",d.toString()).put("ml",m.water).put("kg",m.weight)) }
    val templates=JSONArray()
    presets.forEach { preset ->
        val parts=JSONArray()
        preset.parts.forEach { parts.put(JSONObject().put("food",it.food.json()).put("amount",it.amount)) }
        templates.put(JSONObject().put("id",preset.id).put("name",preset.name)
            .put("meal",preset.meal).put("parts",parts))
    }
    return extras(JSONObject().put("openfuel",DIARY_FORMAT).put("favourites",JSONArray(favourites)).put("presets",templates).put("goals",goals.json()).put("entries",logs)
        .put("foods",saved).put("metrics",notes)).toString()
}

fun decode(text:String):Book = decodeBook(JSONObject(text))

private fun decodeBook(root:JSONObject):Book {
    val version=root.get("openfuel")
    require(version is Int && version in 1..DIARY_FORMAT)
    val entries = root.getJSONArray("entries").items {it.toEntry(version)}
    val foods = root.getJSONArray("foods").items { it.food(version) }
    val notes = root.getJSONArray("metrics").items {
        LocalDate.parse(it.getString("date")) to Metrics(it.getInt("ml"),it.getDouble("kg"))
    }
    val goals = root.getJSONArray("goals").nutrients()
    require(goals.valid() && entries.all { it.valid() } && foods.all { it.valid() })
    val entryIds=HashSet<String>(entries.size)
    val foodIds=HashSet<String>(foods.size)
    require(entries.all {entryIds.add(it.id)} && foods.all {foodIds.add(it.id)})
    require(notes.all { (day,m) -> day.year in 1900..2200 && m.water in 0..99999 && m.weight in 0.0..999.99 })
    require(notes.toMap().size == notes.size)
    val favourites=if(version==1) emptySet() else root.getJSONArray("favourites").let { ids ->
        List(ids.length()){ ids.getString(it) }.toSet()
    }
    require(foodIds.containsAll(favourites))
    val presets=if(version==1) emptyList() else root.getJSONArray("presets").items { preset ->
        val parts=preset.getJSONArray("parts").items {
            Portion(it.getJSONObject("food").food(version),it.getDouble("amount"))
        }
        Preset(preset.getString("name"),preset.getInt("meal"),parts,preset.getString("id"))
    }
    require(presets.all { it.valid() } && presets.map { it.id }.distinct().size==presets.size)
    val base = Book(entries,foods,notes.toMap(),goals,favourites,presets)
    if (version < 3) return base
    val plans = root.getJSONArray("plans").items {it.toPlan()}
    require(plans.all { it.valid() } && plans.zipWithNext().all { (a,b) -> a.start < b.start })
    val journal = root.getJSONArray("journal").items { j ->
        j.date() to DayInfo(j.getString("note"), j.getBoolean("complete"),
            if (j.isNull("training")) null else j.getBoolean("training"))
    }
    require(journal.toMap().size == journal.size && journal.all { (date, value) ->
        date.year in 1900..2200 && value.note.length <= 2000
    })
    val slots = root.getJSONArray("meals").items { j -> MealSlot(j.getInt("id"), j.getString("label"), j.getString("icon")) }
    require(slots.validSlots())
    val legacy=base.copy(plans=plans,journal=journal.toMap(),slots=slots)
    if(version<4) return legacy
    val settings=root.getJSONObject("tracking")
    val keys=settings.getJSONArray("selected")
    val tracking=Tracking(settings.getBoolean("micros"),List(keys.length()){keys.getString(it)}.toSet(),
        settings.getJSONObject("targets").amounts())
    require(tracking.valid())
    val recipes=root.getJSONArray("recipes").items { r ->
        val parts=r.getJSONArray("parts").items {p -> Portion(p.getJSONObject("food").food(version),p.getDouble("amount"))}
        Recipe(r.getString("name"),parts,r.getDouble("servings"),r.getString("unit"),r.getString("id"))
    }
    require(recipes.all {it.valid()} && recipes.distinctBy {it.id}.size==recipes.size)
    val planned=root.getJSONArray("planned").items {it.toEntry(version)}
    require(planned.all {it.valid()} && planned.distinctBy {it.id}.size==planned.size)
    val body=root.getJSONArray("body").items { it.date() to it.getJSONObject("cm").amounts() }
    require(body.toMap().size==body.size && body.all { (date,row) ->
        date.year in 1900..2200 && row.all { (name,v) -> name in dimensions && v in 0.001..9999.0 }
    })
    val saved=root.getJSONObject("profiles")
    val profiles=saved.keys().asSequence().associateWith {saved.getJSONObject(it).toPlan()}
    require(profiles.all { (name,p) -> name in profilesList && p.valid() })
    return legacy.copy(tracking=tracking, recipes=recipes, planned=planned, measurements=body.toMap(),
        profiles=profiles, banking=root.getBoolean("banking"),gym=if(version<5) Gym() else readGym(root.getJSONObject("gym")))
}

data class Snapshot(val file: File, val timestamp: Long)

data class Undo(val previous:Book,val label:String)

// One private snapshot. A failed write leaves the previous snapshot intact.
private fun File.replaceContents(bytes: ByteArray) {
    val next = File(parentFile, name + ".new")
    FileOutputStream(next).use { stream ->
        stream.write(bytes)
        stream.fd.sync()
    }
    Files.move(next.toPath(), toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
}

class DiaryModel(application: Application): AndroidViewModel(application) {
    val nav = Navigation()
    val preferences = Preferences(application)
    private val storage = File(application.filesDir,"diary.json")
    private val resolver = application.contentResolver
    private val history = File(application.filesDir, "snapshots")
    private val local = application.getSharedPreferences("backup", Application.MODE_PRIVATE)
    var welcome by mutableStateOf(!local.getBoolean("introduced",false) && !storage.exists())
        private set
    fun introduced() {
        welcome=false
        local.edit().putBoolean("introduced",true).apply()
    }
    var lastExport by mutableLongStateOf(local.getLong("exported", 0L))
        private set
    var backups by mutableStateOf<List<Snapshot>>(emptyList())
        private set
    var duplicate by mutableStateOf<(() -> Unit)?>(null)
    fun checkDuplicates(data: Book, items: List<Entry>, save: () -> Unit) {
        if (data.hasDuplicate(items)) duplicate = {
            if (book === data) save() else message = "The diary changed. Please try again."
        } else save()
    }

    private fun snapshots() = history.listFiles().orEmpty()
        .filter { it.isFile && it.extension == "json" }
        .sortedByDescending { it.lastModified() }
        .map { Snapshot(it, it.lastModified()) }

    private fun snapshot(name: String, bytes: ByteArray) {
        check(history.isDirectory || history.mkdirs())
        File(history, "$name.json").replaceContents(bytes)
    }

    fun inspectLocal(copy: Snapshot) = runTask("That snapshot couldn’t be read. Try another copy.") {
        candidate=null
        candidate = withContext(Dispatchers.IO) { decode(copy.file.readText()) }
    }

    var pendingVault by mutableStateOf<Verified?>(null)
    fun cancelVault() {
        val old=pendingVault
        pendingVault=null
        viewModelScope.launch(Dispatchers.IO){old?.discard()}
    }
    fun previewVault(uri:Uri,key:CharArray?)=runTask("Verification failed. Check the password and file. Your diary is unchanged.") {
        cancelVault()
        try {
            pendingVault=withContext(Dispatchers.IO){
                checkNotNull(resolver.openInputStream(uri)).use {inspectVault(getApplication(),it,key)}
            }
        } finally {key?.fill(0.toChar())}
    }
    fun restore(data: Book,archive:Verified?=null) {
        update(data, restoring = true, archive=archive) {
            candidate = null
            introduced()
            nav.day = nav.today
            nav.close()
            message = "Diary restored"
        }
    }
    var book by mutableStateOf<Book?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
    var undo by mutableStateOf<Undo?>(null)
        private set
    fun dismissUndo(item:Undo) { if(undo===item) undo=null }
    fun revert(item:Undo) {
        if(undo===item) update(item.previous)
    }
    var candidate by mutableStateOf<Book?>(null)
    private var needsUpgradeCopy=false
    init { load() }

    internal fun runTask(failure: String, action: suspend ()->Unit) {
        if (busy) return
        busy=true
        viewModelScope.launch {
            try { action() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { message=failure }
            finally { busy=false }
        }
    }
    fun load() = runTask("Couldn’t read the diary. Your file is unchanged.") {
        backups = withContext(Dispatchers.IO) { snapshots() }
        book = withContext(Dispatchers.IO) {
            try {
                val root=JSONObject(storage.readText())
                decodeBook(root).also {needsUpgradeCopy=root.getInt("openfuel")<DIARY_FORMAT}
            }
            catch (e: java.io.FileNotFoundException) {
                if (storage.exists() || backups.isNotEmpty()) throw e else Book()
            }
        }
    }
    fun update(value: Book, undoLabel:String?=null, restoring:Boolean=false, archive:Verified?=null, onDone: ()->Unit = {}) =
        runTask("Couldn’t save changes. Check available storage and try again.") {
        val previous = book
        val result = withContext(Dispatchers.IO) {
            try {
                val bytes = value.encode().toByteArray()
                // Never replace existing data during a restore without preserving a copy first.
                if (restoring && storage.isFile) {
                    if (previous == null) {
                        File(history.parentFile, "unreadable-" + System.currentTimeMillis() + ".bak")
                            .replaceContents(storage.readBytes())
                    } else snapshot("before-restore", storage.readBytes())
                }
                if(previous!=null && needsUpgradeCopy && !restoring) {
                    val original=storage.readBytes()
                    check(decode(original.decodeToString())==previous)
                    val name=if(File(history,"before-upgrade.json").exists())
                        "before-upgrade-v6-"+System.currentTimeMillis() else "before-upgrade"
                    snapshot(name,original)
                    check(original.contentEquals(File(history,"$name.json").readBytes()))
                }
                if(archive==null) storage.replaceContents(bytes) else archive.commit(getApplication()){storage.replaceContents(bytes)}
                needsUpgradeCopy=false
                // A snapshot failure must not report a successful diary write as a failed save.
                runCatching {
                    snapshot(LocalDate.now().toString(), bytes)
                    snapshots().filter { it.file.name.first().isDigit() }.drop(7).forEach { it.file.delete() }
                    snapshots()
                }
            } finally {if(archive?.dir?.exists()==true)archive.discard()}
        }
        result.onSuccess { backups = it }
        undo=if(undoLabel!=null && book!=null) Undo(book!!,undoLabel) else null
        book=value
        if(previous?.gym!=value.gym || restoring) runCatching {scheduleDoses(getApplication(),value.gym)}
        refreshWidgets(getApplication(),value)
        onDone()
        if (result.isFailure) message = "Saved the diary, but couldn’t update the local backup. Export a copy in Settings."
    }
    fun export(uri: Uri) = runTask("Couldn’t export. Try another location.") {
        val data = checkNotNull(book)
        withContext(Dispatchers.IO) {
            checkNotNull(resolver.openOutputStream(uri,"wt")).use { it.write(data.encode().toByteArray()) }
        }
        lastExport = System.currentTimeMillis()
        local.edit().putLong("exported",lastExport).apply()
        message="Backup saved"
    }
    fun exportReport(uri: Uri, csv: String) = exportReport(uri){csv}
    fun exportReport(uri: Uri, csv: ()->String) = runTask("Couldn’t save the CSV. Try another location.") {
        withContext(Dispatchers.IO) {
            checkNotNull(resolver.openOutputStream(uri,"wt")).use { it.write(csv().toByteArray()) }
        }
        message="Daily totals saved"
    }
    fun inspect(uri: Uri) = runTask("Couldn’t read this $APP_NAME backup. No changes made.") {
        candidate=null
        candidate = withContext(Dispatchers.IO) {
            checkNotNull(resolver.openInputStream(uri)).bufferedReader().use { reader ->
                val out = StringBuilder()
                val buf = CharArray(8192)
                while (true) {
                    val n = reader.read(buf)
                    if (n==-1) break
                    require(out.length+n <= 50_000_000)
                    out.append(buf,0,n)
                }
                decode(out.toString())
            }
        }
    }
}
