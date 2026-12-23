package ru.potanina.todos.data.room

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
internal interface TodoDao {
    @Query("SELECT * FROM todos ORDER BY rowid")
    fun observeAll(): Flow<List<TodoEntity>>

    @Query("SELECT * FROM todos ORDER BY rowid")
    suspend fun readAll(): List<TodoEntity>

    @Query("SELECT * FROM todos WHERE uid = :uid")
    suspend fun find(uid: String): TodoEntity?

    @Upsert
    suspend fun save(item: TodoEntity)

    @Upsert
    suspend fun saveAll(items: List<TodoEntity>)

    @Query("DELETE FROM todos WHERE uid = :uid")
    suspend fun delete(uid: String)

    @Query("DELETE FROM todos WHERE deadline_millis <= :nowMillis")
    suspend fun deleteExpired(nowMillis: Long)

    @Query("DELETE FROM todos")
    suspend fun deleteAll()
}
