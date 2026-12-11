package com.naaledu.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.naaledu.app.core.datastore.DevicePreferences
import com.naaledu.app.core.i18n.AppLanguage
import com.naaledu.app.core.i18n.applyApplicationLocale
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AppViewModel @Inject constructor(
    private val devicePreferences: DevicePreferences,
) : ViewModel() {

    val language: StateFlow<AppLanguage> = devicePreferences.language.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppLanguage.DEFAULT,
    )

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            devicePreferences.setLanguage(language)
            applyApplicationLocale(language)
        }
    }
}
