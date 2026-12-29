package com.eridanus.assistant.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.eridanus.assistant.service.FloatingWindowService
import com.eridanus.assistant.ui.components.AppSession
import com.eridanus.assistant.ui.components.ImageLightboxDialog
import com.eridanus.assistant.ui.screens.CliWorkbenchScreen
import com.eridanus.assistant.ui.screens.ConfigCenterScreen
import com.eridanus.assistant.ui.screens.ConsoleHubScreen
import com.eridanus.assistant.ui.screens.DashboardScreen
import com.eridanus.assistant.ui.screens.DatabasesScreen
import com.eridanus.assistant.ui.screens.FunctionsScreen
import com.eridanus.assistant.ui.screens.LoginScreen
import com.eridanus.assistant.ui.screens.LogsScreen
import com.eridanus.assistant.ui.screens.MasterChatScreen
import com.eridanus.assistant.ui.screens.MfaceScreen
import com.eridanus.assistant.ui.screens.ModelsScreen
import com.eridanus.assistant.ui.screens.OpsScreen
import com.eridanus.assistant.ui.screens.PersonasScreen
import com.eridanus.assistant.ui.screens.QZoneScreen
import com.eridanus.assistant.ui.screens.SandboxScreen
import com.eridanus.assistant.ui.screens.SchedulesScreen
import com.eridanus.assistant.ui.screens.SecuritySetupScreen
import com.eridanus.assistant.ui.screens.SettingsScreen
import com.eridanus.assistant.ui.screens.UsersScreen
import com.eridanus.assistant.ui.screens.WebQQScreen
import com.eridanus.assistant.ui.theme.EridanusColorsCurrent
import com.eridanus.assistant.ui.theme.EridanusTheme

class MainActivity : ComponentActivity() {

    private lateinit var appSession: AppSession

