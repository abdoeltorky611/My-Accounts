package com.abdo.myaccounts

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class AppTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val app get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun fixture() = InstrumentationRegistry.getInstrumentation().context.assets
        .open("fixture.json").bufferedReader().readText()

    private fun shot(name: String) {
        rule.waitForIdle()
        val dir = File(app.filesDir, "shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use {
            rule.onAllNodes(isRoot()).onFirst().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun a_oldBackupRestoresAndRoundTrips() {
        val store = Store(app)
        val parsed = store.parseBackup(fixture())
        assertNotNull("the old app's backup must parse", parsed)
        assertEquals("all images restored", 0, store.restore(parsed!!))
        assertEquals(3, store.records.size)
        val instapay = store.record("r1")!!
        assertEquals("BM", instapay.optJSONArray("accounts").objects().single().str("title"))

        val again = Store(app) // reload from the encrypted file
        assertEquals(3, again.records.size)
        assertFalse("state must not be stored as plain text",
            String(File(app.filesDir, "state.bin").readBytes()).contains("Instapay"))

        val out = ByteArrayOutputStream()
        again.export(out)
        val back = again.parseBackup(out.toString())!!
        assertEquals(3, back.recordCount)
        assertEquals(1, back.media!!.length())
        assertNull(again.parseBackup("{\"nope\":1}"))
    }

    @Test
    fun b_addingAFieldTouchesOnlyThatRecord() {
        Store(app).let { it.restore(it.parseBackup(fixture())!!) }
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        shot("1-home")
        val before = Store(app)
        val templateSize = before.sections[0].getJSONArray("fields").length()
        val otherSize = before.record("v1")!!.getJSONArray("fields").length()

        rule.onNodeWithText("البنوك").performClick()
        shot("2-section")
        rule.onNode(hasScrollAction() and hasAnyDescendant(hasText("Instapay"))).performScrollToNode(hasText("Instapay"))
        rule.onNodeWithText("Instapay").performClick()
        shot("3-record")
        rule.onNodeWithContentDescription("تعديل").performClick()
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("+ حقل جديد"))
        rule.onNodeWithText("+ حقل جديد").performClick()
        shot("4-edit")
        rule.onNodeWithText("حفظ").performClick()
        rule.waitForIdle()

        val after = Store(app)
        assertEquals(before.record("r1")!!.getJSONArray("fields").length() + 1, after.record("r1")!!.getJSONArray("fields").length())
        assertEquals(otherSize, after.record("v1")!!.getJSONArray("fields").length())
        assertEquals(templateSize, after.sections[0].getJSONArray("fields").length())
    }

    @Test
    fun c_settingsAndIdImages() {
        Store(app).let { it.restore(it.parseBackup(fixture())!!) }
        rule.activityRule.scenario.recreate()
        rule.onNodeWithContentDescription("الإعدادات").performClick()
        shot("5-settings")
        rule.onNodeWithContentDescription("رجوع").performClick()
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("الهوية"))
        rule.onNodeWithText("الهوية").performClick()
        rule.onNodeWithText("أوراقي").performClick()
        rule.onAllNodesWithContentDescription("صورة").onFirst().assertExists()
        shot("6-id")
    }
}
