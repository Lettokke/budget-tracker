package com.lettokke.budgettracker

import android.Manifest
import android.app.Activity
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.common.api.ApiException
import com.lettokke.budgettracker.domain.model.TransactionItem
import com.lettokke.budgettracker.domain.model.TransactionType
import com.lettokke.budgettracker.notifications.ReminderScheduler
import com.lettokke.budgettracker.ui.BudgetViewModel
import com.lettokke.budgettracker.ui.UiEvent
import com.lettokke.budgettracker.ui.components.MonthlyBudgetDialog
import com.lettokke.budgettracker.ui.components.TransactionDialog
import com.lettokke.budgettracker.ui.screens.HistoryScreen
import com.lettokke.budgettracker.ui.screens.IncomeScreen
import com.lettokke.budgettracker.ui.screens.ReportsScreen
import com.lettokke.budgettracker.ui.screens.SettingsScreen
import com.lettokke.budgettracker.ui.screens.TodayScreen
import com.lettokke.budgettracker.ui.theme.BudgetTrackerTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

private enum class AppTab(val label: String, val icon: ImageVector) {
    TODAY("Today", Icons.Rounded.Today),
    HISTORY("History", Icons.Rounded.History),
    REPORTS("Reports", Icons.Rounded.BarChart),
    INCOME("Income", Icons.Rounded.AccountBalanceWallet),
    SETTINGS("Settings", Icons.Rounded.Settings)
}

class MainActivity : ComponentActivity() {
    private val viewModel: BudgetViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            BudgetTrackerTheme(darkTheme = uiState.settings.darkModeEnabled) {
                BudgetTrackerRoot(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun BudgetTrackerRoot(viewModel: BudgetViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var currentTab by remember { mutableStateOf(AppTab.TODAY) }
    var dialogType by remember { mutableStateOf<TransactionType?>(null) }
    var editingItem by remember { mutableStateOf<TransactionItem?>(null) }
    var deletingItem by remember { mutableStateOf<TransactionItem?>(null) }
    var showBudgetDialog by remember { mutableStateOf(false) }

    // Google Sign-In launcher — inspect result.data even on RESULT_CANCELED so real ApiException codes are surfaced
    val googleSignInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (data != null) {
            try {
                val account = GoogleSignIn.getSignedInAccountFromIntent(data)
                    .getResult(ApiException::class.java)
                val email = account.email
                if (!email.isNullOrBlank()) {
                    viewModel.onGoogleSignedIn(email)
                } else {
                    viewModel.onGoogleSignInFailed("No email returned by Google account")
                }
            } catch (e: ApiException) {
                val friendly = when (e.statusCode) {
                    10 -> "Code 10 (DEVELOPER_ERROR): Create an Android OAuth client in Google Cloud with package com.lettokke.budgettracker and SHA-1 1D:C0:15:64:EA:B6:25:2F:23:F2:9A:A9:6C:40:81:89:53:E9:8D:DE"
                    12500 -> "Code 12500 (SIGN_IN_FAILED): Enable Google Drive API, configure OAuth consent screen, and add your Gmail as a Test user"
                    12501 -> "Canceled by user (12501)"
                    7 -> "Network error (7) — check internet connection"
                    else -> "Code ${e.statusCode}: ${e.localizedMessage ?: "Google Sign-In failed"}"
                }
                viewModel.onGoogleSignInFailed(friendly)
            }
        } else if (result.resultCode == Activity.RESULT_CANCELED) {
            viewModel.onGoogleSignInFailed("Canceled (no details returned). If you didn't cancel, verify Google Cloud OAuth Android client package & SHA-1.")
        } else {
            viewModel.onGoogleSignInFailed("Sign-in failed (resultCode=${result.resultCode})")
        }
    }

    // Drive consent recovery launcher
    val driveConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.triggerSync(restoreOnlyLabel = false)
        }
    }

