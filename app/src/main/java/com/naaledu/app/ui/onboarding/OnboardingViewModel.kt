package com.naaledu.app.ui.onboarding

import android.content.Context
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.naaledu.app.R
import com.naaledu.app.data.FarmSessionSource
import com.naaledu.app.data.InviteQrHelper
import com.naaledu.app.domain.repository.AuthCancelledException
import com.naaledu.app.domain.repository.AuthRepository
import com.naaledu.app.domain.repository.ExpiredInviteCodeException
import com.naaledu.app.domain.repository.FarmRepository
import com.naaledu.app.domain.repository.InvalidInviteCodeException
import com.naaledu.app.domain.repository.NoGoogleAccountException
import com.naaledu.app.domain.repository.OfflineJoinRequiredException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class OnboardingMode {
    CHOOSE,
    START_FARM,
    JOIN_FARM,
}

data class OnboardingUiState(
    val mode: OnboardingMode = OnboardingMode.CHOOSE,
    val farmName: String = "",
    val yourName: String = "",
    val joinCode: String = "",
    val isBusy: Boolean = false,
    @StringRes val errorRes: Int? = null,
    val joinedFarmName: String? = null,
)

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val farmRepository: FarmRepository,
    private val sessionSource: FarmSessionSource,
) : ViewModel() {

    private val _uiState = MutableStateFlow(OnboardingUiState())
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            sessionSource.state.collect { session ->
                val defaultName = session.authUser?.displayName.orEmpty()
                if (defaultName.isNotBlank() && _uiState.value.yourName.isBlank()) {
                    _uiState.update { it.copy(yourName = defaultName) }
                }
            }
        }
    }

    fun selectMode(mode: OnboardingMode) {
        _uiState.update { it.copy(mode = mode, errorRes = null) }
    }

    fun updateFarmName(value: String) {
        _uiState.update { it.copy(farmName = value, errorRes = null) }
    }

    fun updateYourName(value: String) {
        _uiState.update { it.copy(yourName = value, errorRes = null) }
    }

    fun updateJoinCode(value: String) {
        val digits = value.filter { it.isDigit() }.take(6)
        _uiState.update { it.copy(joinCode = digits, errorRes = null) }
    }

    fun onQrScanned(rawPayload: String) {
        val code = InviteQrHelper.parseInviteCode(rawPayload)
        if (code != null) {
            _uiState.update { it.copy(joinCode = code, errorRes = null) }
        } else {
            _uiState.update { it.copy(errorRes = R.string.error_invalid_code) }
        }
    }

    fun reportQrError() {
        _uiState.update { it.copy(errorRes = R.string.error_qr_scan_failed) }
    }

    fun signInWithGoogle(activityContext: Context) {
        if (_uiState.value.isBusy) return
        _uiState.update { it.copy(isBusy = true, errorRes = null) }
        viewModelScope.launch {
            val result = authRepository.signInWithGoogle(activityContext)
            result.fold(
                onSuccess = { user ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            yourName = it.yourName.ifBlank { user.displayName },
                            errorRes = null,
                        )
                    }
                },
                onFailure = { err ->
                    val errRes = when (err) {
                        is AuthCancelledException -> R.string.error_sign_in_cancelled
                        is NoGoogleAccountException -> R.string.error_no_google_account
                        else -> R.string.error_sign_in_failed
                    }
                    _uiState.update { it.copy(isBusy = false, errorRes = errRes) }
                },
            )
        }
    }

    fun createFarm(onCreated: () -> Unit) {
        val user = authRepository.currentUser.value ?: return
        val current = _uiState.value
        if (current.isBusy) return
        if (current.farmName.trim().isEmpty() || current.yourName.trim().isEmpty()) {
            _uiState.update { it.copy(errorRes = R.string.error_name_required) }
            return
        }
        _uiState.update { it.copy(isBusy = true, errorRes = null) }
        viewModelScope.launch {
            farmRepository.createFarm(
                farmName = current.farmName.trim(),
                ownerDisplayName = current.yourName.trim(),
                ownerUid = user.uid,
            ).fold(
                onSuccess = {
                    _uiState.update { it.copy(isBusy = false, errorRes = null) }
                    onCreated()
                },
                onFailure = {
                    _uiState.update { it.copy(isBusy = false, errorRes = R.string.error_generic) }
                },
            )
        }
    }

    fun joinFarm(onJoined: () -> Unit) {
        val user = authRepository.currentUser.value ?: return
        val current = _uiState.value
        if (current.isBusy) return
        if (current.yourName.trim().isEmpty()) {
            _uiState.update { it.copy(errorRes = R.string.error_name_required) }
            return
        }
        if (current.joinCode.length != 6) {
            _uiState.update { it.copy(errorRes = R.string.error_invalid_code) }
            return
        }
        _uiState.update { it.copy(isBusy = true, errorRes = null) }
        viewModelScope.launch {
            farmRepository.redeemInvite(
                code = current.joinCode,
                memberDisplayName = current.yourName.trim(),
                memberUid = user.uid,
            ).fold(
                onSuccess = { membership ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            errorRes = null,
                            joinedFarmName = membership.farmName,
                        )
                    }
                    onJoined()
                },
                onFailure = { err ->
                    val errRes = when (err) {
                        is OfflineJoinRequiredException -> R.string.error_offline_join
                        is ExpiredInviteCodeException -> R.string.error_code_expired
                        is InvalidInviteCodeException -> R.string.error_invalid_code
                        else -> R.string.error_generic
                    }
                    _uiState.update { it.copy(isBusy = false, errorRes = errRes) }
                },
            )
        }
    }
}
