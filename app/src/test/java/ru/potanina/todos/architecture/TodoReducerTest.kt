package ru.potanina.todos.architecture

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import todo.model.Importance
import todo.model.TodoItem

class TodoReducerTest {
    private val original = TodoItem(text = "Учёба", importance = Importance.NORMAL)

    @Test
    fun toggleProducesWriteAndAppliesOnlyConfirmedSnapshot() {
        val initial = TodoState.Ready(1, listOf(original))
        val pending = reduceTodo(initial, TodoAction.Toggle(original.uid, true))

        assertEquals(TodoEffect.Write(2, TodoChange.SetDone(original.uid, true)), pending.effect)
        assertEquals(listOf(original), (pending.state as TodoState.Ready).items)

        val changed = original.copy(isDone = true)
        val refreshed = reduceTodo(pending.state, TodoAction.CacheChanged(listOf(changed)))
        val saved = reduceTodo(refreshed.state, TodoAction.Written(2))
        assertEquals(TodoState.Ready(2, listOf(changed)), saved.state)
        assertNull(saved.effect)
    }

    @Test
    fun failedWriteKeepsItemsAndReleasesNextWrite() {
        val initial = TodoState.Ready(1, listOf(original))
        val change = TodoChange.SetDone(original.uid, true)
        val pending = reduceTodo(initial, TodoAction.Toggle(original.uid, true)).state
        val failed = reduceTodo(pending, TodoAction.WriteFailed(2)).state as TodoState.Ready

        assertEquals(listOf(original), failed.items)
        assertEquals(WriteState.Failed(change), failed.write)
        assertEquals(TodoEffect.Write(3, change), reduceTodo(failed, TodoAction.Toggle(original.uid, true)).effect)
    }

    @Test
    fun deleteIsOnlyWrittenAfterConfirmation() {
        val initial = TodoState.Ready(1, listOf(original))
        val prompt = reduceTodo(initial, TodoAction.RequestDelete(original.uid))
        assertEquals(original.uid, (prompt.state as TodoState.Ready).deleteId)
        assertNull(prompt.effect)
        assertEquals(initial, reduceTodo(prompt.state, TodoAction.CancelDelete).state)

        val confirmed = reduceTodo(prompt.state, TodoAction.ConfirmDelete)
        assertEquals(TodoEffect.Write(2, TodoChange.Delete(original.uid)), confirmed.effect)
        assertNull((confirmed.state as TodoState.Ready).deleteId)
    }

    @Test
    fun obsoleteErrorDoesNotReplaceSuccessfulRetry() {
        val waiting = TodoState.Loading(2)
        val result = reduceTodo(waiting, TodoAction.Loaded(2, listOf(original))).state
        assertSame(result, reduceTodo(result, TodoAction.LoadFailed(1)).state)
    }

    @Test
    fun editorTokenIsReturnedOnlyOnSuccessfulWrite() {
        val item = original.copy(text = "Изменённое дело")
        val pending = reduceTodo(TodoState.Ready(1, listOf(original)), TodoAction.Save(item, "editor-a"))
        val stale = reduceTodo(pending.state, TodoAction.Written(1))
        assertSame(pending.state, stale.state)

        val refreshed = reduceTodo(pending.state, TodoAction.CacheChanged(listOf(item)))
        val result = reduceTodo(refreshed.state, TodoAction.Written(2))
        assertEquals(TodoState.Ready(2, listOf(item), write = WriteState.Saved("editor-a")), result.state)
    }

    @Test
    fun secondReadCompletesFirstAndOlderReplyIsIgnored() {
        runBlocking {
            data class Request(val id: Long, val response: CompletableDeferred<TodoAction.Loaded>)

            val requests = Channel<Request>(Channel.UNLIMITED)
            val bogus = TodoItem(text = "Старое состояние", importance = Importance.LOW)
            val service = TodoService { effect ->
                check(effect is TodoEffect.Read)
                val response = CompletableDeferred<TodoAction.Loaded>()
                requests.send(Request(effect.requestId, response))
                response.await()
            }
            withTimeout(5_000) {
                val store = TodoStore(service, this, ::reduceTodo)
                store.dispatch(TodoAction.Load)
                val first = requests.receive()
                store.dispatch(TodoAction.Load)
                val second = requests.receive()

                val latest = TodoAction.Loaded(second.id, listOf(original))
                val obsolete = TodoAction.Loaded(first.id, listOf(bogus))
                val naiveLastReplyWins = listOf(latest, obsolete).last().items
                assertEquals(listOf(bogus), naiveLastReplyWins)

                second.response.complete(latest)
                val newestState = store.state.first { it is TodoState.Ready && it.requestId == second.id }
                first.response.complete(obsolete)
                coroutineContext.job.children.toList().joinAll()
                assertEquals(TodoState.Ready(second.id, listOf(original)), newestState)
                assertSame(newestState, store.state.value)
            }
        }
    }
}