    // Notification permission launcher (requested ONLY when user enables 9 PM reminder)
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.setReminderEnabled(true)
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Notification permission denied. Reminder stays off.")
            }
        }
    }

    // CSV Export launcher (Storage Access Framework — no storage permission required)
    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val csv = viewModel.buildExportCsv()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(csv.toByteArray(Charsets.UTF_8))
                        }
                    }
                    snackbarHostState.showSnackbar("CSV exported successfully")
                } catch (e: Exception) {
                    snackbarHostState.showSnackbar("Export failed: ${e.message}")
                }
            }
        }
    }

    // CSV Import launcher (Storage Access Framework — no storage permission required)
    val importCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val text = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                            it.readText()
                        }.orEmpty()
                    }
                    viewModel.importCsv(text)
                } catch (e: Exception) {
                    snackbarHostState.showSnackbar("Import failed: ${e.message}")
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.Snackbar -> {
                    val res = snackbarHostState.showSnackbar(
                        message = event.message,
                        actionLabel = if (event.undoItemId != null) "Undo" else null,
                        duration = SnackbarDuration.Short
                    )
                    if (res == SnackbarResult.ActionPerformed && event.undoItemId != null) {
                        viewModel.undoDelete(event.undoItemId)
                    }
                }
                is UiEvent.LaunchConsent -> driveConsentLauncher.launch(event.intent)
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                AppTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { currentTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label, maxLines = 1) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (currentTab) {
                AppTab.TODAY -> TodayScreen(
                    today = uiState.today,
                    todayTotalPaise = uiState.todayTotalPaise,
                    todayExpenses = uiState.todayExpenses,
                    budgetSummary = uiState.currentMonthSummary,
                    onQuickAddClick = {
                        editingItem = null
                        dialogType = TransactionType.EXPENSE
                    },
                    onSetBudgetClick = { showBudgetDialog = true },
                    onEditItem = {
                        editingItem = it
                        dialogType = it.type
                    },
                    onDeleteItem = { deletingItem = it }
                )

                AppTab.HISTORY -> HistoryScreen(
                    transactions = uiState.transactions,
                    today = uiState.today,
                    onEditItem = {
                        editingItem = it
                        dialogType = it.type
                    },
                    onDeleteItem = { deletingItem = it }
                )

                AppTab.REPORTS -> ReportsScreen(
                    transactions = uiState.transactions,
                    selectedMonth = uiState.selectedMonth,
                    monthlyBudgetPaise = uiState.settings.monthlyBudgetPaise,
                    today = uiState.today,
                    onPreviousMonth = viewModel::selectPreviousMonth,
                    onNextMonth = viewModel::selectNextMonth
                )

                AppTab.INCOME -> IncomeScreen(
                    transactions = uiState.transactions,
                    selectedMonth = uiState.selectedMonth,
                    monthlyBudgetPaise = uiState.settings.monthlyBudgetPaise,
                    today = uiState.today,
                    onPreviousMonth = viewModel::selectPreviousMonth,
                    onNextMonth = viewModel::selectNextMonth,
                    onAddIncomeClick = {
                        editingItem = null
                        dialogType = TransactionType.INCOME
                    },
                    onEditItem = {
                        editingItem = it
                        dialogType = it.type
                    },
                    onDeleteItem = { deletingItem = it }
                )

                AppTab.SETTINGS -> SettingsScreen(
                    settings = uiState.settings,
                    syncMetadata = uiState.syncMetadata,
                    isSyncing = uiState.isSyncing,
                    onSetBudgetClick = { showBudgetDialog = true },
                    onSignInClick = {
                        googleSignInLauncher.launch(viewModel.driveBackupManager.getSignInClient().signInIntent)
                    },
                    onSignOutClick = viewModel::signOut,
                    onBackupNowClick = { viewModel.triggerSync(restoreOnlyLabel = false) },
                    onRestoreClick = { viewModel.triggerSync(restoreOnlyLabel = true) },
                    onExportCsvClick = {
                        exportCsvLauncher.launch("budget_tracker_${LocalDate.now()}.csv")
                    },
                    onImportCsvClick = {
                        importCsvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "application/csv", "text/plain"))
                    },
                    onReminderToggle = { enable ->
                        if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !ReminderScheduler.canPostNotifications(context)
                        ) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            viewModel.setReminderEnabled(enable)
                        }
                    },
                    onDarkModeToggle = viewModel::setDarkModeEnabled
                )
            }
        }
    }

    // Quick Add / Edit Dialog
    dialogType?.let { initialType ->
        TransactionDialog(
            initialType = initialType,
            editingItem = editingItem,
            defaultDate = uiState.today,
            onDismiss = {
                dialogType = null
                editingItem = null
            },
            onSave = { type, amountPaise, category, note, date ->
                val target = editingItem
                if (target != null) {
                    viewModel.updateTransaction(target.id, type, amountPaise, category, note, date)
                } else {
                    viewModel.addTransaction(type, amountPaise, category, note, date)
                }
                dialogType = null
                editingItem = null
            }
        )
    }

    // Monthly Budget Dialog
    if (showBudgetDialog) {
        MonthlyBudgetDialog(
            currentBudgetPaise = uiState.settings.monthlyBudgetPaise,
            onDismiss = { showBudgetDialog = false },
            onSave = { amountPaise ->
                viewModel.setMonthlyBudget(amountPaise)
                showBudgetDialog = false
            }
        )
    }

    // Delete Confirmation Dialog
    deletingItem?.let { item ->
        AlertDialog(
            onDismissRequest = { deletingItem = null },
            title = { Text("Delete entry?") },
            text = {
                Text("Remove ${item.category} entry? This deletion will also sync safely across devices.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteTransaction(item)
                        deletingItem = null
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingItem = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}
