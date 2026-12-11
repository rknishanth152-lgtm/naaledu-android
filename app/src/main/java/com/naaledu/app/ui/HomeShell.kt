package com.naaledu.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.naaledu.app.R
import com.naaledu.app.core.designsystem.MinTouchTarget
import com.naaledu.app.core.designsystem.NaaleduColors
import com.naaledu.app.core.designsystem.NaaleduTheme
import com.naaledu.app.core.designsystem.PrimaryBottomButton
import com.naaledu.app.core.designsystem.SemanticState
import com.naaledu.app.core.designsystem.StateBadge
import com.naaledu.app.core.designsystem.rememberFarmHaptics
import com.naaledu.app.core.i18n.AppLanguage
import com.naaledu.app.core.i18n.RupeeFormatter

/** Nav3 keys. Run 1 ships only Home; the other five screens arrive in Run 2. */
sealed interface NaaleduRoute {
    data object Home : NaaleduRoute
}

/**
 * Run-1 Home shell: proves the theme, bundled fonts, StateBadge, PrimaryBottomButton and the
 * in-place EN | தமிழ் switch. Real Home content (Today card, 2×2 buttons) comes in Run 2.
 */
@Composable
fun HomeShell(
    language: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberFarmHaptics()
    Scaffold(
        modifier = modifier,
        containerColor = NaaleduColors.PaperCanvas,
        bottomBar = {
            PrimaryBottomButton(
                text = stringResource(R.string.home_btn_attendance),
                onClick = haptics::confirm,
                modifier = Modifier.padding(16.dp),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge)
            LanguageSwitch(language = language, onLanguageChange = {
                haptics.segmentTick()
                onLanguageChange(it)
            })
            Text(stringResource(R.string.home_week_so_far), style = MaterialTheme.typography.bodyLarge)
            Text(RupeeFormatter.format(12_000_000L), style = NaaleduTheme.type.amountHero)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StateBadge(SemanticState.PRESENT, stringResource(R.string.state_present))
                StateBadge(SemanticState.HALF, stringResource(R.string.state_half))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StateBadge(SemanticState.ABSENT, stringResource(R.string.home_count_not_marked))
                StateBadge(SemanticState.CONFLICT, stringResource(R.string.state_conflict))
            }
            Spacer(Modifier.padding(8.dp))
        }
    }
}

@Composable
private fun LanguageSwitch(
    language: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
) {
    val switchCd = stringResource(R.string.lang_switch_cd)
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = switchCd },
    ) {
        val options = AppLanguage.entries
        options.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == language,
                onClick = { onLanguageChange(option) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
                modifier = Modifier.defaultMinSize(minHeight = MinTouchTarget),
            ) {
                Text(
                    text = stringResource(
                        if (option == AppLanguage.ENGLISH) R.string.lang_english else R.string.lang_tamil,
                    ),
                )
            }
        }
    }
}
