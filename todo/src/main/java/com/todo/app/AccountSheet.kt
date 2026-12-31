package com.todo.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import io.github.neoruaa.glasmio.core.LocalGlassColors
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class AuthMode { SignIn, SignUp }

internal const val DEFAULT_ACCOUNT_SERVER = "https://todo.lmo2027.xyz"
internal const val DEVELOPER_CONTACT_EMAIL = "moss932888@gmail.com"
private val ChronoClay = Color(0xFFD07252)
private val ChronoCream = Color(0xFFF5F1E3)
/** iOS systemOrange, matching the iOS "Using custom server" footer. */
private val ChronoCustomServerWarning = Color(0xFFFF9500)

@Composable
internal fun AccountSheet(
    visible: Boolean,
    account: AccountSession?,
    onDismiss: () -> Unit,
    onAccountChanged: (AccountSession?) -> Unit,
    onSnapshotApplied: (AppSnapshot) -> Unit = {},
    pageBackground: Color? = null,
) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    val scope = rememberCoroutineScope()
    val sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true)
    var server by remember { mutableStateOf(DEFAULT_ACCOUNT_SERVER) }
    var showCustomServer by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var authMode by remember {
        mutableStateOf(
            if (AccountSessionStore.hasSignedInBefore(context)) AuthMode.SignIn else AuthMode.SignUp,
        )
    }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }
    var diagnostic by remember { mutableStateOf<SignInDiagnostic?>(null) }
    var showDiagnosticSheet by remember { mutableStateOf(false) }
    var pendingAccountSwitchSession by remember { mutableStateOf<AccountSession?>(null) }
    var showSignOutConfirm by remember { mutableStateOf(false) }
    var showForgotPassword by remember { mutableStateOf(false) }
    var showChangePassword by remember { mutableStateOf(false) }
    var showDeleteAccount by remember { mutableStateOf(false) }
    var pendingRestoreSession by remember { mutableStateOf<AccountSession?>(null) }
    var scheduledDeletionDate by remember { mutableStateOf<String?>(null) }
    val debug = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    LaunchedEffect(visible, account) {
        if (visible && account == null) {
            authMode = if (AccountSessionStore.hasSignedInBefore(context)) AuthMode.SignIn else AuthMode.SignUp
        }
        if (!visible) {
            password = ""
            confirmPassword = ""
            showPassword = false
            error = null
            diagnostic = null
            showDiagnosticSheet = false
            pendingAccountSwitchSession = null
            showSignOutConfirm = false
            showForgotPassword = false
            showChangePassword = false
            showDeleteAccount = false
            pendingRestoreSession = null
            // Deletion already went through on the server; never leave the dead session behind.
            if (scheduledDeletionDate != null) {
                scheduledDeletionDate = null
                AccountSessionStore.clear(context)
                onAccountChanged(null)
            }
        }
    }

    fun clearMessages() {
        error = null
        diagnostic = null
    }

    suspend fun finishSignIn(session: AccountSession) {
        val requiresSwitchConfirm = withContext(Dispatchers.IO) {
            CloudSyncManager.hasSyncedWithDifferentAccount(context, session)
        }
        if (requiresSwitchConfirm) {
            pendingAccountSwitchSession = session
        } else {
            onAccountChanged(session)
            onDismiss()
        }
    }

    fun restorePendingAccount() {
        val session = pendingRestoreSession ?: return
        pendingRestoreSession = null
        busy = true
        clearMessages()
        scope.launch {
            try {
                val restored = session.copy(deleteAfter = null)
                withContext(Dispatchers.IO) {
                    PocketBaseAccountApi.restoreAccount(session)
                    saveSessionOrThrow(context, restored)
                }
                Toast.makeText(context, context.getString(R.string.account_restored), Toast.LENGTH_SHORT).show()
                finishSignIn(restored)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: SignInDiagnosticException) {
                diagnostic = e.diagnostic
                error = accountErrorMessage(e.code)
            } catch (e: Exception) {
                error = R.string.account_error_connection
            } finally { busy = false }
        }
    }

    fun startAuth() {
        if (authMode == AuthMode.SignUp) {
            if (password.length < 8) {
                error = R.string.account_error_password_length
                return
            }
            if (password != confirmPassword) {
                error = R.string.account_error_password_mismatch
                return
            }
        }
        busy = true
        clearMessages()
        scope.launch {
            try {
                val session = withContext(Dispatchers.IO) {
                    val signedIn = if (authMode == AuthMode.SignUp) {
                        PocketBaseAccountApi.signUp(server, email, password, confirmPassword, debug)
                    } else {
                        PocketBaseAccountApi.signIn(server, email, password, debug)
                    }
                    // An account scheduled for deletion is only kept after the user restores it.
                    if (signedIn.deleteAfter == null) saveSessionOrThrow(context, signedIn)
                    signedIn
                }
                password = ""
                confirmPassword = ""
                if (session.deleteAfter != null) {
                    pendingRestoreSession = session
                } else {
                    finishSignIn(session)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: SignInDiagnosticException) {
                diagnostic = e.diagnostic
                error = accountErrorMessage(e.code)
            } catch (e: Exception) {
                diagnostic = SignInDiagnostic(
                    stage = SharedText.string(R.string.account_diag_stage_unexpected_error),
                    summary = "${e::class.java.simpleName}: ${e.message ?: SharedText.string(R.string.account_diag_unknown_error)}",
                    details = e.stackTraceToString(),
                )
                error = accountErrorMessage(e.message)
            } finally { busy = false }
        }
    }

    val requestLocalNetworkPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            startAuth()
        } else {
            error = R.string.account_error_local_network
            diagnostic = SignInDiagnostic(
                stage = SharedText.string(R.string.account_diag_stage_local_network_permission),
                summary = "android.permission.ACCESS_LOCAL_NETWORK denied",
                details = "Android 16+ requires ACCESS_LOCAL_NETWORK (under Nearby devices) to connect to local/LAN servers such as $server.",
            )
            val activity = context.findHostActivity()
            val canShowRationale = activity != null &&
                ActivityCompat.shouldShowRequestPermissionRationale(activity, ACCESS_LOCAL_NETWORK_PERMISSION)
            if (!canShowRationale) {
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(intent) }
            }
        }
    }

    val title = stringResource(R.string.account_title)
    val dialogBlocking = busy || pendingAccountSwitchSession != null || showSignOutConfirm || pendingRestoreSession != null
    val form: @Composable () -> Unit = {
        if (account != null) {
            SecondaryPageHeading(
                account.email,
                color = colors.content,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.account_local_session),
                style = IosTypography.subheadline,
                color = colors.secondaryContent,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            // Same structure as iOS: an "Account" group ending in Sign Out, then Delete Account on its own.
            Spacer(Modifier.height(16.dp))
            GlasmioSectionTitle(stringResource(R.string.account_title))
            GlasmioGroupedList {
                GlasmioListRow(
                    title = stringResource(R.string.account_change_password),
                    onClick = { if (!busy) showChangePassword = true },
                    showTopSeparator = false,
                    enabled = !busy,
                )
                GlasmioListRow(
                    title = stringResource(R.string.account_server_row),
                    detail = serverHost(account.server),
                )
                GlasmioListRow(
                    title = stringResource(R.string.account_sign_out),
                    onClick = { showSignOutConfirm = true },
                    enabled = !busy,
                    showDisclosure = false,
                    titleColor = colors.destructive,
                    trailing = if (busy) {
                        { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) }
                    } else null,
                )
            }
            Spacer(Modifier.height(28.dp))
            GlasmioGroupedList {
                GlasmioListRow(
                    title = stringResource(R.string.account_delete),
                    onClick = { showDeleteAccount = true },
                    enabled = !busy,
                    showTopSeparator = false,
                    titleColor = colors.destructive,
                )
            }
        } else {
            val isSignUp = authMode == AuthMode.SignUp
            SecondaryPageHeading(
                stringResource(if (isSignUp) R.string.account_register_heading else R.string.account_heading),
                color = colors.content,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(if (isSignUp) R.string.account_register_description else R.string.account_description),
                style = IosTypography.subheadline,
                color = colors.secondaryContent,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(24.dp))
            GlasmioSegmentedControl(
                items = listOf(
                    AuthMode.SignIn to stringResource(R.string.account_sign_in),
                    AuthMode.SignUp to stringResource(R.string.account_segment_sign_up),
                ),
                selected = authMode,
                onSelected = { mode ->
                    if (mode != authMode) {
                        authMode = mode
                        password = ""
                        confirmPassword = ""
                        clearMessages()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !busy,
            )
            Spacer(Modifier.height(16.dp))
            val passwordTransformation =
                if (showPassword) VisualTransformation.None else PasswordVisualTransformation()
            GlasmioGroupedList {
                GlasmioTextField(email, { email = it; clearMessages() }, placeholder = stringResource(R.string.account_email),
                    enabled = !busy, showTopSeparator = false, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                GlasmioTextField(password, { password = it; clearMessages() }, placeholder = stringResource(R.string.account_password),
                    enabled = !busy, visualTransformation = passwordTransformation,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), trailing = {
                        PasswordVisibilityToggle(showPassword, enabled = !busy) { showPassword = !showPassword }
                    })
                if (isSignUp) {
                    GlasmioTextField(
                        confirmPassword,
                        { confirmPassword = it; clearMessages() },
                        placeholder = stringResource(R.string.account_password_confirm),
                        enabled = !busy,
                        visualTransformation = passwordTransformation,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                }
            }
            if (isSignUp && error == null) {
                val tooShort = password.isNotEmpty() && password.length < 8
                val mismatch = confirmPassword.isNotEmpty() && confirmPassword != password
                Text(
                    stringResource(
                        if (mismatch) R.string.account_error_password_mismatch else R.string.account_password_rule,
                    ),
                    color = if (tooShort || mismatch) colors.destructive else colors.secondaryContent,
                    style = IosTypography.footnote,
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
                )
            }
            error?.let {
                Text(
                    stringResource(it),
                    color = colors.destructive,
                    style = IosTypography.footnote,
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
                )
                val info = diagnostic
                if (debug && info != null) {
                    Text(
                        text = "${info.summary} · ${stringResource(R.string.account_view_diagnostics)}",
                        color = colors.secondaryContent,
                        style = IosTypography.footnote,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(interactionSource = null, indication = null) { showDiagnosticSheet = true }
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            val canSubmit = email.isNotBlank() && password.isNotEmpty() && server.isNotBlank() &&
                (!isSignUp || (password.length >= 8 && confirmPassword == password))
            ChronoPrimaryButton(
                text = stringResource(if (isSignUp) R.string.account_sign_up else R.string.account_sign_in),
                enabled = canSubmit,
                busy = busy,
                onClick = {
                    if (shouldRequestLocalNetworkPermission(context, server)) {
                        requestLocalNetworkPermission.launch(ACCESS_LOCAL_NETWORK_PERMISSION)
                    } else {
                        startAuth()
                    }
                },
            )
            if (!isSignUp) {
                Spacer(Modifier.height(12.dp))
                AccountTextLink(stringResource(R.string.account_forgot_password), enabled = !busy) {
                    showForgotPassword = true
                }
            }
            Spacer(Modifier.height(28.dp))
            // Mirrors the iOS DisclosureGroup: a collapsible row, the address field and a
            // "Restore Default Server" row. Collapsing keeps the address, so the footer warns
            // when a custom server is still in use.
            val isRtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
            val chevronRotation by androidx.compose.animation.core.animateFloatAsState(
                if (showCustomServer) (if (isRtl) -90f else 90f) else 0f, label = "customServerChevron",
            )
            GlasmioGroupedList {
                GlasmioListRow(
                    title = stringResource(R.string.account_custom_server),
                    onClick = { showCustomServer = !showCustomServer },
                    enabled = !busy,
                    showTopSeparator = false,
                    trailing = {
                        SfIcon(
                            "chevron.forward", null,
                            modifier = Modifier.rotate(chevronRotation),
                            size = 18.dp,
                            tint = colors.accent,
                        )
                    },
                )
                if (showCustomServer) {
                    GlasmioTextField(server, { server = it; clearMessages() }, placeholder = stringResource(R.string.account_server),
                        enabled = !busy, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                    GlasmioListRow(
                        title = stringResource(R.string.account_default_server),
                        onClick = {
                            server = DEFAULT_ACCOUNT_SERVER
                            showCustomServer = false
                            clearMessages()
                        },
                        enabled = !busy,
                        showDisclosure = false,
                        titleColor = colors.accent,
                    )
                }
            }
            val usingCustom = server.isNotBlank() && server.trim().trimEnd('/') != DEFAULT_ACCOUNT_SERVER
            if (showCustomServer) {
                GlasmioGroupedTableFooter(
                    stringResource(if (debug) R.string.account_server_debug_hint else R.string.account_server_hint) + "\n" +
                        stringResource(R.string.account_default_server_value, serverHost(DEFAULT_ACCOUNT_SERVER)),
                )
            } else if (usingCustom) {
                Text(
                    stringResource(R.string.account_custom_server_in_use, serverHost(server.trim())),
                    color = ChronoCustomServerWarning,
                    style = IosTypography.footnote,
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
                )
            }
        }
    }
    if (pageBackground != null) {
        AboutPageShell(title, pageBackground) {
            item {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    form()
                }
            }
        }
    } else {
        val accountScroll = rememberScrollState()
        GlasmioBottomSheet(
            visible = visible,
            sheetState = sheetState,
            onDismissRequest = { if (!dialogBlocking) onDismiss() },
            onDismissAttempt = if (dialogBlocking) ({}) else null,
            dismissOnBackPress = !dialogBlocking,
            dismissOnClickOutside = !dialogBlocking,
            showGrabber = false,
            title = title,
            topBarBlurProgress = sheetScrollBlurProgress(accountScroll),
            topBar = {
                GlasmioSheetTopToolbar(title = title, navigation = {
                    GlasmioSheetToolbarButton(onClick = onDismiss, enabled = !busy) {
                        SfIcon("xmark", stringResource(R.string.action_close))
                    }
                })
            },
        ) {
            val sheetPadding = LocalGlasmioSheetContentPadding.current
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(accountScroll)
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        top = sheetPadding.calculateTopPadding() + 8.dp,
                        bottom = sheetPadding.calculateBottomPadding() + 24.dp,
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(8.dp))
                RemindersAppIcon(72.dp)
                Spacer(Modifier.height(16.dp))
                form()
                Spacer(Modifier.height(32.dp))
            }
        }
    }

    AccountDiagnosticSheet(
        visible = visible && showDiagnosticSheet && diagnostic != null,
        diagnostic = diagnostic,
        onDismiss = { showDiagnosticSheet = false },
    )

    ChangePasswordSheet(
        visible = visible && showChangePassword && account != null,
        account = account,
        onDismiss = { showChangePassword = false },
        onChanged = { updated ->
            onAccountChanged(updated)
            showChangePassword = false
        },
    )

    ForgotPasswordDialog(
        visible = visible && showForgotPassword,
        onDismiss = { showForgotPassword = false },
    )

    DeleteAccountSheet(
        visible = visible && showDeleteAccount && account != null,
        account = account,
        onDismiss = { showDeleteAccount = false },
        onScheduled = { deleteAfter ->
            // Like iOS: confirm with an alert first, then sign this device out on OK.
            showDeleteAccount = false
            scheduledDeletionDate = deleteAfter
        },
    )

    GlasmioAlertDialog(
        visible = visible && scheduledDeletionDate != null,
        onDismissRequest = {},
        title = stringResource(R.string.account_delete_scheduled_title),
        message = stringResource(R.string.account_delete_done, formatAccountDeletionDate(scheduledDeletionDate)),
        messageColor = colors.secondaryContent,
        properties = androidx.compose.ui.window.DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
        buttons = listOf(
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.sync_ok),
                role = GlasmioAlertButtonRole.Default,
                onClick = {
                    scheduledDeletionDate = null
                    AccountSessionStore.clear(context)
                    onAccountChanged(null)
                    onDismiss()
                },
            ),
        ),
    )

    GlasmioAlertDialog(
        visible = visible && pendingRestoreSession != null,
        onDismissRequest = {},
        title = stringResource(R.string.account_restore_title),
        message = stringResource(
            R.string.account_restore_message,
            formatAccountDeletionDate(pendingRestoreSession?.deleteAfter),
        ),
        messageColor = colors.secondaryContent,
        properties = androidx.compose.ui.window.DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
        buttons = listOf(
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.sync_cancel_action),
                role = GlasmioAlertButtonRole.Cancel,
                onClick = { pendingRestoreSession = null },
            ),
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.account_restore_action),
                role = GlasmioAlertButtonRole.Default,
                onClick = { restorePendingAccount() },
            ),
        ),
    )

    GlasmioAlertDialog(
        visible = visible && pendingAccountSwitchSession != null,
        onDismissRequest = {},
        title = stringResource(R.string.account_switch_sync_title),
        message = stringResource(R.string.account_switch_sync_message),
        messageColor = colors.secondaryContent,
        properties = androidx.compose.ui.window.DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
        buttons = listOf(
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.account_switch_sync_skip),
                role = GlasmioAlertButtonRole.Cancel,
                onClick = {
                    val pending = pendingAccountSwitchSession
                    pendingAccountSwitchSession = null
                    if (pending != null) {
                        CloudSyncManager.setEnabled(context, false)
                        onAccountChanged(pending)
                        onDismiss()
                    }
                },
            ),
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.account_switch_sync_continue),
                role = GlasmioAlertButtonRole.Default,
                onClick = {
                    val pending = pendingAccountSwitchSession
                    pendingAccountSwitchSession = null
                    if (pending != null) {
                        CloudSyncManager.recordSyncedAccount(context, pending)
                        CloudSyncManager.setEnabled(context, true)
                        onAccountChanged(pending)
                        onDismiss()
                    }
                },
            ),
        ),
    )

    GlasmioAlertDialog(
        visible = visible && showSignOutConfirm,
        onDismissRequest = { if (!busy) showSignOutConfirm = false },
        title = stringResource(R.string.account_sign_out_confirm_title),
        message = stringResource(R.string.account_sign_out_confirm_message),
        messageColor = colors.secondaryContent,
        buttonLayout = GlasmioAlertButtonLayout.Stacked,
        buttons = listOf(
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.account_sign_out_keep),
                role = GlasmioAlertButtonRole.Default,
                enabled = !busy,
                onClick = {
                    showSignOutConfirm = false
                    AccountSessionStore.clear(context)
                    onAccountChanged(null)
                    onDismiss()
                },
            ),
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.account_sign_out_remove),
                role = GlasmioAlertButtonRole.Destructive,
                enabled = !busy,
                onClick = {
                    showSignOutConfirm = false
                    busy = true
                    scope.launch {
                        try {
                            val cleared = CloudSyncManager.removeLocalSyncedReminders(context)
                            AccountSessionStore.clear(context)
                            onSnapshotApplied(cleared)
                            onAccountChanged(null)
                            onDismiss()
                        } finally {
                            busy = false
                        }
                    }
                },
            ),
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.sync_cancel_action),
                role = GlasmioAlertButtonRole.Cancel,
                enabled = !busy,
                onClick = { showSignOutConfirm = false },
            ),
        ),
    )
}

