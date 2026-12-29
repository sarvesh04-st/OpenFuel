package dev.openfuel

import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.graphics.asAndroidBitmap
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h892dp-420dpi")
class AppTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    @Before fun finishWelcome() {
        ui.runOnIdle {ui.activity.vm.introduced()}
    }
    fun shot(name: String) {
        ui.waitForIdle()
        val bitmap = ui.runOnIdle {
            val v=ui.activity.window.decorView
            android.graphics.Bitmap.createBitmap(v.width,v.height,android.graphics.Bitmap.Config.ARGB_8888).also {
                v.draw(android.graphics.Canvas(it))
            }
        }
        File("build/$name.png").outputStream().use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
    }
    @Test fun diary() {
        waitText("Meals")
        shot("diary")
        tap("Set daily goals")
        input("Calories (kcal)","2200")
        input("Protein (g)","120")
        input("Carbs (g)","250")
        input("Fat (g)","80")
        tap("Save goals")
        waitText("Meals")
        food("Breakfast","Masala omelette","25","5","18",true)
        food("Lunch","Paneer bowl","34","78","21",false)
        food("Snacks","Banana shake","13","42","6",false)
        ui.onNodeWithText("1,193").assertExists()
        shot("logged")
        tap("Foods")
        ui.onNodeWithText("Masala omelette").assertExists()
        ui.onNodeWithContentDescription("Log Masala omelette").performClick()
        ui.onNodeWithText("Servings").performTextReplacement("1.5")
        ui.onNodeWithText("423 kcal").assertExists()
        shot("editor")
        input("Protein (g)","27")
        ui.onNodeWithText("435 kcal").assertExists()
        ui.onNodeWithContentDescription("Back").performClick()
        tap("Cancel")
        ui.onNodeWithText("435 kcal").assertExists()
        ui.onNodeWithContentDescription("Back").performClick()
        tap("Discard")
        openDailyTrends()
        shot("trends")
        tap("Settings")
        shot("settings")
    }
    @Test fun confirmedRestore() {
        waitText("Meals")
        val vm=ui.activity.vm
        val b=Book(goals=Nutrition(1700.0)).log(
            Entry(vm.nav.day,1,Food("Rice",Nutrition(270.0))),true
        )
        val file=File(ui.activity.cacheDir,"backup-test.json")
        val uri=android.net.Uri.fromFile(file)
        ui.runOnIdle { vm.update(b) }
        waitText("270 kcal")
        ui.runOnIdle { vm.export(uri) }
        ui.waitUntil(5000) { ui.runOnIdle { !vm.busy } }
        Assert.assertEquals(b,decode(file.readText()))
        ui.runOnIdle { vm.update(Book()) }
        waitText("Set daily goals")
        tap("Settings")
        ui.runOnIdle { vm.inspect(uri) }
        waitText("Replace")
        Assert.assertEquals(Book(),vm.book)
        tap("Replace")
        ui.waitUntil(5000) { ui.runOnIdle { vm.book==b } }
        val reloaded=ui.runOnIdle { DiaryModel(ui.activity.application) }
        ui.waitUntil(5000) { ui.runOnIdle { !reloaded.busy } }
        Assert.assertEquals(b,reloaded.book)
    }
    @Test fun backupRoundTrip() {
        val day=java.time.LocalDate.of(2026,1,1)
        val m=Nutrition(153.0,10.0,8.0,9.0)
        val b=Book(goals=Nutrition(2000.0)).log(
            Entry(day,2,Food("Roti • रोटी",m,true,estimate=true),150.5),true
        ).record(day,Metrics(500,62.25))
        Assert.assertEquals(b,decode(b.encode()))
        Assert.assertTrue(runCatching { decode("{}") }.isFailure)
        Assert.assertTrue(runCatching { decode(b.copy(entries=b.entries+b.entries).encode()) }.isFailure)
        Assert.assertTrue(runCatching { decode(b.copy(goals=Nutrition(-1.0)).encode()) }.isFailure)
        Assert.assertTrue(runCatching { decode(b.encode().dropLast(15)) }.isFailure)
    }
    @Test @Config(qualifiers="w360dp-h740dp-xhdpi") fun gramsEditDeleteAndPersist() {
        waitText("Meals")
        ui.onNodeWithContentDescription("Add to Lunch").performClick()
        tap("Per 100 g")
        input("Amount (g)","125")
        input("Protein (g)","10")
        input("Calories (kcal)","200")
        tap("Add to lunch")
        waitText("Meals")
        ui.onNodeWithText("12.5g").assertExists()
        ui.onNodeWithText("250 kcal").assertExists()
        val file = File(ui.activity.application.filesDir,"diary.json")
        Assert.assertEquals(250.0,decode(file.readText()).entries.single().total.kcal,0.001)
        tap("Lunch")
        tap("125 g  ·  250 kcal")
        input("Amount (g)","150")
        tap("Save changes")
        waitText("Meals")
        ui.onNodeWithText("300 kcal").assertExists()
        Assert.assertEquals(300.0,decode(file.readText()).entries.single().total.kcal,0.001)
        shot("compact")
        tap("Lunch")
        tap("150 g  ·  300 kcal")
        ui.onNodeWithText("Delete entry").performScrollTo().performClick()
        waitText("Delete")
        tap("Delete")
        waitText("Meals")
        ui.onNodeWithText("300 kcal").assertDoesNotExist()
        Assert.assertTrue(decode(file.readText()).entries.isEmpty())
    }
    @Test fun personalizeAndPersist() {
        waitText("Meals")
        val vm=ui.activity.vm
        val day=vm.nav.day
        val sample=Book(goals=Nutrition(2250.0,125.0,260.0,70.0))
            .log(Entry(day,0,Food("Oats & berries",Nutrition(395.0,18.0,55.0,11.0))))
            .log(Entry(day,1,Food("Rajma rice bowl",Nutrition(622.0,25.0,90.0,18.0))))
            .log(Entry(day,3,Food("Protein shake",Nutrition(243.0,28.0,17.0,7.0))))
            .record(day,Metrics(1250,74.2))
        ui.runOnIdle { vm.update(sample) }
        waitText("1,260")
        tap("Settings")
        tap("Personalize")
        tap("Mint")
        tap("AMOLED black")
        ui.waitForIdle()
        shot("personalize")
        tap("Haptics")
        tap("Done")
        tap("Diary")
        shot("mint")
        tap("Settings")
        tap("Personalize")
        ui.onNodeWithContentDescription("Move Meals up").performScrollTo().performClick()
        ui.onNodeWithContentDescription("Show Daily check-in").performScrollTo().performClick()
        tap("Done")
        tap("Diary")
        ui.onNodeWithText("Daily check-in").assertDoesNotExist()
        ui.onNodeWithText("1,260").assertExists()
        val look=Preferences(ui.activity.application).look
        Assert.assertEquals(Tint.MINT,look.tint)
        Assert.assertTrue(look.black)
        Assert.assertFalse(look.haptics)
        Assert.assertEquals(listOf(Block.MEALS,Block.ENERGY),look.visible)
        Assert.assertEquals(sample,vm.book)
        shot("reordered")
        tap("Settings")
        tap("Personalize")
        ui.onNodeWithText("Reset layout").performScrollTo().performClick()
        tap("Done")
        tap("Diary")
        ui.onNodeWithText("Daily check-in").assertExists()
        Assert.assertEquals(Tint.MINT,vm.preferences.look.tint)
    }
    @Test fun swipingDatesAndEntries() {
        waitText("Meals")
        val vm=ui.activity.vm
        val day=vm.nav.day
        val entry=Entry(day,0,Food("Ragi dosa",Nutrition(185.0)))
        ui.runOnIdle { vm.update(Book().log(entry)) }
        waitText("185 kcal")
        ui.onNodeWithText("Calories eaten").performTouchInput { swipeLeft() }
        ui.waitForIdle()
        Assert.assertEquals(day.plusDays(1),vm.nav.day)
        ui.onNodeWithText("185 kcal").assertDoesNotExist()
        ui.onNodeWithText("Calories eaten").performTouchInput { swipeRight() }
        ui.waitForIdle()
        Assert.assertEquals(day,vm.nav.day)
        // A small motion within Android's tap tolerance can still open the goal editor.
        ui.onNodeWithText("Calories eaten").performTouchInput {
            swipe(center,center.copy(x=center.x-40f),180L)
        }
        ui.waitForIdle()
        Assert.assertEquals(day,vm.nav.day)
        if (vm.nav.goals) ui.onNodeWithContentDescription("Back").performClick()
        // Use a density-independent drag above tap tolerance, short of the 68 dp day threshold.
        val shortDrag=ui.activity.resources.displayMetrics.density*45f
        ui.onNodeWithText("Calories eaten").performTouchInput {
            swipe(center, center.copy(x=center.x-shortDrag), 260L)
        }
        ui.waitForIdle()
        Assert.assertEquals(day,vm.nav.day)
        Assert.assertFalse(vm.nav.goals)
        ui.onNodeWithText("185 kcal").assertExists()
        tap("Breakfast")
        val label="1 serving  ·  185 kcal"
        ui.onNodeWithText(label).performTouchInput { swipeRight() }
        waitText("Edit entry")
        Assert.assertEquals(day,vm.nav.day)
        ui.onNodeWithContentDescription("Back").performClick()
        tap("Breakfast")
        ui.onNodeWithText(label).performTouchInput { swipeLeft() }
        waitText("Delete")
        Assert.assertEquals(day,vm.nav.day)
        tap("Cancel")
        Assert.assertEquals(listOf(entry),vm.book!!.entries)
        ui.onNodeWithText(label).performTouchInput { swipeLeft() }
        waitText("Delete")
        tap("Delete")
        ui.waitUntil(5000) { ui.runOnIdle { vm.book!!.entries.isEmpty() } }
        Assert.assertEquals(day,vm.nav.day)
    }
    @Test fun originalDiaryLoadsWithoutMigration() {
        val legacy="""{"openfuel":1,"goals":[2150,100,255,65],"entries":[{"date":"2026-12-16","meal":1,"id":"one","food":{"id":"f1","name":"Poha","per100g":false,"estimate":false,"values":[214,5,35,6]},"amount":1.5}],"foods":[{"id":"f2","name":"Rice","per100g":true,"estimate":false,"values":[130,3,28,0]}],"metrics":[{"date":"2026-12-16","ml":750,"kg":72.2}]}"""
        waitText("Meals")
        val app=ui.activity.application
        val file=File(app.filesDir,"diary.json")
        file.writeText(legacy)
        val reloaded=ui.runOnIdle { DiaryModel(app) }
        ui.waitUntil(5000) { ui.runOnIdle { !reloaded.busy } }
        val data=reloaded.book!!
        Assert.assertEquals(321.0,data.entries.single().total.kcal,0.001)
        Assert.assertEquals("Rice",data.foods.single().name)
        Assert.assertEquals(750,data.metrics.values.single().water)
        Assert.assertEquals(2150.0,data.goals.kcal,0.001)
        Assert.assertEquals(data,decode(data.encode()))
        Assert.assertEquals(legacy,file.readText())
    }
    @Test @Config(qualifiers="w360dp-h740dp-xhdpi") fun compactPalette() {
        waitText("Meals")
        tap("Settings")
        tap("Personalize")
        tap("Orange")
        tap("Blue")
        tap("Mono")
        tap("AMOLED black")
        shot("mono-controls")
        tap("Done")
        tap("Diary")
        shot("mono")
    }
    private fun loadDiary(book:Book) {
        waitText("Meals")
        val vm=ui.activity.vm
        ui.runOnIdle { vm.update(book) }
        ui.waitUntil(5000) { ui.runOnIdle { !vm.busy && vm.book==book } }
    }
    private fun waitSaved() {
        val vm=ui.activity.vm
        ui.waitUntil(5000) { ui.runOnIdle { !vm.busy } }
    }
    private fun demo():Book {
        val day=ui.activity.vm.nav.day
        val oats=Food("Oats",Nutrition(380.0,12.0,65.0,7.0),true)
        val milk=Food("Milk",Nutrition(150.0,8.0,12.0,8.0))
        val bowl=Food("Paneer rice bowl",Nutrition(530.0,32.0,60.0,18.0))
        val b=Book(foods=listOf(oats,milk,bowl),goals=Nutrition(2200.0,120.0,250.0,80.0))
        return b.log(Entry(day.minusDays(1),0,oats,50.0))
            .log(Entry(day.minusDays(1),0,milk)).log(Entry(day.minusDays(1),1,bowl))
            .log(Entry(day,0,oats,50.0)).log(Entry(day,0,milk)).log(Entry(day,1,bowl))
    }
    @Test fun undoDeletionAlsoRestoresTheSavedDiary() {
        val base=demo()
        loadDiary(base)
        val file=File(ui.activity.application.filesDir,"diary.json")
        val vm=ui.activity.vm
        tap("Lunch")
        ui.onNodeWithText("1 serving  ·  530 kcal").performScrollTo().performTouchInput { swipeLeft() }
        waitText("Delete")
        tap("Delete")
        waitText("Undo")
        Assert.assertEquals(base.entries.size-1, decode(file.readText()).entries.size)
        tap("Undo")
        waitSaved()
        Assert.assertEquals(base,vm.book)
        Assert.assertEquals(base,decode(file.readText()))
    }
    @Test fun quickAddAndUndo() {
        val base=demo()
        loadDiary(base)
        tap("Quick add")
        tap("Snacks")
        input("Protein (g)","20")
        input("Carbs (g)","25")
        input("Fat (g)","5")
        ui.onNodeWithText("1105 kcal left").assertExists()
        input("Calories (kcal)","230")
        ui.onNodeWithText("1100 kcal left").assertExists()
        shot("quick-add")
        tap("Add to snacks")
        waitText("Undo")
        ui.onNodeWithText("1,100").assertExists()
        tap("Undo")
        waitSaved()
        Assert.assertEquals(base,ui.activity.vm.book)
    }
    @Test fun favouritesAndBatchReview() {
        val base=demo()
        loadDiary(base)
        val vm=ui.activity.vm
        tap("Foods")
        ui.onNodeWithContentDescription("Pin Oats").performClick()
        waitSaved()
        ui.onNodeWithContentDescription("Unpin Oats").assertExists()
        Assert.assertEquals("Oats",vm.book!!.sortedFoods().first().name)
        shot("favourites")
        tap("Select foods")
        tap("Oats")
        tap("Milk")
        tap("Review portions · 2")
        tap("Dinner")
        ui.onNodeWithText("50").assertExists()
        input("Grams","75")
        input("Servings","1.5")
        ui.onNodeWithText("820 kcal left").assertExists()
        shot("multi-review")
        tap("Add to dinner")
        waitText("Undo")
        val entries=vm.book!!.on(vm.nav.day).filter {it.meal==2}
        Assert.assertEquals(listOf(75.0,1.5),entries.map {it.amount})
        Assert.assertEquals(510.0,entries.total().kcal,0.01)
        tap("Undo")
        waitSaved()
        Assert.assertEquals(base.entries,vm.book!!.entries)
        Assert.assertEquals(1,vm.book!!.favourites.size)
    }
    @Test fun presetFromDiaryAndReuse() {
        val base=demo()
        loadDiary(base)
        val vm=ui.activity.vm
        tap("Breakfast")
        ui.onNodeWithText("Save preset").performScrollTo().performClick()
        waitText("Preset name")
        input("Preset name","Breakfast staple")
        shot("preset")
        tap("Save preset")
        ui.waitUntil(5000) {ui.runOnIdle { vm.book!!.presets.isNotEmpty() }}
        Assert.assertEquals(base.entries,vm.book!!.entries)
        tap("Foods")
        tap("Meal presets")
        tap("Use preset")
        input("Grams","80")
        tap("Snacks")
        tap("Add to snacks")
        waitText("Undo")
        val today=vm.book!!.on(vm.nav.day)
        Assert.assertEquals(2,today.count {it.meal==3})
        Assert.assertEquals(50.0,vm.book!!.presets.first().parts.first().amount,0.01)
        Assert.assertEquals(80.0,today.first {it.meal==3}.amount,0.01)
    }
    @Test fun copyPreviousDayAndSkipMatches() {
        val vm=ui.activity.vm
        val day=vm.nav.day
        val base=demo()
        val extra=Entry(day.minusDays(1),2,Food("Chana masala",Nutrition(320.0,15.0,42.0,10.0)))
        val fruit=Entry(day.minusDays(1),3,Food("Apple",Nutrition(95.0,0.0,25.0,0.0)))
        val b=base.log(extra).log(fruit).record(day.minusDays(1),Metrics(1000,72.0))
        loadDiary(b)
        ui.onNodeWithContentDescription("Copy yesterday").performClick()
        ui.onNodeWithText("Copy 2 entries").assertExists()
        tap("Snacks")
        shot("copy-yesterday")
        tap("Copy 1 entry")
        waitText("Undo")
        val added=vm.book!!.on(day).last()
        Assert.assertEquals(extra.food,added.food)
        Assert.assertNotEquals(extra.id,added.id)
        Assert.assertEquals(Metrics(),vm.book!!.stats(day))
        Assert.assertEquals(b.entries.size+1,vm.book!!.entries.size)
        tap("Undo")
        waitSaved()
        Assert.assertEquals(b,vm.book)
    }
    @Test fun backupIncludesPinsAndPresetSnapshots() {
        val base=demo()
        val p=Preset("Oats and milk",0,base.entries.take(2).portions())
        val b=base.savePreset(p).togglePin(base.foods.first().id)
        Assert.assertEquals(b,decode(b.encode()))
        val invalid=org.json.JSONObject(b.encode()).put("favourites",org.json.JSONArray(listOf("missing")))
        Assert.assertTrue(runCatching {decode(invalid.toString())}.isFailure)
        val corrupt=b.copy(presets=listOf(p.copy(parts=emptyList())))
        Assert.assertTrue(runCatching { decode(corrupt.encode()) }.isFailure)
    }
    private fun sampleHistory(): Book {
        val end = ui.activity.vm.nav.day
        val entries = mutableListOf<Entry>()
        val stats = mutableMapOf<java.time.LocalDate, Metrics>()
        val totals = listOf(2036, 2250, 1870, 2120, 1685, 2290, 1950)
        val foods = listOf("Fruit oats", "Paneer rice", "Dal and roti", "Banana shake")
        for (i in 0..105) {
            val date = end.minusDays(i.toLong())
            val kcal = totals[i % 7] + (i / 7 % 4) * 43
            if (i !in setOf(9, 12, 13, 17, 25, 26, 29, 35, 50)) {
                for (meal in meals.indices) {
                    val ratio = listOf(.21, .35, .31, .13)[meal]
                    val nutrition = Nutrition(kcal.toDouble(), 100.0 + i % 6 * 4, 235.0, 64.0) * ratio
                    entries.add(Entry(date, meal, Food(foods[meal], nutrition)))
                }
            }
            if (i % 8 != 5) stats[date] = Metrics(1750 + i % 4 * 250, 72.1 + i * .041 + (i * 5 % 7) * .093)
        }
        return Book(entries = entries, metrics = stats, goals = Nutrition(2200.0,120.0,260.0,72.0))
    }

    @Test fun inspectChartAndOpenDateWithoutChangingDiary() {
        val b = sampleHistory()
        loadDiary(b)
        val vm = ui.activity.vm
        val end = vm.nav.day
        openDailyTrends()
        ui.onNodeWithText("7 / 7 days").assertExists()
        ui.onNodeWithText("Calories by meal").assertExists()
        shot("report")
        tap("30 days")
        tap("Weight")
        shot("weight")
        tap("7 days")
        tap("Calories")
        ui.onNodeWithContentDescription("Daily calories chart").performTouchInput { click(center) }
        val middle = end.minusDays(3)
        ui.onNodeWithText(middle.fmt("EEE, d MMM")).assertExists()
        Assert.assertEquals(end, vm.nav.day)
        tap(middle.fmt("EEE, d MMM"))
        waitText("Meals")
        Assert.assertEquals(middle, vm.nav.day)
        Assert.assertEquals(b, vm.book)
    }

    @Test fun calendarNavigationAndRange() {
        val b = sampleHistory()
        loadDiary(b)
        val vm = ui.activity.vm
        val end = vm.nav.day
        openDailyTrends()
        tap("Calendar")
        waitText("Log calendar")
        shot("log-calendar")
        ui.onNodeWithContentDescription("Previous month").performClick()
        ui.onNodeWithText(end.minusMonths(1).fmt("MMMM yyyy")).assertExists()
        ui.onNodeWithContentDescription("Next month").performClick()
        tap("Today")
        val chosen = end.withDayOfMonth(1)
        ui.onNodeWithContentDescription(chosen.fmt("d MMMM yyyy")).performClick()
        ui.onNodeWithText("End range here").performScrollTo().performClick()
        ui.onNodeWithText((chosen.minusDays(6).fmt(if (chosen.minusDays(6).year == chosen.year) "d MMM" else "d MMM yyyy"))
            + " – " + chosen.fmt("d MMM yyyy")).assertExists()
        Assert.assertEquals(end, vm.nav.day)
        tap("Calendar")
        ui.onNodeWithText("Open diary").performScrollTo().performClick()
        waitText("Meals")
        Assert.assertEquals(chosen, vm.nav.day)
        Assert.assertEquals(b, vm.book)
    }

    @Test @Config(qualifiers="w360dp-h740dp-xhdpi") fun rangesWeightAndDailyValuesOnCompactScreen() {
        val b = sampleHistory()
        loadDiary(b)
        val vm = ui.activity.vm
        val end = vm.nav.day
        openDailyTrends()
        tap("30 days")
        tap("Weight")
        ui.onNodeWithText("7-day average").assertExists()
        shot("weight-report")
        ui.onNodeWithContentDescription("Previous period").performClick()
        ui.onNodeWithContentDescription("Next period").performClick()
        tap("90 days")
        ui.onNodeWithContentDescription("Daily weight chart").performTouchInput { swipeLeft() }
        ui.onNodeWithText("Tap or drag across the chart to inspect a day").assertDoesNotExist()
        ui.onNodeWithContentDescription("Daily weight chart").performTouchInput { click(centerRight - androidx.compose.ui.geometry.Offset(1f,0f)) }
        ui.onNodeWithText("7-day avg ", substring = true).assertExists()
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Weight change"))
        ui.onNodeWithText("Weight change").assertIsDisplayed()
        Assert.assertEquals(end, vm.nav.day)
        Assert.assertEquals(b, vm.book)
    }

    @Test fun mealSplitAndCsvKeepTheBackupIntact() {
        val b = sampleHistory()
        loadDiary(b)
        val vm = ui.activity.vm
        val local = File(ui.activity.application.filesDir, "diary.json")
        val original = local.readText()
        openDailyTrends()
        tap("Protein")
        ui.onNodeWithText("Protein by meal").assertExists()
        ui.onNodeWithContentDescription("Export daily totals").performClick()
        waitText("Save CSV")
        tap("Cancel")
        val file = File(ui.activity.cacheDir, "daily.csv")
        val report = ReportIndex(b).report(vm.nav.day, 7)
        ui.runOnIdle { vm.exportReport(android.net.Uri.fromFile(file), report.csv()) }
        waitSaved()
        Assert.assertEquals(report.csv(), file.readText())
        Assert.assertEquals(original, local.readText())
        ui.onNode(hasScrollToIndexAction()).performScrollToIndex(4)
        ui.onNodeWithText("Protein by meal").assertIsDisplayed()
        shot("meal-analysis")
        val day = vm.nav.day.minusDays(1)
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(day.fmt("EEE, d MMM")))
        tap(day.fmt("EEE, d MMM"))
        waitText("Meals")
        Assert.assertEquals(day, vm.nav.day)
    }

    @Test fun emptyPeriodAndSingleWaterReading() {
        val day = ui.activity.vm.nav.day
        loadDiary(Book().record(day, Metrics(water = 500)))
        openDailyTrends()
        ui.onNodeWithText("No entries in this period").assertExists()
        tap("Water")
        ui.onNodeWithText("1 / 7 days").assertExists()
        ui.onNodeWithText("Water logged").assertExists()
        tap("Weight")
        ui.onNodeWithText("No entries in this period").assertExists()
        ui.onNodeWithText("Open diary  ·  " + day.fmt("d MMM")).performClick()
        waitText("Meals")
    }
    @Test fun unsavedNotesStaySafeWhenLeavingDayDetails() {
        val base=demo()
        loadDiary(base)
        val vm=ui.activity.vm
        ui.onNodeWithContentDescription("Day details").performClick()
        input("Daily notes","After training")
        ui.onNodeWithContentDescription("Back").performClick()
        waitText("Discard")
        tap("Cancel")
        ui.onNodeWithText("After training").assertExists()
        tap("Daily goals  ·  Tap to edit")
        waitText("Save and continue")
        Assert.assertEquals(base,vm.book)
        tap("Save and continue")
        waitText("Goal history")
        val persisted=decode(File(ui.activity.application.filesDir,"diary.json").readText())
        Assert.assertEquals("After training",persisted.info(vm.nav.day).note)
        Assert.assertEquals(base.entries,persisted.entries)
    }

    @Test fun snapshotRotationPreservesSevenDaysAndRecoveryCopies() {
        waitText("Meals")
        val app=ui.activity.application
        val folder=File(app.filesDir,"snapshots").apply {mkdirs()}
        val today=java.time.LocalDate.now()
        val data=demo()
        for (n in 1L..9L) {
            val file=File(folder,today.minusDays(n).toString()+".json")
            file.writeText(data.encode())
            file.setLastModified(System.currentTimeMillis()-n*86400000L)
        }
        val safety=File(folder,"before-restore.json").apply {writeText(data.encode())}
        val vm=ui.activity.vm
        ui.runOnIdle {vm.update(data)}
        waitSaved()
        val files=vm.backups.map {it.file}
        Assert.assertTrue(safety in files)
        val days=files.filter {it.name.first().isDigit()}.map {it.nameWithoutExtension}
        Assert.assertEquals((0L..6L).map {today.minusDays(it).toString()},days)
    }

    @Test fun trainRestGoalsDayDetailsAndHistory() {
        waitText("Meals")
        val vm=ui.activity.vm
        val date=vm.nav.day
        tap("Set daily goals")
        input("Calories (kcal)","1900")
        input("Protein (g)","105")
        tap("Training and rest days")
        tap(date.fmt("EEE"))
        input("Calories (kcal)","2300")
        input("Protein (g)","130")
        input("Carbs (g)","260")
        input("Fat (g)","80")
        input("Weekly calories (optional)","14600")
        shot("plan06")
        tap("Save goals")
        waitText("Training day")
        waitSaved()
        Assert.assertEquals(2300.0,vm.book!!.target(date).kcal,.01)
        Assert.assertEquals(1900.0,vm.book!!.target(date.plusDays(1)).kcal,.01)
        Assert.assertEquals(14600.0,vm.book!!.week(date).budget!!,.01)
        // A real zero-energy entry is a food log. A journal note by itself is not.
        ui.runOnIdle {vm.update(vm.book!!.log(Entry(date,1,Food("Zero",Nutrition()))))}
        waitSaved()
        ui.onNodeWithContentDescription("Day details").performClick()
        tap("Rest")
        tap("Day complete")
        input("Daily notes","Long walk today.")
        shot("day06")
        tap("Save day")
        waitSaved()
        waitText("Meals")
        ui.onNodeWithText("Rest day").assertExists()
        val stored=decode(File(ui.activity.application.filesDir,"diary.json").readText())
        Assert.assertEquals(DayInfo("Long walk today.",true,false),stored.info(date))
        Assert.assertEquals("Long walk today.",vm.book!!.info(date).note)
        Assert.assertEquals(1900.0,vm.book!!.target(date).kcal,.01)
        tap("Calories eaten")
        ui.onNodeWithText("Calories left").assertExists()
        tap("Protein")
        waitText("Protein  ·  105g remaining")
        tap("0 kcal eaten")
        tap("Goal history")
        ui.onNodeWithText("Weekly budget  ·  14600 kcal").assertExists()
        val saved=decode(File(ui.activity.application.filesDir,"diary.json").readText())
        Assert.assertEquals(vm.book,saved)
    }

    @Test fun dashboardFavouritesDuplicateConfirmationAndUndo() {
        val vm=ui.activity.vm
        val sample=demo()
        val f=sample.foods.first()
        val base=sample.togglePin(f.id)
        loadDiary(base)
        ui.runOnIdle {
            vm.preferences.set(Look(order=listOf(Block.QUICK)+Block.entries.filterNot {it==Block.QUICK},
                hidden=optionalBlocks-Block.QUICK,compactBlocks=setOf(Block.MEALS)))
        }
        ui.onAllNodesWithText("Breakfast")[0].performClick()
        ui.onNodeWithContentDescription("Quick log Oats").performClick()
        waitText("Add anyway")
        tap("Cancel")
        Assert.assertEquals(base,vm.book)
        ui.onNodeWithContentDescription("Quick log Oats").performClick()
        tap("Add anyway")
        waitText("Undo")
        Assert.assertEquals(base.entries.size+1,vm.book!!.entries.size)
        tap("Undo")
        waitSaved()
        Assert.assertEquals(base,vm.book)
    }

    @Test fun editPresetKeepsSnapshotsAndChangesIngredients() {
        val base=demo()
        val p=Preset("Bowl",0,base.entries.take(2).portions())
        loadDiary(base.savePreset(p))
        tap("Foods")
        tap("Meal presets")
        ui.onNodeWithContentDescription("Edit Bowl").performClick()
        input("Preset name","Big breakfast")
        input("Grams","85")
        tap("Change ingredients")
        tap("Paneer rice bowl")
        tap("Review portions · 3")
        tap("Save changes")
        waitSaved()
        val book=ui.activity.vm.book!!
        Assert.assertEquals(base.entries,book.entries)
        val saved=book.presets.single()
        Assert.assertEquals(p.id,saved.id)
        Assert.assertEquals("Big breakfast",saved.name)
        Assert.assertEquals(3,saved.parts.size)
        Assert.assertEquals(85.0,saved.parts.first().amount,.01)
    }

    @Test fun weeklyReportAndCustomMeals() {
        val data=sampleHistory()
        val vm=ui.activity.vm
        val day=vm.nav.day
        val plan=GoalPlan(day.minusMonths(2),Nutrition(1950.0,105.0,235.0,65.0),data.goals,setOf(1,3,5,7))
        val b=(1L..14L).fold(data.changePlan(plan)) { acc,i -> acc.withInfo(day.minusDays(i),DayInfo(complete=true)) }
        loadDiary(b)
        tap("Settings")
        tap("Customize meals")
        input("Meal 1","Morning")
        ui.onNodeWithContentDescription("Meal icon 1").performClick()
        ui.onNodeWithContentDescription("Choose bolt").performClick()
        ui.onNodeWithContentDescription("Move meal 1 down").performClick()
        tap("Save meals")
        waitSaved()
        Assert.assertEquals(listOf(1,0,2,3),vm.book!!.slots.map {it.id})
        Assert.assertEquals("bolt",vm.book!!.slot(0).icon)
        Assert.assertEquals(b.entries,vm.book!!.entries)
        tap("Diary")
        ui.onNodeWithText("Morning").assertExists()
        if(vm.undo!=null) ui.onNodeWithContentDescription("Dismiss").performClick()
        shot("diary06")
        openDailyTrends()
        ui.onNodeWithText("Daily targets vary by date").assertExists()
        tap("Weekly")
        waitText("Weekly budget")
        shot("weekly06")
        ui.onNodeWithText("Week A  ·  Macro split").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Week A  ·  Daily logs").performScrollTo()
        shot("donut06")
        ui.onNodeWithText("Goal consistency").assertExists()
        Assert.assertEquals(day,vm.nav.day)
    }

    @Test fun versionTwoMigrationAndBackupValidation() {
        val b=demo()
        val day=ui.activity.vm.nav.day
        val old=org.json.JSONObject(b.encode()).put("openfuel",2)
        for(k in listOf("plans","journal","meals")) old.remove(k)
        Assert.assertEquals(b,decode(old.toString()))
        val data=b.changePlan(GoalPlan(day,b.goals,Nutrition(2300.0),setOf(1,4),14500.0))
            .withInfo(day,DayInfo("Walk • सुबह",true,true)).copy(slots=defaultSlots.reversed())
        Assert.assertEquals(data,decode(data.encode()))
        Assert.assertTrue(runCatching { decode(data.copy(plans=data.plans+data.plans).encode()) }.isFailure)
        Assert.assertTrue(runCatching { decode(data.copy(slots=data.slots.drop(1)).encode()) }.isFailure)
        Assert.assertTrue(runCatching { decode(data.copy(plans=listOf(data.plans.single().copy(weekly=-1.0))).encode()) }.isFailure)
    }

    @Test fun dailySnapshotsRestoreAndRecoverFromUnreadableDiary() {
        val app=ui.activity.application
        val vm=ui.activity.vm
        val first=demo()
        val diary=File(app.filesDir,"diary.json")
        waitText("Meals")
        val old=org.json.JSONObject(first.encode()).put("openfuel",2)
        for(k in listOf("plans","journal","meals")) old.remove(k)
        diary.writeText(old.toString())
        ui.runOnIdle {vm.load()}
        waitSaved()
        Assert.assertEquals(first,vm.book)
        val second=first.withInfo(vm.nav.day,DayInfo("Test"))
        ui.runOnIdle {vm.update(second)}
        waitSaved()
        Assert.assertEquals(2,vm.backups.size)
        val before=vm.backups.single {it.file.name=="before-upgrade.json"}
        tap("Settings")
        ui.onNodeWithText("Local backups").performScrollTo().performClick()
        ui.onNodeWithText("Before upgrade").performScrollTo().performClick()
        waitText("Replace")
        Assert.assertEquals(second,vm.book)
        tap("Replace")
        waitSaved()
        Assert.assertEquals(first,decode(diary.readText()))
        Assert.assertEquals(first,decode(before.file.readText()))
        val recovered=vm.backups.single {it.file.name=="before-restore.json"}
        Assert.assertEquals(second,decode(recovered.file.readText()))
        diary.writeText("{broken")
        val reload=ui.runOnIdle {DiaryModel(app)}
        ui.waitUntil(5000) {ui.runOnIdle {!reload.busy}}
        Assert.assertNull(reload.book)
        ui.runOnIdle {reload.inspectLocal(recovered)}
        ui.waitUntil(5000) {ui.runOnIdle {!reload.busy}}
        ui.runOnIdle {reload.restore(reload.candidate!!)}
        ui.waitUntil(5000) {ui.runOnIdle {!reload.busy}}
        Assert.assertEquals(second,decode(diary.readText()))
        Assert.assertTrue(app.filesDir.listFiles()!!.any {it.extension=="bak" && it.readText()=="{broken"})
    }

    @Test fun lightThemeWaterAndLayoutPersistence() {
        loadDiary(demo())
        val vm=ui.activity.vm
        tap("Settings")
        tap("Personalize")
        ui.onNodeWithText("Light theme").performScrollTo().performClick()
        ui.onNodeWithText("Custom colour").performScrollTo().performClick()
        ui.onNodeWithContentDescription("Red").performScrollTo().performTouchInput {click(center)}
        ui.onNodeWithText("Large text").performScrollTo().performClick()
        ui.onNodeWithText("Glass size (ml)").performScrollTo().performTextReplacement("350")
        ui.onNodeWithText("Apply").performScrollTo().performClick()
        ui.onNodeWithContentDescription("Move Foods left").performScrollTo().performClick()
        tap("Done")
        tap("Diary")
        val prefs=Preferences(ui.activity.application).look
        Assert.assertTrue(prefs.light)
        Assert.assertNotNull(prefs.custom)
        Assert.assertEquals(350,prefs.glass)
        Assert.assertEquals(listOf(0,2,1,3),prefs.tabs)
        shot("light06")
        ui.onNodeWithContentDescription("Add 350 ml").performScrollTo().performClick()
        waitSaved()
        Assert.assertEquals(350,vm.book!!.stats(vm.nav.day).water)
    }

    @Test fun suggestedPortionAndDuplicateProtection() {
        val data=demo()
        loadDiary(data)
        ui.onNodeWithContentDescription("Add to Lunch").performClick()
        tap("Paneer rice bowl")
        tap("1½×")
        ui.onNodeWithText("795 kcal").assertExists()
        tap("1×")
        tap("Add to lunch")
        waitText("Add anyway")
        tap("Cancel")
        Assert.assertEquals(data,ui.activity.vm.book)
    }
    private fun openTool(label:String) {
        tap("Settings")
        ui.onNodeWithText(label).performScrollTo().performClick()
        ui.waitForIdle()
    }

    @Test fun optionalMicrosKeepDataAcrossToggleAndEdit() {
        waitText("Meals")
        val vm=ui.activity.vm
        openTool("Nutrition")
        ui.onNodeWithText("Iron").assertDoesNotExist()
        ui.onNodeWithText("Micronutrient tracking").assertIsOff()
        tap("Fibre")
        tap("Micronutrient tracking")
        tap("Iron")
        ui.onNodeWithText("Iron").assertIsOn()
        shot("nutrition10")
        input("Iron (mg)","12")
        input("Fibre (g)","30")
        tap("Save nutrition")
        waitSaved()
        tap("Diary")
        tap("Quick add")
        tap("Lunch")
        input("Calories (kcal)","350")
        input("Iron (mg)","4.25")
        input("Fibre (g)","9")
        tap("Add to lunch")
        waitText("Meals")
        ui.onNodeWithText("4.25 / 12 mg").assertExists()
        openTool("Nutrition")
        tap("Micronutrient tracking")
        ui.onNodeWithText("Iron (mg)").assertDoesNotExist()
        tap("Save nutrition")
        waitSaved()
        ui.onNodeWithText("1 optional nutrient enabled").assertExists()
        tap("Diary")
        ui.onNodeWithText("Iron").assertDoesNotExist()
        ui.onNodeWithText("9 / 30 g").assertExists()
        tap("Lunch")
        tap("1 serving  ·  350 kcal")
        ui.onNodeWithText("Iron (mg)").assertDoesNotExist()
        input("Fibre (g)","10")
        input("Servings","2")
        tap("Save changes")
        waitText("Meals")
        val stored=decode(File(ui.activity.filesDir,"diary.json").readText())
        Assert.assertFalse(stored.tracking.micros)
        Assert.assertEquals(12.0,stored.tracking.targets.getValue("iron"),.0001)
        Assert.assertEquals(8.5,stored.entries.single().total.extra.getValue("iron"),.0001)
        openTool("Nutrition")
        tap("Micronutrient tracking")
        ui.onNodeWithText("Iron").assertIsOn()
        tap("Save nutrition")
        waitSaved()
        tap("Diary")
        ui.onNodeWithText("8.5 / 12 mg").assertExists()
        Assert.assertTrue(vm.book!!.tracking.micros)
    }
    @Test fun makeRecipeAndLogACustomPortion() {
        loadDiary(demo())
        tap("Foods")
        tap("Recipes")
        tap("Build a recipe")
        input("Recipe name","Overnight oats")
        input("Unit","bowl")
        input("Portions made","2")
        tap("Choose ingredients")
        tap("Oats")
        tap("Milk")
        tap("Done")
        input("Grams","100")
        input("serving","2")
        ui.onNodeWithText("340 kcal").assertExists()
        shot("recipe10")
        tap("Save recipe")
        waitText("Log recipe")
        tap("Log recipe")
        tap("Snacks")
        ui.onNode(hasSetTextAction() and hasText("bowl") and hasText("1")).performTextReplacement("1.5")
        tap("Add to snacks")
        waitText("Meals")
        val entry=ui.activity.vm.book!!.entries.last()
        Assert.assertEquals("1.5 bowl",entry.portion)
        Assert.assertEquals(510.0,entry.total.kcal,.0001)
    }
    @Test fun planThenLogThenUndo() {
        waitText("Meals")
        val vm=ui.activity.vm
        openTool("Meal planner")
        tap("Plan a food")
        ui.onNodeWithContentDescription("Back").performClick()
        tap("Plan a food")
        input("Food name (optional)","Rice")
        input("Calories (kcal)","170")
        tap("Save to plan")
        waitText("Eaten")
        Assert.assertTrue(vm.book!!.entries.isEmpty())
        ui.onNodeWithText("Eaten").performScrollTo().performClick()
        waitText("Meals")
        Assert.assertTrue(vm.book!!.planned.isEmpty())
        Assert.assertEquals(170.0,vm.book!!.entries.single().total.kcal,0.0)
        tap("Undo")
        waitSaved()
        Assert.assertTrue(vm.book!!.entries.isEmpty())
        Assert.assertEquals("Rice",vm.book!!.planned.single().food.name)
    }
    @Test fun restore06AndRoundTripCurrentBackup() {
        val legacy=demo()
        val root=org.json.JSONObject(legacy.encode()).put("openfuel",3)
        for(k in listOf("tracking","banking","profiles","body","recipes","planned")) root.remove(k)
        Assert.assertEquals(legacy,decode(root.toString()))
        val date=ui.activity.vm.nav.day
        val recipe=Recipe("Porridge",listOf(Portion(legacy.foods.first(),50.0)),1.0,"cup")
        val f=Food("Meal",Nutrition(134.0,extra=mapOf("iron" to 5.3,"a" to 0.0)),serving="bowl")
        val b=legacy.copy(tracking=Tracking(false,setOf("iron"),mapOf("iron" to 12.0)),recipes=listOf(recipe),
            banking=true,profiles=mapOf("Maintenance" to GoalPlan(date,legacy.goals)),
            measurements=mapOf(date to mapOf("Waist" to 77.5))).queue(Entry(date,2,f)).log(Entry(date,1,f))
        Assert.assertEquals(b,decode(b.encode()))
        for(bad in listOf(b.copy(recipes=listOf(recipe.copy(servings=0.0))),
            b.copy(planned=b.planned+b.planned),b.copy(tracking=Tracking(targets=mapOf("iron" to -1.0))),
            b.copy(measurements=mapOf(date to mapOf("Waist" to -8.0))))) {
            Assert.assertTrue(runCatching {decode(bad.encode())}.isFailure)
        }
    }
    @Test fun progressReportMonthAndYear() {
        loadDiary(sampleHistory())
        openTool("Progress reports")
        waitText("Logging calendar")
        shot("report10")
        tap("Yearly")
        ui.onNodeWithText("Export report as CSV").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Calories and weight").assertExists()
        ui.onNodeWithText("Nutrient averages").assertDoesNotExist()
    }
    @Test fun saveMeasurementsAndReview() {
        waitText("Meals")
        openTool("Body journal")
        input("Waist","80.5")
        ui.onNodeWithContentDescription("Back").performClick()
        waitText("Discard")
        tap("Cancel")
        ui.onNodeWithText("Save measurements").performScrollTo().performClick()
        waitSaved()
        val vm=ui.activity.vm
        Assert.assertEquals(80.5,vm.book!!.measurements.getValue(vm.nav.day).getValue("Waist"),.0001)
        ui.onNodeWithText("Body journal").performScrollTo().performClick()
        tap("History")
        ui.onNodeWithText("80.5",substring=true).assertExists()
    }
    @Test fun appLockRedactsWidgetAndAndroidOptionsOpen() {
        val b=demo()
        loadDiary(b)
        openTool("Android & privacy")
        waitText("Reminders")
        shot("phone10")
        val app=ui.activity
        fun read():String=ui.runOnIdle {
            val view=progressViews(app,b).apply(app,android.widget.FrameLayout(app))
            view.findViewById<android.widget.TextView>(R.id.widget_energy).text.toString()
        }
        Assert.assertTrue(read().contains("870"))
        app.privateSettings().edit().putBoolean("locked",true).apply()
        try { Assert.assertEquals("Open diary",read()) }
        finally {app.privateSettings().edit().putBoolean("locked",false).apply()}
    }
    @Test fun profilesAndBanking() {
        val b=demo()
        loadDiary(b)
        openTool("Goal profiles")
        ui.onAllNodesWithText("Save current")[1].performClick()
        tap("Confirm")
        waitSaved()
        val vm=ui.activity.vm
        Assert.assertEquals(b.goals,vm.book!!.profiles.getValue("Maintenance").rest)
        tap("Calorie banking")
        waitSaved()
        ui.onNodeWithText("Calorie bank").assertExists()
        Assert.assertTrue(vm.book!!.banking)
    }
    @Test fun missingDiaryKeepsDailyBackupAvailableForRecovery() {
        val original=demo()
        loadDiary(original)
        val app=ui.activity.application
        val file=File(app.filesDir,"diary.json")
        Assert.assertTrue(file.renameTo(File(app.cacheDir,"moved-test.json")))
        val recovery=ui.runOnIdle {DiaryModel(app)}
        ui.waitUntil(5000) {ui.runOnIdle {!recovery.busy}}
        Assert.assertNull(recovery.book)
        ui.runOnIdle {recovery.inspectLocal(recovery.backups.first())}
        ui.waitUntil(5000) {ui.runOnIdle {!recovery.busy}}
        Assert.assertEquals(original,recovery.candidate)
        ui.runOnIdle {recovery.restore(recovery.candidate!!)}
        ui.waitUntil(5000) {ui.runOnIdle {!recovery.busy}}
        Assert.assertEquals(original,decode(file.readText()))
    }
    @Test fun photoCopyIsBoundedAndInvalidReplacementKeepsFirstCopy() {
        val app=ui.activity.application
        val date=ui.activity.vm.nav.day
        val source=File(app.cacheDir,"test-source.png")
        val bitmap=android.graphics.Bitmap.createBitmap(2200,200,android.graphics.Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.BLUE)
        source.outputStream().use { Assert.assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)) }
        bitmap.recycle()
        val uri=android.net.Uri.fromFile(source)
        saveProgressPhoto(app,date,uri)
        val copy=File(app.filesDir,"progress/$date.jpg")
        val result=android.graphics.BitmapFactory.decodeFile(copy.path)
        Assert.assertTrue(result.width in 1..1900)
        Assert.assertEquals(11.0,result.width.toDouble()/result.height,.01)
        result.recycle()
        val saved=copy.readBytes()
        source.writeText("invalid test image")
        Assert.assertTrue(runCatching {saveProgressPhoto(app,date,uri)}.isFailure)
        Assert.assertArrayEquals(saved,copy.readBytes())
    }
    @Test fun notificationTargetsMealAndKeepsUnfinishedEdit() {
        waitText("Meals")
        val vm=ui.activity.vm
        ui.runOnIdle {vm.shortcut("meal2")}
        waitText("Add to dinner")
        input("Calories (kcal)","650")
        ui.runOnIdle {vm.shortcut("water")}
        tap("Add to dinner")
        waitText("Meals")
        Assert.assertEquals(2,vm.book!!.entries.single().meal)
        ui.runOnIdle {vm.shortcut("water")}
        waitText("Daily check-in")
    }
    @Test fun invalidNumbersCannotBeSaved() {
        waitText("Meals")
        openTool("Nutrition")
        tap("Micronutrient tracking")
        tap("Iron")
        input("Iron (mg)","9999999.5")
        ui.onNodeWithText("Save nutrition").assertIsNotEnabled()
        input("Iron (mg)","")
        tap("Save nutrition")
        waitSaved()
        tap("Diary")
        tap("Quick add")
        tap("Breakfast")
        input("Iron (mg)","9999999.5")
        ui.onNodeWithText("Add to breakfast").assertIsNotEnabled()
    }
    @Test fun gymTrackingAndJournalEdit() {
        waitText("Meals")
        val vm=ui.activity.vm
        openTool("Gym & tracking")
        for(k in listOf("Meal timestamps","Workout meal tags","Protein by meal","Caffeine","Supplement tracker"))tap(k)
        input("Daily water (ml)","2300")
        input("Goal weight (kg)","75")
        shot("gym11")
        tap("Save tracking")
        waitSaved()
        tap("Diary")
        tap("Quick add")
        tap("Lunch")
        tap("Pre-workout")
        input("Protein (g)","22")
        input("Caffeine (mg)","55")
        tap("Add to lunch")
        waitText("Meals")
        val b=vm.book!!
        Assert.assertTrue(b.gym.tags)
        Assert.assertEquals(1,b.entries.single().workout)
        Assert.assertNotNull(b.entries.single().minute)
        Assert.assertEquals(55.0,b.entries.single().total.extra.getValue("caffeine"),.01)
        tap("Lunch")
        tap("1 serving  ·  88 kcal")
        tap("Post-workout")
        tap("Save changes")
        waitSaved()
        Assert.assertEquals(2,vm.book!!.entries.single().workout)
        Assert.assertEquals(vm.book!!,decode(File(ui.activity.filesDir,"diary.json").readText()))
    }
    @Test fun supplementScheduleAndInventory() {
        loadDiary(Book(gym=Gym(supplements=true)))
        openTool("Supplements")
        tap("Add supplement")
        input("Supplement name","Whey")
        input("Unit","scoop")
        input("Amount","1")
        input("In stock","10")
        input("Low at","9")
        tap("Save supplement")
        waitSaved()
        waitText("Daily")
        waitText("Whey")
        tap("Whey")
        waitSaved()
        val b=ui.activity.vm.book!!
        Assert.assertEquals(9.0,b.gym.items.single().left!!,.001)
        waitText("Low stock  ·  9 scoop")
        Assert.assertEquals(1,b.gym.items.single().taken.size)
        Assert.assertEquals(b,decode(b.encode()))
        tap("History")
        ui.onNodeWithText("1/1 taken",substring=true).assertExists()
        tap("Schedule")
        tap("End schedule")
        tap("End")
        waitSaved()
        Assert.assertEquals(ui.activity.vm.nav.day,ui.activity.vm.book!!.gym.items.single().until)
    }
    private fun openReport(name:String) {
        tap("Reports")
        waitText("All reports")
        ui.onNodeWithContentDescription("Report $name").performScrollTo().performClick()
        ui.waitForIdle()
    }
    private fun openDailyTrends() {
        tap("Analytics")
        openReport("Daily trends")
        waitText("Daily")
    }
    @Test fun interactiveAnalytics() {
        val end=ui.activity.vm.nav.day
        var b=sampleHistory()
        for(i in 0L..25L) {
            val d=end.minusDays(i)
            if(i%7L!=0L && b.on(d).isNotEmpty())
                b=b.log(Entry(d,2,Food("Greek yogurt",Nutrition(148.0,17.0,13.0,3.0))))
        }
        loadDiary(b.copy(journal=b.entries.map{it.date}.distinct().associateWith {DayInfo(complete=it!=end)}))
        tap("Analytics")
        waitText("What changed")
        shot("overview111")
        tap("Target")
        ui.onNodeWithContentDescription("Calories history").performTouchInput { click(center) }
        waitText("Open day")
        tap("Reset")
        tap("Compare")
        waitText("Compare periods")
        tap("Custom dates")
        tap("Apply dates")
        ui.onNodeWithText("Breakdown").performScrollTo().performClick()
        waitText("Change by meal")
        shot("breakdown111")
        ui.onNodeWithText("Dinner").performScrollTo().performClick()
        waitText("Dinner foods")
        ui.onNodeWithText("Greek yogurt").assertExists()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("All metrics").performScrollTo().performClick()
        waitText("Change in units")
        shot("comparison111")
        tap("Change in %")
        ui.onNodeWithText("Weight").performScrollTo().performClick()
        ui.onNodeWithContentDescription("Weight history").assertExists()
        ui.onNodeWithContentDescription("Choose metric").performClick()
        waitText("Chart metric")
        ui.onNodeWithContentDescription("Metric Protein").performClick()
        ui.onNodeWithContentDescription("Protein history").performTouchInput {swipe(centerLeft,centerRight,350L)}
        tap("Open day")
        waitText("Meals")
        Assert.assertEquals(end,ui.activity.vm.nav.day)
    }
    @Test @Config(qualifiers="w360dp-h740dp-xhdpi") fun smallAnalytics() {
        waitText("Meals")
        tap("Analytics")
        waitText("No readings yet")
        shot("empty111")
        tap("Open diary")
        loadDiary(sampleHistory())
        tap("Analytics")
        waitText("What changed")
        tap("7d")
        waitText("What changed")
        shot("small111")
        ui.onNodeWithText("Completed food days only").performScrollTo().performClick()
        waitText("No readings yet")
    }
    @Test fun firstWeekAnalyticsAndLegacyDiary() {
        val end=ui.activity.vm.nav.day
        val b=Book().log(Entry(end,1,Food("Toast",Nutrition(250.0))))
        loadDiary(b)
        openTool("Advanced analytics")
        waitText("Period summary")
        ui.onNodeWithText("Lunch supplied 100% of calories").assertExists()
        ui.onNodeWithText("Breakdown").performScrollTo().performClick()
        waitText("Average by meal")
        ui.onNodeWithText("Average by food").assertExists()
        openReport("Daily trends")
        tap("Calendar")
        ui.onNodeWithText("Open diary").performScrollTo().performClick()
        waitText("Meals")
        Assert.assertFalse(ui.activity.vm.nav.inForm)
        Assert.assertEquals(end,ui.activity.vm.nav.day)
    }
    @Test fun analyticsAllPanelsAndExport() {
        val base=sampleHistory()
        val today=ui.activity.vm.nav.day
        val g=Gym(times=true,tags=true,protein=true,supplements=true,water=2500,weight=70.0,
            phases=mapOf(today.minusDays(45) to "Cut",today.minusDays(15) to "Maintenance"),
            items=listOf(Supplement("Creatine",1.0,"scoop",listOf(480),today.minusDays(15))))
        val b=base.copy(gym=g,tracking=Tracking(true,setOf("fibre","iron","caffeine")),
            journal=base.entries.map {it.date}.distinct().associateWith {DayInfo(complete=it!=today,training=it.dayOfWeek.value<=4)})
        loadDiary(b)
        openTool("Advanced analytics")
        waitText("What changed")
        shot("analytics111")
        tap("90d")
        waitText("What changed")
        val labels=listOf("Calories" to "Daily calories","Macros" to "Macro energy mix","Training" to "Training vs rest",
            "Body" to "Weight milestones","Foods" to "Meal patterns","Hydration" to "Daily water","Supplements" to "Supplement completion",
            "Nutrients" to "Recorded nutrients","Phases" to "View and export phase","Export" to "Export this period")
        for((name,content) in labels){
            openReport(name)
            waitText(content)
            if(name=="Macros")shot("macros111")
            if(name=="Phases")shot("phases111")
        }
        val a=DeepReport(b,Span(today.minusDays(89),today),today)
        val out=java.io.ByteArrayOutputStream()
        a.pdf(DeepReport(b,a.span.previous(),today),out)
        Assert.assertTrue(out.size()>1000)
        File("build/report11.pdf").writeBytes(out.toByteArray())
        Assert.assertEquals("%PDF",out.toByteArray().copyOf(4).decodeToString())
        out.reset()
        a.card(out)
        Assert.assertTrue(out.size()>1000)
        Assert.assertEquals(1080,android.graphics.BitmapFactory.decodeByteArray(out.toByteArray(),0,out.size()).width)
    }
    @Test fun diaryDragBarAndSummary() {
        val b=demo()
        loadDiary(b)
        val vm=ui.activity.vm
        val today=vm.nav.day
        tap("Settings")
        tap("Personalize")
        tap("Bar")
        tap("Reduce motion")
        ui.onNodeWithContentDescription("Drag Meals").performScrollTo().performTouchInput {swipe(center,center.copy(y=center.y-170),400)}
        ui.waitForIdle()
        Assert.assertEquals(Block.MEALS,vm.preferences.look.order.first())
        ui.onNodeWithContentDescription("Show Daily summary").performScrollTo().performClick()
        tap("Done")
        tap("Diary")
        ui.onNodeWithText("Daily summary").assertExists()
        val prefs=Preferences(ui.activity.application).look
        Assert.assertEquals(1,prefs.layout)
        Assert.assertTrue(prefs.reduced)
        val day=ui.onNodeWithContentDescription(today.fmt("EEEE, d MMMM"))
        day.performTouchInput {swipe(center,center.copy(x=center.x-250),400)}
        ui.waitForIdle()
        Assert.assertEquals(today.plusDays(7),vm.nav.day)
    }
    @Test fun exportAndRestoreOldAndNewArchives() {
        val app=ui.activity.application
        val b=demo().copy(gym=Gym(times=true,tags=true),tracking=Tracking(true,setOf("iron")))
        loadDiary(b)
        val day=ui.activity.vm.nav.day
        val json=org.json.JSONObject(demo().encode()).put("openfuel",4)
        json.remove("gym")
        Assert.assertEquals(Gym(),decode(json.toString()).gym)
        val photo=app.photo(day)
        photo.parentFile!!.mkdirs()
        val bitmap=android.graphics.Bitmap.createBitmap(20,20,android.graphics.Bitmap.Config.ARGB_8888)
        photo.outputStream().use {bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG,85,it)}
        bitmap.recycle()
        val existing=photo.readBytes()
        val archive=File(app.cacheDir,"test.ofb")
        val secret="only a test value".toCharArray()
        writeVerified(app,b,android.net.Uri.fromFile(archive),true,secret)
        val raw=archive.readBytes()
        Assert.assertFalse(raw.decodeToString().contains("Paneer"))
        Assert.assertTrue(runCatching {inspectVault(app,raw.inputStream(),"incorrect".toCharArray())}.isFailure)
        Assert.assertTrue(runCatching {inspectVault(app,raw.copyOf(raw.size/2).inputStream(),secret)}.isFailure)
        Assert.assertEquals(b,decode(File(app.filesDir,"diary.json").readText()))
        val verified=inspectVault(app,raw.inputStream(),secret)
        Assert.assertEquals(b,verified.book)
        Assert.assertEquals(listOf(day),verified.photos)
        Assert.assertTrue(verified.encrypted)
        photo.writeBytes(byteArrayOf(12,13))
        verified.commit(app){}
        Assert.assertArrayEquals(byteArrayOf(12,13),photo.readBytes())
        photo.writeBytes(existing)
        writeVerified(app,b,android.net.Uri.fromFile(archive),true,null)
        val plain=inspectVault(app,archive.inputStream(),null)
        Assert.assertFalse(plain.encrypted)
        Assert.assertTrue(photo.delete())
        Assert.assertTrue(runCatching {plain.commit(app){error("simulated failed diary write")}}.isFailure)
        Assert.assertFalse(photo.exists())
        inspectVault(app,archive.inputStream(),null).commit(app){}
        Assert.assertArrayEquals(existing,photo.readBytes())
    }
    @Test fun backupCentreNavigation() {
        loadDiary(demo())
        openTool("Backup centre")
        waitText("Password encryption")
        ui.onNodeWithText("Password encryption").assertIsOn()
        ui.onNodeWithText("Include progress photos").assertIsOff()
        shot("backup11")
        tap("Schedule")
        tap("Weekly")
        ui.onNodeWithText("Choose folder").assertExists()
        ui.onNodeWithText("Save schedule").assertIsNotEnabled()
        tap("Restore")
        waitText("Open .ofb backup")
    }
    fun tap(text:String) { ui.onNodeWithText(text).performClick() }
    fun waitText(text:String) {
        ui.waitUntil(5000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }
    fun input(label:String, value:String) {
        ui.onNodeWithText(label).performTextReplacement(value)
    }
    fun food(meal:String, name:String, p:String,c:String,f:String,save:Boolean) {
        ui.onNodeWithContentDescription("Add to $meal").performClick()
        input("Food name (optional)",name)
        input("Protein (g)",p)
        input("Carbs (g)",c)
        input("Fat (g)",f)
        if(save) ui.onNodeWithText("Save to my foods").performScrollTo().performClick()
        tap("Add to "+meal.lowercase())
        waitText("Meals")
    }
    @Test fun ambiguousInputMustBeResolvedBeforeSaving() {
        waitText("Meals")
        tap("Quick add")
        tap("Lunch")
        input("Calories (kcal)","1,500")
        ui.onNodeWithText("Add to lunch").assertIsNotEnabled()
        ui.onNodeWithText("Use 1500 kcal").assertExists()
        shot("a2-choices")
        ui.onNodeWithText("Use 1.5 kcal").performScrollTo().performClick()
        ui.onNodeWithText("Add to lunch").assertIsEnabled()
        input("Calories (kcal)","1,500")
        ui.onNodeWithText("Use 1500 kcal").performScrollTo().performClick()
        input("Protein (g)","bad")
        ui.onNodeWithText("Add to lunch").assertIsNotEnabled()
        input("Protein (g)","10,5")
        tap("Add to lunch")
        waitText("Meals")
        val vm=ui.activity.vm
        val b=vm.book!!
        val n=b.entries.single().total
        Assert.assertEquals(1500.0,n.kcal,.001)
        Assert.assertEquals(10.5,n.protein,.001)
        ui.onNodeWithText("1,500").assertExists()
        val app=ui.activity
        val widget=ui.runOnIdle {progressViews(app,b).apply(app,android.widget.FrameLayout(app))}
        Assert.assertTrue(widget.findViewById<android.widget.TextView>(R.id.widget_macros).text.contains("10.5"))
        Assert.assertEquals("1500 kcal",widget.findViewById<android.widget.TextView>(R.id.widget_energy).text.toString())
        Assert.assertEquals(1500.0,DeepReport(b,Span(vm.nav.day,vm.nav.day),vm.nav.today).mean(0)!!,.001)
    }
    private fun formatFive():String = checkNotNull(javaClass.getResourceAsStream("/reference-v5.json"))
        .bufferedReader().use {it.readText()}

    @Test fun oldDiaryUpgradeKeepsVerifiedCopyAndRejectsBrokenMasks() {
        waitText("Meals")
        val vm=ui.activity.vm
        val original=formatFive()
        val data=decode(original)
        val diary=File(ui.activity.filesDir,"diary.json")
        diary.writeText(original)
        ui.runOnIdle {vm.load()}
        waitSaved()
        Assert.assertEquals(data,vm.book)
        Assert.assertEquals(original,diary.readText())
        val next=data.withInfo(vm.nav.today,DayInfo("Upgrade"))
        ui.runOnIdle {vm.update(next)}
        waitSaved()
        val before=vm.backups.single {it.file.name=="before-upgrade.json"}.file
        Assert.assertEquals(original,before.readText())
        Assert.assertEquals(data,decode(before.readText()))
        Assert.assertEquals(next,decode(diary.readText()))
        Assert.assertEquals(6,org.json.JSONObject(diary.readText()).getInt("openfuel"))
        val current=diary.readText()
        val bad=File(ui.activity.cacheDir,"rejected.json")
        val json=org.json.JSONObject(current)
        val f=json.getJSONArray("foods").getJSONObject(0)
        val corrupt=listOf(json.put("openfuel",7).toString(),json.put("openfuel",6).also {f.put("missingMacros",8)}.toString(),
            json.also {f.put("missingMacros",1);f.put("partialMacros",1)}.toString(),
            json.also {f.remove("missingMacros")}.toString(),current.dropLast(10))
        for(text in corrupt) {
            bad.writeText(text)
            ui.runOnIdle {vm.inspect(android.net.Uri.fromFile(bad))}
            waitSaved()
            Assert.assertNull(vm.candidate)
            Assert.assertEquals(next,vm.book)
            Assert.assertEquals(current,diary.readText())
        }
    }

    @Test fun coverageSurvivesSaveEditUndoAndRestore() {
        val vm=ui.activity.vm
        val day=vm.nav.today
        val a=Food("A",nutrition(listOf("100","","0",""))!!.copy(extra=mapOf("iron" to 2.0)))
        val b=Food("B",nutrition(listOf("200","10","0",""))!!)
        val parts=listOf(Portion(a,1.0),Portion(b,1.0))
        val recipe=Recipe("Pair",parts,2.0)
        val preset=Preset("Preset",1,parts)
        val meal=Entry(day,1,recipe.food,2.0)
        val original=Book(foods=listOf(a,b),presets=listOf(preset),recipes=listOf(recipe),
            goals=Nutrition(2000.0,100.0,200.0,60.0),tracking=Tracking(false,setOf("iron")))
            .queue(meal).append(preset.logs(day))
        loadDiary(original)
        val encoded=original.encode()
        Assert.assertEquals(original,decode(encoded))
        val eaten=original.eat(meal)
        Assert.assertEquals(eaten,decode(eaten.encode()))
        Assert.assertEquals("≥20g",eaten.on(day).total().amountText(1,"g"))
        Assert.assertTrue(eaten.entries.last().total.unknown(3))
        ui.runOnIdle {vm.update(eaten,"Eaten")}
        waitText("Undo")
        tap("Undo")
        waitSaved()
        Assert.assertEquals(original,vm.book)
        val restored=decode(encoded)
        ui.runOnIdle {vm.restore(restored)}
        waitSaved()
        Assert.assertEquals(restored,decode(File(ui.activity.filesDir,"diary.json").readText()))
        Assert.assertEquals("≥10g",vm.book!!.on(day).total().amountText(1,"g"))
        ui.runOnIdle {vm.message=null}
        shot("a3-coverage")
        tap("Lunch")
        ui.onNodeWithText("1 serving  ·  100 kcal").performScrollTo().performClick()
        input("Calories (kcal)","101")
        tap("Save changes")
        waitSaved()
        val edited=vm.book!!.entries.first().total
        Assert.assertTrue(edited.unknown(1))
        Assert.assertEquals(0.0,edited.reading(2)!!,.001)
        Assert.assertEquals(2.0,edited.extra.getValue("iron"),.001)
    }
    @Test fun emptyDayKeepsNotesWithoutCountingForAdherence() {
        waitText("Meals")
        val vm=ui.activity.vm
        ui.onNodeWithContentDescription("Day details").performClick()
        ui.onNodeWithText("Day complete").assertIsNotEnabled().assertIsOff()
        input("Daily notes","No meals recorded")
        shot("a4-empty")
        tap("Save day")
        waitSaved()
        Assert.assertEquals(DayInfo("No meals recorded"),vm.book!!.info(vm.nav.day))
    }

    @Test fun bankUsesActualThursdayAcrossAllThreeViews() {
        val vm=ui.activity.vm
        val mon=java.time.LocalDate.of(2026,12,7)
        val today=mon.plusDays(3)
        val rows=listOf(1000.0,2000.0,2000.0,1000.0).mapIndexed {i,k->
            Entry(mon.plusDays(i.toLong()),1,Food("Lunch",Nutrition(k)))
        }
        val flags=listOf(1L,2L).associate {mon.plusDays(it) to DayInfo(complete=true)}
        loadDiary(Book(entries=rows,goals=Nutrition(2000.0),journal=flags,banking=true))
        ui.runOnIdle {vm.nav.today=today;vm.nav.day=mon.plusDays(6)}
        val label="2000 kcal per day · 4 open days"
        ui.onNodeWithText(label).performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("1 earlier day unfinished · Logged food included").assertExists()
        ui.onNodeWithText("Calorie bank").performScrollTo()
        shot("a5-bank")
        openTool("Goal profiles")
        ui.onNodeWithText(label).performScrollTo().assertIsDisplayed()
        ui.onNodeWithContentDescription("Back").performClick()
        tap("Analytics")
        waitText("Period summary")
        openReport("Calories")
        ui.onNodeWithText(label).performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("8000 kcal left").assertExists()
    }

    @Test @Config(qualifiers="w360dp-h740dp-xhdpi") fun portionBasisAndManualCaloriesSurviveEditing() {
        val vm=ui.activity.vm
        val day=vm.nav.day
        waitText("Meals")
        ui.onNodeWithContentDescription("Add to Lunch").performClick()
        input("Food name (optional)","Tofu")
        input("Servings","1,25")
        tap("Per 100 g")
        input("Protein (g)","10")
        input("Carbs (g)","20")
        input("Fat (g)","5")
        input("Amount (g)","150")
        ui.onNodeWithText("247.5 kcal").assertExists()
        tap("Per serving")
        tap("Cancel")
        ui.onNodeWithText("Amount (g)").assertTextContains("150")
        tap("Per serving")
        tap("Switch basis")
        ui.onNodeWithText("Servings").assertTextContains("1,25")
        tap("Per 100 g")
        tap("Switch basis")
        ui.onNodeWithText("Amount (g)").assertTextContains("150")
        tap("Add to lunch")
        waitText("Meals")
        val auto=vm.book!!.on(day).single()
        Assert.assertTrue(auto.food.estimate)
        Assert.assertEquals(Nutrition(247.5,15.0,30.0,7.5),auto.total)
        tap("Lunch")
        ui.onNodeWithText("150 g  ·  248 kcal").performScrollTo().performClick()
        input("Calories (kcal)","180")
        ui.onNodeWithText("For reference, 4/4/9 gives 247.5 kcal.",substring=true).performScrollTo()
        ui.onNodeWithText("270 kcal").assertExists()
        ui.onNodeWithText("Day preview").performScrollTo()
        ui.onNodeWithText("270").assertExists()
        shot("b-portion")
        tap("Save changes")
        waitText("Meals")
        val item=decode(File(ui.activity.filesDir,"diary.json").readText()).on(day).single()
        Assert.assertEquals(auto.id,item.id)
        Assert.assertFalse(item.food.estimate)
        Assert.assertEquals(Nutrition(270.0,15.0,30.0,7.5),item.total)
    }

    @Test fun recipeReopenRestoreAndEditKeepSnapshotAndYield() {
        val vm=ui.activity.vm
        val rice=Food("Rice",Nutrition(1000.0,11.0,extra=mapOf("iron" to 1.234567)))
        val third=Recipe("Rice pot",listOf(Portion(rice,1.0)),3.0,"bowl")
        loadDiary(Book(recipes=listOf(third),foods=listOf(rice)))
        tap("Foods")
        tap("Recipes")
        ui.onNodeWithContentDescription("Edit Rice pot").performClick()
        tap("Save recipe")
        waitText("Log recipe")
        tap("Log recipe")
        tap("Lunch")
        ui.onNode(hasSetTextAction() and hasText("bowl") and hasText("1")).performTextReplacement("3")
        ui.onNodeWithText("1000 kcal").assertExists()
        tap("Add to lunch")
        waitText("Meals")
        val logged=vm.book!!.entries.single()
        Assert.assertEquals(1000.0,logged.total.kcal,1e-9)
        Assert.assertEquals(1.234567,logged.total.extra.getValue("iron"),1e-9)
        tap("Foods")
        ui.onNodeWithContentDescription("Edit Rice pot").performClick()
        input("Portions made","4")
        tap("Save recipe")
        waitText("Log recipe")
        val next=decode(File(ui.activity.filesDir,"diary.json").readText())
        Assert.assertEquals(250.0,next.recipes.single().food.nutrients.kcal,1e-9)
        Assert.assertEquals(logged,next.entries.single())
    }

    @Test fun untouchedRecipePresetAndEntryQuantitiesKeepFullPrecision() {
        val vm=ui.activity.vm
        val day=vm.nav.day
        val food=Food("Grain",Nutrition(200.0))
        val parts=listOf(Portion(food,1.0004))
        val batch=Recipe("Rice pot",parts,3.0004)
        val preset=Preset("Box",1,parts)
        val entry=Entry(day,1,food,1.0004)
        val starting=Book(entries=listOf(entry),recipes=listOf(batch),presets=listOf(preset))
        loadDiary(starting)
        tap("Lunch")
        ui.onNodeWithText("1 serving  ·  200 kcal").performScrollTo().performClick()
        tap("Save changes")
        waitText("Meals")
        tap("Foods")
        tap("Recipes")
        ui.onNodeWithContentDescription("Edit Rice pot").performClick()
        tap("Save recipe")
        waitText("Log recipe")
        tap("Meal presets")
        ui.onNodeWithContentDescription("Edit Box").performClick()
        tap("Save changes")
        waitText("Use preset")
        Assert.assertEquals(starting,decode(File(ui.activity.filesDir,"diary.json").readText()))
    }

    @Test @Config(qualifiers="w360dp-h740dp-xhdpi") fun copyOnlyMissingRepeatAndUndoIncludingDayDetails() {
        val vm=ui.activity.vm
        val day=vm.nav.day
        val food=Food("Yogurt",Nutrition(120.0),serving="cup")
        val first=Entry(day.minusDays(1),1,food,1.5,minute=745,workout=1,plannedEnergy=170.0)
        val second=first.copy(id=uid(),minute=840,workout=2)
        val current=Entry(day,1,food,1.5)
        val base=Book(entries=listOf(first,second,current),gym=Gym(times=true,tags=true),
            planned=listOf(Entry(day,2,food)),journal=mapOf(day to DayInfo("Leg day",true,true)),
            slots=defaultSlots.map {if(it.id==1) it.copy(label="After training") else it}.reversed(),
            metrics=mapOf(day to Metrics(720,65.0)))
        loadDiary(base)
        val option="Keep meal times and workout tags"
        fun open() {
            ui.onNodeWithContentDescription("Copy yesterday").performClick()
            ui.onNodeWithText("After training").assertExists()
            ui.onNodeWithText("Copy 1 entry").assertIsEnabled()
            ui.onNodeWithText(option).assertIsOff()
        }
        open()
        tap("Skip matching entries")
        ui.onNodeWithText("Copy 2 entries").assertIsEnabled()
        tap("Skip matching entries")
        shot("b-copy")
        tap("Copy 1 entry")
        tap("Cancel")
        Assert.assertEquals(base,vm.book!!)
        ui.onNodeWithContentDescription("Back").performClick()
        Assert.assertEquals(base,decode(File(ui.activity.filesDir,"diary.json").readText()))
        for(keep in listOf(false,true)) {
            open()
            if(keep) tap(option)
            tap("Copy 1 entry")
            tap("Add anyway")
            waitText("Undo")
            val saved=decode(File(ui.activity.filesDir,"diary.json").readText())
            val copy=saved.on(day).last()
            Assert.assertEquals(2,saved.on(day).size)
            Assert.assertFalse(saved.info(day).complete)
            Assert.assertEquals(base.planned,saved.planned)
            Assert.assertEquals(base.metrics,saved.metrics)
            Assert.assertEquals(4,saved.entries.distinctBy {it.id}.size)
            Assert.assertEquals(current.copy(id=copy.id,minute=if(keep)840 else null,workout=if(keep)2 else 0),copy)
            tap("Undo")
            waitSaved()
            Assert.assertEquals(base,decode(File(ui.activity.filesDir,"diary.json").readText()))
        }
    }

    @Test fun plannedEnergyRetainedOnEditAndUndo() {
        val vm=ui.activity.vm
        val day=vm.nav.day
        val food=Food("Lunch bowl",Nutrition(400.0,20.0))
        val plan=Entry(day,1,food)
        val base=Book(planned=listOf(plan))
        loadDiary(base)
        Assert.assertEquals(0.0,vm.book!!.on(day).total().kcal,0.0)
        openTool("Meal planner")
        ui.onNodeWithText("Eaten").performScrollTo().performClick()
        waitText("Meals")
        val eaten=vm.book!!
        Assert.assertTrue(eaten.planned.isEmpty())
        Assert.assertEquals(400.0,eaten.on(day).total().kcal,0.0)
        Assert.assertNotEquals(plan.id,eaten.entries.single().id)
        tap("Lunch")
        ui.onNodeWithText("1 serving  ·  400 kcal").performScrollTo().performClick()
        input("Servings","1.125")
        ui.onNodeWithText("450").assertExists()
        tap("Save changes")
        waitText("Meals")
        val saved=decode(File(ui.activity.filesDir,"diary.json").readText())
        Assert.assertEquals(450.0,saved.on(day).total().kcal,0.0)
        Assert.assertEquals(400.0,saved.entries.single().plannedEnergy!!,0.0)
        tap("Undo")
        waitSaved()
        Assert.assertEquals(eaten,decode(File(ui.activity.filesDir,"diary.json").readText()))
        Assert.assertEquals(400.0,vm.book!!.entries.single().plannedEnergy!!,0.0)
    }

    @Test @Config(qualifiers="w360dp-h520dp-xhdpi") fun compactEntryValidationNextDoneBackAndLibraryEdit() {
        val vm=ui.activity.vm
        loadDiary(Book(tracking=Tracking(selected=setOf("fibre","iron"))))
        ui.runOnIdle {vm.nav.add(1)}
        ui.onNodeWithText("Iron (mg)").assertDoesNotExist()
        ui.onNodeWithText("Custom serving unit").performScrollTo().performClick()
        val order=listOf("Food name (optional)","Calories (kcal)","Protein (g)","Carbs (g)","Fat (g)","Fibre (g)","Serving unit")
        val values=listOf("Granola","","10","20","5","2.5","scoop")
        ui.onNodeWithText(order.first()).performScrollTo().performClick()
        order.forEachIndexed {i,label ->
            ui.onNodeWithText(label).assertIsFocused()
            input(label,values[i])
            ui.onNodeWithText(label).performImeAction()
        }
        val quantity=hasSetTextAction() and hasText("scoop") and !hasText("Serving unit")
        ui.onNode(quantity).assertIsFocused().performTextReplacement("0")
        ui.onNodeWithText("Add to lunch").assertIsNotEnabled()
        ui.onNodeWithText("Enter at least 0.001").performScrollTo().assertIsDisplayed()
        shot("b-amount-error")
        ui.onNode(quantity).performTextReplacement("1,25")
        ui.onNode(quantity).performImeAction()
        ui.onNode(quantity).assertIsNotFocused()
        ui.onNodeWithText("Estimated · 1.25 scoop").assertIsDisplayed()
        ui.onNodeWithText("206.25 kcal").assertIsDisplayed()
        ui.onNodeWithText("Save to my foods").performScrollTo().performClick()
        shot("b-compact")
        tap("Add to lunch")
        waitText("Meals")
        val before=vm.book!!.entries.single()
        Assert.assertEquals(206.25,before.total.kcal,0.0)
        Assert.assertEquals(3.125,before.total.extra["fibre"]!!,0.0)
        tap("Foods")
        tap("Granola")
        input("Serving unit","")
        input("Serving unit","scoop")
        input("Calories (kcal)","100000")
        ui.onNodeWithText("Maximum 99,999").assertExists()
        ui.onNodeWithText("Save food").assertIsNotEnabled()
        input("Calories (kcal)","175")
        ui.onNodeWithText("Manual · 1 scoop").assertIsDisplayed()
        ui.runOnIdle {ui.activity.onBackPressedDispatcher.onBackPressed()}
        tap("Cancel")
        ui.onNodeWithText("Calories (kcal)").assertTextContains("175")
        tap("Save food")
        waitText("My foods")
        val stored=decode(File(ui.activity.filesDir,"diary.json").readText())
        Assert.assertEquals(before,stored.entries.single())
        Assert.assertEquals(175.0,stored.foods.single().nutrients.kcal,0.0)
        Assert.assertFalse(stored.foods.single().estimate)
        Assert.assertEquals(1.25,stored.lastPortion(stored.foods.single()),0.0)
    }

    @Test @Config(qualifiers="w360dp-h520dp-xhdpi") fun quickAddRetainsDraftUntilConfirmedAndOnlyShowsVisibleFields() {
        val vm=ui.activity.vm
        loadDiary(Book(tracking=Tracking(selected=setOf("iron","fibre"))))
        ui.onNodeWithText("Quick add").performScrollTo().performClick()
        tap("Lunch")
        input("Protein (g)","12,5")
        ui.onNodeWithText("50 kcal").assertIsDisplayed()
        ui.onNodeWithText("Estimated calories").assertIsDisplayed()
        ui.onNodeWithText("Iron (mg)").assertDoesNotExist()
        ui.onNodeWithText("Caffeine (mg)").assertDoesNotExist()
        ui.onNodeWithText("Fat (g)").performScrollTo().performClick().performImeAction()
        ui.onNodeWithText("Fibre (g)").assertIsFocused()
        input("Fibre (g)","2.3456")
        ui.onNodeWithText("Add to lunch").assertIsNotEnabled()
        input("Fibre (g)","2.3")
        ui.onNodeWithText("Fibre (g)").performImeAction()
        ui.onNodeWithText("Fibre (g)").assertIsNotFocused()
        input("Calories (kcal)","95.5")
        ui.onNodeWithContentDescription("Back").performClick()
        tap("Cancel")
        ui.onNodeWithText("Manual calories").assertIsDisplayed()
        ui.onNodeWithText("95.5 kcal").assertIsDisplayed()
        ui.onNodeWithText("For reference",substring=true).assertDoesNotExist()
        ui.onNodeWithText("Fibre (g)").assertTextContains("2.3")
        shot("b-quick")
        tap("Add to lunch")
        waitText("Meals")
        val entry=vm.book!!.entries.single()
        Assert.assertEquals(95.5,entry.total.kcal,0.0)
        Assert.assertEquals(12.5,entry.total.protein,0.0)
        Assert.assertEquals(2.3,entry.total.extra["fibre"]!!,0.0)
        ui.onNodeWithText("Quick add").performScrollTo().performClick()
        input("Calories (kcal)","777")
        ui.runOnIdle {ui.activity.onBackPressedDispatcher.onBackPressed()}
        tap("Discard")
        waitText("Meals")
        Assert.assertEquals(entry,vm.book!!.entries.single())
    }

    private fun dashboardMatrix(width:Int) {
        val vm=ui.activity.vm
        val date=java.time.LocalDate.of(2026,12,24)
        val goals=Nutrition(2200.0,125.0,260.0,70.0)
        val standard=Book(goals=goals,metrics=mapOf(date to Metrics(1250,74.2)),
            entries=listOf(
                Entry(date,0,Food("Oats, banana & almonds",Nutrition(510.0,23.5,62.0,18.0))),
                Entry(date,1,Food("Paneer rice bowl with coriander chutney and roasted vegetables",Nutrition(735.0,43.0,92.5,25.0))),
                Entry(date,3,Food("Mango shake",Nutrition(265.0,18.0,36.0,5.0)))))
        val near=standard.log(Entry(date,2,Food("Dinner plate",Nutrition(689.0,40.5,69.0,21.9))))
        val over=near.log(Entry(date,3,Food("Nuts",Nutrition(186.0,6.0,6.0,16.0))))
        val large=Book(goals=goals,slots=defaultSlots.map {if(it.id==1) it.copy(label="Post-training recovery") else it},
            entries=List(2){Entry(date,1,Food("Very long name for a custom serving of a homemade meal",Nutrition(98765.0,88000.5,88020.0,9.0)))},
            metrics=mapOf(date to Metrics(99999,101.75)))
        waitText("Meals")
        ui.runOnIdle {vm.nav.day=date;vm.nav.today=date}
        fun render(name:String,b:Book,look:Look) {
            ui.runOnIdle {vm.preferences.set(look); vm.update(b)}
            waitSaved()
            ui.waitForIdle()
            shot("c-$width-$name")
            val nodes=ui.onAllNodes(SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult),
                useUnmergedTree=true).fetchSemanticsNodes()
            ui.runOnIdle {
                for(node in nodes) {
                    val results=mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
                    node.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action?.invoke(results)
                    for(layout in results) {
                        val label=layout.layoutInput.text.text
                        // Meal previews are one-line excerpts. Expanded entries retain the entire name.
                        if(label.contains("Paneer rice bowl") || label.contains("Very long name")) continue
                        // Check each rendered line and the last character, with one pixel for rounding.
                        val last=layout.lineCount-1
                        val cut=last<0 || layout.getLineEnd(last)<label.length || (0..last).any { line ->
                            layout.isLineEllipsized(line) || layout.getLineRight(line)>layout.size.width+1f ||
                                layout.getLineLeft(line)<-1f || layout.getLineBottom(line)>layout.size.height+1f
                        }
                        Assert.assertFalse("$width $name clipped $label",cut)
                    }
                }
            }
            when(name) {
                "dark","light" -> ui.onNodeWithText("690 kcal left").assertIsDisplayed()
                "zero" -> ui.onNodeWithText("2,200 kcal left").assertIsDisplayed()
                "light-large" -> ui.onNodeWithText("1 kcal left").assertIsDisplayed()
                "compact" -> ui.onNodeWithText("185 kcal over").assertIsDisplayed()
                "dark-large" -> ui.onNodeWithText("Calories over").assertIsDisplayed()
                "wide-values" -> ui.onNodeWithText("197,530").assertIsDisplayed()
                "summary" -> ui.onNodeWithText("1,510 kcal eaten").assertIsDisplayed()
            }
        }
        render("dark",standard,Look())
        render("light",standard,Look(light=true))
        render("dark-large",over,Look(scale=2,remaining=true))
        render("light-large",near,Look(scale=2,layout=1,light=true))
        render("zero",Book(goals=goals),Look(layout=2,scale=2))
        render("compact",over,Look(compactBlocks=setOf(Block.ENERGY,Block.MEALS),scale=2))
        render("wide-values",large,Look(scale=2))
        render("summary",standard,Look(light=true,scale=2,hidden=optionalBlocks-Block.SUMMARY,
            order=listOf(Block.SUMMARY)+Block.entries.filterNot {it==Block.SUMMARY}))
    }
    @Test @Config(qualifiers="w360dp-h740dp-xhdpi") fun dashboardAt360() = dashboardMatrix(360)
    @Test @Config(qualifiers="w412dp-h892dp-xhdpi") fun dashboardAt412() = dashboardMatrix(412)

    @Test fun dashboardSwitchTiming() {
        waitText("Meals")
        val vm=ui.activity.vm
        val initial=vm.preferences.look
        ui.runOnIdle {vm.nav.customize=true}
        val row=ui.onNodeWithText("Haptics").performScrollTo()
        val storage=ui.activity.getSharedPreferences("appearance",0)
        val rect=row.fetchSemanticsNode().boundsInWindow
        fun now()=System.nanoTime()
        fun median(samples:List<Long>)=samples.sorted()[samples.size/2]/1000
        val input=mutableListOf<Long>()
        val paint=mutableListOf<Long>()
        val save=mutableListOf<Long>()
        fun draw()=ui.runOnUiThread {
            val image=android.graphics.Bitmap.createBitmap(150,rect.height.toInt(),android.graphics.Bitmap.Config.ARGB_8888)
            val canvas=android.graphics.Canvas(image)
            canvas.translate(150-rect.right,-rect.top)
            val start=now()
            ui.activity.window.decorView.draw(canvas)
            paint+=now()-start
            image
        }
        val changes=mutableListOf<Boolean>()
        val listener=android.content.SharedPreferences.OnSharedPreferenceChangeListener {prefs,key ->
            if(key=="haptics") changes+=prefs.getBoolean(key,false)
        }
        storage.registerOnSharedPreferenceChangeListener(listener)
        try {
            repeat(20) { i ->
                row.performTouchInput {click(center)}
                ui.waitForIdle()
                val expected=if(i%2==0) !initial.haptics else initial.haptics
                Assert.assertEquals(expected,vm.preferences.look.haptics)
                Assert.assertEquals(expected,storage.getBoolean("haptics",!expected))
            }
        } finally {storage.unregisterOnSharedPreferenceChangeListener(listener)}
        Assert.assertEquals(List(20) {if(it%2==0) !initial.haptics else initial.haptics},changes)
        Assert.assertEquals(initial,vm.preferences.look)
        val prefs=Preferences(ui.activity)
        ui.runOnUiThread {
            repeat(20) {
                val changed=prefs.look.copy(haptics=!prefs.look.haptics)
                val start=now()
                prefs.set(changed)
                save+=now()-start
            }
        }
        repeat(20) {
            val action=row.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!
            ui.runOnUiThread {
                val start=now()
                action()
                input+=now()-start
            }
            ui.waitForIdle()
        }
        ui.mainClock.autoAdvance=false
        try {
            val click=row.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!
            val first=draw()
            ui.runOnUiThread {click()}
            val immediate=vm.preferences.look.haptics!=initial.haptics
            val frames=List(18) {ui.mainClock.advanceTimeByFrame(); draw()}
            val changed=frames.indexOfFirst {!it.sameAs(first)}+1
            val settled=frames.indexOfLast {!it.sameAs(frames.last())}+2
            Assert.assertTrue(immediate)
            Assert.assertTrue(changed>0)
            File("build/c-switch.txt").writeText(
                "20 touch changes, initial state restored. Immediate state change = $immediate\n"+
                "Median host us, semantic click including settings update = ${median(input)}, isolated settings update including apply = ${median(save)}, decor draw = ${median(paint)}\n"+
                "First changed frame = $changed, final appearance from frame = $settled (16 ms test clock)\n")
        } finally {ui.mainClock.autoAdvance=true}
    }

    @Test @Config(qualifiers="w360dp-h740dp-xhdpi") fun verticalScrollKeepsDateAndExpansionRevealsTheMeal() {
        val vm=ui.activity.vm
        val day=vm.nav.day
        val book=demo().log(Entry(day,3,Food("Shake",Nutrition(200.0,16.0))))
        loadDiary(book)
        val px=ui.activity.resources.displayMetrics.density
        val header=ui.onNodeWithText("Meals")
        for(reduced in listOf(false,true)) {
            ui.runOnIdle {vm.preferences.set(vm.preferences.look.copy(reduced=reduced))}
            val date=ui.onNodeWithContentDescription(day.fmt("EEEE, d MMMM"))
            for(drift in listOf(0f,92f,-85f)) {
                date.performScrollTo()
                val before=header.fetchSemanticsNode().boundsInRoot.top
                date.performTouchInput {swipe(center,center.copy(x=center.x+drift*px,y=center.y-155*px),450)}
                ui.waitForIdle()
                Assert.assertTrue("The diary must scroll",header.fetchSemanticsNode().boundsInRoot.top<before)
                Assert.assertEquals(day,vm.nav.day)
                ui.onNodeWithText("Calories eaten").performScrollTo().performTouchInput {
                    swipe(center,center.copy(x=center.x+drift*px,y=center.y-180*px),420)
                }
                ui.waitForIdle()
                Assert.assertEquals(day,vm.nav.day)
            }
            date.performScrollTo()
            val slot=ui.onNodeWithText("Snacks")
            slot.performScrollTo().performClick()
            ui.waitForIdle()
            slot.assertIsDisplayed()
            ui.onNodeWithText("1 serving  ·  200 kcal").assertIsDisplayed()
            ui.onNodeWithText("Save preset").assertIsDisplayed()
            if(!reduced) shot("c-meal-expanded")
            slot.performClick()
            ui.onNodeWithText("Save preset").assertDoesNotExist()
            Assert.assertEquals(book,vm.book)
        }
    }

    @Test fun ringAndBarFollowAddEditUndoAndReducedMotion() {
        val vm=ui.activity.vm
        loadDiary(Book(goals=Nutrition(1000.0)))
        fun progress(label:String,expected:Float) {
            val node=ui.onNodeWithContentDescription(label,useUnmergedTree=true).fetchSemanticsNode()
            val range=node.config[androidx.compose.ui.semantics.SemanticsProperties.ProgressBarRangeInfo]
            Assert.assertEquals(expected,range.current,.0001f)
        }
        progress("Calorie ring",0f)
        tap("Quick add")
        tap("Lunch")
        input("Calories (kcal)","400")
        tap("Add to lunch")
        waitText("Meals")
        progress("Calorie ring",.4f)
        ui.onNodeWithText("600 kcal left").assertExists()
        tap("Lunch")
        ui.onNodeWithText("1 serving  ·  400 kcal").performScrollTo().performClick()
        input("Servings","1.5")
        tap("Save changes")
        waitText("Meals")
        progress("Calorie ring",.6f)
        tap("Undo")
        waitSaved()
        progress("Calorie ring",.4f)
        ui.runOnIdle {vm.preferences.set(vm.preferences.look.copy(layout=1,reduced=true))}
        progress("Calorie bar",.4f)
        val old=vm.book!!.entries.single()
        ui.runOnIdle {vm.update(vm.book!!.log(old.copy(amount=3.0)))}
        waitSaved()
        progress("Calorie bar",1f)
        ui.onNodeWithText("200 kcal over").assertExists()
        ui.onNodeWithText("120%").assertExists()
        tap("Calories eaten")
        ui.onNodeWithText("Calories over").assertExists()
        ui.onNodeWithText("1,200 kcal eaten").assertExists()
        ui.runOnIdle {vm.update(vm.book!!.log(old.copy(amount=2.5)))}
        waitSaved()
        ui.onNodeWithText("At goal").assertExists()
        ui.onNodeWithText("100%").assertExists()
    }

    @Test fun dragCancelsCleanlyAndCommittedOrderSurvivesRecreation() {
        val vm=ui.activity.vm
        waitText("Meals")
        ui.runOnIdle {vm.nav.customize=true}
        val original=vm.preferences.look
        val grip=ui.onNodeWithContentDescription("Drag Meals").performScrollTo()
        val px=ui.activity.resources.displayMetrics.density
        grip.performTouchInput {
            down(center)
            moveBy(androidx.compose.ui.geometry.Offset(0f,-65*px))
            cancel()
        }
        ui.waitForIdle()
        Assert.assertEquals(original,Preferences(ui.activity).look)
        grip.performTouchInput {swipe(center,center.copy(y=center.y-70*px),400)}
        ui.waitForIdle()
        val expected=original.move(Block.MEALS,-1)
        Assert.assertEquals(expected,vm.preferences.look)
        Assert.assertEquals(expected,Preferences(ui.activity.application).look)
        tap("Done")
        ui.activityRule.scenario.recreate()
        waitText("Meals")
        Assert.assertEquals(expected,Preferences(ui.activity.application).look)
        Assert.assertTrue(ui.onNodeWithText("Meals").fetchSemanticsNode().boundsInRoot.top <
            ui.onNodeWithText("Calories eaten").fetchSemanticsNode().boundsInRoot.top)
    }

    private fun reportBack() {
        ui.runOnIdle {ui.activity.onBackPressedDispatcher.onBackPressed()}
        ui.waitForIdle()
    }
    private fun chartAction(chart:String,label:String) {
        val actions=ui.onNodeWithContentDescription(chart).fetchSemanticsNode().config[SemanticsActions.CustomActions]
        ui.runOnIdle {Assert.assertTrue(actions.single {it.label==label}.action())}
        ui.waitForIdle()
    }
    private fun selectReading(chart:String,index:Int) {
        ui.onNodeWithContentDescription(chart).performSemanticsAction(SemanticsActions.SetProgress) {
            Assert.assertTrue(it(index.toFloat()))
        }
        ui.waitForIdle()
    }

    @Test fun partDFilterSummaryFilesAndRestorableDiary() {
        val vm=ui.activity.vm
        val end=vm.nav.day
        val b=filterDiary(end.minusDays(2))
        loadDiary(b)
        tap("Analytics")
        waitText("1400")
        ui.onNodeWithText("Completed food days only").performScrollTo().performClick()
        waitText("2000")
        openReport("Calories")
        waitText("Daily calories")
        ui.onAllNodesWithText("2000").onFirst().assertIsDisplayed()
        ui.onNodeWithText("1400").assertDoesNotExist()
        shot("d-filter")
        openReport("Hydration")
        waitText("Daily water")
        ui.onAllNodesWithText("500").onFirst().assertIsDisplayed()
        openReport("Foods")
        waitText("Meal patterns")
        ui.onNodeWithText("Snack").assertDoesNotExist()
        openReport("Export")
        waitText("Summary CSV")
        ui.onNodeWithText("Full range CSV").assertExists()
        shot("d-export")
        val app=ui.activity.application
        val local=File(app.filesDir,"diary.json")
        val original=local.readBytes()
        val photo=app.photo(end)
        photo.parentFile!!.mkdirs()
        val photoBitmap=android.graphics.Bitmap.createBitmap(32,32,android.graphics.Bitmap.Config.ARGB_8888)
        photoBitmap.eraseColor(android.graphics.Color.GREEN)
        photo.outputStream().use {photoBitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG,85,it)}
        photoBitmap.recycle()
        for(only in listOf(false,true)) {
            val fixed=java.time.LocalDate.of(2026,12,7)
            val book=filterDiary(fixed)
            val a=DeepReport(book,Span(fixed,fixed.plusDays(2)),fixed.plusDays(2),only)
            val p=DeepReport(book,a.span.previous(),a.today,only)
            val stem=if(only)"build/d-completed" else "build/d-all"
            val csv=File("$stem.csv")
            ui.runOnIdle {vm.exportReport(android.net.Uri.fromFile(csv)){a.csv(p)}}
            waitSaved()
            Assert.assertEquals(a.csv(p),csv.readText())
            Assert.assertFalse(csv.readText().contains("iron"))
            Assert.assertTrue("800" in a.fullRange().csv())
            val pdf=File("$stem.pdf")
            pdf.outputStream().use {a.pdf(p,it)}
            val text=pdf.readText(Charsets.US_ASCII)
            Assert.assertTrue(text.contains(if(only)"(2000)" else "(1400)"))
            Assert.assertTrue("(500)" in text)
            Assert.assertFalse("Iron" in text || "/Image" in text)
            val png=File("$stem.png")
            png.outputStream().use {a.card(it,p)}
            val bitmap=android.graphics.BitmapFactory.decodeFile(png.absolutePath)
            Assert.assertEquals(1080,bitmap.width)
            Assert.assertEquals(1080,bitmap.height)
            Assert.assertTrue(bitmap.getPixel(150,175)!=bitmap.getPixel(0,0))
            bitmap.recycle()
        }
        val a=DeepReport(b,Span(end.minusDays(2),end),end,true)
        val p=DeepReport(b,a.span.previous(),end,true)
        val before=java.io.ByteArrayOutputStream().also {a.card(it,p)}.toByteArray()
        Assert.assertTrue(photo.delete())
        val after=java.io.ByteArrayOutputStream().also {a.card(it,p)}.toByteArray()
        Assert.assertArrayEquals(before,after)
        val backup=File(app.cacheDir,"part-d.json")
        ui.runOnIdle {vm.export(android.net.Uri.fromFile(backup))}
        waitSaved()
        Assert.assertEquals(b,decode(backup.readText()))
        val archive=File(app.cacheDir,"part-d.ofb")
        writeVerified(app,vm.book!!,android.net.Uri.fromFile(archive),false,null)
        val verified=inspectVault(app,archive.inputStream(),null)
        Assert.assertEquals(b,verified.book)
        Assert.assertEquals(2,verified.book.entries.size)
        Assert.assertTrue(verified.photos.isEmpty())
        Assert.assertArrayEquals(original,local.readBytes())
        Assert.assertEquals(b,vm.book)
    }

    @Test fun partDPartialDaysAndMealContributions() {
        val end=ui.activity.vm.nav.day
        val b=Book(entries=listOf(
            Entry(end.minusDays(3),0,Food("Breakfast item",Nutrition(600.0,missing=1))),
            Entry(end.minusDays(3),1,Food("Lunch item",Nutrition(1400.0,missing=1))),
            Entry(end.minusDays(2),1,Food("Meal",Nutrition(2400.0))),
            Entry(end.minusDays(1),2,Food("Other",Nutrition(2000.0,30.0))),
            Entry(end,2,Food("Other",Nutrition(1000.0,10.0))),
            Entry(end,2,Food("Unknown",Nutrition(1400.0,missing=1)))))
        loadDiary(b)
        tap("Analytics")
        waitText("2200")
        openReport("Macros")
        waitText("Macro energy mix")
        ui.onNodeWithText("15").assertExists()
        ui.onNodeWithText("2/4 known · 1 partial · 1 missing",substring=true).assertExists()
        selectReading("Protein history",29)
        ui.onNodeWithText("Partial · ≥10 g").assertExists()
        shot("d-partial")
        openReport("Foods")
        waitText("Meal patterns")
        ui.onNodeWithText("600 kcal when eaten · 1/4 days").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("150 kcal/day").assertExists()
        ui.onNodeWithText("Meal patterns").performScrollTo()
        shot("d-meals")
    }

    @Test @Config(qualifiers="w360dp-h740dp-xhdpi") fun partDWeightGapScrubResetAndOpen() {
        val vm=ui.activity.vm
        val end=vm.nav.day
        val day=end.minusDays(6)
        val b=Book(metrics=mapOf(day.minusDays(6) to Metrics(weight=80.0),day.minusDays(1) to Metrics(weight=78.0),
            day to Metrics(weight=76.0)))
        loadDiary(b)
        tap("Analytics")
        waitText("No readings yet")
        tap("7d")
        openReport("Body")
        waitText("Weight milestones")
        ui.onNodeWithText("76").assertExists()
        tap("7d avg")
        selectReading("Weight history",0)
        ui.onNodeWithText("78").assertExists()
        ui.onNodeWithText("Raw · 76 kg").assertExists()
        shot("d-weight")
        chartAction("Weight history","Next day")
        ui.onNodeWithText("No reading").assertExists()
        ui.onNodeWithText("Raw · 76 kg").assertDoesNotExist()
        chartAction("Weight history","Reset selection")
        ui.onNodeWithText("76").assertExists()
        openReport("Daily trends")
        waitText("Daily")
        tap("Weight")
        selectReading("Daily weight chart",0)
        ui.onNodeWithText("7-day avg 78 kg").assertExists()
        shot("d-daily")
        chartAction("Daily weight chart","Next day")
        ui.onNodeWithText("No reading").assertExists()
        chartAction("Daily weight chart","Previous day")
        chartAction("Daily weight chart","Open diary date")
        waitText("Meals")
        Assert.assertEquals(day,vm.nav.day)
        Assert.assertEquals(b,vm.book)
    }

    @Test fun partDUnequalDatesTargetAndBothBackPaths() {
        val vm=ui.activity.vm
        val end=vm.nav.day
        val b=sampleHistory()
        loadDiary(b)
        tap("Analytics")
        waitText("What changed")
        tap("Compare")
        waitText("Compare periods")
        tap("Custom dates")
        ui.onAllNodesWithText("90d").onLast().performClick()
        waitText("These periods overlap.")
        tap("Apply dates")
        waitText("Comparison average")
        ui.onNodeWithText("Dates overlap",substring=true).assertExists()
        val prior=DeepReport(b,Span(end.minusDays(59),end.minusDays(30)),end)
        ui.onNodeWithText("vs avg "+coreMeasures[0].fmt(prior.mean(0))).assertExists()
        shot("d-unequal")
        tap("365d")
        waitText("Comparison average")
        shot("d-year")
        tap("Target")
        selectReading("Calories history",364)
        val kcal=b.on(end).total().kcal
        ui.onNodeWithText(kcal.display(0)).assertExists()
        ui.onNodeWithText("vs goal 2200 kcal").assertExists()
        shot("d-target")
        tap("Reset")
        openReport("Calories")
        waitText("Daily calories")
        reportBack()
        waitText("What changed")
        reportBack()
        waitText("Meals")
        openTool("Advanced analytics")
        waitText("What changed")
        openReport("Calendar")
        waitText("Log calendar")
        reportBack()
        waitText("What changed")
        reportBack()
        ui.onNodeWithText("Advanced analytics").assertExists()
        Assert.assertEquals(end,vm.nav.day)
        Assert.assertEquals(b,vm.book)
    }

    @Test fun partDSingleDayFlatSeriesAndT7FoodPanel() {
        val vm=ui.activity.vm
        val end=java.time.LocalDate.of(2026,12,1)
        val b=Book(entries=listOf(
            Entry(end.minusDays(1),0,Food("Toast",Nutrition(600.0))),
            Entry(end.minusDays(1),1,Food("Lunch item",Nutrition(1400.0))),
            Entry(end,1,Food("Meal",Nutrition(2400.0)))),
            metrics=(0..6).associate {end.minusDays(it.toLong()) to Metrics(weight=76.0)})
        loadDiary(b)
        ui.runOnIdle {vm.nav.today=end;vm.nav.day=end}
        tap("Analytics")
        waitText("2200")
        tap("7d")
        openReport("Foods")
        waitText("Meal patterns")
        ui.onNodeWithText("600 kcal when eaten · 1/2 days").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("300 kcal/day").assertExists()
        shot("d-breakfast")
        openReport("Body")
        waitText("Weight milestones")
        shot("d-flat")
        reportBack()
        waitText("Period summary")
        tap("Compare")
        waitText("Compare periods")
        tap("Month to date")
        tap("Apply dates")
        waitText("What changed")
        ui.onNodeWithText("1 Dec 2026").assertExists()
        ui.onAllNodesWithText("2400").onFirst().assertIsDisplayed()
        ui.onNodeWithContentDescription("Calories history").performTouchInput {click(center)}
        waitText("Open day")
        shot("d-single")
        chartAction("Calories history","Open diary date")
        waitText("Meals")
        Assert.assertEquals(end,vm.nav.day)
        Assert.assertEquals(b,vm.book)
    }

    @Test fun partDFilterFollowsNestedReportRoutes() {
        val vm=ui.activity.vm
        val day=java.time.LocalDate.of(2026,12,7)
        val b=filterDiary(day)
        loadDiary(b)
        ui.runOnIdle {vm.nav.day=day.plusDays(2)}
        tap("Analytics")
        waitText("1400")
        ui.onNodeWithText("Completed food days only").performScrollTo().performClick()
        waitText("2000")
        openReport("Weekly")
        waitText("Weekly summary")
        ui.onNodeWithText("Completed food days only").assertExists()
        ui.onNodeWithText("A  ·  1/7").assertExists()
        reportBack()
        waitText("2000")
        openReport("Daily trends")
        waitText("Daily")
        ui.onNodeWithText("Completed food days only · 1/7 days").assertExists()
        tap("Calendar")
        waitText("Log calendar")
        ui.onNodeWithContentDescription(day.plusDays(1).fmt("d MMMM yyyy")).performClick()
        ui.onNodeWithText("No completed food log").assertExists()
        ui.onNodeWithText("Weight  76 kg").assertExists()
        reportBack()
        waitText("Daily")
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Progress reports"))
        tap("Progress reports")
        waitText("Logging calendar")
        ui.onNodeWithText("2000 kcal/day").assertExists()
        tap("Yearly")
        ui.onNodeWithText("2000 kcal/day").assertExists()
        reportBack()
        ui.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        waitText("Daily")
        reportBack()
        waitText("2000")
        ui.onNodeWithText("Completed food days only").performScrollTo().performClick()
        waitText("1400")
        Assert.assertEquals(b,vm.book)
    }
}
