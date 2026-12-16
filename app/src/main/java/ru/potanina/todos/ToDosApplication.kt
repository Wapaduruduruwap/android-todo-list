package ru.potanina.todos

import android.app.Application
import timber.log.Timber

class ToDosApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Timber.plant(Timber.DebugTree())
        Timber.tag("ToDos").i("Приложение запущено")
    }
}
