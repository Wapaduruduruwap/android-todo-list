package ru.potanina.todos.data

import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import org.json.JSONException
import org.json.JSONObject
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import todo.model.TodoItem
import todo.serialization.json
import todo.serialization.parse
import java.io.IOException
import java.time.Clock
import java.util.UUID
import java.util.concurrent.TimeUnit

internal class BearerInterceptor(private val token: String) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response =
        chain.proceed(chain.request().newBuilder()
            .header("Authorization", "Bearer $token")
            .build())
}

internal fun todoApi(baseUrl: String, token: String): TodoApi = Retrofit.Builder()
    .baseUrl(baseUrl)
    .client(OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .followRedirects(false)
        .retryOnConnectionFailure(false)
        .addInterceptor(BearerInterceptor(token))
        .build())
    .addConverterFactory(GsonConverterFactory.create())
    .build()
    .create(TodoApi::class.java)

internal class RetrofitTodoBackend(
    private val api: TodoApi,
    private val deviceId: String,
    private val clock: Clock
) : TodoBackend {
    private val network = Mutex()
    private var revision: Long? = null
    private val known = mutableMapOf<String, StorageObject>()

    override suspend fun fetch(): List<TodoItem> = network.withLock {
        request { read().mapNotNull { it.toTodo() } }
    }

    override suspend fun save(item: TodoItem) = write { expected ->
        val id = item.uid.toString()
        val previous = known[id]
        val now = clock.instant().epochSecond
        val body = StorageObject(
            id, JsonParser.parseString(item.json.toString()),
            previous?.createdAt ?: now,
            maxOf(now, previous?.changedAt ?: now),
            deviceId
        )
        val response = if (previous == null) api.create(expected, body)
            else api.update(id, expected, body)
        val returned = response.item?.takeIf { it.id.equals(id, ignoreCase = true) }
            ?: throw IOException("Некорректный объект в ответе сервера")
        revision = response.revision.checkedRevision()
        known[id] = returned
    }

    override suspend fun delete(uid: UUID) = write { expected ->
        val id = uid.toString()
        if (id in known) {
            revision = api.delete(id, expected).revision.checkedRevision()
            known.remove(id)
        }
    }

    private suspend fun write(operation: suspend (Long) -> Unit): Unit = network.withLock {
        request {
            if (revision == null) read()
            try {
                operation(checkNotNull(revision))
            } catch (error: HttpException) {
                val conflict = error.code() == 400 && error.response()?.errorBody()?.use {
                    try {
                        JSONObject(it.string()).optJSONArray("errors")?.let { errors ->
                            (0 until errors.length()).any { i -> errors.optString(i) == "unsynchronizedData" }
                        } == true
                    } catch (_: JSONException) {
                        false
                    }
                } == true
                if (!conflict) throw error
                // Сохраняем именно намерение пользователя, но пересчитываем метод и ревизию.
                read()
                operation(checkNotNull(revision))
            }
        }
    }

    private suspend fun read(): List<StorageObject> {
        val response = api.getAll()
        val list = response.objects ?: throw IOException("В ответе сервера нет списка дел")
        val version = response.revision.checkedRevision()
        known.clear()
        list.forEach { known[it.id.lowercase()] = it }
        revision = version
        return list
    }

    private suspend fun <T> request(block: suspend () -> T): T {
        try {
            return block()
        } catch (error: HttpException) {
            revision = null
            error.response()?.errorBody()?.close()
            throw IOException("Ошибка API: HTTP ${error.code()}")
        } catch (error: JsonParseException) {
            revision = null
            throw IOException("Некорректный JSON ответа")
        } catch (error: IOException) {
            revision = null
            throw error
        } catch (error: kotlinx.coroutines.CancellationException) {
            // Отменённый запрос мог успеть изменить данные на сервере.
            revision = null
            throw error
        }
    }

    private fun Long?.checkedRevision(): Long =
        this?.takeIf { it >= 0 } ?: throw IOException("В ответе сервера нет корректной ревизии")

    private fun StorageObject.toTodo(): TodoItem? = try {
        if (payload?.isJsonObject != true) null
        else TodoItem.parse(JSONObject(payload.toString()))?.takeIf {
            it.uid.toString().equals(id, ignoreCase = true)
        }
    } catch (_: JSONException) {
        null
    }
}
