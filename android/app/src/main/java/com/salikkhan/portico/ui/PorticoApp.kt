package com.salikkhan.portico.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import com.salikkhan.portico.AppModel
import com.salikkhan.portico.AppPhase
import com.salikkhan.portico.AppTab
import com.salikkhan.portico.ui.components.CaptchaDialog
import com.salikkhan.portico.ui.screens.AttendanceDailyScreen
import com.salikkhan.portico.ui.screens.AttendanceDetailScreen
import com.salikkhan.portico.ui.screens.AttendanceScreen
import com.salikkhan.portico.ui.screens.AwardsScreen
import com.salikkhan.portico.ui.screens.CoursesForExamScreen
import com.salikkhan.portico.ui.screens.FeesScreen
import com.salikkhan.portico.ui.screens.HomeScreen
import com.salikkhan.portico.ui.screens.LoginScreen
import com.salikkhan.portico.ui.screens.ProfileScreen
import com.salikkhan.portico.ui.screens.ReceiptDetailScreen
import com.salikkhan.portico.ui.screens.RegistrationScreen
import com.salikkhan.portico.ui.screens.ResultsCourseDetailScreen
import com.salikkhan.portico.ui.screens.ResultsScreen
import com.salikkhan.portico.ui.screens.ServiceDetailScreen
import com.salikkhan.portico.ui.screens.ServicesScreen
import com.salikkhan.portico.data.UpdateUiState
import com.salikkhan.portico.ui.screens.canRequestInstalls
import com.salikkhan.portico.ui.screens.launchInstaller
import com.salikkhan.portico.ui.screens.SettingsScreen
import com.salikkhan.portico.ui.screens.UpdateAvailableDialog
import com.salikkhan.portico.ui.screens.UpdatesScreen

/** Services opened from a page's own links are not all in the catalog. */
private val serviceRegistry = mutableMapOf<String, com.salikkhan.portico.data.ServiceItem>()

private fun registerService(item: com.salikkhan.portico.data.ServiceItem): String {
    val key = Integer.toHexString(item.resolvedRoute.hashCode())
    serviceRegistry[key] = item
    return key
}

private data class TopTab(
    val tab: AppTab,
    val route: String,
    val label: String,
    val icon: ImageVector,
)

private val topTabs = listOf(
    TopTab(AppTab.Home, "home", "Home", Icons.Filled.Home),
    TopTab(AppTab.Attendance, "attendance", "Attendance", Icons.Filled.CalendarMonth),
    TopTab(AppTab.Results, "results", "Results", Icons.Filled.BarChart),
    TopTab(AppTab.Services, "services", "Services", Icons.Filled.Apps),
    TopTab(AppTab.Profile, "profile", "Profile", Icons.Filled.Person),
)

@Composable
fun PorticoApp(model: AppModel, autoStart: Boolean = true) {
    LaunchedEffect(autoStart) { if (autoStart) model.beginStart() }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(model.message) {
        val message = model.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(
            message = message.message,
            withDismissAction = true,
            duration = SnackbarDuration.Long,
        )
        model.dismissMessage()
    }

    Box(Modifier.fillMaxSize()) {
        when (model.phase) {
            AppPhase.Starting -> SplashScreen()
            AppPhase.SignedOut -> LoginScreen(model)
            AppPhase.SignedIn -> SignedInApp(model)
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    bottom = if (model.phase == AppPhase.SignedIn) 78.dp else 16.dp,
                ),
        )
    }

    if (model.phase == AppPhase.SignedIn) {
        CaptchaDialog(model)
    }

    // The prompt also belongs on the sign-in screen: an update matters before
    // sign-in, not only after it.
    if (model.phase != AppPhase.SignedIn) {
        UpdateAvailableDialog(model = model) { info ->
            model.hideUpdateDialog()
            model.requestUpdateDownload(info)
        }
        val context = androidx.compose.ui.platform.LocalContext.current
        var launched by remember { mutableStateOf<Set<String>>(emptySet()) }
        LaunchedEffect(model.updateState) {
            val ready = model.updateState as? UpdateUiState.ReadyToInstall
            if (ready != null && ready.file.absolutePath !in launched && canRequestInstalls(context)) {
                launched = launched + ready.file.absolutePath
                launchInstaller(context, ready.file)
            }
        }
    }
}

@Composable
private fun SplashScreen() {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(24.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.School,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(44.dp),
                )
            }
            androidx.compose.foundation.layout.Spacer(Modifier.size(18.dp))
            Text(
                "Portico",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            androidx.compose.foundation.layout.Spacer(Modifier.size(20.dp))
            CircularProgressIndicator()
        }
    }
}

