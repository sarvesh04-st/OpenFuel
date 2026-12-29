package dev.openfuel

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import java.io.File
import java.time.LocalDate
import java.util.Locale
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*

// Host diagnostics only. Avoid timing thresholds on a shared JVM.
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk=[34],qualifiers="w360dp-h740dp-xhdpi")
class PerformanceTest {
    @get:Rule val ui=createAndroidComposeRule<MainActivity>()
    private val end=LocalDate.of(2026,12,21)
    private fun fixture(sparse:Boolean):Book {
        val foods=List(if(sparse)120 else 10000){i->
            Food("Test food $i",Nutrition(100.0+i%150,12.0,18.0,4.0),id="f$i")
        }
        val entries=List(if(sparse)120 else 15000){i->
            Entry(end.minusDays(if(sparse)i*30L else i%365L),i%4,foods[i%foods.size],id="e$i")
        }
        return Book(foods=foods,entries=entries,goals=Nutrition(2100.0,120.0,220.0,80.0))
    }
    @Test fun repeatedWorkloads() {
        val vm=ui.activity.vm
        val app=ui.activity.application
        val file=File("build/e-host.csv")
        file.writeText("case,unit,s1,s2,s3,s4,s5,median,worst\n")
        fun record(label:String,unit:String="ms",values:List<Double>) {
            fun Double.f()=String.format(Locale.ROOT,"%.3f",this)
            file.appendText("$label,$unit,"+values.joinToString(","){it.f()}+","
                +values.sorted()[2].f()+","+values.max().f()+"\n")
        }
        fun sample(label:String,action:(Int)->Unit) {
            action(0)
            record(label,values=List(5){i->
                val start=System.nanoTime()
                action(i+1)
                (System.nanoTime()-start)/1e6
            })
        }
        fun ready(model:DiaryModel) {
            ui.waitUntil(30000){ui.runOnIdle {!model.busy}}
            checkNotNull(model.book)
        }
        ready(vm)
        ui.runOnIdle {vm.introduced();vm.nav.day=end}
        for(sparse in listOf(true,false)) {
            val name=if(sparse)"sparse" else "large"
            val b=fixture(sparse)
            var current=b
            sample("$name save and snapshot"){i->
                current=b.withInfo(end,DayInfo("revision $i"))
                ui.runOnIdle {vm.update(current)}
                ready(vm)
                Assert.assertSame(current,vm.book)
            }
            sample("$name load new model"){_->
                val fresh=ui.runOnIdle {DiaryModel(app)}
                ready(fresh)
                Assert.assertEquals(current,fresh.book)
            }
            val span=Span(end.minusDays(if(sparse)3659L else 364L),end)
            sample("$name analytics"){_->
                val a=DeepReport(current,span,end)
                val p=DeepReport(current,span.previous(),end)
                val c=Contrast(a,p,coreMeasures.first())
                check(c.meals.isNotEmpty() && c.avg!=null && a.food.isNotEmpty())
            }
        }
        fun nav(change:Navigation.()->Unit) {ui.runOnIdle {vm.nav.change()};ui.waitForIdle()}
        val heading=ui.onNodeWithContentDescription(end.fmt("EEEE, d MMMM"))
        sample("diary scroll"){_->
            heading.performScrollTo().performTouchInput {swipe(center,center.copy(y=center.y-260f),360)}
            ui.waitForIdle()
            Assert.assertEquals(end,vm.nav.day)
        }
        nav {customize=true}
        val toggle=ui.onNodeWithText("Haptics").performScrollTo()
        sample("switch click to idle"){_->
            val start=vm.preferences.look.haptics
            toggle.performClick()
            ui.waitForIdle()
            Assert.assertEquals(!start,vm.preferences.look.haptics)
        }
        nav {close();add(1)}
        val name=ui.onNodeWithText("Food name (optional)")
        sample("editor focus and IME next"){_->
            name.performScrollTo().performClick()
            name.performImeAction()
            ui.onNodeWithText("Calories (kcal)").assertIsFocused()
        }
        nav {close();tab=2}
        val field=ui.onNodeWithText("Search my foods")
        sample("library search"){i->
            val term="Test food "+(9980+i)
            field.performTextReplacement(term)
            ui.onNodeWithContentDescription("Pin "+term).assertExists()
        }
        nav {tab=0}
        val memory=mutableListOf<Double>()
        sample("navigation round trip"){i->
            nav {tab=2}
            nav {tab=3}
            nav {tab=0}
            if(i>0) {
                val r=Runtime.getRuntime()
                memory+=(r.totalMemory()-r.freeMemory())/1048576.0
            }
        }
        record("JVM heap after navigation","MiB",memory)
        val saved=File(app.filesDir,"diary.json")
        val stamp=saved.lastModified()
        val content=saved.readBytes()
        ui.mainClock.advanceTimeBy(60000)
        ui.waitForIdle()
        Assert.assertEquals(stamp,saved.lastModified())
        Assert.assertArrayEquals(content,saved.readBytes())
    }
}
