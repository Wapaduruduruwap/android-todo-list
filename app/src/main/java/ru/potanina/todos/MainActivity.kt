package ru.potanina.todos

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import ru.potanina.todos.ui.ToDosNavHost
import ru.potanina.todos.ui.ToDosTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val store = (application as ToDosApplication).graph.store
        setContent {
            ToDosTheme {
                val state by store.state.collectAsState()
                ToDosNavHost(state = state, dispatch = store::dispatch)
            }
        }
    }
}
