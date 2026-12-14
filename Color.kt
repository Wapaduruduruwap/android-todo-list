package todo.model

/** Цвет в формате ARGB, не зависящий от Android SDK. */
@JvmInline
value class Color(val argb: UInt) {
    companion object {
        val WHITE = Color(0xFFFFFFFFu)
    }
}
