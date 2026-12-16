package ru.potanina.todos.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import ru.potanina.todos.architecture.TodoAction
import ru.potanina.todos.architecture.TodoChange
import ru.potanina.todos.architecture.TodoState
import ru.potanina.todos.architecture.WriteState
import java.util.UUID

private const val LIST = "list"
private const val EDIT = "edit?todoId={todoId}"
private const val COLOR_PICKER = "colorPicker/{initialColor}"
private const val COLOR_RESULT = "chosenColor"

@Composable
internal fun ToDosNavHost(state: TodoState, dispatch: (TodoAction) -> Unit) {
    val navController = rememberNavController()
    val observedState by rememberUpdatedState(state)

    fun openEditor(id: UUID?) {
        if (navController.currentDestination?.route != LIST) return
        val route = id?.let { "edit?todoId=$it" } ?: "edit"
        navController.navigate(route) { launchSingleTop = true }
    }

    NavHost(navController = navController, startDestination = LIST) {
        composable(LIST) {
            TodoListScreen(
                state = observedState,
                onAction = dispatch,
                onAdd = { openEditor(null) },
                onEdit = { openEditor(it) }
            )
        }
        composable(
            route = EDIT,
            arguments = listOf(navArgument("todoId") {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            })
        ) { entry ->
            val onBack: () -> Unit = { navController.popBackStack() }
            when (val screenState = observedState) {
                is TodoState.Loading -> EditorStatus("Загрузка", onBack) {
                    CircularProgressIndicator()
                }
                is TodoState.LoadFailed -> EditorStatus("Не удалось загрузить дело", onBack) {
                    TextButton(onClick = { dispatch(TodoAction.Load) }) { Text("Повторить") }
                }
                is TodoState.Ready -> {
                    // У каждого открытия редактора свой ключ для ответа сохранения.
                    val editorId = rememberSaveable { UUID.randomUUID().toString() }
                    val savedId = (screenState.write as? WriteState.Saved)?.editorId
                    val currentEntry by navController.currentBackStackEntryAsState()
                    LaunchedEffect(savedId, editorId, currentEntry) {
                        if (savedId == editorId && currentEntry == entry) {
                            navController.popBackStack()
                        }
                    }
                    val id = entry.arguments?.getString("todoId")
                    val existing = screenState.items.firstOrNull { it.uid.toString() == id }
                    if (id != null && existing == null) {
                        EditorStatus("Дело не найдено", onBack) {
                            Text("Это дело больше не доступно", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        var draft by rememberSaveable(stateSaver = TodoEditorDraft.Saver) {
                            mutableStateOf(TodoEditorDraft.from(existing))
                        }
                        val chosenColor by entry.savedStateHandle
                            .getStateFlow<Int?>(COLOR_RESULT, null).collectAsState()

                        LaunchedEffect(chosenColor) {
                            chosenColor?.let { color ->
                                draft = draft.copy(colorArgb = color, customColor = color, customSelected = true)
                                entry.savedStateHandle[COLOR_RESULT] = null as Int?
                            }
                        }
                        val failed = (screenState.write as? WriteState.Failed)?.change as? TodoChange.Save
                        TodoEditorScreen(
                            draft = draft,
                            onChange = { draft = it },
                            onBack = onBack,
                            onSave = {
                                if (draft.text.isNotBlank()) dispatch(TodoAction.Save(draft.toItem(), editorId))
                            },
                            onOpenColorPicker = { initialColor ->
                                if (navController.currentDestination?.route == EDIT) {
                                    navController.navigate("colorPicker/$initialColor") {
                                        launchSingleTop = true
                                    }
                                }
                            },
                            error = if (failed?.editorId == editorId) "Не удалось сохранить дело" else null,
                            canSave = screenState.write !is WriteState.Pending
                        )
                    }
                }
            }
        }
        composable(
            route = COLOR_PICKER,
            arguments = listOf(navArgument("initialColor") { type = NavType.IntType }),
            enterTransition = {
                slideInVertically(animationSpec = tween(360), initialOffsetY = { it }) +
                    fadeIn(animationSpec = tween(220))
            },
            exitTransition = {
                slideOutVertically(animationSpec = tween(280), targetOffsetY = { it }) +
                    fadeOut(animationSpec = tween(180))
            },
            popEnterTransition = {
                slideInVertically(animationSpec = tween(360), initialOffsetY = { it })
            },
            popExitTransition = {
                slideOutVertically(animationSpec = tween(300), targetOffsetY = { it }) +
                    fadeOut(animationSpec = tween(180))
            }
        ) { entry ->
            val initialColor = entry.arguments?.getInt("initialColor") ?: 0xFFFFFFFF.toInt()
            ColorPickerScreen(
                initialColor = initialColor,
                onCancel = { navController.popBackStack() },
                onConfirm = { selectedColor ->
                    navController.previousBackStackEntry?.savedStateHandle?.set(COLOR_RESULT, selectedColor)
                    navController.popBackStack()
                }
            )
        }
    }
}

@Composable
private fun EditorStatus(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Scaffold(topBar = { ScreenTopBar(title = title, onBack = onBack) }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) { content() }
        }
    }
}
