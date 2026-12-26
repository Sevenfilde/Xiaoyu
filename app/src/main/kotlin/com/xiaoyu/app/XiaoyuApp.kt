package com.xiaoyu.app

import android.net.Uri
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.xiaoyu.core.ui.components.FullScreenLoading
import com.xiaoyu.core.ui.theme.XiaoyuTheme
import com.xiaoyu.feature.auth.AuthRoute
import com.xiaoyu.feature.auth.AuthViewModel
import com.xiaoyu.feature.chat.ChatRoute
import com.xiaoyu.feature.chat.ChatViewModel
import com.xiaoyu.feature.home.ConnectionRoute
import com.xiaoyu.feature.home.ConnectionViewModel
import com.xiaoyu.feature.home.HomeRoute
import com.xiaoyu.feature.home.HomeViewModel
import com.xiaoyu.feature.home.NextcloudRoute
import com.xiaoyu.feature.home.NextcloudViewModel

private object Routes {
    const val HOME = "home"
    const val CONNECTION = "connection"
    const val NEXTCLOUD = "nextcloud"
    const val CHAT = "chat"
}

@Composable
fun XiaoyuApp(container: AppContainer) {
    XiaoyuTheme {
        val appViewModel: AppViewModel = viewModel(factory = AppViewModel.factory(container.authRepository))
        val sessionState by appViewModel.sessionState.collectAsStateWithLifecycle()

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            when (sessionState) {
                SessionState.Loading -> FullScreenLoading()
                SessionState.LoggedOut -> {
                    val authViewModel: AuthViewModel = viewModel(
                        factory = AuthViewModel.factory(container.authRepository),
                    )
                    AuthRoute(viewModel = authViewModel)
                }

                is SessionState.LoggedIn -> MainNavHost(container = container)
            }
        }
    }
}

@Composable
private fun MainNavHost(container: AppContainer) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = Routes.HOME,
    ) {
        composable(Routes.HOME) {
            val viewModel: HomeViewModel = viewModel(
                factory = HomeViewModel.factory(
                    authRepository = container.authRepository,
                    chatRepository = container.chatRepository,
                    connection = container.connectionManager,
                    nextcloudBackup = container.nextcloudBackup,
                ),
            )
            HomeRoute(
                viewModel = viewModel,
                onOpenChat = { conversationId ->
                    navController.navigate("${Routes.CHAT}/${Uri.encode(conversationId)}")
                },
                onOpenConnection = { navController.navigate(Routes.CONNECTION) },
                onOpenNextcloud = { navController.navigate(Routes.NEXTCLOUD) },
            )
        }

        composable(Routes.NEXTCLOUD) {
            val viewModel: NextcloudViewModel = viewModel(
                factory = NextcloudViewModel.factory(
                    authRepository = container.authRepository,
                    configRepository = container.nextcloudConfigRepository,
                    backup = container.nextcloudBackup,
                ),
            )
            NextcloudRoute(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
            )
        }

        composable(Routes.CONNECTION) {
            val viewModel: ConnectionViewModel = viewModel(
                factory = ConnectionViewModel.factory(
                    authRepository = container.authRepository,
                    configRepository = container.configRepository,
                    connection = container.connectionManager,
                ),
            )
            ConnectionRoute(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = "${Routes.CHAT}/{conversationId}",
            arguments = listOf(
                navArgument("conversationId") { type = NavType.StringType },
            ),
        ) { entry ->
            val rawId = entry.arguments?.getString("conversationId").orEmpty()
            val conversationId = Uri.decode(rawId)
            val viewModel: ChatViewModel = viewModel(
                key = "chat-$conversationId",
                factory = ChatViewModel.factory(
                    authRepository = container.authRepository,
                    chatRepository = container.chatRepository,
                    connection = container.connectionManager,
                    mediaStore = container.chatMediaStore,
                    conversationId = conversationId,
                ),
            )
            ChatRoute(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onOpenConnection = { navController.navigate(Routes.CONNECTION) },
            )
        }
    }
}
