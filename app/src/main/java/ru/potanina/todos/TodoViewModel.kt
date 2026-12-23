package ru.potanina.todos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import ru.potanina.todos.architecture.TodoAction
import ru.potanina.todos.architecture.TodoService
import ru.potanina.todos.architecture.TodoState
import ru.potanina.todos.architecture.TodoStore
import ru.potanina.todos.architecture.reduceTodo
import ru.potanina.todos.data.TodoRepository
import java.io.IOException

internal class TodoViewModel(
    repository: TodoRepository,
    service: TodoService,
    logError: (Exception) -> Unit
) : ViewModel() {
    private val store = TodoStore(service, viewModelScope, ::reduceTodo)
    val state = store.state
    val events = repository.events

    init {
        viewModelScope.launch {
            state.map { it is TodoState.Ready }.distinctUntilChanged().collectLatest { ready ->
                if (ready) {
                    repository.observeTodos().catch { error ->
                        when (error) {
                            is IOException -> logError(error)
                            is SecurityException -> logError(error)
                            else -> throw error
                        }
                    }.collect { dispatch(TodoAction.CacheChanged(it)) }
                }
            }
        }
        dispatch(TodoAction.Load)
        viewModelScope.launch {
            // Подгружаем с бэкенда только после чтения кэша; ожидание не блокирует экран.
            state.first { it is TodoState.Ready }
            try {
                repository.refreshFromBackend()
            } catch (error: IOException) {
                logError(error)
            } catch (error: SecurityException) {
                logError(error)
            }
        }
    }

    fun dispatch(action: TodoAction) = store.dispatch(action)

    class Factory(
        private val repository: TodoRepository,
        private val service: TodoService,
        private val logError: (Exception) -> Unit
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass == TodoViewModel::class.java)
            @Suppress("UNCHECKED_CAST")
            return TodoViewModel(repository, service, logError) as T
        }
    }
}
