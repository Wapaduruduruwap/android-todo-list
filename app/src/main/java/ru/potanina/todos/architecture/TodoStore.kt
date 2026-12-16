package ru.potanina.todos.architecture

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal fun interface TodoService {
    suspend fun execute(effect: TodoEffect): TodoAction
}

internal class TodoStore(
    private val service: TodoService,
    private val scope: CoroutineScope,
    private val reduce: (TodoState, TodoAction) -> TodoTransition
) {
    private val lock = Any()
    private val current = MutableStateFlow<TodoState>(TodoState.Loading(requestId = 0))
    val state = current.asStateFlow()

    fun dispatch(action: TodoAction) {
        val effect = synchronized(lock) {
            val transition = reduce(current.value, action)
            current.value = transition.state
            transition.effect
        }
        if (effect != null) {
            scope.launch { dispatch(service.execute(effect)) }
        }
    }
}
