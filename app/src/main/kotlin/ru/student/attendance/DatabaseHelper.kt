package ru.student.attendance

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Локальное хранилище одной учебной группы. */
class DatabaseHelper(context: Context) : SQLiteOpenHelper(context, "attendance.db", null, 1) {

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE students (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL)")
        db.execSQL(
            "CREATE TABLE marks (student_id INTEGER NOT NULL, day TEXT NOT NULL, " +
                "status INTEGER NOT NULL, PRIMARY KEY(student_id,day), " +
                "FOREIGN KEY(student_id) REFERENCES students(id) ON DELETE CASCADE)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, from: Int, to: Int) {
        throw IllegalStateException("Не предусмотрено обновление схемы $from -> $to")
    }

    fun addStudent(name: String): Long {
        val values = ContentValues().apply { put("name", validName(name)) }
        return writableDatabase.insertOrThrow("students", null, values)
    }

    fun renameStudent(id: Long, name: String) {
        val values = ContentValues().apply { put("name", validName(name)) }
        writableDatabase.update("students", values, "id=?", arrayOf(id.toString()))
    }

    fun deleteStudent(id: Long) {
        writableDatabase.delete("students", "id=?", arrayOf(id.toString()))
    }

    fun setMark(id: Long, day: String, status: Int) {
        require(status in STATUSES.indices) { "Неизвестный статус" }
        if (status == 0) {
            writableDatabase.delete("marks", "student_id=? AND day=?", arrayOf(id.toString(), day))
        } else {
            val values = ContentValues().apply {
                put("student_id", id)
                put("day", day)
                put("status", status)
            }
            writableDatabase.insertWithOnConflict("marks", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    fun journal(day: String): Cursor = readableDatabase.rawQuery(
        "SELECT s.id,s.name,COALESCE(m.status,0) FROM students s " +
            "LEFT JOIN marks m ON m.student_id=s.id AND m.day=? ORDER BY s.name COLLATE NOCASE",
        arrayOf(day)
    )

    fun stats(): Cursor = readableDatabase.rawQuery(
        "SELECT s.id,s.name," +
            "SUM(CASE WHEN m.status=1 THEN 1 ELSE 0 END)," +
            "SUM(CASE WHEN m.status=2 THEN 1 ELSE 0 END)," +
            "SUM(CASE WHEN m.status=3 THEN 1 ELSE 0 END) " +
            "FROM students s LEFT JOIN marks m ON s.id=m.student_id " +
            "GROUP BY s.id ORDER BY s.name COLLATE NOCASE",
        null
    )

    fun exportCsv(): String {
        val result = StringBuilder().append(BOM).append("Студент;Дата;Статус\r\n")
        readableDatabase.rawQuery(
            "SELECT s.name,m.day,m.status FROM marks m JOIN students s ON s.id=m.student_id ORDER BY m.day,s.name",
            null
        ).use { c ->
            while (c.moveToNext()) {
                result.append(csvCell(c.getString(0))).append(';')
                    .append(csvCell(c.getString(1))).append(';')
                    .append(csvCell(STATUSES[c.getInt(2)])).append("\r\n")
            }
        }
        return result.toString()
    }

    companion object {
        val STATUSES = arrayOf("Не отмечен", "Присутствовал", "Отсутствовал", "Опоздал")

        /** Маркер порядка байтов, чтобы табличный редактор распознал UTF-8. */
        private val BOM = 0xFEFF.toChar()

        fun validName(name: String): String {
            val value = name.trim().replace(Regex("\\s+"), " ")
            require(value.isNotEmpty() && value.length <= 100) { "Введите имя от 1 до 100 символов" }
            return value
        }

        private fun csvCell(text: String): String {
            // Не позволяем табличному редактору исполнять формулы из имени.
            val safe = if (text.isNotEmpty() && text[0] in "=+@-\t\r") "'$text" else text
            return "\"" + safe.replace("\"", "\"\"") + "\""
        }
    }
}
