package com.naaledu.app.ui.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import com.naaledu.app.core.designsystem.IconWell
import com.naaledu.app.core.designsystem.LedgerRule
import com.naaledu.app.core.designsystem.NaaleduLogo
import com.naaledu.app.core.designsystem.SectionLabel
import com.naaledu.app.core.designsystem.TactileSurface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.naaledu.app.BuildConfig
import com.naaledu.app.R
import com.naaledu.app.core.designsystem.LocalReducedMotion
import com.naaledu.app.core.designsystem.MinTouchTarget
import com.naaledu.app.core.designsystem.NaaleduColors
import com.naaledu.app.core.designsystem.NaaleduIcons
import com.naaledu.app.core.designsystem.NaaleduMotion
import com.naaledu.app.core.designsystem.PrimaryBottomButton
import com.naaledu.app.core.designsystem.rememberFarmHaptics
import com.naaledu.app.core.i18n.AppLanguage
import com.naaledu.app.domain.repository.AuthUser
import com.naaledu.app.ui.common.LanguagePill
import com.naaledu.app.ui.common.NaaleduTopBar

@Composable
fun OnboardingScreen(
    language: AppLanguage,
    authUser: AuthUser?,
    allowBackToHome: Boolean,
    accessRevokedNotice: Boolean,
    onLanguageChange: (AppLanguage) -> Unit,
    onDismissAccessRevoked: () -> Unit,
    onFarmReady: () -> Unit,
    onEnterDemoMode: () -> Unit,
    onBack: (() -> Unit)?,
    onSignOut: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptics = rememberFarmHaptics()
    val reduceMotion = LocalReducedMotion.current

    Scaffold(
        containerColor = NaaleduColors.PaperCanvas,
        topBar = {
            NaaleduTopBar(
                title = stringResource(
                    if (authUser == null) R.string.app_name else R.string.onb_setup_title,
                ),
                onBack = when {
                    uiState.mode != OnboardingMode.CHOOSE -> {
                        { viewModel.selectMode(OnboardingMode.CHOOSE) }
                    }
                    allowBackToHome && onBack != null -> onBack
                    else -> null
                },
                actions = {
                    LanguagePill(
                        language = language,
                        onToggle = {
                            haptics.segmentTick()
                            onLanguageChange(it)
                        },
                        modifier = Modifier.padding(end = 8.dp),
                    )
                },
            )
        },
        bottomBar = {
            OnboardingBottomBar(
                authUser = authUser,
                uiState = uiState,
                onGoogleSignIn = {
                    haptics.segmentTick()
                    viewModel.signInWithGoogle(context)
                },
                onEnterDemoMode = {
                    haptics.confirm()
                    onEnterDemoMode()
                },
                onCreateFarm = {
                    viewModel.createFarm {
                        haptics.confirm()
                        onFarmReady()
                    }
                },
                onJoinFarm = {
                    viewModel.joinFarm {
                        haptics.confirm()
                        onFarmReady()
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .animateContentSize(NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ExpandSpring))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            if (accessRevokedNotice) {
                Surface(
                    color = NaaleduColors.WarningSurface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.5.dp, NaaleduColors.WarningInk),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = NaaleduIcons.Warning,
                            contentDescription = null,
                            tint = NaaleduColors.WarningInk,
                            modifier = Modifier.size(24.dp),
                        )
                        Text(
                            text = stringResource(R.string.error_no_access),
                            style = MaterialTheme.typography.bodyLarge,
                            color = NaaleduColors.InkPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = onDismissAccessRevoked,
                            modifier = Modifier.defaultMinSize(minHeight = MinTouchTarget),
                        ) {
                            Text(stringResource(R.string.common_close), color = NaaleduColors.WarningInk)
                        }
                    }
                }
            }

            if (authUser == null) {
                WelcomeAndLanguageStep(
                    language = language,
                    onLanguageChange = {
                        haptics.segmentTick()
                        onLanguageChange(it)
                    },
                )
            } else {
                AnimatedContent(
                    targetState = uiState.mode,
                    transitionSpec = {
                        NaaleduMotion.wizardStepTransform(
                            forward = targetState != OnboardingMode.CHOOSE,
                            reduceMotion = reduceMotion,
                        )
                    },
                    contentKey = { it },
                    label = "onboarding_mode",
                ) { targetMode ->
                    when (targetMode) {
                        OnboardingMode.CHOOSE -> FarmChoiceStep(
                            onStartFarm = {
                                haptics.segmentTick()
                                viewModel.selectMode(OnboardingMode.START_FARM)
                            },
                            onJoinFarm = {
                                haptics.segmentTick()
                                viewModel.selectMode(OnboardingMode.JOIN_FARM)
                            },
                            onSignOut = onSignOut,
                        )
                        OnboardingMode.START_FARM -> StartFarmStep(
                            farmName = uiState.farmName,
                            yourName = uiState.yourName,
                            onFarmNameChange = viewModel::updateFarmName,
                            onYourNameChange = viewModel::updateYourName,
                        )
                        OnboardingMode.JOIN_FARM -> JoinFarmStep(
                            yourName = uiState.yourName,
                            joinCode = uiState.joinCode,
                            onYourNameChange = viewModel::updateYourName,
                            onJoinCodeChange = viewModel::updateJoinCode,
                            onScanQr = {
                                val options = GmsBarcodeScannerOptions.Builder()
                                    .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                                    .enableAutoZoom()
                                    .build()
                                val scanner = GmsBarcodeScanning.getClient(context, options)
                                scanner.startScan()
                                    .addOnSuccessListener { barcode ->
                                        val raw = barcode.rawValue
                                        if (raw != null) {
                                            haptics.confirm()
                                            viewModel.onQrScanned(raw)
                                        } else {
                                            haptics.reject()
                                            viewModel.reportQrError()
                                        }
                                    }
                                    .addOnFailureListener {
                                        haptics.reject()
                                        viewModel.reportQrError()
                                    }
                            },
                        )
                    }
                }
            }

            uiState.errorRes?.let { errRes ->
                Surface(
                    color = NaaleduColors.CutSurface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, NaaleduColors.CutInk),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = NaaleduIcons.Warning,
                            contentDescription = null,
                            tint = NaaleduColors.CutInk,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = stringResource(errRes),
                            style = MaterialTheme.typography.bodyLarge,
                            color = NaaleduColors.CutInk,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomeAndLanguageStep(
    language: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        BrandHeader()
        Text(
            text = stringResource(R.string.onb_welcome_title),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = NaaleduColors.InkPrimary,
        )
        Text(
            text = stringResource(R.string.onb_welcome_body),
            style = MaterialTheme.typography.bodyLarge,
            color = NaaleduColors.InkSecondary,
        )

        LedgerRule(modifier = Modifier.padding(vertical = 6.dp))

        SectionLabel(stringResource(R.string.onb_choose_language))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LanguageBigOption(
                label = stringResource(R.string.lang_tamil),
                selected = language == AppLanguage.TAMIL,
                onClick = { onLanguageChange(AppLanguage.TAMIL) },
                modifier = Modifier.weight(1f),
            )
            LanguageBigOption(
                label = stringResource(R.string.lang_english),
                selected = language == AppLanguage.ENGLISH,
                onClick = { onLanguageChange(AppLanguage.ENGLISH) },
                modifier = Modifier.weight(1f),
            )
        }

        Row(
            modifier = Modifier.padding(top = 6.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconWell(
                icon = NaaleduIcons.SyncOk,
                ink = NaaleduColors.PresentInk,
                surface = NaaleduColors.PresentSurface,
                size = 36.dp,
                iconSize = 20.dp,
            )
            Text(
                text = stringResource(R.string.onb_sign_in_reason),
                style = MaterialTheme.typography.bodyMedium,
                color = NaaleduColors.InkSecondary,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Warm brand header: logo mark beside the bilingual wordmark. */
@Composable
private fun BrandHeader() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.padding(bottom = 4.dp),
    ) {
        NaaleduLogo(size = 64.dp)
        Column {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = NaaleduColors.PresentInk,
            )
            Box(
                Modifier
                    .padding(top = 4.dp)
                    .width(40.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(NaaleduColors.HalfFill),
            )
        }
    }
}

@Composable
private fun LanguageBigOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TactileSurface(
        onClick = onClick,
        modifier = modifier
            .fillMaxHeight()
            .defaultMinSize(minHeight = 72.dp),
        color = if (selected) NaaleduColors.PresentSurface else NaaleduColors.CardSurface,
        edgeColor = if (selected) NaaleduColors.PresentInk else NaaleduColors.BorderHairline,
        lipColor = if (selected) NaaleduColors.PresentInk.copy(alpha = 0.45f) else NaaleduColors.BorderHairline,
        role = Role.RadioButton,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 72.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = if (selected) NaaleduIcons.Check else NaaleduIcons.EmptyCircle,
                contentDescription = null,
                tint = if (selected) NaaleduColors.PresentInk else NaaleduColors.BorderStrong,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = if (selected) NaaleduColors.PresentInk else NaaleduColors.InkPrimary,
            )
        }
    }
}

@Composable
private fun FarmChoiceStep(
    onStartFarm: () -> Unit,
    onJoinFarm: () -> Unit,
    onSignOut: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        BrandHeader()
        Text(
            text = stringResource(R.string.onb_welcome_body),
            style = MaterialTheme.typography.bodyLarge,
            color = NaaleduColors.InkSecondary,
        )
        Spacer(Modifier.height(4.dp))
        FarmChoiceOption(
            label = stringResource(R.string.onb_start_farm),
            icon = NaaleduIcons.Plus,
            ink = NaaleduColors.PresentInk,
            surface = NaaleduColors.PresentSurface,
            onClick = onStartFarm,
        )
        FarmChoiceOption(
            label = stringResource(R.string.onb_join_farm),
            icon = NaaleduIcons.QrCode,
            ink = NaaleduColors.AdvanceInk,
            surface = NaaleduColors.AdvanceSurface,
            onClick = onJoinFarm,
        )

        Spacer(Modifier.height(8.dp))

        TextButton(
            onClick = onSignOut,
            modifier = Modifier.defaultMinSize(minHeight = MinTouchTarget),
        ) {
            Text(
                text = stringResource(R.string.onb_sign_out),
                style = MaterialTheme.typography.labelLarge,
                color = NaaleduColors.InkSecondary,
            )
        }
    }
}

