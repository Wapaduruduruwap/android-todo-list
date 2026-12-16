package todo.serialization

import org.json.JSONObject
import todo.model.Color
import todo.model.Importance
import todo.model.TodoItem
import java.time.Instant
import java.util.UUID

val TodoItem.json: JSONObject
    get() = JSONObject().apply {
        put("uid", uid.toString())
        put("text", text)
        if (importance != Importance.NORMAL) put("importance", importance.name)
        if (color != Color.WHITE) {
            put("color", "#" + color.argb.toString(16).padStart(8, '0').uppercase())
        }
        deadline?.let { put("deadline", it.toEpochMilli()) }
        put("isDone", isDone)
    }

fun TodoItem.Companion.parse(json: JSONObject): TodoItem? {
    val rawUid = json.opt("uid") as? String ?: return null
    // При загрузке существующей задачи нельзя создавать новый идентификатор.
    val uid = try {
        UUID.fromString(rawUid).takeIf { it.toString().equals(rawUid, ignoreCase = true) }
            ?: return null
    } catch (_: IllegalArgumentException) {
        return null
    }

    val text = json.opt("text") as? String ?: return null
    if (text.isBlank()) return null

    val importance = if (json.has("importance")) {
        val name = json.opt("importance") as? String ?: return null
        Importance.entries.firstOrNull { it.name == name } ?: return null
    } else Importance.NORMAL

    val color = if (json.has("color")) {
        val hex = json.opt("color") as? String ?: return null
        if (!hex.matches(Regex("#[0-9a-fA-F]{8}"))) return null
        Color(hex.drop(1).toUIntOrNull(16) ?: return null)
    } else Color.WHITE

    val deadline = if (!json.has("deadline") || json.isNull("deadline")) {
        null
    } else {
        val raw = json.opt("deadline")
        val millis = when (raw) {
            is Int -> raw.toLong()
            is Long -> raw
            else -> return null
        }
        Instant.ofEpochMilli(millis)
    }

    val isDone = if (json.has("isDone")) {
        json.opt("isDone") as? Boolean ?: return null
    } else false

    return TodoItem(uid, text, importance, color, deadline, isDone)
}