private fun accountErrorMessage(code: String?): Int = when (code) {
    "invalid_server" -> R.string.account_error_server
    "invalid_credentials" -> R.string.account_error_credentials
    "register_rejected" -> R.string.account_error_register_rejected
    "wrong_old_password" -> R.string.account_error_wrong_old_password
    "session_expired" -> R.string.account_error_session_expired
    else -> R.string.account_error_connection
}

private fun serverHost(server: String): String =
    runCatching { java.net.URI(server).host }.getOrNull()?.takeIf { it.isNotBlank() } ?: server

/** Match the adaptive launcher crop. */
@Composable
private fun RemindersAppIcon(size: Dp) {
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.2237f))
            .background(Color.White),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = null,
            modifier = Modifier.requiredSize(size * 1.5f),
        )
    }
}

/** Full-width primary action in the app-icon colors. */
@Composable
private fun ChronoPrimaryButton(text: String, enabled: Boolean, busy: Boolean, onClick: () -> Unit) {
    val base = LocalGlassColors.current
    CompositionLocalProvider(LocalGlassColors provides base.copy(prominentContainer = ChronoClay)) {
        GlasmioButton(
            onClick = { if (!busy) onClick() },
            enabled = enabled || busy,
            modifier = Modifier.fillMaxWidth(),
            size = GlasmioButtonSize.Large,
            emphasis = GlassEmphasis.Prominent,
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = ChronoCream, strokeWidth = 2.dp)
            else Text(text, color = if (enabled) ChronoCream else Color.Unspecified)
        }
    }
}

