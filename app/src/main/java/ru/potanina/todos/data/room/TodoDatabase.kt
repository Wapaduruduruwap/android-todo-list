package ru.potanina.todos.data.room

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import todo.storage.FileStorage
import todo.storage.LoadResult
import java.io.File
import java.io.IOException
import java.time.Clock

@Database(entities = [TodoEntity::class], version = 2, exportSchema = true)
internal abstract class TodoDatabase : RoomDatabase() {
    abstract fun todoDao(): TodoDao

    companion object {
        fun open(context: Context, clock: Clock): TodoDatabase =
            Room.databaseBuilder(context, TodoDatabase::class.java, "todos.db")
                .addMigrations(MIGRATION_1_2)
                .addCallback(ImportLegacyTasks(File(context.filesDir, "tasks.json"), clock))
                .build()
    }
}

internal val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE todos_new (
                uid TEXT NOT NULL PRIMARY KEY,
                text TEXT NOT NULL,
                importance INTEGER NOT NULL,
                color_argb INTEGER NOT NULL,
                deadline_millis INTEGER,
                is_done INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            INSERT INTO todos_new (uid, text, importance, color_argb, deadline_millis, is_done)
            SELECT uid, text,
                CASE importance WHEN 'LOW' THEN 0 WHEN 'HIGH' THEN 2 ELSE 1 END,
                color_argb, deadline_millis, is_done
            FROM todos ORDER BY rowid
            """.trimIndent()
        )
        db.execSQL("DROP TABLE todos")
        db.execSQL("ALTER TABLE todos_new RENAME TO todos")
    }
}

// Room calls this once, in the transaction that creates the database.
internal class ImportLegacyTasks(private val file: File, private val clock: Clock) : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) {
        if (!file.exists()) return
        val storage = FileStorage(clock)
        val result = storage.load(file)
        if (result is LoadResult.Failure) throw IOException(result.reason)

        for (item in storage.items) {
            val row = item.toEntity()
            db.execSQL(
                """
                INSERT INTO todos (uid, text, importance, color_argb, deadline_millis, is_done)
                VALUES (?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                arrayOf(row.uid, row.text, row.importance, row.colorArgb, row.deadlineMillis, row.isDone)
            )
        }
    }
}
