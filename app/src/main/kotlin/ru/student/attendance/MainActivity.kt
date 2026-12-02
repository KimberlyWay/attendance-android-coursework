package ru.student.attendance

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Intent
import android.database.sqlite.SQLiteException
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var db: DatabaseHelper
    private lateinit var body: LinearLayout
    private lateinit var date: String
    private var screen = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = DatabaseHelper(this)
        date = savedInstanceState?.getString("date")
            ?: SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())
        screen = savedInstanceState?.getInt("screen") ?: 0
        showScreen()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("date", date)
        outState.putInt("screen", screen)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        db.close()
        super.onDestroy()
    }

    private fun dp(n: Int): Int = Math.round(n * resources.displayMetrics.density)

    private fun label(text: String, size: Int): TextView = TextView(this).apply {
        this.text = text
        textSize = size.toFloat()
        setTextColor(Color.rgb(38, 35, 48))
    }

    private fun button(text: String, action: () -> Unit): Button = Button(this).apply {
        this.text = text
        isAllCaps = false
        minHeight = dp(48)
        setOnClickListener { action() }
    }

    private fun showScreen() {
        when (screen) {
            1 -> showStudents()
            2 -> showStats()
            else -> showJournal()
        }
    }

    private fun frame(title: String, current: Int) {
        screen = current
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(248, 247, 252))
            setPadding(dp(20), dp(16), dp(20), dp(8))
            setOnApplyWindowInsetsListener { view, insets ->
                view.setPadding(
                    dp(20), dp(16) + insets.systemWindowInsetTop,
                    dp(20), dp(8) + insets.systemWindowInsetBottom
                )
                insets
            }
        }
        setContentView(root)
        root.requestApplyInsets()

        val heading = label(title, 26).apply {
            setTypeface(null, Typeface.BOLD)
            setTextColor(ACCENT)
            setPadding(0, dp(12), 0, dp(16))
        }
        root.addView(heading)

        val nav = LinearLayout(this)
        root.addView(nav)
        val names = listOf("Журнал", "Студенты", "Итоги")
        names.forEachIndexed { index, name ->
            val b = button(name) {
                screen = index
                showScreen()
            }
            b.setTextColor(if (index == current) ACCENT else Color.DKGRAY)
            nav.addView(b, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }

        val scroll = ScrollView(this)
        root.addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(body)
    }

    private fun card(): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(16).toFloat()
            }
        }
        val params = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            setMargins(0, dp(10), 0, 0)
        }
        body.addView(card, params)
        return card
    }

    private fun displayDate(): String =
        date.substring(8, 10) + "." + date.substring(5, 7) + "." + date.substring(0, 4)

    private fun chooseDate() {
        val c = Calendar.getInstance()
        c.set(date.substring(0, 4).toInt(), date.substring(5, 7).toInt() - 1, date.substring(8, 10).toInt())
        DatePickerDialog(
            this,
            { _, y, m, d ->
                date = String.format(Locale.ROOT, "%04d-%02d-%02d", y, m + 1, d)
                showJournal()
            },
            c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun showJournal() {
        frame("Посещаемость группы", 0)
        body.addView(button("Дата: " + displayDate()) { chooseDate() })
        body.addView(label("Выберите отметку для каждого студента", 15))
        var total = 0
        var done = 0
        db.journal(date).use { c ->
            total = c.count
            if (total == 0) {
                body.addView(label("Список пуст. Добавьте студентов во вкладке «Студенты».", 17))
            }
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val name = c.getString(1)
                val status = c.getInt(2)
                if (status != 0) done++
                val row = card()
                row.addView(label(name, 18))
                val mark = button(DatabaseHelper.STATUSES[status]) {
                    AlertDialog.Builder(this)
                        .setTitle(name)
                        .setSingleChoiceItems(DatabaseHelper.STATUSES, status) { dialog, which ->
                            db.setMark(id, date, which)
                            dialog.dismiss()
                            showJournal()
                        }
                        .setNegativeButton("Отмена", null)
                        .show()
                }
                mark.setTextColor(STATUS_COLORS[status])
                row.addView(mark)
            }
        }
        val summary = label("Отмечено: $done из $total", 16)
        summary.setPadding(0, dp(16), 0, dp(12))
        body.addView(summary)
    }

    private fun showStudents() {
        frame("Студенты группы", 1)
        body.addView(button("Добавить студента") { editStudent(0, "") })
        db.readableDatabase.rawQuery("SELECT id,name FROM students ORDER BY name COLLATE NOCASE", null).use { c ->
            if (c.count == 0) body.addView(label("Добавьте фамилию и имя первого студента", 17))
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val name = c.getString(1)
                val row = card()
                row.addView(label(name, 18))
                val actions = LinearLayout(this)
                row.addView(actions)
                actions.addView(button("Изменить") { editStudent(id, name) }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                actions.addView(
                    button("Удалить") {
                        AlertDialog.Builder(this)
                            .setTitle("Удалить студента?")
                            .setMessage(name + "\nВсе отметки студента также будут удалены. Восстановление недоступно.")
                            .setNegativeButton("Отмена", null)
                            .setPositiveButton("Удалить") { _, _ ->
                                db.deleteStudent(id)
                                showStudents()
                            }
                            .show()
                    },
                    LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
                )
            }
        }
    }

    private fun editStudent(id: Long, name: String) {
        val input = EditText(this).apply {
            setSingleLine(true)
            hint = "Фамилия Имя"
            setText(name)
            setPadding(dp(24), dp(12), dp(24), dp(12))
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (id == 0L) "Новый студент" else "Изменение имени")
            .setView(input)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Сохранить", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                try {
                    if (id == 0L) db.addStudent(input.text.toString()) else db.renameStudent(id, input.text.toString())
                    dialog.dismiss()
                    showStudents()
                } catch (e: IllegalArgumentException) {
                    input.error = e.message
                } catch (e: SQLiteException) {
                    Toast.makeText(this, "Не удалось сохранить запись", Toast.LENGTH_LONG).show()
                }
            }
        }
        dialog.show()
    }

    private fun showStats() {
        frame("Итоги посещаемости", 2)
        body.addView(label("За все сохранённые даты. Одна отметка в день.", 15))
        body.addView(button("Экспорт отметок в CSV") {
            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "text/csv"
                putExtra(Intent.EXTRA_TITLE, "attendance.csv")
            }
            startActivityForResult(intent, EXPORT)
        })
        db.stats().use { c ->
            if (c.count == 0) body.addView(label("Итоги появятся после добавления студентов", 17))
            while (c.moveToNext()) {
                val row = card()
                row.addView(label(c.getString(1), 18))
                row.addView(
                    label(
                        "Присутствовал: ${c.getInt(2)}\nОтсутствовал: ${c.getInt(3)}\nОпоздал: ${c.getInt(4)}",
                        16
                    )
                )
            }
        }
    }

    @Deprecated("Используется простой вариант для учебного проекта")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode == EXPORT && resultCode == RESULT_OK && uri != null) {
            try {
                val out = contentResolver.openOutputStream(uri) ?: throw IOException("Нет потока")
                out.use { it.write(db.exportCsv().toByteArray(Charsets.UTF_8)) }
                Toast.makeText(this, "CSV сохранён", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Не удалось сохранить CSV", Toast.LENGTH_LONG).show()
            }
        }
    }

    private companion object {
        const val EXPORT = 10
        val ACCENT = Color.rgb(86, 73, 165)
        val STATUS_COLORS = intArrayOf(
            Color.DKGRAY, Color.rgb(30, 110, 69), Color.rgb(170, 45, 50), Color.rgb(145, 93, 15)
        )
    }
}
