package todo

import todo.model.Color
import todo.model.Importance
import todo.model.TodoItem
import todo.storage.FileStorage
import java.io.File
import java.time.Instant
import java.time.temporal.ChronoUnit

fun main(args: Array<String>) {
    val file = File(args.firstOrNull() ?: "tasks.json")
    val storage = FileStorage()
    println("Загрузка: ${storage.load(file)}")

    val task = TodoItem(text = "Выполнить домашнюю работу", importance = Importance.HIGH)
    val later = TodoItem(
        text = "Повторить Kotlin",
        importance = Importance.NORMAL,
        color = Color(0xFF90CAF9u),
        deadline = Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MILLIS)
    )
    storage.add(task)
    storage.add(later)
    storage.add(task.copy(isDone = true))

    val expired = TodoItem(
        text = "Просроченное дело",
        importance = Importance.LOW,
        deadline = Instant.now().minusSeconds(60).truncatedTo(ChronoUnit.MILLIS)
    )
    storage.add(expired)
    check(storage.items.none { it.uid == expired.uid })

    storage.save(file)
    println("Сохранено в ${file.absolutePath}")

    val restored = FileStorage()
    println("Повторная загрузка: ${restored.load(file)}")
    check(restored.items == storage.items)
    restored.items.forEach { println("${if (it.isDone) "[x]" else "[ ]"} ${it.text} (${it.importance})") }

    restored.remove(later.uid)
    restored.save(file)
    println("Удалена задача «${later.text}»; осталось ${restored.items.size}")
}