@Composable
private fun AccountTextLink(
    text: String,
    enabled: Boolean,
    secondary: Boolean = false,
    color: Color = Color.Unspecified,
    onClick: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    Text(
        text = text,
        color = when {
            color != Color.Unspecified -> color
            secondary -> colors.secondaryContent
            else -> colors.accent
        },
        style = if (secondary) IosTypography.footnote else IosTypography.subheadline,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .clickable(interactionSource = null, indication = null, enabled = enabled, onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 12.dp),
    )
}

@Composable
private fun PasswordVisibilityToggle(visible: Boolean, enabled: Boolean, onToggle: () -> Unit) {
    Box(
        Modifier
            .clickable(interactionSource = null, indication = null, enabled = enabled, onClick = onToggle)
            .padding(8.dp),
    ) {
        SfIcon(
            if (visible) "eye.slash" else "eye",
            stringResource(if (visible) R.string.account_hide else R.string.account_show),
            tint = GlasmioTheme.colors.secondaryContent,
            size = 18.dp,
        )
    }
}

@Composable
private fun ForgotPasswordDialog(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    GlasmioAlertDialog(
        visible = visible,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.account_forgot_title),
        message = stringResource(R.string.account_forgot_message, DEVELOPER_CONTACT_EMAIL),
        messageColor = GlasmioTheme.colors.secondaryContent,
        buttons = listOf(
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.account_copy_email),
                role = GlasmioAlertButtonRole.Cancel,
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    clipboard?.setPrimaryClip(ClipData.newPlainText("Email", DEVELOPER_CONTACT_EMAIL))
                    Toast.makeText(context, context.getString(R.string.account_email_copied), Toast.LENGTH_SHORT).show()
                    onDismiss()
                },
            ),
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.sync_ok),
                role = GlasmioAlertButtonRole.Default,
                onClick = onDismiss,
            ),
        ),
    )
}

