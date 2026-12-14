package todo.model

import java.time.Instant
import java.util.UUID

data class TodoItem(
    val uid: UUID = UUID.randomUUID(),
    val text: String,
    val importance: Importance,
    val color: Color = Color.WHITE,
    val deadline: Instant? = null,
    val isDone: Boolean = false
) {
    init {
        require(text.isNotBlank()) { "Текст задачи не должен быть пустым" }
        // Дедлайн хранится с точностью до миллисекунд, как и в JSON.
        require(deadline == null || deadline.nano % 1_000_000 == 0) {
            "Дедлайн должен иметь точность до миллисекунд"
        }
        deadline?.let {
            require(runCatching { it.toEpochMilli() }.isSuccess) {
                "Дедлайн выходит за диапазон Unix-времени в миллисекундах"
            }
        }
    }

    companion object
}
