package com.example.mailbot.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.example.mailbot.ui.screens.home.HomeScreen
import com.example.mailbot.ui.screens.onboarding.OnboardingScreen
import com.example.mailbot.ui.screens.review.ReviewQueueScreen
import com.example.mailbot.ui.screens.settings.SettingsScreen

object Routes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val REVIEW_QUEUE = "review/{category}"
    const val SETTINGS = "settings"
    const val ACTIVITY_LOG = "activity_log"

    fun reviewQueue(category: String) = "review/$category"
}

@Composable
fun MailBotNavGraph(
    navController: NavHostController,
    isSignedIn: Boolean,
    onSignInClick: () -> Unit,
) {
    // React to auth state changes — navigate when sign-in/sign-out happens.
    // startDestination is only evaluated on first composition, so we use
    // LaunchedEffect to handle subsequent auth state transitions.
    LaunchedEffect(isSignedIn) {
        val currentRoute = navController.currentDestination?.route
        if (isSignedIn && currentRoute == Routes.ONBOARDING) {
            navController.navigate(Routes.HOME) {
                popUpTo(Routes.ONBOARDING) { inclusive = true }
            }
        } else if (!isSignedIn && currentRoute != Routes.ONBOARDING) {
            navController.navigate(Routes.ONBOARDING) {
                popUpTo(0) { inclusive = true }
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = if (isSignedIn) Routes.HOME else Routes.ONBOARDING,
    ) {
        composable(Routes.ONBOARDING) {
            OnboardingScreen(
                onConnectGmail = onSignInClick,
                onConnectOutlook = { /* V1: Microsoft Graph */ },
            )
        }

        composable(Routes.HOME) {
            HomeScreen(
                onCategoryClick = { category ->
                    navController.navigate(Routes.reviewQueue(category))
                },
                onSettingsClick = {
                    navController.navigate(Routes.SETTINGS)
                },
            )
        }

        composable(Routes.REVIEW_QUEUE) { backStackEntry ->
            val category = backStackEntry.arguments?.getString("category") ?: "PROMOTION"
            ReviewQueueScreen(
                category = category,
                onBack = { navController.popBackStack() },
            )
        }

        composable(Routes.SETTINGS) {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onSignOut = {
                    // Navigation handled by LaunchedEffect when isSignedIn becomes false
                },
            )
        }
    }
}