@Composable
private fun ChangePasswordSheet(
    visible: Boolean,
    account: AccountSession?,
    onDismiss: () -> Unit,
    onChanged: (AccountSession) -> Unit,
) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    val scope = rememberCoroutineScope()
    val sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true)
    var current by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var showPasswords by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(visible) {
        if (!visible) {
            current = ""; newPassword = ""; confirm = ""; showPasswords = false; error = null
        }
    }
    val title = stringResource(R.string.account_change_password)
    val scroll = rememberScrollState()
    val transformation = if (showPasswords) VisualTransformation.None else PasswordVisualTransformation()

    fun submit() {
        val session = account ?: return
        error = when {
            newPassword.length < 8 -> R.string.account_error_password_length
            newPassword != confirm -> R.string.account_error_password_mismatch
            newPassword == current -> R.string.account_error_same_password
            else -> null
        }
        if (error != null) return
        busy = true
        scope.launch {
            try {
                val updated = withContext(Dispatchers.IO) {
                    val next = PocketBaseAccountApi.changePassword(session, current, newPassword)
                    AccountSessionStore.save(context, next)
                    next
                }
                Toast.makeText(context, context.getString(R.string.account_password_changed), Toast.LENGTH_SHORT).show()
                onChanged(updated)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: SignInDiagnosticException) {
                error = accountErrorMessage(e.code)
            } catch (e: Exception) {
                error = R.string.account_error_connection
            } finally {
                busy = false
            }
        }
    }

    GlasmioBottomSheet(
        visible = visible,
        sheetState = sheetState,
        onDismissRequest = { if (!busy) onDismiss() },
        dismissOnBackPress = !busy,
        dismissOnClickOutside = !busy,
        showGrabber = false,
        title = title,
        topBarBlurProgress = sheetScrollBlurProgress(scroll),
        topBar = {
            GlasmioSheetTopToolbar(title = title, navigation = {
                GlasmioSheetToolbarButton(onClick = onDismiss, enabled = !busy) {
                    SfIcon("xmark", stringResource(R.string.action_close))
                }
            })
        },
    ) {
        val sheetPadding = LocalGlasmioSheetContentPadding.current
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = sheetPadding.calculateTopPadding() + 16.dp,
                    bottom = sheetPadding.calculateBottomPadding() + 24.dp,
                ),
        ) {
            GlasmioGroupedList {
                GlasmioTextField(current, { current = it; error = null }, placeholder = stringResource(R.string.account_current_password),
                    enabled = !busy, showTopSeparator = false, visualTransformation = transformation,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), trailing = {
                        PasswordVisibilityToggle(showPasswords, enabled = !busy) { showPasswords = !showPasswords }
                    })
            }
            Spacer(Modifier.height(20.dp))
            GlasmioGroupedList {
                GlasmioTextField(newPassword, { newPassword = it; error = null }, placeholder = stringResource(R.string.account_new_password),
                    enabled = !busy, showTopSeparator = false, visualTransformation = transformation,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                GlasmioTextField(confirm, { confirm = it; error = null }, placeholder = stringResource(R.string.account_new_password_confirm),
                    enabled = !busy, visualTransformation = transformation,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
            }
            val mismatch = confirm.isNotEmpty() && confirm != newPassword
            val shownError = error ?: if (mismatch) R.string.account_error_password_mismatch else null
            if (shownError != null) {
                Text(
                    stringResource(shownError),
                    color = colors.destructive,
                    style = IosTypography.footnote,
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
                )
            } else {
                GlasmioGroupedTableFooter(stringResource(R.string.account_change_password_footer))
            }
            Spacer(Modifier.height(24.dp))
            ChronoPrimaryButton(
                text = title,
                enabled = current.isNotEmpty() && newPassword.length >= 8 && confirm == newPassword,
                busy = busy,
                onClick = ::submit,
            )
        }
    }
}