@Composable
private fun SignedInApp(model: AppModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route
    val showBottomBar = topTabs.any { it.route == route }

    LaunchedEffect(route) {
        topTabs.firstOrNull { it.route == route }?.let { model.selectedTab = it.tab }
    }

    Scaffold(
        containerColor = com.salikkhan.portico.ui.theme.Stage.colors.canvas,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = com.salikkhan.portico.ui.theme.Stage.colors.surface,
                    tonalElevation = 0.dp,
                ) {
                    for (tab in topTabs) {
                        val selected = route == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navController.navigateTopLevel(tab.route) },
                            icon = {
                                Icon(
                                    tab.icon,
                                    contentDescription = tab.label,
                                    tint = if (selected) {
                                        com.salikkhan.portico.ui.theme.Stage.colors.accent
                                    } else {
                                        com.salikkhan.portico.ui.theme.Stage.colors.icon
                                    },
                                )
                            },
                            label = {
                                Text(
                                    tab.label,
                                    style = com.salikkhan.portico.ui.theme.Stage.type.caption,
                                    color = if (selected) {
                                        com.salikkhan.portico.ui.theme.Stage.colors.accentText
                                    } else {
                                        com.salikkhan.portico.ui.theme.Stage.colors.text
                                    },
                                )
                            },
                            colors = androidx.compose.material3.NavigationBarItemDefaults.colors(
                                indicatorColor = com.salikkhan.portico.ui.theme.Stage.colors.accentSoft,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            composable("home") {
                HomeScreen(
                    model = model,
                    onOpenAttendance = { navController.navigateTopLevel("attendance") },
                    onOpenResults = { navController.navigateTopLevel("results") },
                    onOpenFees = { navController.navigate("fees") },
                    onOpenServices = { navController.navigateTopLevel("services") },
                )
            }
            composable("attendance") {
                AttendanceScreen(
                    model = model,
                    onOpenCourse = { courseId ->
                        navController.navigate("attendance/${Uri.encode(courseId)}")
                    },
                )
            }
            composable("attendance/{courseId}") { entry ->
                val courseId = entry.arguments?.getString("courseId").orEmpty().let(Uri::decode)
                AttendanceDetailScreen(
                    model = model,
                    courseId = courseId,
                    onBack = { navController.popBackStack() },
                    onOpenMonth = { id, month ->
                        navController.navigate("attendance/${Uri.encode(id)}/month/${Uri.encode(month)}")
                    },
                )
            }
            composable("attendance/{courseId}/month/{month}") { entry ->
                val courseId = entry.arguments?.getString("courseId").orEmpty().let(Uri::decode)
                val month = entry.arguments?.getString("month").orEmpty().let(Uri::decode)
                AttendanceDailyScreen(
                    model = model,
                    courseId = courseId,
                    monthShort = month,
                    onBack = { navController.popBackStack() },
                )
            }
            composable("results") {
                ResultsScreen(
                    model = model,
                    onOpenCourse = { semester, code ->
                        navController.navigate("results/course/$semester/${Uri.encode(code)}")
                    },
                )
            }
            composable("results/course/{semester}/{code}") { entry ->
                val semester = entry.arguments?.getString("semester")?.toIntOrNull() ?: 0
                val code = entry.arguments?.getString("code").orEmpty().let(Uri::decode)
                ResultsCourseDetailScreen(
                    model = model,
                    semesterNumber = semester,
                    courseCode = code,
                    onBack = { navController.popBackStack() },
                )
            }
            composable("services") {
                ServicesScreen(
                    model = model,
                    onOpenAttendance = { navController.navigateTopLevel("attendance") },
                    onOpenResults = { navController.navigateTopLevel("results") },
                    onOpenFees = { navController.navigate("fees") },
                    onOpenRegistration = { navController.navigate("registration") },
                    onOpenProfile = { navController.navigateTopLevel("profile") },
                    onOpenAwards = { navController.navigate("awards") },
                    onOpenCoursesForExam = { navController.navigate("courses-exam") },
                    onOpenService = { item ->
                        navController.navigate("service/${registerService(item)}")
                    },
                )
            }
            composable("service/{key}") { entry ->
                val key = entry.arguments?.getString("key").orEmpty()
                val item = serviceRegistry[key]
                if (item != null) {
                    ServiceDetailScreen(
                        model = model,
                        item = item,
                        onBack = { navController.popBackStack() },
                        onOpenService = { next ->
                            navController.navigate("service/${registerService(next)}")
                        },
                    )
                }
            }
            composable("profile") {
                ProfileScreen(
                    model = model,
                    onOpenSettings = { navController.navigate("settings") },
                    onOpenFees = { navController.navigate("fees") },
                    onOpenResults = { navController.navigateTopLevel("results") },
                    onOpenRegistration = { navController.navigate("registration") },
                )
            }
            composable("fees") {
                FeesScreen(
                    model = model,
                    onOpenReceipt = { number -> navController.navigate("fees/receipt/${Uri.encode(number)}") },
                    onBack = { navController.popBackStack() },
                )
            }
            composable("fees/receipt/{receiptNumber}") { entry ->
                val number = entry.arguments?.getString("receiptNumber").orEmpty().let(Uri::decode)
                ReceiptDetailScreen(
                    model = model,
                    receiptNumber = number,
                    onBack = { navController.popBackStack() },
                )
            }
            composable("registration") {
                RegistrationScreen(model = model, onBack = { navController.popBackStack() })
            }
            composable("settings") {
                SettingsScreen(
                    model = model,
                    onBack = { navController.popBackStack() },
                    onOpenUpdates = { navController.navigate("updates") },
                )
            }
            composable("updates") {
                UpdatesScreen(model = model, onBack = { navController.popBackStack() })
            }
            composable("awards") {
                AwardsScreen(model = model, onBack = { navController.popBackStack() })
            }
            composable("courses-exam") {
                CoursesForExamScreen(model = model, onBack = { navController.popBackStack() })
            }
        }
    }
    UpdateAvailableDialog(model = model) { info ->
        model.hideUpdateDialog()
        navController.navigate("updates")
        model.requestUpdateDownload(info)
    }
}

private fun NavHostController.navigateTopLevel(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
