package com.nxc.zooz

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.compose.rememberNavController
import com.nxc.zooz.core.theme.ZoozTheme
import com.nxc.zooz.navigation.ZoozNavGraph
import com.nxc.zooz.navigation.ZoozRoute
import com.nxc.zooz.splash.ZoozSplashScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

class MainActivity : ComponentActivity() {

    private val pendingRoute = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)

        val app = application as ZoozApp

        setContent {
            ZoozTheme {
                val navController = rememberNavController()

                var isReady by remember { mutableStateOf(false) }

                LaunchedEffect(Unit) {
                    val startTime = System.currentTimeMillis()
                    app.rootfsRepository.observeContainers().first()
                    val elapsed = System.currentTimeMillis() - startTime
                    val remaining = (900L - elapsed).coerceAtLeast(0L)
                    if (remaining > 0L) delay(remaining)
                    isReady = true
                }

                val currentPendingRoute by pendingRoute
                LaunchedEffect(isReady, currentPendingRoute) {
                    if (isReady && currentPendingRoute != null) {
                        currentPendingRoute?.let { route ->
                            navController.navigate(route) {
                                launchSingleTop = true
                            }
                            pendingRoute.value = null
                        }
                    }
                }

                Crossfade(
                    targetState = isReady,
                    animationSpec = tween(250),
                    label = "splash_to_home"
                ) { ready ->
                    if (!ready) {
                        ZoozSplashScreen()
                    } else {
                        Surface(modifier = Modifier.fillMaxSize()) {
                            ZoozNavGraph(
                                app = app,
                                navController = navController,
                                startDestination = ZoozRoute.Home.route
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val containerId = intent?.getStringExtra("extra_container_id")
        if (!containerId.isNullOrBlank()) {
            pendingRoute.value = ZoozRoute.Terminal.route(containerId)
        }
    }
}
