package todo

import org.json.JSONArray
import org.json.JSONObject
import todo.model.Color
import todo.model.Importance
import todo.model.TodoItem
import todo.serialization.json
import todo.serialization.parse
import todo.storage.FileStorage
import todo.storage.LoadResult
import java.nio.file.Files
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID

private class TestClock(var now: Instant) : Clock() {
    override fun getZone(): ZoneId = ZoneOffset.UTC
    override fun withZone(zone: ZoneId): Clock = Clock.fixed(now, zone)
    override fun instant(): Instant = now
}

fun main() {
    var passed = 0
    fun test(name: String, body: () -> Unit) {
        body()
        println("OK: $name")
        passed++
    }

    val uid = UUID.randomUUID()
    val now = Instant.parse("2026-12-14T10:00:00Z")
    val task = TodoItem(uid, "Учебная задача", Importance.NORMAL)
    val special = task.copy(importance = Importance.HIGH, color = Color(0x80123456u), deadline = now.plusSeconds(20), isDone = true)

    test("Уникальные ID и изменение через copy") {
        val a = TodoItem(text = "A", importance = Importance.LOW)
        val b = TodoItem(text = "A", importance = Importance.LOW)
        check(a.uid != b.uid)
        check(!a.isDone && a.copy(isDone = true).isDone)
        check(a.copy(isDone = true).uid == a.uid)
    }
    test("Значения по умолчанию отсутствуют в JSON") {
        check(!task.json.has("color") && !task.json.has("importance") && !task.json.has("deadline"))
        check(TodoItem.parse(task.json) == task)
    }
    test("Круговой тест всех вариантов важности и специальных полей") {
        for (importance in Importance.entries) {
            val item = special.copy(importance = importance, text = "Кавычки: \"да\"\nНовая строка")
            check(TodoItem.parse(JSONObject(item.json.toString())) == item)
        }
        check(special.json.opt("color") == "#80123456")
        check(special.json.opt("deadline") == now.plusSeconds(20).toEpochMilli())
    }
    test("Отсутствующий или повреждённый ID отклоняется") {
        check(TodoItem.parse(task.json.apply { remove("uid") }) == null)
        check(TodoItem.parse(task.json.put("uid", "bad-uuid")) == null)
    }
    test("Некорректный тип или значение поля отклоняется") {
        for ((key, value) in listOf(
            "text" to 123, "text" to JSONObject(), "text" to " ",
            "importance" to "UNKNOWN", "importance" to JSONObject.NULL,
            "color" to "red", "deadline" to "123", "deadline" to 1.5,
            "isDone" to "true"
        )) check(TodoItem.parse(task.json.put(key, value)) == null) { "Invalid $key" }
    }
    test("Явный null дедлайна допустим") {
        check(TodoItem.parse(task.json.put("deadline", JSONObject.NULL)) == task)
    }

    val folder = Files.createTempDirectory("todo-checks-")
    val file = folder.resolve("tasks.json").toFile()
    try {
        val clock = TestClock(now)
        val storage = FileStorage(clock)
        test("Первая загрузка при отсутствии файла") {
            check(storage.load(file) == LoadResult.Success(0, 0, 0))
        }
        test("Добавление, обновление, удаление и защита коллекции") {
            storage.add(task)
            storage.add(special)
            check(storage.items == listOf(special))
            val snapshot = storage.items
            check(runCatching { (snapshot as MutableList).clear() }.isFailure)
            check(storage.items == listOf(special))
            check(!storage.remove(UUID.randomUUID()))
            check(storage.remove(uid) && storage.items.isEmpty())
        }
        test("Сохранение и восстановление в новом хранилище") {
            storage.add(special)
            storage.save(file)
            val restored = FileStorage(clock)
            check(restored.load(file) == LoadResult.Success(1, 0, 0))
            check(restored.items == listOf(special))
        }
        test("Пропуск повреждённых записей и дублей") {
            file.writeText(JSONArray().put(special.json).put(JSONObject()).put(special.json).put(1).toString())
            check(storage.load(file) == LoadResult.Success(1, 3, 0))
            check(storage.items == listOf(special))
        }
        test("Повреждённый файл не уничтожает действующий список") {
            file.writeText("{broken")
            check(storage.load(file) is LoadResult.Failure)
            check(storage.items == listOf(special))
            file.writeText("[] garbage")
            check(storage.load(file) is LoadResult.Failure)
        }
        test("Самоуничтожение при наступлении дедлайна и после загрузки") {
            storage.add(task.copy(uid = UUID.randomUUID(), deadline = now.minusSeconds(1)))
            check(storage.items == listOf(special))
            storage.save(file)
            clock.now = now.plusSeconds(20)
            check(storage.items.isEmpty())
            val restored = FileStorage(clock)
            check(restored.load(file) == LoadResult.Success(0, 0, 1))
            check(restored.items.isEmpty())
            restored.save(file)
            check(JSONArray(file.readText()).length() == 0)
        }
    } finally {
        Files.deleteIfExists(file.toPath())
        Files.deleteIfExists(folder)
    }
    println("Passed: $passed/$passed")
}
