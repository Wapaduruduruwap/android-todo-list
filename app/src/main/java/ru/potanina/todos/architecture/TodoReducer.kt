package ru.potanina.todos.architecture

internal fun reduceTodo(state: TodoState, action: TodoAction): TodoTransition {
    val ready = state as? TodoState.Ready
    val pending = ready?.write as? WriteState.Pending

    return when (action) {
        TodoAction.Load -> {
            if (pending != null) TodoTransition(state)
            else {
                val requestId = state.requestId + 1
                TodoTransition(TodoState.Loading(requestId), TodoEffect.Read(requestId))
            }
        }

        is TodoAction.Loaded -> {
            if (state is TodoState.Loading && state.requestId == action.requestId) {
                TodoTransition(TodoState.Ready(action.requestId, action.items.toList()))
            } else TodoTransition(state)
        }

        is TodoAction.LoadFailed -> {
            if (state is TodoState.Loading && state.requestId == action.requestId) {
                TodoTransition(TodoState.LoadFailed(action.requestId))
            } else TodoTransition(state)
        }

        is TodoAction.CacheChanged -> {
            if (ready == null) TodoTransition(state)
            else TodoTransition(ready.copy(
                items = action.items.toList(),
                deleteId = ready.deleteId?.takeIf { id -> action.items.any { it.uid == id } }
            ))
        }

        is TodoAction.Toggle -> {
            if (ready != null && ready.items.any { it.uid == action.id && it.isDone != action.done }) {
                startWrite(ready, TodoChange.SetDone(action.id, action.done))
            } else TodoTransition(state)
        }

        is TodoAction.RequestDelete -> {
            if (ready != null && pending == null && ready.items.any { it.uid == action.id }) {
                TodoTransition(ready.copy(deleteId = action.id))
            } else TodoTransition(state)
        }

        TodoAction.CancelDelete -> {
            TodoTransition(ready?.copy(deleteId = null) ?: state)
        }

        TodoAction.ConfirmDelete -> {
            val id = ready?.deleteId
            if (ready != null && id != null) startWrite(ready, TodoChange.Delete(id))
            else TodoTransition(state)
        }

        is TodoAction.Save -> {
            if (ready != null) startWrite(ready, TodoChange.Save(action.item, action.editorId))
            else TodoTransition(state)
        }

        is TodoAction.Written -> {
            if (ready != null && pending != null && ready.requestId == action.requestId) {
                val result = when (val change = pending.change) {
                    is TodoChange.Save -> WriteState.Saved(change.editorId)
                    is TodoChange.SetDone, is TodoChange.Delete -> WriteState.Idle
                }
                TodoTransition(ready.copy(write = result))
            } else TodoTransition(state)
        }

        is TodoAction.WriteFailed -> {
            if (ready != null && pending != null && ready.requestId == action.requestId) {
                TodoTransition(ready.copy(write = WriteState.Failed(pending.change)))
            } else TodoTransition(state)
        }
    }
}

private fun startWrite(state: TodoState.Ready, change: TodoChange): TodoTransition {
    if (state.write is WriteState.Pending) return TodoTransition(state)
    val id = state.requestId + 1
    val next = state.copy(requestId = id, deleteId = null, write = WriteState.Pending(change))
    return TodoTransition(next, TodoEffect.Write(id, change))
}
