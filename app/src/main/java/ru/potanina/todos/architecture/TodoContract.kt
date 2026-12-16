package ru.potanina.todos.architecture

import todo.model.TodoItem
import java.util.UUID

internal sealed interface TodoState {
    val requestId: Long

    data class Loading(override val requestId: Long) : TodoState
    data class LoadFailed(override val requestId: Long) : TodoState
    data class Ready(
        override val requestId: Long,
        val items: List<TodoItem>,
        val deleteId: UUID? = null,
        val write: WriteState = WriteState.Idle
    ) : TodoState
}

internal sealed interface WriteState {
    data object Idle : WriteState
    data class Pending(val change: TodoChange) : WriteState
    data class Saved(val editorId: String) : WriteState
    data class Failed(val change: TodoChange) : WriteState
}

internal sealed interface TodoChange {
    data class SetDone(val id: UUID, val done: Boolean) : TodoChange
    data class Delete(val id: UUID) : TodoChange
    data class Save(val item: TodoItem, val editorId: String) : TodoChange
}

internal sealed interface TodoAction {
    data object Load : TodoAction
    data class Toggle(val id: UUID, val done: Boolean) : TodoAction
    data class RequestDelete(val id: UUID) : TodoAction
    data object CancelDelete : TodoAction
    data object ConfirmDelete : TodoAction
    data class Save(val item: TodoItem, val editorId: String) : TodoAction
    data class Loaded(val requestId: Long, val items: List<TodoItem>) : TodoAction
    data class LoadFailed(val requestId: Long) : TodoAction
    data class CacheChanged(val items: List<TodoItem>) : TodoAction
    data class Written(val requestId: Long) : TodoAction
    data class WriteFailed(val requestId: Long) : TodoAction
}

internal sealed interface TodoEffect {
    val requestId: Long

    data class Read(override val requestId: Long) : TodoEffect
    data class Write(override val requestId: Long, val change: TodoChange) : TodoEffect
}

internal data class TodoTransition(val state: TodoState, val effect: TodoEffect? = null)
