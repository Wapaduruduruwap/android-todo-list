package ru.potanina.todos.data

import ru.potanina.todos.architecture.TodoAction
import ru.potanina.todos.architecture.TodoChange
import ru.potanina.todos.architecture.TodoEffect
import ru.potanina.todos.architecture.TodoService
import java.io.IOException

internal class RepositoryTodoService(
    private val repository: TodoRepository,
    private val logError: (Exception) -> Unit
) : TodoService {
    override suspend fun execute(effect: TodoEffect): TodoAction = try {
        when (effect) {
            is TodoEffect.Read -> TodoAction.Loaded(effect.requestId, repository.loadFromCache())
            is TodoEffect.Write -> {
                when (val change = effect.change) {
                    is TodoChange.Save -> repository.save(change.item)
                    is TodoChange.SetDone -> repository.setDone(change.id, change.done)
                    is TodoChange.Delete -> repository.delete(change.id)
                }
                TodoAction.Written(effect.requestId)
            }
        }
    } catch (error: IOException) {
        failed(effect, error)
    } catch (error: SecurityException) {
        failed(effect, error)
    }

    private fun failed(effect: TodoEffect, error: Exception): TodoAction {
        logError(error)
        return when (effect) {
            is TodoEffect.Read -> TodoAction.LoadFailed(effect.requestId)
            is TodoEffect.Write -> TodoAction.WriteFailed(effect.requestId)
        }
    }
}
