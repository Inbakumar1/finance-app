package com.inbakumar.finance.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.inbakumar.finance.app.FinanceApp
import com.inbakumar.finance.app.data.FinanceDatabase
import com.inbakumar.finance.app.data.DuplicatePairWithSpends
import com.inbakumar.finance.app.data.ImportEntity
import com.inbakumar.finance.app.data.SPEND_KINDS
import com.inbakumar.finance.app.data.TransactionEntity
import com.inbakumar.finance.app.data.monthRange
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TodayState(
    val loading: Boolean = true,
    val transactionCount: Int = 0,
    val monthSpendCount: Int = 0,
    val monthSpendPaise: Long = 0,
    val recentSpends: List<TransactionEntity> = emptyList(),
    val lastImport: ImportEntity? = null,
    val pendingDuplicates: Int = 0,
    val error: String? = null,
)

data class ReviewState(
    val pending: List<DuplicatePairWithSpends> = emptyList(),
    val decided: List<DuplicatePairWithSpends> = emptyList(),
)

sealed interface ImportUi {
    data object Idle : ImportUi
    data object Running : ImportUi
    data class Done(val summary: ImportEntity) : ImportUi
    data class Failed(val message: String) : ImportUi
}

@OptIn(ExperimentalCoroutinesApi::class)
class FinanceViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = (app as FinanceApp).repository
    private val database = MutableStateFlow<FinanceDatabase?>(null)
    private val openError = MutableStateFlow<String?>(null)

    private val _importUi = MutableStateFlow<ImportUi>(ImportUi.Idle)
    val importUi: StateFlow<ImportUi> = _importUi.asStateFlow()

    val today: StateFlow<TodayState> = combine(database, openError) { db, error -> db to error }
        .flatMapLatest { (db, error) ->
            when {
                error != null -> flowOf(TodayState(loading = false, error = error))
                db == null -> flowOf(TodayState())
                else -> {
                    val (from, to) = monthRange(Instant.now(), repository.zone)
                    combine(
                        db.transactions().count(),
                        db.transactions().spendBetween(SPEND_KINDS, from, to),
                        db.transactions().recentSpends(SPEND_KINDS, RECENT_LIMIT),
                        db.imports().latest(),
                        db.duplicates().pendingCount(),
                    ) { count, month, recent, latest, pendingDuplicates ->
                        TodayState(
                            loading = false,
                            transactionCount = count,
                            monthSpendCount = month.count,
                            monthSpendPaise = month.totalPaise ?: 0,
                            recentSpends = recent,
                            lastImport = latest,
                            pendingDuplicates = pendingDuplicates,
                        )
                    }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayState())

    val review: StateFlow<ReviewState> = database
        .flatMapLatest { db ->
            if (db == null) flowOf(ReviewState())
            else combine(db.duplicates().pending(), db.duplicates().recentlyDecided(DECIDED_LIMIT)) { p, d ->
                ReviewState(pending = p, decided = d)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReviewState())

    fun decide(pairId: Long, sameSpend: Boolean) {
        viewModelScope.launch { repository.decideDuplicate(pairId, sameSpend) }
    }

    fun undo(pairId: Long) {
        viewModelScope.launch { repository.undoDuplicate(pairId) }
    }

    init {
        viewModelScope.launch {
            runCatching { repository.database() }
                .onSuccess { database.value = it }
                .onFailure { openError.value = "The secure database could not be opened." }
        }
    }

    fun importBackupCsv(uri: Uri) {
        if (_importUi.value == ImportUi.Running) return
        _importUi.value = ImportUi.Running
        viewModelScope.launch {
            _importUi.value = runCatching { repository.importBackupCsv(uri) }.fold(
                onSuccess = { ImportUi.Done(it) },
                // Importer messages are short and hold no data ("Not a supported backup file").
                onFailure = { ImportUi.Failed(it.message ?: "The backup could not be read.") },
            )
        }
    }

    private companion object {
        const val RECENT_LIMIT = 15
        const val DECIDED_LIMIT = 10
    }
}