private fun saveSessionOrThrow(context: Context, session: AccountSession) {
    try {
        AccountSessionStore.save(context, session)
    } catch (e: Exception) {
        throw SignInDiagnosticException(
            code = "save_error",
            diagnostic = SignInDiagnostic(
                stage = SharedText.string(R.string.account_diag_stage_local_session_storage),
                summary = "${e::class.java.simpleName}: ${e.message ?: SharedText.string(R.string.account_diag_save_session_failed)}",
                details = e.stackTraceToString(),
            ),
            cause = e,
        )
    }
}

/** Formats PocketBase's "2026-12-12 10:00:00.000Z"; falls back to 7 days from now. */
internal fun formatAccountDeletionDate(raw: String?): String {
    val instant = raw?.trim()?.takeIf { it.isNotEmpty() }
        ?.let { runCatching { java.time.Instant.parse(it.replace(' ', 'T')) }.getOrNull() }
        ?: java.time.Instant.now().plus(java.time.Duration.ofDays(7))
    return java.time.format.DateTimeFormatter
        .ofLocalizedDateTime(java.time.format.FormatStyle.MEDIUM, java.time.format.FormatStyle.SHORT)
        .withZone(java.time.ZoneId.systemDefault())
        .format(instant)
}

@Composable
private fun DeleteAccountSheet(
    visible: Boolean,
    account: AccountSession?,
    onDismiss: () -> Unit,
    onScheduled: (deleteAfter: String) -> Unit,
) {
    val colors = GlasmioTheme.colors
    val scope = rememberCoroutineScope()
    val sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true)
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }
    var confirm by remember { mutableStateOf(false) }
    LaunchedEffect(visible) {
        if (!visible) {
            password = ""; showPassword = false; error = null; confirm = false
        }
    }
    val title = stringResource(R.string.account_delete)
    val scroll = rememberScrollState()

    fun submit() {
        val session = account ?: return
        busy = true
        error = null
        scope.launch {
            try {
                val deleteAfter = withContext(Dispatchers.IO) {
                    PocketBaseAccountApi.requestAccountDeletion(session, password)
                }
                onScheduled(deleteAfter)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: SignInDiagnosticException) {
                error = if (e.code == "wrong_password") R.string.account_error_wrong_password else accountErrorMessage(e.code)
            } catch (e: Exception) {
                error = R.string.account_error_connection
            } finally {
                busy = false
            }
        }
    }

    GlasmioBottomSheet(
        visible = visible,
        sheetState = sheetState,
        onDismissRequest = { if (!busy) onDismiss() },
        dismissOnBackPress = !busy,
        dismissOnClickOutside = !busy,
        showGrabber = false,
        title = title,
        topBarBlurProgress = sheetScrollBlurProgress(scroll),
        topBar = {
            GlasmioSheetTopToolbar(title = title, navigation = {
                GlasmioSheetToolbarButton(onClick = onDismiss, enabled = !busy) {
                    SfIcon("xmark", stringResource(R.string.action_close))
                }
            })
        },
    ) {
        val sheetPadding = LocalGlasmioSheetContentPadding.current
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = sheetPadding.calculateTopPadding() + 16.dp,
                    bottom = sheetPadding.calculateBottomPadding() + 24.dp,
                ),
        ) {
            Text(
                stringResource(R.string.account_delete_intro),
                style = IosTypography.subheadline,
                color = colors.secondaryContent,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            GlasmioGroupedList {
                listOf(
                    R.string.account_delete_item_sync,
                    R.string.account_delete_item_shared,
                    R.string.account_delete_item_account,
                ).forEachIndexed { index, item ->
                    Text(
                        stringResource(item),
                        style = IosTypography.body,
                        color = colors.content,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .glasmioGroupedListSeparator(colors.separator, visible = index > 0)
                            .padding(vertical = 12.dp),
                    )
                }
            }
            GlasmioGroupedTableFooter(stringResource(R.string.account_delete_local_note))
            Spacer(Modifier.height(20.dp))
            GlasmioGroupedList {
                GlasmioTextField(
                    password,
                    { password = it; error = null },
                    placeholder = stringResource(R.string.account_delete_password),
                    enabled = !busy,
                    showTopSeparator = false,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailing = {
                        PasswordVisibilityToggle(showPassword, enabled = !busy) { showPassword = !showPassword }
                    },
                )
            }
            error?.let {
                Text(
                    stringResource(it),
                    color = colors.destructive,
                    style = IosTypography.footnote,
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
                )
            }
            Spacer(Modifier.height(28.dp))
            // iOS uses a destructive Form row here, not a filled button.
            GlasmioGroupedList {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clickable(enabled = password.isNotEmpty() && !busy) { confirm = true },
                    contentAlignment = Alignment.Center,
                ) {
                    if (busy) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text(
                            title,
                            style = IosTypography.body,
                            color = colors.destructive.copy(alpha = if (password.isNotEmpty()) 1f else 0.4f),
                        )
                    }
                }
            }
        }
    }

    GlasmioAlertDialog(
        visible = visible && confirm,
        onDismissRequest = { confirm = false },
        title = stringResource(R.string.account_delete_confirm_title),
        message = stringResource(R.string.account_delete_confirm_message),
        messageColor = colors.secondaryContent,
        buttons = listOf(
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.sync_cancel_action),
                role = GlasmioAlertButtonRole.Cancel,
                onClick = { confirm = false },
            ),
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.account_delete_action),
                role = GlasmioAlertButtonRole.Destructive,
                onClick = { confirm = false; submit() },
            ),
        ),
    )
}

