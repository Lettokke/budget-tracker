package com.lettokke.budgettracker.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lettokke.budgettracker.BudgetTrackerApp
import com.lettokke.budgettracker.data.backup.BackupSyncOutcome
import com.lettokke.budgettracker.data.backup.BackupSyncScheduler
import com.lettokke.budgettracker.data.local.SyncMetadata
import com.lettokke.budgettracker.domain.logic.BudgetCalculator
import com.lettokke.budgettracker.domain.logic.CsvCodec
import com.lettokke.budgettracker.domain.model.BudgetSettings
import com.lettokke.budgettracker.domain.model.BudgetSummary
import com.lettokke.budgettracker.domain.model.TransactionItem
import com.lettokke.budgettracker.domain.model.TransactionType
import com.lettokke.budgettracker.notifications.ReminderScheduler
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

data class MainUiState(
    val today: LocalDate = LocalDate.now(),
    val selectedMonth: YearMonth = YearMonth.now(),
    val transactions: List<TransactionItem> = emptyList(),
    val todayExpenses: List<TransactionItem> = emptyList(),
    val todayTotalPaise: Long = 0L,
    val settings: BudgetSettings = BudgetSettings(),
    val currentMonthSummary: BudgetSummary = BudgetCalculator.summarizeMonth(
        emptyList(), YearMonth.now(), 0L, LocalDate.now()
    ),
    val syncMetadata: SyncMetadata = SyncMetadata(),
    val isSyncing: Boolean = false
)

sealed class UiEvent {
    data class Snackbar(val message: String, val undoItemId: String? = null) : UiEvent()
    data class LaunchConsent(val intent: Intent) : UiEvent()
}

class BudgetViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as BudgetTrackerApp
    private val repository = app.repository
    val driveBackupManager = app.driveBackupManager

    private val _selectedMonth = MutableStateFlow(YearMonth.now())
    private val _isSyncing = MutableStateFlow(false)

    private val _events = MutableSharedFlow<UiEvent>()
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    val uiState: StateFlow<MainUiState> = combine(
        repository.activeTransactionsFlow,
        repository.budgetSettingsFlow,
        repository.syncMetadataFlow,
        _selectedMonth,
        _isSyncing
    ) { items, settings, syncMeta, month, syncing ->
        val today = LocalDate.now()
        val currentMonth = YearMonth.from(today)
        MainUiState(
            today = today,
            selectedMonth = month,
            transactions = items,
            todayExpenses = BudgetCalculator.todayExpenses(items, today),
            todayTotalPaise = BudgetCalculator.todayTotalPaise(items, today),
            settings = settings,
            currentMonthSummary = BudgetCalculator.summarizeMonth(
                items = items,
                month = currentMonth,
                monthlyBudgetPaise = settings.monthlyBudgetPaise,
                today = today
            ),
            syncMetadata = syncMeta,
            isSyncing = syncing
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState()
    )

    init {
        viewModelScope.launch {
            val email = driveBackupManager.getSignedInEmail()
            repository.setSignedInEmail(email)
            if (email != null) {
                BackupSyncScheduler.ensurePeriodicSync(app)
            }
            val currentSettings = repository.getBudgetSettings()
            if (currentSettings.reminderEnabled) {
                ReminderScheduler.scheduleNext(app)
            }
        }
    }

    fun selectPreviousMonth() {
        _selectedMonth.value = _selectedMonth.value.minusMonths(1)
    }

    fun selectNextMonth() {
        _selectedMonth.value = _selectedMonth.value.plusMonths(1)
    }

    fun addTransaction(
        type: TransactionType,
        amountPaise: Long,
        category: String,
        note: String,
        date: LocalDate
    ) {
        viewModelScope.launch {
            repository.addTransaction(type, amountPaise, category, note, date)
            _events.emit(UiEvent.Snackbar(if (type == TransactionType.EXPENSE) "Expense saved" else "Income saved"))
        }
    }

    fun updateTransaction(
        id: String,
        type: TransactionType,
        amountPaise: Long,
        category: String,
        note: String,
        date: LocalDate
    ) {
        viewModelScope.launch {
            repository.updateTransaction(id, type, amountPaise, category, note, date)
            _events.emit(UiEvent.Snackbar("Updated"))
        }
    }

    fun deleteTransaction(item: TransactionItem) {
        viewModelScope.launch {
            repository.deleteTransaction(item.id)
            _events.emit(UiEvent.Snackbar("Deleted ${item.category}", undoItemId = item.id))
        }
    }

    fun undoDelete(id: String) {
        viewModelScope.launch {
            repository.restoreDeletedTransaction(id)
        }
    }

    fun setMonthlyBudget(amountPaise: Long) {
        viewModelScope.launch {
            repository.setMonthlyBudget(amountPaise)
            _events.emit(
                UiEvent.Snackbar(
                    if (amountPaise > 0L) "Monthly budget saved" else "Monthly budget cleared"
                )
            )
        }
    }

    fun setReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setReminderEnabled(enabled)
            if (enabled) {
                ReminderScheduler.scheduleNext(app)
                _events.emit(UiEvent.Snackbar("9 PM daily reminder turned on"))
            } else {
                ReminderScheduler.cancel(app)
                _events.emit(UiEvent.Snackbar("Daily reminder turned off"))
            }
        }
    }

    fun setDarkModeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setDarkModeEnabled(enabled)
        }
    }

    suspend fun buildExportCsv(): String {
        val active = repository.getAllActiveTransactions()
        return CsvCodec.exportTransactions(active)
    }

    fun importCsv(content: String) {
        viewModelScope.launch {
            val existing = repository.getAllTransactionsIncludingDeleted().associateBy { it.id }
            val result = CsvCodec.importTransactions(content, existing)
            if (result.importedItems.isNotEmpty()) {
                repository.upsertMergedTransactions(result.importedItems)
                if (driveBackupManager.getSignedInEmail() != null) {
                    BackupSyncScheduler.enqueueDebouncedSync(app)
                }
            }
            _events.emit(
                UiEvent.Snackbar(
                    "CSV import: ${result.addedCount} added, ${result.updatedCount} updated, ${result.skippedCount} skipped"
                )
            )
        }
    }

    fun onGoogleSignedIn(email: String) {
        viewModelScope.launch {
            repository.setSignedInEmail(email)
            BackupSyncScheduler.ensurePeriodicSync(app)
            _events.emit(UiEvent.Snackbar("Signed in as $email — checking backup…"))
            triggerSync(restoreOnlyLabel = true)
        }
    }

    fun onGoogleSignInFailed(message: String) {
        viewModelScope.launch {
            repository.updateSyncResult("Sign-in error: $message")
            _events.emit(UiEvent.Snackbar("Google Sign-In failed: $message"))
        }
    }

    fun signOut() {
        viewModelScope.launch {
            driveBackupManager.getSignInClient().signOut()
            repository.setSignedInEmail(null)
            repository.updateSyncResult("Signed out — offline mode active")
            _events.emit(UiEvent.Snackbar("Signed out. Local data is safe on this phone."))
        }
    }

    fun triggerSync(restoreOnlyLabel: Boolean = false) {
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                when (val outcome = driveBackupManager.syncAndMerge(restoreOnlyLabel)) {
                    is BackupSyncOutcome.Success -> _events.emit(UiEvent.Snackbar(outcome.message))
                    is BackupSyncOutcome.NeedsConsent -> _events.emit(UiEvent.LaunchConsent(outcome.intent))
                    is BackupSyncOutcome.NotSignedIn -> _events.emit(UiEvent.Snackbar(outcome.message))
                    is BackupSyncOutcome.Offline -> _events.emit(UiEvent.Snackbar(outcome.message))
                    is BackupSyncOutcome.Error -> _events.emit(UiEvent.Snackbar(outcome.message))
                }
            } finally {
                _isSyncing.value = false
            }
        }
    }
}
