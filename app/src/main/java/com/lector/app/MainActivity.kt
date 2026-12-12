package com.lector.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.lector.app.dict.DictionaryScreen
import com.lector.app.discover.DiscoverScreen
import com.lector.app.library.LibraryScreen
import com.lector.app.progress.ProgressScreen
import com.lector.app.reader.ReaderScreen
import com.lector.app.ui.theme.LectorTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LectorTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    AppRoot()
                }
            }
        }
    }
}

private enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    LIBRARY("library", "Mis libros", Icons.AutoMirrored.Filled.LibraryBooks),
    DISCOVER("discover", "Buscar libros", Icons.Filled.Search),
    DICTIONARY("dictionary", "Diccionario", Icons.AutoMirrored.Filled.MenuBook),
    PROGRESS("progress", "Progreso", Icons.Filled.Insights),
}

@Composable
private fun AppRoot() {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showBars = Tab.entries.any { it.route == currentRoute }

    Scaffold(
        bottomBar = {
            if (showBars) {
                NavigationBar {
                    val dest = backStack?.destination
                    Tab.entries.forEach { tab ->
                        val selected = dest?.hierarchy?.any { it.route == tab.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, tab.label) },
                            label = { Text(tab.label, maxLines = 1) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Tab.LIBRARY.route,
        ) {
            composable(Tab.LIBRARY.route) {
                androidx.compose.foundation.layout.Box(Modifier.padding(padding)) {
                    LibraryScreen(onOpenBook = { navController.navigate("reader/$it") })
                }
            }
            composable(Tab.DISCOVER.route) {
                androidx.compose.foundation.layout.Box(Modifier.padding(padding)) {
                    DiscoverScreen(onOpenBook = { navController.navigate("reader/$it") })
                }
            }
            composable(Tab.DICTIONARY.route) {
                androidx.compose.foundation.layout.Box(Modifier.padding(padding)) { DictionaryScreen() }
            }
            composable(Tab.PROGRESS.route) {
                androidx.compose.foundation.layout.Box(Modifier.padding(padding)) { ProgressScreen() }
            }
            composable("reader/{bookId}") { entry ->
                val bookId = entry.arguments?.getString("bookId") ?: return@composable
                ReaderScreen(bookId = bookId, onBack = { navController.popBackStack() })
            }
        }
    }
}
