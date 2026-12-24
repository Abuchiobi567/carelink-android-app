package com.example.carelink.nav

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.carelink.CareLinkApplication
import com.example.carelink.data.auth.SESSION_EXPIRED_MESSAGE
import com.example.carelink.data.auth.signOutReason
import com.example.carelink.data.models.Roles
import com.example.carelink.ui.auth.LoginScreen
import com.example.carelink.ui.auth.LoginViewModel
import com.example.carelink.ui.auth.RegisterScreen
import com.example.carelink.ui.auth.RegisterViewModel
import com.example.carelink.ui.coordinator.AssignTaskScreen
import com.example.carelink.ui.coordinator.AssignTaskViewModel
import com.example.carelink.ui.coordinator.CoordinatorInboxScreen
import com.example.carelink.ui.coordinator.CoordinatorInboxViewModel
import com.example.carelink.ui.coordinator.TeamWorkloadScreen
import com.example.carelink.ui.coordinator.TeamWorkloadViewModel
import com.example.carelink.ui.resident.RequestDetailScreen
import com.example.carelink.ui.resident.RequestDetailViewModel
import com.example.carelink.ui.resident.ResidentHomeScreen
import com.example.carelink.ui.resident.ResidentHomeViewModel
import com.example.carelink.ui.resident.SubmitRequestScreen
import com.example.carelink.ui.resident.SubmitRequestViewModel
import com.example.carelink.ui.reviewer.ReviewDetailScreen
import com.example.carelink.ui.reviewer.ReviewDetailViewModel
import com.example.carelink.ui.reviewer.ReviewQueueScreen
import com.example.carelink.ui.reviewer.ReviewQueueViewModel
import com.example.carelink.ui.shared.AuditLogScreen
import com.example.carelink.ui.shared.AuditLogViewModel
import com.example.carelink.ui.shared.SettingsScreen
import com.example.carelink.ui.worker.CompleteVisitScreen
import com.example.carelink.ui.resident.UpdatesScreen
import com.example.carelink.ui.resident.UpdatesViewModel
import com.example.carelink.ui.worker.CompleteVisitViewModel
import com.example.carelink.ui.worker.MyVisitsScreen
import com.example.carelink.ui.worker.MyVisitsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AppNavigation(
    onThemeChanged: (Boolean?) -> Unit = {},
    onNotice: (String) -> Unit = {},
    navController: NavHostController = rememberNavController()
) {
    val app = LocalContext.current.applicationContext as CareLinkApplication
    val scope = rememberCoroutineScope()
    val endSession: (notice: String?) -> Unit = { notice ->
        scope.launch {
            withContext(Dispatchers.IO) { app.authRepository.signOut() }
            app.sessionManager.clearSession()
            navController.navigate(Routes.LOGIN) {
                popUpTo(0) { inclusive = true }
            }
            notice?.let(onNotice)
        }
    }
    val signOut: () -> Unit = { endSession(null) }
    // the startup check and the sign-in screens handle signed-out users themselves
    val inSignedInArea = {
        app.sessionManager.isLoggedIn() &&
            navController.currentDestination?.route !in setOf(Routes.STARTUP, Routes.LOGIN, Routes.REGISTER)
    }

    // G13: the server ended the session (refresh token expired or revoked)
    LaunchedEffect(Unit) {
        app.authRepository.sessionEnded.collect {
            if (inSignedInArea()) endSession(SESSION_EXPIRED_MESSAGE)
        }
    }
    // G13: a coordinator changed this user's role or removed them; checked
    // whenever the app comes back to the foreground
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (inSignedInArea()) scope.launch {
            val check = withContext(Dispatchers.IO) { app.authRepository.checkAccount() }
            val reason = signOutReason(app.sessionManager.getUserRole(), check)
            if (reason != null && inSignedInArea()) endSession(reason)
        }
    }

    // tab screens show the role's bottom bar; pushed screens (details, forms) don't
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val tabs = tabsForRole(app.sessionManager.getUserRole())
    val showTabs = tabs.any { it.route == currentRoute }

    // shared by the Updates screen and its badge; keyed so the next person to
    // sign in on this phone never sees the last one's updates
    val updates = viewModel(key = "updates-${app.sessionManager.getUserId()}") { UpdatesViewModel(app.repository) }
    val unseenUpdates by updates.unseen.collectAsStateWithLifecycle()
    val refreshBadge = {
        // the Updates screen loads its own list
        if (showTabs && currentRoute != Routes.UPDATES && tabs.any { it.route == Routes.UPDATES }) updates.refresh()
    }
    LaunchedEffect(currentRoute) { refreshBadge() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refreshBadge() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (showTabs) RoleBottomBar(tabs, currentRoute, badges = mapOf(Routes.UPDATES to unseenUpdates)) { tab ->
                navController.navigate(tab.route) {
                    popUpTo(tabs.first().route) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }
    ) { padding ->
    NavHost(navController = navController, startDestination = Routes.STARTUP, modifier = Modifier.padding(padding)) {

        // never trust the role cached on the phone: ask the server (or the
        // local user table) who is signed in and what their role is now
        composable(Routes.STARTUP) {
            StartupScreen()
            LaunchedEffect(Unit) {
                val user = withContext(Dispatchers.IO) { app.authRepository.restoreSession() }
                val destination = if (user == null) {
                    app.sessionManager.clearSession()
                    Routes.LOGIN
                } else {
                    app.sessionManager.saveSession(user)
                    homeRouteForRole(user.role)
                }
                navController.navigate(destination) {
                    popUpTo(Routes.STARTUP) { inclusive = true }
                }
            }
        }

        composable(Routes.LOGIN) {
            LoginScreen(
                viewModel = viewModel { LoginViewModel(app.authRepository) },
                sessionManager = app.sessionManager,
                onLoginSuccess = { role ->
                    navController.navigate(homeRouteForRole(role)) {
                        popUpTo(Routes.LOGIN) { inclusive = true }
                    }
                },
                onNavigateToRegister = { navController.navigate(Routes.REGISTER) }
            )
        }

        composable(Routes.REGISTER) {
            RegisterScreen(
                viewModel = viewModel { RegisterViewModel(app.authRepository) },
                sessionManager = app.sessionManager,
                onRegistered = {
                    navController.navigate(Routes.RESIDENT_HOME) {
                        popUpTo(Routes.LOGIN) { inclusive = true }
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.RESIDENT_HOME) {
            ResidentHomeScreen(
                viewModel = viewModel { ResidentHomeViewModel(app.repository) },
                onNewRequest = { navController.navigate(Routes.submitRequest(Routes.NEW_DRAFT)) },
                onOpenDraft = { id -> navController.navigate(Routes.submitRequest(id)) },
                onOpenRequestDetail = { id -> navController.navigate(Routes.requestDetail(id)) },
                userName = app.sessionManager.getUserName()
            )
        }

        composable(Routes.UPDATES) {
            UpdatesScreen(viewModel = updates, onOpenRequest = { id -> navController.navigate(Routes.requestDetail(id)) })
        }

        composable(
            route = Routes.SUBMIT_REQUEST,
            arguments = listOf(navArgument("requestId") { type = NavType.LongType })
        ) { backStackEntry ->
            val requestId = backStackEntry.arguments?.getLong("requestId") ?: -1L
            SubmitRequestScreen(
                viewModel = viewModel {
                    SubmitRequestViewModel(app.repository, requestId, app.sessionManager.currentActor())
                },
                onSubmitted = { navController.popBackStack() },
                onDeleted = { navController.popBackStack() },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Routes.REQUEST_DETAIL,
            arguments = listOf(navArgument("requestId") { type = NavType.LongType })
        ) { backStackEntry ->
            val requestId = backStackEntry.arguments?.getLong("requestId") ?: -1L
            RequestDetailScreen(
                viewModel = viewModel { RequestDetailViewModel(app.repository, requestId) },
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.COORDINATOR_INBOX) {
            CoordinatorInboxScreen(
                viewModel = viewModel { CoordinatorInboxViewModel(app.repository) },
                actor = app.sessionManager.currentActor(),
                onAssignSingle = { id -> navController.navigate(Routes.assignTask(id)) },
                onOpenDetail = { id -> navController.navigate(Routes.requestDetail(id)) },
                userName = app.sessionManager.getUserName()
            )
        }

        composable(
            route = Routes.ASSIGN_TASK,
            arguments = listOf(navArgument("requestId") { type = NavType.LongType })
        ) { backStackEntry ->
            val requestId = backStackEntry.arguments?.getLong("requestId") ?: -1L
            AssignTaskScreen(
                viewModel = viewModel {
                    AssignTaskViewModel(app.repository, requestId, app.sessionManager.currentActor())
                },
                onAssigned = { navController.popBackStack() },
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.MY_VISITS) {
            MyVisitsScreen(
                viewModel = viewModel { MyVisitsViewModel(app.repository) },
                onOpenVisit = { id -> navController.navigate(Routes.completeVisit(id)) },
                userName = app.sessionManager.getUserName()
            )
        }

        composable(
            route = Routes.COMPLETE_VISIT,
            arguments = listOf(navArgument("requestId") { type = NavType.LongType })
        ) { backStackEntry ->
            val requestId = backStackEntry.arguments?.getLong("requestId") ?: -1L
            CompleteVisitScreen(
                viewModel = viewModel {
                    CompleteVisitViewModel(app.repository, requestId, app.sessionManager.currentActor())
                },
                onCompleted = { navController.popBackStack() },
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.REVIEW_QUEUE) {
            ReviewQueueScreen(
                viewModel = viewModel { ReviewQueueViewModel(app.repository) },
                onOpenReview = { id -> navController.navigate(Routes.reviewDetail(id)) }
            )
        }

        composable(
            route = Routes.REVIEW_DETAIL,
            arguments = listOf(navArgument("requestId") { type = NavType.LongType })
        ) { backStackEntry ->
            val requestId = backStackEntry.arguments?.getLong("requestId") ?: -1L
            ReviewDetailScreen(
                viewModel = viewModel {
                    ReviewDetailViewModel(app.repository, requestId, app.sessionManager.currentActor())
                },
                onDecisionMade = { navController.popBackStack() },
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.TEAM) {
            TeamWorkloadScreen(viewModel = viewModel { TeamWorkloadViewModel(app.repository) })
        }

        composable(Routes.AUDIT_LOG) {
            AuditLogScreen(viewModel = viewModel { AuditLogViewModel(app.repository) })
        }

        composable(Routes.SETTINGS) {
            SettingsScreen(
                sessionManager = app.sessionManager,
                onThemeChanged = onThemeChanged,
                onSignOut = signOut
            )
        }
    }
    }
}

// where each role lands after sign-in
fun homeRouteForRole(role: String): String = when (role) {
    Roles.RESIDENT -> Routes.RESIDENT_HOME
    Roles.COORDINATOR -> Routes.COORDINATOR_INBOX
    Roles.WORKER -> Routes.MY_VISITS
    Roles.REVIEWER -> Routes.REVIEW_QUEUE
    else -> Routes.LOGIN
}

@Composable
private fun StartupScreen() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}
