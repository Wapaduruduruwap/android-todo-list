package ru.potanina.todos.data.room

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import todo.model.Color
import todo.model.Importance
import todo.model.TodoItem
import todo.storage.FileStorage
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class TodoDatabaseTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC)

    @get:Rule val folder = TemporaryFolder()

    @get:Rule
    val migrations = MigrationTestHelper(instrumentation, TodoDatabase::class.java)

    @Test
    fun migrationConvertsImportanceAndKeepsEveryTaskField() {
        val name = "migration-${UUID.randomUUID()}.db"
        val deadline = clock.millis() + 60_000
        val rows = listOf("LOW" to 0, "NORMAL" to 1, "HIGH" to 2)
        val ids = rows.map { UUID.randomUUID().toString() }

        migrations.createDatabase(name, 1).use { old ->
            rows.forEachIndexed { index, (importance, _) ->
                old.execSQL(
                    """
                    INSERT INTO todos (uid, text, importance, color_argb, deadline_millis, is_done)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """.trimIndent(),
                    arrayOf(ids[index], "Task $index", importance, -1234, if (index == 0) null else deadline, index % 2)
                )
            }
        }

        migrations.runMigrationsAndValidate(name, 2, true, MIGRATION_1_2).use { migrated ->
            migrated.query(
                "SELECT uid, text, importance, color_argb, deadline_millis, is_done FROM todos ORDER BY rowid"
            ).use { cursor ->
                assertEquals(ids.size, cursor.count)
                rows.forEachIndexed { index, (_, number) ->
                    cursor.moveToNext()
                    assertEquals(ids[index], cursor.getString(0))
                    assertEquals("Task $index", cursor.getString(1))
                    assertEquals(number, cursor.getInt(2))
                    assertEquals(-1234, cursor.getInt(3))
                    if (index == 0) assertEquals(true, cursor.isNull(4))
                    else assertEquals(deadline, cursor.getLong(4))
                    assertEquals(index % 2, cursor.getInt(5))
                }
            }
        }
    }

    @Test
    fun roomCacheSupportsListAndSingleWritesReadsDeletesAndObservation() = runBlocking {
        Room.inMemoryDatabaseBuilder(context, TodoDatabase::class.java).build().use { database ->
            val cache = RoomTodoCache(database, clock)
            val first = TodoItem(text = "First", importance = Importance.LOW)
            val second = TodoItem(text = "Second", importance = Importance.HIGH, color = Color(0xFF123456u))
            cache.replaceAll(listOf(first, second))
            assertEquals(listOf(first, second), cache.readAll())
            assertEquals(second, cache.get(second.uid))

            val edited = second.copy(text = "Renamed", isDone = true)
            val updated = async {
                withTimeout(5_000) { cache.observeAll().first { edited in it } }
            }
            cache.save(edited)
            assertEquals(listOf(first, edited), updated.await())

            cache.delete(first.uid)
            assertNull(cache.get(first.uid))
            assertEquals(listOf(edited), cache.observeAll().first())
        }
    }

    @Test
    fun importsHomeworkSevenFileOnlyWhenCreatingDatabase() = runBlocking {
        val oldFile = folder.newFile("tasks.json")
        val item = TodoItem(text = "Offline task", importance = Importance.HIGH, isDone = true)
        FileStorage(clock).apply { add(item); save(oldFile) }
        val name = "legacy-${UUID.randomUUID()}.db"

        fun open() = Room.databaseBuilder(context, TodoDatabase::class.java, name)
            .addCallback(ImportLegacyTasks(oldFile, clock))
            .build()

        try {
            open().use { database ->
                val cache = RoomTodoCache(database, clock)
                assertEquals(listOf(item), cache.readAll())
                cache.delete(item.uid)
            }
            open().use { database ->
                assertEquals(emptyList<TodoItem>(), RoomTodoCache(database, clock).readAll())
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
