package dev.openfuel

import androidx.compose.ui.test.*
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
class LaunchTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun waitFor(label:String) {
        ui.waitUntil(5000) {ui.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()}
    }
    @Test fun newInstallOffersOptionalSetupOnlyOnce() {
        waitFor("Open my diary")
        ui.onNodeWithText("Open my diary").performClick()
        waitFor("Meals")
        val vm=ui.activity.vm
        Assert.assertFalse(vm.welcome)
        Assert.assertTrue(vm.book!!.tracking.visible.isEmpty())
        val reload=ui.runOnIdle {DiaryModel(ui.activity.application)}
        ui.waitUntil(5000) {ui.runOnIdle {!reload.busy}}
        Assert.assertFalse(reload.welcome)
    }
    @Test fun firstLaunchRestoreNeedsConfirmation() {
        waitFor("Open my diary")
        val vm=ui.activity.vm
        val restored=Book(foods=listOf(Food("Curd",Nutrition(120.0))))
        val file=File(ui.activity.cacheDir,"restore-launch.json")
        file.writeText(restored.encode())
        ui.runOnIdle {vm.inspect(android.net.Uri.fromFile(file))}
        waitFor("Replace")
        Assert.assertTrue(vm.welcome)
        Assert.assertEquals(Book(),vm.book)
        ui.onNodeWithText("Replace").performClick()
        waitFor("Meals")
        Assert.assertFalse(vm.welcome)
        Assert.assertEquals(restored,vm.book)
    }
}
