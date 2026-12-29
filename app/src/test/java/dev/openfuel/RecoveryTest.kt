package dev.openfuel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import java.io.File
import java.time.LocalDate
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*

internal fun recoveryFixture(day:LocalDate,legacy:Boolean=false):Book {
    val food=Food("Manual food",Nutrition(233.125,0.0,19.75,4.0,mapOf("iron" to 8.5,"caffeine" to 60.0),missing=if(legacy) 0 else 1),id="saved")
    val entry=Entry(day,1,food,1.125,id="logged",minute=599,workout=1,plannedEnergy=212.75)
    val dose=Supplement("Example",2.5,"units",listOf(480,960),day.minusDays(1),stock=50.0,reminder=true,id="supp")
        .toggle(day,480)
    val plan=GoalPlan(day,Nutrition(1800.0),Nutrition(2100.0),setOf(1,4),14000.0)
    val parts=listOf(Portion(food,1.75))
    return Book(entries=listOf(entry),foods=listOf(food),favourites=setOf(food.id),
        presets=listOf(Preset("Example meal",1,parts,"preset")),recipes=listOf(Recipe("Recipe",parts,2.5,id="recipe")),
        planned=listOf(entry.copy(date=day.plusDays(1),id="planned")),metrics=mapOf(day to Metrics(500,74.25)),
        goals=Nutrition(1700.0),profiles=mapOf("Cut" to plan),plans=listOf(plan),banking=true,
        journal=mapOf(day to DayInfo("One day",true,true)),measurements=mapOf(day to mapOf("Waist" to 77.25)),
        tracking=Tracking(false,setOf("iron","caffeine")),gym=Gym(true,true,true,true,2100,72.0,listOf(dose),mapOf(day to "Cut")))
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk=[34],qualifiers="w360dp-h740dp-xhdpi")
class RecoveryTest {
    @get:Rule val ui=createAndroidComposeRule<MainActivity>()
    private val day=LocalDate.of(2026,12,31)
    private val b=recoveryFixture(day)
    private val vm get()=ui.activity.vm
    private val app:Application get()=ui.activity.application
    private val diary get()=File(app.filesDir,"diary.json")
    private fun waitForSave(model:DiaryModel=vm) {
        ui.waitUntil(15000) {ui.runOnIdle {!model.busy}}
    }
    private fun restart():DiaryModel=ui.runOnIdle {DiaryModel(app)}.also {waitForSave(it)}
    @Before fun prepare() {
        waitForSave()
        ui.runOnIdle {vm.introduced();vm.update(b)}
        waitForSave()
        assertEquals(b,decode(diary.readText()))
    }
    @Test fun failedOrInterruptedSaveReopensLastCompleteFile() {
        val newer=b.withInfo(day,DayInfo("next state"))
        val staged=File(app.filesDir,"diary.json.new")
        val old=diary.readBytes()
        staged.writeText(newer.encode().take(100))
        assertEquals(b,restart().book)
        staged.writeText(newer.encode())
        assertEquals(b,restart().book)
        assertTrue(staged.delete())
        assertTrue(staged.mkdir())
        var done=false
        ui.runOnIdle {vm.update(newer,"changed"){done=true}}
        waitForSave()
        assertFalse(done)
        assertEquals(b,vm.book)
        assertArrayEquals(old,diary.readBytes())
        assertTrue(staged.delete())
        ui.runOnIdle {vm.update(newer)}
        waitForSave()
        assertEquals(newer,restart().book)
        assertEquals(newer,decode(diary.readText()))
    }
    @Test fun snapshotAndRestoreWriteFailuresAreIndependent() {
        val old=diary.readBytes()
        val history=File(app.filesDir,"snapshots")
        val blocker=File(history,"before-restore.json.new").apply {check(mkdir())}
        ui.runOnIdle {vm.restore(Book())}
        waitForSave()
        assertEquals(b,vm.book)
        assertArrayEquals(old,diary.readBytes())
        assertTrue(blocker.delete())
        val daily=File(history,"${LocalDate.now()}.json")
        assertTrue(File(history,daily.name+".new").mkdir())
        val next=b.withInfo(day,DayInfo("next"))
        ui.runOnIdle {vm.update(next)}
        waitForSave()
        assertEquals(next,restart().book)
        assertEquals(b,decode(daily.readText()))
    }
    @Test fun archiveWithUnreadablePhotoCannotBeVerified() {
        val photo=app.photo(day)
        photo.parentFile!!.mkdirs()
        photo.writeBytes(byteArrayOf(1,2,3))
        val dest=File(app.cacheDir,"bad-photo.ofb")
        assertTrue(runCatching {writeVerified(app,b,Uri.fromFile(dest),true,null)}.isFailure)
    }
    @Test fun cancellingPreviewAndInvalidReplacementsKeepDiaryAndPhotos() {
        val existing=diary.readBytes()
        val file=File(app.cacheDir,"archive.ofb")
        val other=b.withInfo(day,DayInfo("candidate"))
        val secret="example only".toCharArray()
        val photo=app.photo(day)
        photo.parentFile!!.mkdirs()
        val image=Bitmap.createBitmap(8,8,Bitmap.Config.ARGB_8888)
        photo.outputStream().use {image.compress(Bitmap.CompressFormat.JPEG,85,it)}
        image.recycle()
        val source=photo.readBytes()
        for(images in listOf(false,true))for(password in listOf(null,secret)) {
            writeVerified(app,other,Uri.fromFile(file),images,password)
            val verified=inspectVault(app,file.inputStream(),password)
            assertEquals(other,verified.book)
            assertEquals(if(images)listOf(day) else emptyList(),verified.photos)
            verified.discard()
        }
        val key=secret.copyOf()
        ui.runOnIdle {vm.previewVault(Uri.fromFile(file),key)}
        waitForSave()
        assertTrue(key.all {it.code==0})
        val temp=checkNotNull(vm.pendingVault).dir
        ui.onNodeWithText("Cancel").performClick()
        ui.waitUntil(5000){!temp.exists()}
        assertNull(vm.pendingVault)
        ui.runOnIdle {vm.previewVault(Uri.fromFile(file),"wrong value".toCharArray())}
        waitForSave()
        assertNull(vm.pendingVault)
        val json=File(app.cacheDir,"test.json")
        ui.runOnIdle {vm.export(Uri.fromFile(json))}
        waitForSave()
        assertEquals(b,decode(json.readText()))
        assertFalse(json.readText().contains(".jpg"))
        json.writeText("{bad")
        ui.runOnIdle {vm.inspect(Uri.fromFile(json))}
        waitForSave()
        assertNull(vm.candidate)
        assertArrayEquals(existing,diary.readBytes())
        assertArrayEquals(source,photo.readBytes())
        assertEquals(b,restart().book)
    }

