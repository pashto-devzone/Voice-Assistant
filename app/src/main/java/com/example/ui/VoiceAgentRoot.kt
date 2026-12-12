package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.assistant.AssistantScreen
import com.example.ui.components.NavTabItem
import com.example.ui.components.VoiceAgentBottomBar
import com.example.ui.components.VoiceAgentNavRail
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.models.ModelsScreen
import com.example.ui.navigation.AboutRoute
import com.example.ui.navigation.AccessibilitySettingsRoute
import com.example.ui.navigation.AssistantRoute
import com.example.ui.navigation.LanguageVoiceSettingsRoute
import com.example.ui.navigation.ModelsRoute
import com.example.ui.navigation.OnboardingRoute
import com.example.ui.navigation.PerAppPermissionsRoute
import com.example.ui.navigation.PrivacyPolicyRoute
import com.example.ui.navigation.RoutinesRoute
import com.example.ui.navigation.SettingsRoute
import com.example.ui.navigation.StorageHardwareSettingsRoute
import com.example.ui.navigation.SubscriptionRoute
import com.example.ui.onboarding.OnboardingScreen
import com.example.ui.routines.RoutinesScreen
import com.example.ui.settings.AboutScreen
import com.example.ui.settings.AccessibilitySettingsScreen
import com.example.ui.settings.LanguageVoiceSettingsScreen
import com.example.ui.settings.PerAppPermissionsScreen
import com.example.ui.settings.PrivacyPolicyScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.StorageHardwareSettingsScreen
import com.example.ui.settings.SubscriptionScreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceAgentRoot(
    startOnOnboarding: Boolean,
    widthSizeClass: WindowWidthSizeClass
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val strings = LocalAppStrings.current

    val navItems = listOf(
        NavTabItem(
            id = "assistant",
            label = strings.navAssistant,
            selectedIcon = Icons.Filled.GraphicEq,
            unselectedIcon = Icons.Outlined.GraphicEq,
            testTag = "nav_tab_assistant"
        ),
        NavTabItem(
            id = "routines",
            label = strings.navRoutines,
            selectedIcon = Icons.Filled.Layers,
            unselectedIcon = Icons.Outlined.Layers,
            testTag = "nav_tab_routines"
        ),
        NavTabItem(
            id = "models",
            label = strings.navModels,
            selectedIcon = Icons.Filled.CloudDownload,
            unselectedIcon = Icons.Outlined.CloudDownload,
            testTag = "nav_tab_models"
        ),
        NavTabItem(
            id = "settings",
            label = strings.navSettings,
            selectedIcon = Icons.Filled.Settings,
            unselectedIcon = Icons.Outlined.Settings,
            testTag = "nav_tab_settings"
        )
    )

    val selectedTabId = when {
        currentDestination?.hasRoute<AssistantRoute>() == true -> "assistant"
        currentDestination?.hasRoute<RoutinesRoute>() == true -> "routines"
        currentDestination?.hasRoute<ModelsRoute>() == true -> "models"
        currentDestination?.hasRoute<SettingsRoute>() == true -> "settings"
        else -> null
    }

    val isTopLevelScreen = selectedTabId != null
    val useNavRail = widthSizeClass != WindowWidthSizeClass.Compact
    val startDestination: Any = if (startOnOnboarding) OnboardingRoute else AssistantRoute

    fun navigateTopLevel(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun onTabSelected(item: NavTabItem) {
        when (item.id) {
            "assistant" -> navigateTopLevel(AssistantRoute)
            "routines" -> navigateTopLevel(RoutinesRoute)
            "models" -> navigateTopLevel(ModelsRoute)
            "settings" -> navigateTopLevel(SettingsRoute)
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            if (isTopLevelScreen) {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = strings.onboardingTitle,
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            }
        },
        bottomBar = {
            if (isTopLevelScreen && !useNavRail) {
                VoiceAgentBottomBar(
                    items = navItems,
                    selectedId = selectedTabId ?: "assistant",
                    onSelect = ::onTabSelected
                )
            }
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (isTopLevelScreen && useNavRail) {
                VoiceAgentNavRail(
                    items = navItems,
                    selectedId = selectedTabId ?: "assistant",
                    onSelect = ::onTabSelected
                )
            }

            NavHost(
                navController = navController,
                startDestination = startDestination,
                modifier = Modifier.weight(1f)
            ) {
                composable<OnboardingRoute> {
                    OnboardingScreen(
                        onFinished = {
                            navController.navigate(AssistantRoute) {
                                popUpTo<OnboardingRoute> { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    )
                }

                composable<AssistantRoute> {
                    AssistantScreen(
                        onOpenModels = { navigateTopLevel(ModelsRoute) },
                        onOpenAccessibilitySettings = { navController.navigate(AccessibilitySettingsRoute) }
                    )
                }

                composable<RoutinesRoute> {
                    RoutinesScreen(
                        onOpenSubscription = { navController.navigate(SubscriptionRoute) }
                    )
                }

                composable<ModelsRoute> {
                    ModelsScreen()
                }

                composable<SettingsRoute> {
                    SettingsScreen(
                        onOpenLanguageVoice = { navController.navigate(LanguageVoiceSettingsRoute) },
                        onOpenAccessibility = { navController.navigate(AccessibilitySettingsRoute) },
                        onOpenStorageHardware = { navController.navigate(StorageHardwareSettingsRoute) },
                        onOpenSubscription = { navController.navigate(SubscriptionRoute) },
                        onOpenPrivacyPolicy = { navController.navigate(PrivacyPolicyRoute) },
                        onOpenAbout = { navController.navigate(AboutRoute) }
                    )
                }

                composable<LanguageVoiceSettingsRoute> {
                    LanguageVoiceSettingsScreen(onBack = { navController.popBackStack() })
                }

                composable<AccessibilitySettingsRoute> {
                    AccessibilitySettingsScreen(
                        onBack = { navController.popBackStack() },
                        onOpenPerAppPermissions = { navController.navigate(PerAppPermissionsRoute) }
                    )
                }

                composable<PerAppPermissionsRoute> {
                    PerAppPermissionsScreen(onBack = { navController.popBackStack() })
                }

                composable<StorageHardwareSettingsRoute> {
                    StorageHardwareSettingsScreen(
                        onBack = { navController.popBackStack() },
                        onReopenOnboarding = {
                            navController.navigate(OnboardingRoute) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    inclusive = true
                                }
                                launchSingleTop = true
                            }
                        }
                    )
                }

                composable<SubscriptionRoute> {
                    SubscriptionScreen(onBack = { navController.popBackStack() })
                }

                composable<PrivacyPolicyRoute> {
                    PrivacyPolicyScreen(onBack = { navController.popBackStack() })
                }

                composable<AboutRoute> {
                    AboutScreen(onBack = { navController.popBackStack() })
                }
            }
        }
    }
}

@Composable
fun VoiceAgentLoadingSplash() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator()
    }
}
