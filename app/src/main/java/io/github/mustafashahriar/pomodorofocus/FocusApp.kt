package io.github.mustafashahriar.pomodorofocus

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.activity.compose.BackHandler
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Text
import kotlinx.coroutines.delay

@Composable
fun FocusTheme(themeMode: String, content: @Composable (Boolean, androidx.compose.material3.ColorScheme) -> Unit) {
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    val dark = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> systemDark
    }
    val colors = if (dark) {
        androidx.compose.material3.darkColorScheme(
            primary = Color(0xFFF07867),
            onPrimary = Color(0xFF21110F),
            secondary = Color(0xFF8AC1A5),
            tertiary = Color(0xFFE7B86A),
            background = Color(0xFF111312),
            surface = Color(0xFF1B1F1D),
            surfaceVariant = Color(0xFF262B28),
            onBackground = Color(0xFFF1F1EC),
            onSurface = Color(0xFFF1F1EC),
            onSurfaceVariant = Color(0xFFB7BDB8),
            outline = Color(0xFF39403B)
        )
    } else {
        androidx.compose.material3.lightColorScheme(
            primary = Color(0xFFD95649),
            onPrimary = Color.White,
            secondary = Color(0xFF47795F),
            tertiary = Color(0xFFB9822E),
            background = Color(0xFFF6F5F2),
            surface = Color(0xFFFFFEFC),
            surfaceVariant = Color(0xFFF0EEE9),
            onBackground = Color(0xFF262724),
            onSurface = Color(0xFF262724),
            onSurfaceVariant = Color(0xFF747771),
            outline = Color(0xFFDBD9D3)
        )
    }

    MaterialTheme(colorScheme = colors) {
        content(dark, colors)
    }
}

@Composable
fun FocusApp(model: FocusModel) {
    val snackbar = remember { SnackbarHostState() }
    val message = model.completionMessage
    BackHandler(enabled = model.fullscreenMode) {
        model.setFullscreen(false)
    }

    LaunchedEffect(model) {
        while (true) {
            model.tick()
            delay(250L)
        }
    }
    LaunchedEffect(message) {
        if (message != null) {
            snackbar.showSnackbar(message)
            model.clearCompletionMessage()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (!model.fullscreenMode) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp
                ) {
                    FocusTab.entries.forEach { tab ->
                        val selected = model.selectedTab == tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { model.selectedTab = tab },
                            icon = {
                                Text(
                                    text = tab.icon,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            label = {
                                Text(
                                    text = tab.title,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.11f),
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
            }
        }
    ) { padding ->
        AnimatedContent(
            targetState = model.selectedTab,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            transitionSpec = {
                (fadeIn() + slideInHorizontally { it / 14 }) togetherWith
                    (fadeOut() + slideOutHorizontally { -it / 14 })
            },
            label = "page transition"
        ) { tab ->
            when (tab) {
                FocusTab.FOCUS -> FocusScreen(model)
                FocusTab.TASKS -> TasksScreen(model)
                FocusTab.INSIGHTS -> InsightsScreen(model)
                FocusTab.SETTINGS -> SettingsScreen(model)
            }
        }
    }
}

@Composable
fun PageColumn(
    eyebrow: String,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(top = 22.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = eyebrow.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp
            )
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.7f).sp
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        content()
    }
}