    private class TestFolder(val root:File):BackupFolder {
        var revoked=false
        var locked=false
        var existing:Uri?=null
        var renamed:Uri?=null
        val created=mutableListOf<Uri>()
        override fun create(name:String):Uri {
            if(revoked)throw SecurityException("test folder unavailable")
            return existing ?: Uri.fromFile(File(root,name)).also {created+=it}
        }
        fun file(uri:Uri)=File(requireNotNull(uri.path))
        override fun name(uri:Uri)=file(uri).takeIf {it.exists()}?.name?.let {if(uri==renamed)"archive-$it" else it}
        override fun remove(uri:Uri)=!locked && file(uri).delete()
    }
    @Test fun renamedAppKeepsItsIdentityAndRotatesOnlyRecordedLegacyArchives() {
        assertEquals("dev.openfuel",app.packageName)
        assertEquals("MacroFitt",app.getString(R.string.app_name))
        assertEquals(APP_NAME,app.getString(R.string.app_name))
        assertEquals("MacroFitt · Today",app.getString(R.string.widget_name))
        assertEquals("MacroFitt · Quick add",app.getString(R.string.add_name))
        val folder=TestFolder(File(app.cacheDir,"retention").apply {mkdirs()})
        val tree="content://synthetic/tree/old"
        configureCopies(app,tree,1,1,false,null)
        val oldName="OpenFuel-2026-01-01-"+uid()+".ofb"
        val old=folder.create(oldName)
        val suffix=uid()
        val older=folder.create("OpenFuel-2025-01-01-$suffix.ofb")
        val other=folder.create("OpenFuel-2026-01-01-"+uid()+".ofb")
        listOf(old,older,other).forEach { folder.file(it).writeText("sample") }
        app.archivePrefs().edit().putString("history-$tree","$suffix $older\n$oldName $old").commit()
        scheduledCopy(app,true,day,folder)
        assertFalse(folder.file(old).exists())
        assertFalse(folder.file(older).exists())
        assertTrue(folder.file(other).exists())
        val fresh=folder.created.last()
        assertTrue(folder.file(fresh).name.startsWith("MacroFitt-$day-"))
        val verified=inspectVault(app,folder.file(fresh).inputStream(),null)
        try {assertEquals(b,verified.book)} finally {verified.discard()}
    }

