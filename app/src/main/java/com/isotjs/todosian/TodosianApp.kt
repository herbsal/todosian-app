package com.isotjs.todosian

import android.net.Uri
import androidx.core.net.toUri
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.isotjs.todosian.data.FileRepository
import com.isotjs.todosian.data.PreferencesManager
import com.isotjs.todosian.data.settings.AppSettingsRepository
import com.isotjs.todosian.ui.addtask.AddTaskScreen
import com.isotjs.todosian.ui.category.CategoryScreen
import com.isotjs.todosian.ui.dailyfocus.DailyFocusScreen
import com.isotjs.todosian.ui.home.HomeScreen
import com.isotjs.todosian.ui.onboarding.OnboardingScreen
import com.isotjs.todosian.ui.settings.SettingsScreen
import com.isotjs.todosian.ui.settings.VaultContentScreen
import com.isotjs.todosian.ui.weekreview.WeekReviewScreen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

@Composable
fun TodosianApp(
    fileRepository: FileRepository,
    appSettingsRepository: AppSettingsRepository,
    preferencesManager: PreferencesManager,
    addTaskSignal: StateFlow<AddTaskRequest>,
    initialAddTaskRequest: AddTaskRequest,
    editTaskSignal: StateFlow<EditTaskRequest?>,
    decideSignal: MutableStateFlow<EditTaskRequest?>,
    weekReviewSignal: MutableStateFlow<Boolean>,
) {
    val navController = rememberNavController()
    val addTaskRequest by addTaskSignal.collectAsStateWithLifecycle(initialValue = initialAddTaskRequest)
    val startDestination = remember(fileRepository, addTaskRequest) {
        val categoryUri = addTaskRequest.categoryUri
        when {
            fileRepository.getFolderUri() == null -> Routes.Onboarding
            addTaskRequest.tick > 0L && addTaskRequest.quick -> Routes.Home
            addTaskRequest.tick > 0L && categoryUri != null ->
                Routes.category(categoryUri.toUri(), addTodo = true, text = addTaskRequest.text)
            addTaskRequest.tick > 0L -> Routes.addTask(addTaskRequest.text)
            else -> Routes.Home
        }
    }

    val editRequest by editTaskSignal.collectAsStateWithLifecycle()
    LaunchedEffect(editRequest) {
        val request = editRequest ?: return@LaunchedEffect
        if (fileRepository.getFolderUri() != null) {
            navController.navigate(
                Routes.category(request.categoryUri.toUri(), editText = request.text, editLine = request.lineIndex),
            )
        }
    }

    val decideRequest by decideSignal.collectAsStateWithLifecycle()
    LaunchedEffect(decideRequest) {
        if (decideRequest != null && fileRepository.getFolderUri() != null && !navController.popBackStack(Routes.Home, inclusive = false)) {
            navController.navigate(Routes.Home) { launchSingleTop = true }
        }
    }

    val weekReviewRequested by weekReviewSignal.collectAsStateWithLifecycle()
    LaunchedEffect(weekReviewRequested) {
        if (weekReviewRequested && fileRepository.getFolderUri() != null) {
            navController.navigate(Routes.WeekReview) { launchSingleTop = true }
            weekReviewSignal.value = false
        }
    }
    // Set by the weekly review: the home screen opens the tab "Needs a decision".
    var showDecisions by remember { mutableStateOf(false) }

    LaunchedEffect(addTaskRequest) {
        val request = addTaskRequest
        if (request.tick > 0L && fileRepository.getFolderUri() != null) {
            val destination = navController.currentDestination?.route
            // Shared text always opens a fresh sheet, even if that screen is already showing.
            val shared = request.text != null
            when {
                // ⚡ Quick capture opens on the home screen.
                request.quick && destination != Routes.Home ->
                    navController.navigate(Routes.Home) {
                        popUpTo(Routes.Home) { inclusive = true }
                        launchSingleTop = true
                    }

                request.quick -> Unit

                request.categoryUri != null && (shared || destination != Routes.Category) ->
                    navController.navigate(
                        Routes.category(request.categoryUri.toUri(), addTodo = true, text = request.text),
                    ) { launchSingleTop = !shared }

                request.categoryUri == null && (shared || destination != Routes.AddTask) ->
                    navController.navigate(Routes.addTask(request.text)) { launchSingleTop = !shared }
            }
        }
    }

    val openVaultContent = { vault: Uri, path: String ->
        navController.navigate(Routes.vaultContent(vault, path)) { launchSingleTop = true }
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = Modifier,
        enterTransition = {
            slideInHorizontally(
                initialOffsetX = { it },
                animationSpec = tween(300),
            ) + fadeIn(animationSpec = tween(150))
        },
        exitTransition = {
            slideOutHorizontally(
                targetOffsetX = { -it / 4 },
                animationSpec = tween(300),
            ) + fadeOut(animationSpec = tween(150))
        },
        popEnterTransition = {
            slideInHorizontally(
                initialOffsetX = { -it / 4 },
                animationSpec = tween(300),
            ) + fadeIn(animationSpec = tween(150))
        },
        popExitTransition = {
            slideOutHorizontally(
                targetOffsetX = { it },
                animationSpec = tween(300),
            ) + fadeOut(animationSpec = tween(150))
        },
        // Predictive back gestures (swipe from edge) use these instead of popEnter/popExit.
        // Without them, the system's default scale-down "zoom out" animation plays, which
        // clashes with the app's slide-based motion language.
        predictivePopEnterTransition = { _ ->
            slideInHorizontally(
                initialOffsetX = { -it / 4 },
                animationSpec = tween(300),
            ) + fadeIn(animationSpec = tween(150))
        },
        predictivePopExitTransition = { _ ->
            slideOutHorizontally(
                targetOffsetX = { it },
                animationSpec = tween(300),
            ) + fadeOut(animationSpec = tween(150))
        },
    ) {
        composable(Routes.Onboarding) {
            OnboardingScreen(
                fileRepository = fileRepository,
                onFinished = {
                    navController.navigate(Routes.Home) {
                        popUpTo(Routes.Onboarding) { inclusive = true }
                    }
                },
            )
        }

        composable(Routes.Home) { backStackEntry ->
            val refreshSignal = backStackEntry.savedStateHandle
                .getStateFlow(KEY_REFRESH_HOME, 0L)
                .collectAsStateWithLifecycle()
                .value

            HomeScreen(
                fileRepository = fileRepository,
                appSettingsRepository = appSettingsRepository,
                preferencesManager = preferencesManager,
                onOpenCategory = { uri ->
                    navController.navigate(Routes.category(uri))
                },
                onOpenFilteredCategory = { uri, filter ->
                    navController.navigate(Routes.category(uri, filter = filter))
                },
                onOpenSettings = {
                    navController.navigate(Routes.Settings)
                },
                onHideCategory = { category -> category.vault?.let { openVaultContent(it, category.pathInVault) } },
                refreshSignal = refreshSignal,
                quickAddRequest = addTaskRequest.takeIf { it.quick },
                decideRequest = decideRequest,
                onDecideRequestTaken = { decideSignal.value = null },
                showDecisions = showDecisions,
                onDecisionsShown = { showDecisions = false },
                onOpenWeekReview = { navController.navigate(Routes.WeekReview) { launchSingleTop = true } },
                onRequireOnboarding = {
                    navController.navigate(Routes.Onboarding) {
                        popUpTo(Routes.Home) { inclusive = true }
                    }
                },
            )
        }

        composable(Routes.Settings) {
            SettingsScreen(
                fileRepository = fileRepository,
                appSettingsRepository = appSettingsRepository,
                preferencesManager = preferencesManager,
                onBack = {
                    navController.previousBackStackEntry?.savedStateHandle?.set(
                        KEY_REFRESH_HOME,
                        System.currentTimeMillis(),
                    )
                    navController.popBackStack()
                },
                onRequireOnboarding = {
                    navController.navigate(Routes.Onboarding) {
                        popUpTo(Routes.Home) { inclusive = true }
                    }
                },
            )
        }

        composable(
            route = Routes.Category,
            arguments = listOf(
                navArgument(Routes.ARG_CATEGORY_URI) {
                    type = NavType.StringType
                },
                navArgument(Routes.ARG_CATEGORY_ADD) {
                    type = NavType.BoolType
                    defaultValue = false
                },
                navArgument(Routes.ARG_TEXT) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument(Routes.ARG_EDIT_TEXT) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument(Routes.ARG_FILTER) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument(Routes.ARG_EDIT_LINE) {
                    type = NavType.IntType
                    defaultValue = -1
                },
            ),
        ) { backStackEntry ->
            val encoded = backStackEntry.arguments?.getString(Routes.ARG_CATEGORY_URI).orEmpty()
            val uri = encoded.toUri()
            val autoOpenAddTodo = backStackEntry.arguments?.getBoolean(Routes.ARG_CATEGORY_ADD) ?: false
            CategoryScreen(
                fileRepository = fileRepository,
                appSettingsRepository = appSettingsRepository,
                categoryUri = uri,
                autoOpenAddTodo = autoOpenAddTodo,
                initialAddText = backStackEntry.arguments?.getString(Routes.ARG_TEXT).orEmpty(),
                editTodoText = backStackEntry.arguments?.getString(Routes.ARG_EDIT_TEXT),
                editTodoLine = backStackEntry.arguments?.getInt(Routes.ARG_EDIT_LINE) ?: -1,
                initialFilter = backStackEntry.arguments?.getString(Routes.ARG_FILTER).orEmpty(),
                onHide = { fileRepository.notePlace(uri)?.let { (vault, path) -> openVaultContent(vault, path) } },
                onBack = {
                    navController.previousBackStackEntry?.savedStateHandle?.set(
                        KEY_REFRESH_HOME,
                        System.currentTimeMillis(),
                    )
                    navController.popBackStack()
                },
            )
        }

        composable(
            route = Routes.AddTask,
            arguments = listOf(
                navArgument(Routes.ARG_TEXT) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { backStackEntry ->
            val text = backStackEntry.arguments?.getString(Routes.ARG_TEXT)
            AddTaskScreen(
                fileRepository = fileRepository,
                onSelectCategory = { uri ->
                    navController.navigate(Routes.category(uri, addTodo = true, text = text))
                },
                onBack = {
                    navController.previousBackStackEntry?.savedStateHandle?.set(
                        KEY_REFRESH_HOME,
                        System.currentTimeMillis(),
                    )
                    navController.popBackStack()
                },
            )
        }

        composable(
            route = Routes.VaultContent,
            arguments = listOf(
                navArgument(Routes.ARG_VIEW_FOLDER) { type = NavType.StringType },
                navArgument(Routes.ARG_PATH) { type = NavType.StringType },
            ),
        ) { backStackEntry ->
            VaultContentScreen(
                folder = backStackEntry.arguments?.getString(Routes.ARG_VIEW_FOLDER).orEmpty().toUri(),
                fileRepository = fileRepository,
                onBack = { navController.popBackStack() },
                focus = backStackEntry.arguments?.getString(Routes.ARG_PATH),
            )
        }

        composable(Routes.WeekReview) {
            val settings by appSettingsRepository.settings.collectAsStateWithLifecycle(initialValue = appSettingsRepository.current)
            WeekReviewScreen(
                fileRepository = fileRepository,
                appSettingsRepository = appSettingsRepository,
                preferencesManager = preferencesManager,
                onBack = { navController.popBackStack() },
                onEditTask = { category, todo ->
                    navController.navigate(Routes.category(category.uri, editText = todo.text, editLine = todo.lineIndex))
                },
                onDecide = if (!settings.showDecisions || !settings.enableTasksPluginSupport) null else {
                    {
                        showDecisions = true
                        if (!navController.popBackStack(Routes.Home, inclusive = false)) navController.navigate(Routes.Home)
                    }
                },
            )
        }

        composable(Routes.DailyFocus) {
            DailyFocusScreen(
                fileRepository = fileRepository,
                appSettingsRepository = appSettingsRepository,
                onBack = { navController.popBackStack() },
                onOpenList = { uri -> navController.navigate(Routes.category(uri)) },
            )
        }

        composable(
            route = Routes.SavedView,
            arguments = listOf(
                navArgument(Routes.ARG_VIEW_FOLDER) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument(Routes.ARG_VIEW_NAME) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { backStackEntry ->
            DailyFocusScreen(
                fileRepository = fileRepository,
                appSettingsRepository = appSettingsRepository,
                onBack = { navController.popBackStack() },
                onOpenList = { uri -> navController.navigate(Routes.category(uri)) },
                viewFolder = backStackEntry.arguments?.getString(Routes.ARG_VIEW_FOLDER),
                viewName = backStackEntry.arguments?.getString(Routes.ARG_VIEW_NAME),
            )
        }
    }
}

private const val KEY_REFRESH_HOME = "refresh_home"

object Routes {
    const val Onboarding = "onboarding"
    const val Home = "home"
    const val Settings = "settings"
    const val DailyFocus = "daily_focus"
    const val WeekReview = "week_review"
    const val ARG_TEXT = "text"
    const val AddTask = "add_task?$ARG_TEXT={$ARG_TEXT}"

    const val ARG_CATEGORY_URI = "categoryUri"
    const val ARG_CATEGORY_ADD = "add"
    const val ARG_EDIT_TEXT = "edit"
    const val ARG_EDIT_LINE = "line"
    const val ARG_FILTER = "filter"
    const val Category = "category/{$ARG_CATEGORY_URI}?$ARG_CATEGORY_ADD={$ARG_CATEGORY_ADD}&$ARG_TEXT={$ARG_TEXT}" +
        "&$ARG_EDIT_TEXT={$ARG_EDIT_TEXT}&$ARG_EDIT_LINE={$ARG_EDIT_LINE}&$ARG_FILTER={$ARG_FILTER}"

    fun addTask(text: String? = null): String =
        if (text == null) "add_task" else "add_task?$ARG_TEXT=${Uri.encode(text)}"

    const val ARG_VIEW_FOLDER = "folder"
    const val ARG_VIEW_NAME = "name"
    const val SavedView = "view?$ARG_VIEW_FOLDER={$ARG_VIEW_FOLDER}&$ARG_VIEW_NAME={$ARG_VIEW_NAME}"

    const val ARG_PATH = "path"
    const val VaultContent = "vault_content?$ARG_VIEW_FOLDER={$ARG_VIEW_FOLDER}&$ARG_PATH={$ARG_PATH}"

    /** The notes shown of [vault], at the list [path]. */
    fun vaultContent(vault: Uri, path: String): String =
        "vault_content?$ARG_VIEW_FOLDER=${Uri.encode(vault.toString())}&$ARG_PATH=${Uri.encode(path)}"

    fun savedView(folder: String, name: String): String =
        "view?$ARG_VIEW_FOLDER=${Uri.encode(folder)}&$ARG_VIEW_NAME=${Uri.encode(name)}"

    fun category(
        uri: Uri,
        addTodo: Boolean = false,
        text: String? = null,
        editText: String? = null,
        editLine: Int = -1,
        filter: String = "",
    ): String =
        "category/${Uri.encode(uri.toString())}?$ARG_CATEGORY_ADD=$addTodo" +
            (text?.let { "&$ARG_TEXT=${Uri.encode(it)}" } ?: "") +
            (editText?.let { "&$ARG_EDIT_TEXT=${Uri.encode(it)}&$ARG_EDIT_LINE=$editLine" } ?: "") +
            (if (filter.isEmpty()) "" else "&$ARG_FILTER=${Uri.encode(filter)}")
}
