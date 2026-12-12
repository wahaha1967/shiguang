package com.shiguang.study.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.shiguang.study.data.Rules
import com.shiguang.study.ui.screens.AiSettingsScreen
import com.shiguang.study.ui.screens.CalendarScreen
import com.shiguang.study.ui.screens.CaptureScreen
import com.shiguang.study.ui.screens.FocusScreen
import com.shiguang.study.ui.screens.HomeScreen
import com.shiguang.study.ui.screens.LibraryScreen
import com.shiguang.study.ui.screens.PetScreen
import com.shiguang.study.ui.screens.PracticeScreen
import com.shiguang.study.ui.screens.QuestionEditorScreen
import com.shiguang.study.ui.screens.ReviewScreen
import com.shiguang.study.ui.screens.SettingsScreen
import com.shiguang.study.ui.screens.StatsScreen
import com.shiguang.study.ui.screens.TrashScreen
import com.shiguang.study.ui.screens.VariationsScreen
import com.shiguang.study.ui.theme.ShiguangTheme

private enum class TopLevel(val route: String, val label: String, val icon: ImageVector) {
    HOME("home", "概览", Icons.Filled.Home),
    LIBRARY("library", "错题库", Icons.Filled.MenuBook),
    REVIEW("review", "复习", Icons.Filled.Autorenew),
    STATS("stats", "统计", Icons.Filled.BarChart),
    SETTINGS("settings", "我的", Icons.Filled.Settings),
}

@Composable
fun AppRoot(viewModel: StudyViewModel = viewModel()) {
    val state by viewModel.state.collectAsState()
    val ready by viewModel.ready.collectAsState()

    ShiguangTheme(darkTheme = state.prefs.theme == "night") {
        if (ready) {
            AppScaffold(viewModel)
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
    }
}

@Composable
private fun AppScaffold(viewModel: StudyViewModel) {
    val navController = rememberNavController()
    val snackbarHost = remember { SnackbarHostState() }
    val state by viewModel.state.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.notices.collect { notice ->
            snackbarHost.currentSnackbarData?.dismiss()
            snackbarHost.showSnackbar(notice.text)
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route
    val dueCount = Rules.dueQuestions(state).size

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHost) },
        bottomBar = {
            if (TopLevel.entries.any { it.route == route }) {
                NavigationBar {
                    TopLevel.entries.forEach { item ->
                        NavigationBarItem(
                            selected = route == item.route,
                            onClick = {
                                navController.navigate(item.route) {
                                    popUpTo(TopLevel.HOME.route) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                if (item == TopLevel.REVIEW && dueCount > 0) {
                                    BadgedBox(badge = { Badge { Text(dueCount.toString()) } }) {
                                        Icon(item.icon, contentDescription = item.label)
                                    }
                                } else {
                                    Icon(item.icon, contentDescription = item.label)
                                }
                            },
                            label = { Text(item.label) },
                        )
                    }
                }
            }
        },
    ) { inner ->
        NavHost(
            navController = navController,
            startDestination = TopLevel.HOME.route,
            modifier = Modifier.padding(inner),
        ) {
            composable("home") {
                HomeScreen(
                    viewModel = viewModel,
                    onOpen = { navController.navigate(it) },
                )
            }
            composable("library") {
                LibraryScreen(
                    viewModel = viewModel,
                    onEdit = { id -> navController.navigate("editor?id=$id") },
                    onCreate = { navController.navigate("editor") },
                    onCapture = { navController.navigate("capture") },
                    onVariations = { id -> navController.navigate("variations?source=$id") },
                    onOpenTrash = { navController.navigate("trash") },
                )
            }
            composable("review") {
                ReviewScreen(
                    viewModel = viewModel,
                    onPractice = { navController.navigate("practice") },
                )
            }
            composable("practice") {
                PracticeScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
            composable("stats") { StatsScreen(viewModel = viewModel) }
            composable("settings") {
                SettingsScreen(viewModel = viewModel, onOpen = { navController.navigate(it) })
            }
            composable(
                route = "editor?id={id}",
                arguments = listOf(
                    navArgument("id") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                ),
            ) { entry ->
                QuestionEditorScreen(
                    viewModel = viewModel,
                    questionId = entry.arguments?.getString("id"),
                    onReview = { navController.navigate(TopLevel.REVIEW.route) },
                    onDone = { navController.popBackStack() },
                )
            }
            composable("trash") {
                TrashScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
            composable("calendar") {
                CalendarScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
            composable("focus") {
                FocusScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
            composable("pet") {
                PetScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
            composable("capture") {
                CaptureScreen(
                    viewModel = viewModel,
                    onOpenSettings = { navController.navigate("ai") },
                    onBack = { navController.popBackStack() },
                )
            }
            composable(
                route = "variations?source={source}",
                arguments = listOf(
                    navArgument("source") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                ),
            ) { entry ->
                VariationsScreen(
                    viewModel = viewModel,
                    sourceId = entry.arguments?.getString("source"),
                    onOpenSettings = { navController.navigate("ai") },
                    onBack = { navController.popBackStack() },
                )
            }
            composable("ai") {
                AiSettingsScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
        }
    }
}