@Composable
private fun AccountDiagnosticSheet(
    visible: Boolean,
    diagnostic: SignInDiagnostic?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    val sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true)
    val title = stringResource(R.string.account_diagnostics_title)
    val diagnosticScroll = rememberScrollState()
    GlasmioBottomSheet(
        visible = visible,
        sheetState = sheetState,
        onDismissRequest = onDismiss,
        showGrabber = false,
        title = title,
        topBarBlurProgress = sheetScrollBlurProgress(diagnosticScroll),
        topBar = {
            GlasmioSheetTopToolbar(
                title = title,
                navigation = {
                    GlasmioSheetToolbarButton(onClick = onDismiss) {
                        SfIcon("xmark", stringResource(R.string.action_close))
                    }
                },
            )
        },
    ) {
        val sheetPadding = LocalGlasmioSheetContentPadding.current
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(diagnosticScroll)
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = sheetPadding.calculateTopPadding() + 8.dp,
                    bottom = sheetPadding.calculateBottomPadding() + 24.dp,
                ),
        ) {
            if (diagnostic != null) {
                GlasmioSectionTitle(stringResource(R.string.account_diagnostics_stage))
                GlasmioGroupedList {
                    DiagnosticTextRow(diagnostic.stage, showTopSeparator = false)
                }
                Spacer(Modifier.height(12.dp))
                GlasmioSectionTitle(stringResource(R.string.account_diagnostics_summary))
                GlasmioGroupedList {
                    DiagnosticTextRow(diagnostic.summary, showTopSeparator = false)
                }
                Spacer(Modifier.height(12.dp))
                GlasmioSectionTitle(stringResource(R.string.account_diagnostics_details))
                GlasmioGroupedList {
                    SelectionContainer {
                        Text(
                            text = diagnostic.details,
                            style = IosTypography.body.copy(
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = colors.secondaryContent,
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
                GlasmioButton(
                    modifier = Modifier.fillMaxWidth(),
                    size = GlasmioButtonSize.Large,
                    onClick = {
                        val payload = buildString {
                            appendLine("Stage: ${diagnostic.stage}")
                            appendLine("Reason: ${diagnostic.summary}")
                            appendLine()
                            append(diagnostic.details)
                        }
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText("Sign-In Diagnostics", payload))
                        Toast.makeText(
                            context,
                            context.getString(R.string.account_diagnostics_copied),
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                ) {
                    Text(stringResource(R.string.account_diagnostics_copy))
                }
            }
        }
    }
}

@Composable
private fun DiagnosticTextRow(
    text: String,
    showTopSeparator: Boolean,
) {
    val colors = GlasmioTheme.colors
    SelectionContainer {
        Text(
            text = text,
            style = IosTypography.body,
            color = colors.content,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .glasmioGroupedListSeparator(colors.separator, visible = showTopSeparator)
                .padding(vertical = 13.dp),
        )
    }
}

private const val ACCESS_LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"

private fun shouldRequestLocalNetworkPermission(context: Context, serverInput: String): Boolean {
    if (Build.VERSION.SDK_INT < 36) return false
    val permissionKnown = runCatching {
        context.packageManager.getPermissionInfo(ACCESS_LOCAL_NETWORK_PERMISSION, 0)
        true
    }.getOrDefault(false)
    if (!permissionKnown) return false
    if (context.checkSelfPermission(ACCESS_LOCAL_NETWORK_PERMISSION) == PackageManager.PERMISSION_GRANTED) {
        return false
    }
    val host = runCatching {
        java.net.URI(serverInput.trim().trimEnd('/')).host
    }.getOrNull()?.lowercase() ?: return false
    return host == "localhost" ||
        host.endsWith(".local") ||
        host.startsWith("10.") ||
        host.startsWith("192.168.") ||
        host.startsWith("127.") ||
        isPrivate172(host)
}

private fun isPrivate172(host: String): Boolean {
    if (!host.startsWith("172.")) return false
    val second = host.removePrefix("172.").substringBefore('.').toIntOrNull() ?: return false
    return second in 16..31
}