    private val mediaProjectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            startFloatingService(result.resultCode, result.data!!)
        } else {
            Toast.makeText(this, "未授予截屏权限，仅启用悬浮球入口", Toast.LENGTH_SHORT).show()
            startFloatingService(0, null)
        }
    }

    private val overlayPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (checkOverlayPermission()) {
            requestMediaProjectionPermission()
        } else {
            Toast.makeText(this, "请授予悬浮窗权限以启用屏幕助理", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        appSession = AppSession(
            context = this,
            onRequestStartFloating = { requestStartFloatingFlow() },
            onRequestStopFloating = { stopFloatingService() }
        )

        setContent {
            EridanusTheme(themeMode = appSession.themeMode) {
                EridanusRootApp(session = appSession)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::appSession.isInitialized) {
            appSession.floatingRunning = appSession.config.isFloatingRunning
        }
    }

    private fun requestStartFloatingFlow() {
        if (!checkOverlayPermission()) {
            requestOverlayPermission()
        } else {
            requestMediaProjectionPermission()
        }
    }

    private fun checkOverlayPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(this)
        } else true
    }

    private fun requestOverlayPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                overlayPermissionLauncher.launch(intent)
            } catch (_: Exception) {
                Toast.makeText(this, "请前往系统设置手动开启悬浮窗权限", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun requestMediaProjectionPermission() {
        try {
            val mpManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            mediaProjectionLauncher.launch(mpManager.createScreenCaptureIntent())
        } catch (_: Exception) {
            startFloatingService(0, null)
        }
    }

    private fun startFloatingService(resultCode: Int, data: Intent?) {
        try {
            val intent = Intent(this, FloatingWindowService::class.java).apply {
                action = FloatingWindowService.ACTION_START
                if (resultCode != 0 && data != null) {
                    putExtra(FloatingWindowService.EXTRA_RESULT_CODE, resultCode)
                    putExtra(FloatingWindowService.EXTRA_RESULT_DATA, data)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
            appSession.config.isFloatingRunning = true
            appSession.floatingRunning = true
            appSession.showToast("悬浮球已启动，可切换到其他应用识屏")
            moveTaskToBack(true)
        } catch (e: Exception) {
            appSession.showToast("启动悬浮服务失败: ${e.message}")
        }
    }

    private fun stopFloatingService() {
        try {
            val intent = Intent(this, FloatingWindowService::class.java).apply {
                action = FloatingWindowService.ACTION_STOP
            }
            startService(intent)
            appSession.config.isFloatingRunning = false
            appSession.floatingRunning = false
            appSession.showToast("悬浮助理已停止")
        } catch (e: Exception) {
            appSession.showToast("停止失败: ${e.message}")
        }
    }
}

private data class BottomTab(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val PRIMARY_TABS = listOf(
    BottomTab("dashboard", "总览", Icons.Default.Dashboard),
    BottomTab("chat", "对话", Icons.Default.ChatBubble),
    BottomTab("webqq", "WebQQ", Icons.Default.Forum),
    BottomTab("cli", "CLI", Icons.Default.Terminal),
    BottomTab("hub", "控制台", Icons.Default.GridView)
)

@Composable
private fun EridanusRootApp(session: AppSession) {
    val c = EridanusColorsCurrent
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        session.verifyExistingSession()
    }

    LaunchedEffect(session.authenticated) {
        if (session.authenticated) {
            session.refreshBotIdentity()
        }
    }

    LaunchedEffect(session.snackbarMessage) {
        val msg = session.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        session.clearToast()
    }

    Box(modifier = Modifier.fillMaxSize().background(c.bg)) {
        when {
            !session.authChecked -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = c.ink)
                }
            }
            !session.authenticated -> {
                Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { pad ->
                    Box(modifier = Modifier.padding(pad)) {
                        LoginScreen(session = session)
                    }
                }
            }
            session.mustChangePassword -> {
                Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { pad ->
                    Box(modifier = Modifier.padding(pad)) {
                        SecuritySetupScreen(session = session)
                    }
                }
            }
            else -> {
                val navController = rememberNavController()
                val backStack by navController.currentBackStackEntryAsState()
                val currentRoute = backStack?.destination?.route ?: "dashboard"
                val showBottomBar = PRIMARY_TABS.any { it.route == currentRoute } && !session.hideBottomBar

                Scaffold(
                    modifier = Modifier.fillMaxSize().statusBarsPadding(),
                    containerColor = c.bg,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        if (showBottomBar) {
                            Column {
                                HorizontalDivider(color = c.border, thickness = 0.5.dp)
                                NavigationBar(
                                    containerColor = c.card,
                                    tonalElevation = 0.dp
                                ) {
                                    PRIMARY_TABS.forEach { tab ->
                                        val isWebQQ = tab.route == "webqq"
                                        val activeAccent = if (isWebQQ) c.qqSelf else c.ink
                                        val activeBg = if (isWebQQ) c.qqBlueSoft else c.tile
                                        NavigationBarItem(
                                            selected = currentRoute == tab.route,
                                            onClick = {
                                                session.hideBottomBar = false
                                                navController.navigate(tab.route) {
                                                    popUpTo(navController.graph.findStartDestination().id) {
                                                        saveState = true
                                                    }
                                                    launchSingleTop = true
                                                    restoreState = true
                                                }
                                            },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = activeAccent,
                                                selectedTextColor = activeAccent,
                                                indicatorColor = activeBg,
                                                unselectedIconColor = c.muted,
                                                unselectedTextColor = c.muted
                                            ),
                                            icon = {
                                                if (isWebQQ && session.webqqUnreadTotal > 0) {
                                                    BadgedBox(
                                                        badge = {
                                                            Badge(
                                                                containerColor = Color(0xFFFF4D4F),
                                                                contentColor = Color.White
                                                            ) {
                                                                Text(
                                                                    if (session.webqqUnreadTotal > 99) "99+" else "${session.webqqUnreadTotal}",
                                                                    fontSize = 9.sp
                                                                )
                                                            }
                                                        }
                                                    ) {
                                                        Icon(tab.icon, contentDescription = tab.label)
                                                    }
                                                } else {
                                                    Icon(tab.icon, contentDescription = tab.label)
                                                }
                                            },
                                            label = { Text(tab.label, fontSize = 11.sp) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    NavHost(
                        navController = navController,
                        startDestination = "dashboard",
                        modifier = Modifier.fillMaxSize().padding(innerPadding)
                    ) {
                        composable("dashboard") {
                            DashboardScreen(session = session, onNavigate = { navController.navigate(it) })
                        }
                        composable("chat") { MasterChatScreen(session = session) }
                        composable("webqq") { WebQQScreen(session = session) }
                        composable("cli") { CliWorkbenchScreen(session = session) }
                        composable("hub") {
                            ConsoleHubScreen(session = session, onNavigate = { navController.navigate(it) })
                        }
                        composable("config") { ConfigCenterScreen(session = session, onBack = { navController.popBackStack() }) }
                        composable("ops") { OpsScreen(session = session, onBack = { navController.popBackStack() }) }
                        composable("models") { ModelsScreen(session = session, onBack = { navController.popBackStack() }) }
                        composable("personas") { PersonasScreen(session = session, onBack = { navController.popBackStack() }) }
                        composable("functions") { FunctionsScreen(session = session, onBack = { navController.popBackStack() }) }
                        composable("sandbox") { SandboxScreen(session = session, onBack = { navController.popBackStack() }) }
                        composable("mface") { MfaceScreen(session = session, onBack = { navController.popBackStack() }) }
                        composable("logs") { LogsScreen(session = session, onBack = { navController.popBackStack() }) }
                        composable("databases") { DatabasesScreen(session = session, onBack = { navController.popBackStack() }) }
                        composable("users") { UsersScreen(session = session, onBack = { navController.popBackStack() }) }
                        composable("schedules") { SchedulesScreen(session = session, onBack = { navController.popBackStack() }) }
                        composable("qzone") { QZoneScreen(session = session, onBack = { navController.popBackStack() }) }
                        composable("settings") { SettingsScreen(session = session, onBack = { navController.popBackStack() }) }
                    }
                }
            }
        }

        // Global QQ-style pinch-to-zoom image viewer + lossless save to gallery
        session.lightboxPayload?.let { payload ->
            ImageLightboxDialog(
                payload = payload,
                apiClient = session.api,
                onDismiss = { session.closeImage() },
                onToast = { session.showToast(it) }
            )
        }
    }
}
