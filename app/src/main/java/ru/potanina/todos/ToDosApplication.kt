package ru.potanina.todos

import android.app.Application
import timber.log.Timber

class ToDosApplication : Application() {
    internal lateinit var graph: TodoGraph
        private set

    override fun onCreate() {
        super.onCreate()
        Timber.plant(Timber.DebugTree())
        graph = TodoGraph(filesDir)
        Timber.tag("ToDos").i("Приложение запущено")
    }
}