    @Test fun scheduledFailuresPreserveLastGoodArchiveAndOnlyRotateOwnedFiles() {
        val folder=TestFolder(File(app.cacheDir,"copies").apply {mkdirs()})
        val tree="content://synthetic/tree/one"
        val prefs=app.archivePrefs()
        configureCopies(app,tree,1,1,true,null)
        fun run(days:Long,force:Boolean=false)=scheduledCopy(app,force,day.plusDays(days),folder)
        run(0)
        val first=folder.created.single()
        val bytes=folder.file(first).readBytes()
        run(0)
        assertEquals(1,folder.created.size)
        folder.revoked=true
        assertTrue(runCatching {run(1)}.isFailure)
        copyFailure(app)
        assertTrue(prefs.getString("status","")!!.contains("failed"))
        folder.revoked=false
        folder.existing=first
        assertTrue(runCatching {run(1)}.isFailure)
        folder.existing=null
        val bad=app.photo(day)
        bad.parentFile!!.mkdirs()
        bad.writeText("broken")
        assertTrue(runCatching {run(1)}.isFailure)
        assertFalse(folder.file(folder.created.last()).exists())
        assertTrue(bad.delete())
        assertArrayEquals(bytes,folder.file(first).readBytes())
        assertEquals(day.toString(),prefs.getString("last",null))
        val prior=inspectVault(app,bytes.inputStream(),null)
        assertEquals(b,prior.book)
        prior.discard()

        val unrelated=File(folder.root,"other.ofb").apply {writeText("untouched")}
        folder.locked=true
        run(1)
        assertTrue(folder.file(first).exists())
        assertTrue(prefs.getString("status","")!!.contains("pending cleanup"))
        folder.locked=false
        val second=folder.created.last()
        folder.renamed=second
        run(2)
        val third=folder.created.last()
        assertFalse(folder.file(first).exists())
        assertTrue(folder.file(second).exists())
        run(2,force=true)
        assertFalse(folder.file(third).exists())
        assertEquals("untouched",unrelated.readText())
        assertTrue(folder.file(second).exists())
        val latest=inspectVault(app,folder.file(folder.created.last()).inputStream(),null)
        assertEquals(b,latest.book)
        latest.discard()
        configureCopies(app,tree,0,1,false,null)
        run(3,force=true)
        assertEquals(5,folder.created.size)
    }

    @Test fun weeklyAndMonthlySchedulesHaveIndependentFolderHistory() {
        val a=TestFolder(File(app.cacheDir,"alpha").apply {mkdirs()})
        val z=TestFolder(File(app.cacheDir,"omega").apply {mkdirs()})
        val start=LocalDate.of(2028,1,31)
        configureCopies(app,"content://synthetic/tree/weekly",2,2,false,null)
        for(offset in listOf(0L,6L,7L,14L))scheduledCopy(app,false,start.plusDays(offset),a)
        assertEquals(3,a.created.size)
        assertEquals(2,a.root.listFiles()!!.size)
        configureCopies(app,"content://synthetic/tree/monthly",3,1,false,null)
        for(offset in listOf(0L,28L,29L))scheduledCopy(app,false,start.plusDays(offset),z)
        assertEquals(2,z.created.size)
        assertEquals(1,z.root.listFiles()!!.size)
        assertEquals(2,a.root.listFiles()!!.size)
    }

