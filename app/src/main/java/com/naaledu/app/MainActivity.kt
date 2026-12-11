package com.naaledu.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import com.naaledu.app.core.designsystem.NaaleduTheme
import com.naaledu.app.core.i18n.AppLanguage
import com.naaledu.app.core.i18n.NaaleduLocaleProvider
import com.naaledu.app.ui.HomeShell
import com.naaledu.app.ui.NaaleduRoute
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val appViewModel: AppViewModel = hiltViewModel()
            val language by appViewModel.language.collectAsStateWithLifecycle()

            // Back stack is hoisted ABOVE the locale provider so a language switch keeps it intact.
            val backStack = remember { mutableStateListOf<NaaleduRoute>(NaaleduRoute.Home) }

            NaaleduLocaleProvider(language = language) {
                NaaleduTheme(isTamil = language == AppLanguage.TAMIL) {
                    NavDisplay(
                        backStack = backStack,
                        onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
                        entryProvider = entryProvider {
                            entry<NaaleduRoute.Home> {
                                HomeShell(
                                    language = language,
                                    onLanguageChange = appViewModel::setLanguage,
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}
