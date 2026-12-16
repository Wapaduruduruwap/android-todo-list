package ru.potanina.todos

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import ru.potanina.todos.data.SyncFailure
import ru.potanina.todos.ui.ToDosNavHost
import ru.potanina.todos.ui.ToDosTheme

class MainActivity : ComponentActivity() {
    private val model: TodoViewModel by viewModels { (application as ToDosApplication).graph.viewModelFactory }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            ToDosTheme {
                val state by model.state.collectAsStateWithLifecycle()
                val snackbars = remember { SnackbarHostState() }
                LaunchedEffect(model, snackbars) {
                    lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                        model.events.collect { event ->
                            snackbars.showSnackbar(when (event) {
                                SyncFailure.FETCH -> "Не удалось обновить данные. Показан локальный список."
                                SyncFailure.UPLOAD -> "Дело сохранено на устройстве, но не отправлено."
                                SyncFailure.DELETE -> "Дело удалено на устройстве, но не на сервере."
                            })
                        }
                    }
                }
                Box(Modifier.fillMaxSize()) {
                    ToDosNavHost(state = state, dispatch = model::dispatch)
                    SnackbarHost(
                        hostState = snackbars,
                        modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                            .padding(start = 16.dp, end = 16.dp, bottom = 84.dp)
                    )
                }
            }
        }
    }
}
