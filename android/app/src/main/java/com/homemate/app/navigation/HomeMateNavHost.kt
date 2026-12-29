package com.homemate.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.homemate.app.feature.auth.ui.AuthMode
import com.homemate.app.feature.auth.ui.WaitingScreen
import com.homemate.app.feature.notifications.Reminders
import com.homemate.app.feature.auth.ui.AuthScreen
import com.homemate.app.feature.auth.ui.RecoveryCodeScreen
import com.homemate.app.feature.auth.ui.SessionViewModel
import com.homemate.app.feature.auth.ui.WelcomeScreen
import kotlinx.serialization.Serializable

@Serializable
data object Welcome

@Serializable
data object Create

@Serializable
data object Join

@Serializable
data object ResetPin

/**
 * The saved session picks the screen group, so Back can never return to a
 * sign-in form after logging in, or to a signed-in page after logging out.
 */
@Composable
fun HomeMateNavHost(viewModel: SessionViewModel = hiltViewModel()) {
    val session by viewModel.session.collectAsStateWithLifecycle()
    val current = session
    val recoveryCode = current?.recoveryCode
    val pending by viewModel.pending.collectAsStateWithLifecycle()
    val logOutProblem by viewModel.logOutProblem.collectAsStateWithLifecycle()

    // Background checks run only while there is something to check.
    val context = LocalContext.current
    val active = current != null || pending != null
    LaunchedEffect(active) {
        if (active) Reminders.start(context) else Reminders.stop(context)
    }

    when {
        current == null -> pending?.let { WaitingScreen(it, viewModel::cancelJoin) }
            ?: SignedOutNavHost()
        recoveryCode != null -> RecoveryCodeScreen(recoveryCode, viewModel::recoveryCodeSaved)
        else -> MainScreen(
            current.familyName,
            viewModel::logOut,
            logOutProblem,
            viewModel::logOutProblemShown,
        )
    }
}

@Composable
private fun SignedOutNavHost() {
    val navController = rememberNavController()
    val back: () -> Unit = { navController.popBackStack() }

    NavHost(navController = navController, startDestination = Welcome) {
        composable<Welcome> {
            WelcomeScreen(
                onJoin = { navController.navigate(Join) { launchSingleTop = true } },
                onCreate = { navController.navigate(Create) { launchSingleTop = true } },
            )
        }
        composable<Create> { AuthScreen(AuthMode.CREATE, onBack = back) }
        composable<Join> {
            AuthScreen(
                AuthMode.JOIN,
                onBack = back,
                onForgotPin = { navController.navigate(ResetPin) { launchSingleTop = true } },
            )
        }
        composable<ResetPin> { AuthScreen(AuthMode.RESET_PIN, onBack = back) }
    }
}
