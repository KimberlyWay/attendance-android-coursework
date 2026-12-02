package ru.student.attendance

import android.content.Context
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AttendanceTest {
    private fun context(): Context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun databaseScenarios() {
        context().deleteDatabase("attendance.db")
        val db = DatabaseHelper(context())
        try {
            val a = db.addStudent("  Иванов   Иван  ")
            val b = db.addStudent("Петрова Анна")
            db.journal("2026-11-01").use { c ->
                assertEquals(2, c.count)
                c.moveToFirst()
                assertEquals("Иванов Иван", c.getString(1))
                assertEquals(0, c.getInt(2))
            }
            try {
                db.addStudent("  ")
                fail("Пустое имя")
            } catch (expected: IllegalArgumentException) {
            }
            try {
                db.addStudent("А".repeat(101))
                fail("Длинное имя")
            } catch (expected: IllegalArgumentException) {
            }
            db.setMark(a, "2026-11-01", 1)
            db.setMark(a, "2026-11-01", 2)
            db.readableDatabase.rawQuery("SELECT COUNT(*) FROM marks", null).use { c ->
                c.moveToFirst()
                assertEquals(1, c.getInt(0))
            }
            db.setMark(a, "2026-11-02", 3)
            db.setMark(b, "2026-11-01", 1)
            db.stats().use { c ->
                c.moveToFirst()
                assertEquals(0, c.getInt(2))
                assertEquals(1, c.getInt(3))
                assertEquals(1, c.getInt(4))
            }
            db.renameStudent(a, "Иванов Илья")
            assertTrue(db.exportCsv().contains("Иванов Илья"))
            assertTrue(db.exportCsv().contains("Опоздал"))
            db.setMark(a, "2026-11-01", 0)
            db.deleteStudent(a)
            db.readableDatabase.rawQuery(
                "SELECT COUNT(*) FROM marks WHERE student_id=?", arrayOf(a.toString())
            ).use { c ->
                c.moveToFirst()
                assertEquals(0, c.getInt(0))
            }
            val formula = db.addStudent("=1+1")
            db.setMark(formula, "2026-11-02", 1)
            assertTrue(db.exportCsv().contains("'=1+1"))
        } finally {
            db.close()
        }
        val reopened = DatabaseHelper(context())
        try {
            reopened.journal("2026-11-01").use { c -> assertEquals(2, c.count) }
        } finally {
            reopened.close()
        }
    }

    private fun find(view: View, text: String): View? {
        if (view is TextView && view.text.toString() == text) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                val found = find(view.getChildAt(i), text)
                if (found != null) return found
            }
        }
        return null
    }

    private fun screenshot(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.waitForIdleSync()
        val image = instrumentation.uiAutomation.takeScreenshot()
        assertNotNull(image)
        val dir = File(context().getExternalFilesDir(null), "screenshots")
        dir.mkdirs()
        FileOutputStream(File(dir, "$name.png")).use { out ->
            image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
        }
        image.recycle()
    }

    @Test
    fun interfaceAndScreenshots() {
        context().deleteDatabase("attendance.db")
        val day = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())
        val db = DatabaseHelper(context())
        try {
            val a = db.addStudent("Иванов Артём")
            val b = db.addStudent("Петрова Анна")
            val c = db.addStudent("Смирнов Максим")
            db.setMark(a, day, 1)
            db.setMark(b, day, 3)
            db.setMark(c, day, 2)
        } finally {
            db.close()
        }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val activity = instrumentation.startActivitySync(
            Intent(context(), MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        instrumentation.waitForIdleSync()
        screenshot("01-journal")
        instrumentation.runOnMainSync {
            val button = find(activity.window.decorView, "Студенты")
            assertNotNull(button)
            button!!.performClick()
        }
        screenshot("02-students")
        instrumentation.runOnMainSync {
            val button = find(activity.window.decorView, "Итоги")
            assertNotNull(button)
            button!!.performClick()
        }
        screenshot("03-stats")
        instrumentation.runOnMainSync { activity.finish() }
    }
}