@Composable
private fun FarmChoiceOption(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    ink: androidx.compose.ui.graphics.Color,
    surface: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
) {
    TactileSurface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        lipColor = ink.copy(alpha = 0.3f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 80.dp)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            IconWell(icon = icon, ink = ink, surface = surface, size = 52.dp, iconSize = 28.dp)
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = NaaleduColors.InkPrimary,
                modifier = Modifier.weight(1f),
            )
            Icon(NaaleduIcons.ChevronRight, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun StartFarmStep(
    farmName: String,
    yourName: String,
    onFarmNameChange: (String) -> Unit,
    onYourNameChange: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            text = stringResource(R.string.onb_start_farm),
            style = MaterialTheme.typography.headlineMedium,
            color = NaaleduColors.InkPrimary,
        )
        OutlinedTextField(
            value = farmName,
            onValueChange = onFarmNameChange,
            label = { Text(stringResource(R.string.onb_farm_name_label)) },
            placeholder = { Text(stringResource(R.string.onb_farm_name_hint)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = yourName,
            onValueChange = onYourNameChange,
            label = { Text(stringResource(R.string.onb_your_name_label)) },
            placeholder = { Text(stringResource(R.string.onb_your_name_hint)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier.fillMaxWidth(),
        )
        Surface(
            color = NaaleduColors.PresentSurface,
            shape = MaterialTheme.shapes.medium,
        ) {
            Text(
                text = stringResource(R.string.onb_you_are_owner),
                style = MaterialTheme.typography.bodyMedium,
                color = NaaleduColors.PresentInk,
                modifier = Modifier.padding(14.dp),
            )
        }
    }
}

@Composable
private fun JoinFarmStep(
    yourName: String,
    joinCode: String,
    onYourNameChange: (String) -> Unit,
    onJoinCodeChange: (String) -> Unit,
    onScanQr: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            text = stringResource(R.string.onb_join_farm),
            style = MaterialTheme.typography.headlineMedium,
            color = NaaleduColors.InkPrimary,
        )
        OutlinedTextField(
            value = yourName,
            onValueChange = onYourNameChange,
            label = { Text(stringResource(R.string.onb_your_name_label)) },
            placeholder = { Text(stringResource(R.string.onb_your_name_hint)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = joinCode,
            onValueChange = onJoinCodeChange,
            label = { Text(stringResource(R.string.onb_join_code_label)) },
            placeholder = { Text(stringResource(R.string.onb_join_code_hint)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(
            onClick = onScanQr,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 56.dp),
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.5.dp, NaaleduColors.AdvanceInk),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = NaaleduColors.AdvanceInk),
        ) {
            Icon(NaaleduIcons.QrCode, contentDescription = null, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.onb_scan_qr),
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun OnboardingBottomBar(
    authUser: AuthUser?,
    uiState: OnboardingUiState,
    onGoogleSignIn: () -> Unit,
    onEnterDemoMode: () -> Unit,
    onCreateFarm: () -> Unit,
    onJoinFarm: () -> Unit,
) {
    // Debug builds also offer the in-memory demo to a signed-in user on the choose screen (QA walks
    // without touching the real farm). BuildConfig.DEBUG is a compile-time false in release.
    val showDebugDemoOnly = BuildConfig.DEBUG && authUser != null && uiState.mode == OnboardingMode.CHOOSE
    val showCta = authUser == null || uiState.mode != OnboardingMode.CHOOSE || showDebugDemoOnly
    if (!showCta) return

    Surface(color = NaaleduColors.PaperCanvas) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (uiState.isBusy) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 56.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        color = NaaleduColors.PresentInk,
                        modifier = Modifier.size(28.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = stringResource(
                            if (authUser == null) R.string.onb_signing_in else R.string.common_loading,
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = NaaleduColors.InkPrimary,
                    )
                }
            } else {
                when {
                    authUser == null -> {
                        PrimaryBottomButton(
                            text = stringResource(R.string.onb_continue_google),
                            onClick = onGoogleSignIn,
                            containerColor = NaaleduColors.PresentInk,
                        )
                        if (BuildConfig.DEBUG) DebugDemoButton(onEnterDemoMode)
                    }
                    showDebugDemoOnly -> DebugDemoButton(onEnterDemoMode)
                    uiState.mode == OnboardingMode.START_FARM -> PrimaryBottomButton(
                        text = stringResource(R.string.onb_create_button),
                        onClick = onCreateFarm,
                        containerColor = NaaleduColors.PresentInk,
                        icon = NaaleduIcons.Check,
                    )
                    uiState.mode == OnboardingMode.JOIN_FARM -> PrimaryBottomButton(
                        text = stringResource(R.string.onb_join_button),
                        onClick = onJoinFarm,
                        containerColor = NaaleduColors.AdvanceInk,
                        icon = NaaleduIcons.Check,
                    )
                }
            }
        }
    }
}

/** Debug-only entry to the in-memory demo. Never composed in release (BuildConfig.DEBUG == false). */
@Composable
private fun DebugDemoButton(onEnterDemoMode: () -> Unit) {
    OutlinedButton(
        onClick = onEnterDemoMode,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = MinTouchTarget),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.5.dp, NaaleduColors.AdvanceInk),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = NaaleduColors.AdvanceSurface,
            contentColor = NaaleduColors.AdvanceInk,
        ),
    ) {
        Text(
            text = stringResource(R.string.onb_demo_preview),
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
        )
    }
}