    @Test fun confirmedArchiveRestoresHiddenFieldsWhilePreservingBeforeRestoreSnapshot() {
        val other=b.withInfo(day,DayInfo("changed"))
        val dest=File(app.cacheDir,"restore.ofb")
        writeVerified(app,other,Uri.fromFile(dest),false,null)
        ui.runOnIdle {vm.previewVault(Uri.fromFile(dest),null)}
        waitForSave()
        assertEquals(b,vm.book)
        ui.onNodeWithText("Replace diary").performClick()
        waitForSave()
        assertEquals(other,restart().book)
        assertEquals(b,decode(File(app.filesDir,"snapshots/before-restore.json").readText()))
        assertEquals(8.5,vm.book!!.foods.single().nutrients.extra.getValue("iron"),0.0)
        assertTrue(vm.book!!.entries.single().total.unknown(1))
    }

    @Test fun automaticFailureUpdatesAnAlreadyOpenBackupScreen() {
        configureCopies(app,"content://synthetic/tree/monitor",1,2,false,null)
        ui.runOnIdle {vm.nav.page=Page.VAULT}
        ui.onNodeWithText("Schedule").performClick()
        ui.onNodeWithText("Scheduled  ·  Daily",substring=true).assertExists()
        copyFailure(app)
        ui.waitForIdle()
        ui.onNodeWithText("Backup failed. Check folder access",substring=true).assertExists()
        val folder=TestFolder(File(app.cacheDir,"monitor").apply {mkdirs()})
        scheduledCopy(app,false,day,folder)
        ui.waitForIdle()
        ui.onNodeWithText("Verified  ·  $day",substring=true).assertExists()
    }

    @Test fun populatedV5UpgradeKeepsEveryFieldSnapshotAndPhotoThroughRestart() {
        // v1.1.1 stored all three macro numbers, including a genuine zero, with no masks.
        val expected=recoveryFixture(day,legacy=true)
        val raw=expected.encode().replace("\"openfuel\":6","\"openfuel\":5")
            .replace(",\"missingMacros\":0","").replace(",\"partialMacros\":0","")
        assertEquals(5,org.json.JSONObject(raw).getInt("openfuel"))
        assertFalse(raw.contains("Macros\""))
        assertEquals(expected,decode(raw))
        diary.writeText(raw)
        val retained=File(app.filesDir,"snapshots/2026-12-30.json")
        retained.parentFile!!.mkdirs()
        retained.writeText(raw)
        val photo=app.photo(day)
        photo.parentFile!!.mkdirs()
        val bitmap=Bitmap.createBitmap(16,16,Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(0xff467b66.toInt())
        photo.outputStream().use {assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG,90,it))}
        bitmap.recycle()
        val image=photo.readBytes()
        val prior=restart()
        assertEquals(expected,prior.book)
        assertEquals(raw,diary.readText())
        val out=File("build/upgrade-fixture").apply {mkdirs()}
        diary.copyTo(File(out,"diary.json"),overwrite=true)
        photo.copyTo(File(out,photo.name),overwrite=true)
        val archive=File(out,"portable.ofb")
        writeVerified(app,expected,Uri.fromFile(archive),true,null)
        val verified=inspectVault(app,archive.inputStream(),null)
        try {
            assertEquals(expected,verified.book)
            assertEquals(listOf(day),verified.photos)
            assertArrayEquals(image,File(verified.dir,photo.name).readBytes())
        } finally {verified.discard()}
        ui.runOnIdle {prior.update(expected)}
        waitForSave(prior)
        assertEquals(6,org.json.JSONObject(diary.readText()).getInt("openfuel"))
        assertEquals(raw,File(app.filesDir,"snapshots/before-upgrade.json").readText())
        assertEquals(raw,retained.readText())
        assertArrayEquals(image,photo.readBytes())
        assertEquals(expected,restart().book)
    }
}
