package ir.taghziehoshmand.app.cloud

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FirebaseFirestoreException
import ir.taghziehoshmand.app.core.Fa
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface BackupMetaUiState {
    data object Loading : BackupMetaUiState
    data class Success(val meta: CloudBackupMeta?) : BackupMetaUiState
    data class Error(val message: String) : BackupMetaUiState
}

sealed interface BackupActionState {
    data object Idle : BackupActionState
    data class Working(val label: String) : BackupActionState
    data class Done(val message: String) : BackupActionState
    data class Error(val message: String) : BackupActionState
}

class CloudBackupViewModel(
    private val repository: CloudBackupRepository,
    private val currentUserId: String
) : ViewModel() {

    val metaState: StateFlow<BackupMetaUiState> = repository.observeBackupMeta(currentUserId)
        .map<CloudBackupMeta?, BackupMetaUiState> { BackupMetaUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing cloud backup metadata", rootError)
            emit(
                BackupMetaUiState.Error(
                    friendlyFirebaseErrorMessage(rootError, "خطا در دریافت وضعیت پشتیبان ابری")
                )
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = BackupMetaUiState.Loading
        )

    private val _actionState = MutableStateFlow<BackupActionState>(BackupActionState.Idle)
    val actionState: StateFlow<BackupActionState> = _actionState.asStateFlow()

    fun backupNow() {
        if (_actionState.value is BackupActionState.Working) return
        _actionState.value = BackupActionState.Working("در حال آپلود اطلاعات در حساب گوگل...")
        viewModelScope.launch {
            repository.backupNow(currentUserId)
                .onSuccess { meta ->
                    val total = meta.mealsCount + meta.watersCount + meta.exercisesCount +
                        meta.weightsCount + meta.stepsCount + meta.customFoodsCount +
                        meta.planItemsCount + meta.remindersCount
                    _actionState.value = BackupActionState.Done(
                        "پشتیبان‌گیری ابری انجام شد ✅ (${Fa.num(total.toInt())} رکورد ذخیره شد)"
                    )
                }
                .onFailure { err ->
                    _actionState.value = BackupActionState.Error(
                        friendlyFirebaseErrorMessage(err, "پشتیبان‌گیری ابری ناموفق بود")
                    )
                }
        }
    }

    fun restoreNow() {
        if (_actionState.value is BackupActionState.Working) return
        _actionState.value = BackupActionState.Working("در حال بازیابی اطلاعات از حساب گوگل...")
        viewModelScope.launch {
            repository.restoreFromCloud(currentUserId)
                .onSuccess { count ->
                    _actionState.value = BackupActionState.Done(
                        "اطلاعات با موفقیت بازیابی شد ✅ (${Fa.num(count)} رکورد)"
                    )
                }
                .onFailure { err ->
                    _actionState.value = BackupActionState.Error(
                        friendlyFirebaseErrorMessage(err, "بازیابی از ابر ناموفق بود")
                    )
                }
        }
    }

    fun deleteBackup() {
        if (_actionState.value is BackupActionState.Working) return
        _actionState.value = BackupActionState.Working("در حال حذف نسخه ابری...")
        viewModelScope.launch {
            repository.deleteCloudBackup(currentUserId)
                .onSuccess {
                    _actionState.value = BackupActionState.Done("پشتیبان ابری از حساب گوگل حذف شد")
                }
                .onFailure { err ->
                    _actionState.value = BackupActionState.Error(
                        friendlyFirebaseErrorMessage(err, "حذف نسخه ابری ناموفق بود")
                    )
                }
        }
    }

    fun clearAction() {
        _actionState.value = BackupActionState.Idle
    }

    private companion object {
        const val TAG = "CloudBackupVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
