package todo.storage

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import todo.model.TodoItem
import todo.serialization.json
import todo.serialization.parse
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Clock
import java.util.Collections
import java.util.UUID

sealed interface LoadResult {
    data class Success(val loaded: Int, val skipped: Int, val expired: Int) : LoadResult
    data class Failure(val reason: String) : LoadResult
}

class FileStorage(private val clock: Clock = Clock.systemUTC()) {
    private val tasks = linkedMapOf<UUID, TodoItem>()

    val items: List<TodoItem>
        get() {
            removeExpired()
            return Collections.unmodifiableList(tasks.values.toList())
        }

    // Повторный uid означает обновление уже существующей записи.
    fun add(item: TodoItem) {
        removeExpired()
        tasks[item.uid] = item
        removeExpired()
    }

    fun remove(uid: UUID): Boolean {
        removeExpired()
        return tasks.remove(uid) != null
    }

    fun removeExpired(): Int {
        val now = clock.instant()
        val before = tasks.size
        // После дедлайна исчезают как выполненные, так и невыполненные задачи.
        tasks.entries.removeAll { (_, item) -> item.deadline?.let { it <= now } == true }
        return before - tasks.size
    }

    @Throws(IOException::class)
    fun save(file: File) {
        removeExpired()
        val array = JSONArray()
        tasks.values.forEach { array.put(it.json) }
        val target = file.absoluteFile.toPath()
        Files.createDirectories(target.parent)
        // Временный файл предотвращает потерю старого списка при ошибке записи.
        val temp = Files.createTempFile(target.parent, "todo-", ".tmp")
        try {
            temp.toFile().writeText(array.toString(2), Charsets.UTF_8)
            try {
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temp)
        }
    }

    fun load(file: File): LoadResult {
        if (!file.exists()) {
            tasks.clear()
            return LoadResult.Success(loaded = 0, skipped = 0, expired = 0)
        }

        val array = try {
            val tokener = JSONTokener(file.readText(Charsets.UTF_8))
            val parsed = tokener.nextValue() as? JSONArray
                ?: return LoadResult.Failure("Ожидался JSON-массив задач")
            if (tokener.nextClean() != '\u0000') return LoadResult.Failure("Лишние данные после массива")
            parsed
        } catch (e: IOException) {
            return LoadResult.Failure("Ошибка чтения файла: ${e.message}")
        } catch (e: JSONException) {
            return LoadResult.Failure("Некорректный JSON: ${e.message}")
        }

        // Сначала собираем новый список; при повреждении всего файла старые данные остаются.
        val loaded = linkedMapOf<UUID, TodoItem>()
        var skipped = 0
        for (i in 0 until array.length()) {
            val item = (array.opt(i) as? JSONObject)?.let { TodoItem.parse(it) }
            if (item == null || loaded.containsKey(item.uid)) {
                skipped++
            } else {
                loaded[item.uid] = item
            }
        }

        tasks.clear()
        tasks.putAll(loaded)
        val expired = removeExpired()
        return LoadResult.Success(tasks.size, skipped, expired)
    }
}
