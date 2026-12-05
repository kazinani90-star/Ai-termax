package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.termux.TERMUX_PERMISSION_RUN_COMMAND
import com.example.ui.theme.BgMidnight
import com.example.ui.theme.SurfaceCard
import com.example.ui.viewmodel.MainViewModel

object Routes {
    const val DASHBOARD = "dashboard"
    const val UPLOAD = "upload"
    const val PROJECTS = "projects"
    const val ANALYZER = "analyzer"
    const val TERMINAL = "terminal"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
}

private data class NavDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
)

@Composable
fun MainAppScreen(
    viewModel: MainViewModel = viewModel()
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: Routes.DASHBOARD

    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val activeProject by viewModel.activeProject.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val termuxDiagnostics by viewModel.termuxDiagnostics.collectAsStateWithLifecycle()
    val uploadProgress by viewModel.uploadProgress.collectAsStateWithLifecycle()
    val workflowStage by viewModel.workflowStage.collectAsStateWithLifecycle()
    val isAnalyzing by viewModel.isAnalyzing.collectAsStateWithLifecycle()
    val analysisError by viewModel.analysisError.collectAsStateWithLifecycle()
    val terminalLines by viewModel.terminalLines.collectAsStateWithLifecycle()
    val commandHistory by viewModel.commandHistory.collectAsStateWithLifecycle()
    val isRunning by viewModel.isRunning.collectAsStateWithLifecycle()
    val pendingApproval by viewModel.pendingApproval.collectAsStateWithLifecycle()
    val isDiagnosingError by viewModel.isDiagnosingError.collectAsStateWithLifecycle()
    val latestErrorFix by viewModel.latestErrorFix.collectAsStateWithLifecycle()
    val errorDiagnosisMessage by viewModel.errorDiagnosisMessage.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    val termuxPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshTermuxStatus()
    }

    LaunchedEffect(bannerMessage) {
        val msg = bannerMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    val navigateSingleTop: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val primaryTabs = listOf(
        NavDestination(Routes.DASHBOARD, "Home", Icons.Default.Home),
        NavDestination(Routes.UPLOAD, "Upload", Icons.Default.CloudUpload),
        NavDestination(Routes.PROJECTS, "Projects", Icons.Default.FolderCopy),
        NavDestination(Routes.ANALYZER, "Analyzer", Icons.Default.AutoAwesome),
        NavDestination(Routes.TERMINAL, "Terminal", Icons.Default.Terminal)
    )

    val allRailTabs = primaryTabs + listOf(
        NavDestination(Routes.HISTORY, "History", Icons.Default.History),
        NavDestination(Routes.SETTINGS, "Settings", Icons.Default.Settings)
    )

    pendingApproval?.let { approval ->
        ApprovalSheetDialog(
            approval = approval,
            onApprove = {
                viewModel.confirmAndExecuteApproval()
                navigateSingleTop(Routes.TERMINAL)
            },
            onDismiss = { viewModel.dismissApproval() }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = BgMidnight,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = SurfaceCard,
                        modifier = Modifier.navigationBarsPadding()
                    ) {
                        primaryTabs.forEach { tab ->
                            NavigationBarItem(
                                selected = currentRoute == tab.route,
                                onClick = { navigateSingleTop(tab.route) },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(containerColor = SurfaceCard) {
                        allRailTabs.forEach { tab ->
                            NavigationRailItem(
                                selected = currentRoute == tab.route,
                                onClick = { navigateSingleTop(tab.route) },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = Routes.DASHBOARD,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(Routes.DASHBOARD) {
                        DashboardScreen(
                            activeProject = activeProject,
                            projectCount = projects.size,
                            historyCount = history.size,
                            termuxDiagnostics = termuxDiagnostics,
                            workflowStage = workflowStage,
                            isRunning = isRunning,
                            isAnalyzing = isAnalyzing,
                            onNavigateUpload = { navigateSingleTop(Routes.UPLOAD) },
                            onNavigateProjects = { navigateSingleTop(Routes.PROJECTS) },
                            onNavigateAnalyzer = { navigateSingleTop(Routes.ANALYZER) },
                            onNavigateTerminal = { navigateSingleTop(Routes.TERMINAL) },
                            onNavigateHistory = { navigateSingleTop(Routes.HISTORY) },
                            onNavigateSettings = { navigateSingleTop(Routes.SETTINGS) },
                            onRunActiveProject = {
                                activeProject?.let { viewModel.requestRunProject(it, includeSetup = true) }
                            },
                            onRequestTermuxPermission = {
                                termuxPermissionLauncher.launch(TERMUX_PERMISSION_RUN_COMMAND)
                            }
                        )
                    }

                    composable(Routes.UPLOAD) {
                        UploadScreen(
                            uploadProgress = uploadProgress,
                            activeProject = activeProject,
                            onImportFiles = { uris -> viewModel.importFiles(uris) },
                            onImportFolder = { uri -> viewModel.importFolder(uri) },
                            onOpenAnalyzer = { navigateSingleTop(Routes.ANALYZER) },
                            onRunProject = { project -> viewModel.requestRunProject(project, includeSetup = true) }
                        )
                    }

                    composable(Routes.PROJECTS) {
                        ProjectsScreen(
                            projects = projects,
                            onRunProject = { project -> viewModel.requestRunProject(project, includeSetup = true) },
                            onStopProject = { project -> viewModel.stopActiveProject(project) },
                            onReopenProject = { project ->
                                viewModel.selectProject(project.id)
                                navigateSingleTop(Routes.ANALYZER)
                            },
                            onDeleteProject = { project -> viewModel.deleteProject(project) },
                            onNavigateUpload = { navigateSingleTop(Routes.UPLOAD) }
                        )
                    }

                    composable(Routes.ANALYZER) {
                        AnalyzerScreen(
                            project = activeProject,
                            isAnalyzing = isAnalyzing,
                            analysisError = analysisError,
                            onReanalyze = { id -> viewModel.analyzeProject(id) },
                            onSaveCommands = { id, setup, run -> viewModel.updateProjectCommands(id, setup, run) },
                            onRunWithSetup = { project -> viewModel.requestRunProject(project, includeSetup = true) },
                            onRunDirect = { project -> viewModel.requestRunProject(project, includeSetup = false) },
                            onNavigateUpload = { navigateSingleTop(Routes.UPLOAD) }
                        )
                    }

                    composable(Routes.TERMINAL) {
                        TerminalScreen(
                            activeProject = activeProject,
                            terminalLines = terminalLines,
                            commandHistory = commandHistory,
                            isRunning = isRunning,
                            isDiagnosingError = isDiagnosingError,
                            latestErrorFix = latestErrorFix,
                            errorDiagnosisMessage = errorDiagnosisMessage,
                            onStopProcess = { viewModel.stopActiveProject() },
                            onRestartProcess = { viewModel.restartActiveProject() },
                            onClearTerminal = { viewModel.clearTerminal() },
                            onDiagnoseError = { viewModel.diagnoseLatestTerminalError() },
                            onApproveErrorFix = { fix -> viewModel.approveErrorFixAndRetry(fix) },
                            buildExportLogText = { viewModel.buildExportLogText() }
                        )
                    }

                    composable(Routes.HISTORY) {
                        HistoryScreen(
                            history = history,
                            onDiagnoseEntry = { entry ->
                                viewModel.diagnoseHistoryEntry(entry)
                                navigateSingleTop(Routes.TERMINAL)
                            },
                            onClearHistory = { viewModel.clearHistory() }
                        )
                    }

                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            settings = settings,
                            termuxDiagnostics = termuxDiagnostics,
                            onRefreshTermux = { viewModel.refreshTermuxStatus() },
                            onRequestTermuxPermission = {
                                termuxPermissionLauncher.launch(TERMUX_PERMISSION_RUN_COMMAND)
                            },
                            onOpenTermux = { viewModel.openTermuxApp() },
                            onDownloadTermux = { viewModel.openTermuxDownloadPage() },
                            onTimeoutChange = { viewModel.setTimeoutSeconds(it) },
                            onBackgroundExecChange = { viewModel.setBackgroundExecution(it) },
                            onAutoAnalyzeChange = { viewModel.setAutoAnalyzeOnUpload(it) },
                            onStrictSecurityChange = { viewModel.setStrictSecurityGuard(it) },
                            onAutoStageChange = { viewModel.setAutoStageInTermux(it) }
                        )
                    }
                }
            }
        }
    }
}
