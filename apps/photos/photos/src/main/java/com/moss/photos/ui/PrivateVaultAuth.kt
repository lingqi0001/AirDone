package com.moss.photos.ui

import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.moss.photos.theme.PhotosPalette
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonLayout
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioAlertFieldGroup
import io.github.neoruaa.glasmio.ui.GlasmioAlertTextField
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioButtonSize
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioTextField
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * Persistence for Photos privacy vault lock protecting "已隐藏" and "最近删除".
 * Supports both Android system biometrics/screen lock AND an optional user-defined passcode.
 */
object PrivateVaultPrefs {
    private const val PREFS = "photos_private_vault_prefs"
    private const val KEY_LOCK_ENABLED = "vault_lock_enabled"
    private const val KEY_PASSCODE_SALT = "vault_passcode_salt"
    private const val KEY_PASSCODE_HASH = "vault_passcode_hash"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isLockEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_LOCK_ENABLED, true)

    fun setLockEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_LOCK_ENABLED, enabled).apply()
    }

    fun hasPasscode(context: Context): Boolean =
        !prefs(context).getString(KEY_PASSCODE_HASH, null).isNullOrBlank()

    fun setPasscode(context: Context, passcode: String) {
        val clean = passcode.trim()
        require(clean.length >= 4) { "密码至少需要 4 位" }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = hashPasscode(salt, clean)
        val enc = Base64.getEncoder()
        prefs(context).edit()
            .putString(KEY_PASSCODE_SALT, enc.encodeToString(salt))
            .putString(KEY_PASSCODE_HASH, enc.encodeToString(hash))
            .putBoolean(KEY_LOCK_ENABLED, true)
            .apply()
    }

    fun clearPasscode(context: Context) {
        prefs(context).edit()
            .remove(KEY_PASSCODE_SALT)
            .remove(KEY_PASSCODE_HASH)
            .apply()
    }

    fun verifyPasscode(context: Context, passcode: String): Boolean {
        val p = prefs(context)
        val saltB64 = p.getString(KEY_PASSCODE_SALT, null) ?: return false
        val expectedB64 = p.getString(KEY_PASSCODE_HASH, null) ?: return false
        val dec = Base64.getDecoder()
        val salt = runCatching { dec.decode(saltB64) }.getOrNull() ?: return false
        val expected = runCatching { dec.decode(expectedB64) }.getOrNull() ?: return false
        val actual = hashPasscode(salt, passcode.trim())
        return MessageDigest.isEqual(expected, actual)
    }

    private fun hashPasscode(salt: ByteArray, passcode: String): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = salt + passcode.toByteArray(Charsets.UTF_8)
        var out = digest.digest(input)
        // Light key stretching to slow brute-force attempts on local prefs.
        repeat(4096) {
            digest.reset()
            digest.update(salt)
            out = digest.digest(out)
        }
        return out
    }
}

private fun Context.findComponentActivity(): ComponentActivity? {
    var cur: Context? = this
    while (cur is ContextWrapper) {
        if (cur is ComponentActivity) return cur
        cur = cur.baseContext
    }
    return null
}

fun canUseDeviceAuth(context: Context): Boolean {
    val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
    if (km?.isDeviceSecure == true) return true
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val bm = context.getSystemService(BiometricManager::class.java)
        val flags = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        return bm?.canAuthenticate(flags) == BiometricManager.BIOMETRIC_SUCCESS
    }
    return false
}

/**
 * Triggers Android's native BiometricPrompt (fingerprint / face / screen PIN or pattern)
 * without requiring androidx.biometric.
 */
fun launchDeviceVaultAuth(
    context: Context,
    title: String,
    subtitle: String,
    onSuccess: () -> Unit,
    onFailure: (String?) -> Unit,
): CancellationSignal? {
    val activity = context.findComponentActivity()
    if (activity == null || !canUseDeviceAuth(context)) {
        onFailure("当前设备未开启指纹或锁屏密码，请先设置独立隐私密码")
        return null
    }
    val signal = CancellationSignal()
    val builder = BiometricPrompt.Builder(activity)
        .setTitle(title)
        .setSubtitle(subtitle)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        builder.setAllowedAuthenticators(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL,
        )
    } else {
        @Suppress("DEPRECATION")
        builder.setDeviceCredentialAllowed(true)
    }
    val prompt = builder.build()
    runCatching {
        prompt.authenticate(
            signal,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                    val userCanceled = errorCode == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED ||
                        errorCode == BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                    onFailure(if (userCanceled) null else errString?.toString() ?: "验证未通过")
                }

                override fun onAuthenticationFailed() {
                    // System prompt displays retry message; keep waiting.
                }
            },
        )
    }.onFailure { err ->
        onFailure(err.message ?: "无法调起系统验证")
        return null
    }
    return signal
}

/**
 * Full-screen iOS Photos / Notes style lock gate shown before revealing "已隐藏" or "最近删除".
 * Supports custom privacy password AND system fingerprint/face/screen lock seamlessly.
 */
@Composable
fun PrivateVaultLockGate(
    title: String,
    onUnlocked: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bg = if (colors.isDark) Color.Black else Color.White
    val gateBackdrop = rememberCanvasBackdrop(bg)

    var hasPasscode by remember { mutableStateOf(PrivateVaultPrefs.hasPasscode(context)) }
    val deviceSecure = remember { canUseDeviceAuth(context) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showSetupPasscodeDialog by remember { mutableStateOf(false) }
    var activeSignal by remember { mutableStateOf<CancellationSignal?>(null) }

    val triggerDevicePrompt = {
        errorText = null
        activeSignal?.cancel()
        activeSignal = launchDeviceVaultAuth(
            context = context,
            title = "解锁「$title」",
            subtitle = "验证身份以查看受保护的照片",
            onSuccess = onUnlocked,
            onFailure = { msg -> if (!msg.isNullOrBlank()) errorText = msg },
        )
    }

    LaunchedEffect(Unit) {
        if (!hasPasscode && deviceSecure) {
            triggerDevicePrompt()
        }
    }

    DisposableEffect(Unit) {
        onDispose { activeSignal?.cancel() }
    }

    GlasmioBackdropProvider(gateBackdrop) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bg)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = statusBarTop + 10.dp, start = 16.dp),
            ) {
                GlasmioIconButton(
                    onClick = onBack,
                    size = 44.dp,
                    style = GlassSurfaceStyle.Navigation,
                ) {
                    SfIcon("chevron.left", "返回", size = 18.dp, tint = colors.content)
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp),
            ) {
                // Giant soft-gray iOS padlock matching Notes' lock gate
                Box(
                    modifier = Modifier.size(width = 136.dp, height = 148.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val lockFill = if (colors.isDark) Color(0xFF2C2C2E) else Color(0xFFE4E4E7)
                    Canvas(modifier = Modifier.size(width = 106.dp, height = 132.dp)) {
                        val w = size.width
                        val h = size.height
                        val shackleStroke = w * 0.135f
                        val shackleOuterW = w * 0.64f
                        val left = (w - shackleOuterW) / 2f + shackleStroke / 2f
                        val right = (w + shackleOuterW) / 2f - shackleStroke / 2f
                        val arcW = right - left
                        val bodyTop = h * 0.42f
                        val path = Path().apply {
                            moveTo(left, bodyTop + shackleStroke * 0.4f)
                            lineTo(left, shackleStroke / 2f + arcW / 2f)
                            arcTo(
                                rect = Rect(left, shackleStroke / 2f, right, shackleStroke / 2f + arcW),
                                startAngleDegrees = 180f,
                                sweepAngleDegrees = 180f,
                                forceMoveTo = false,
                            )
                            lineTo(right, bodyTop + shackleStroke * 0.4f)
                        }
                        drawPath(
                            path = path,
                            color = lockFill,
                            style = Stroke(width = shackleStroke, cap = StrokeCap.Round),
                        )
                        drawRoundRect(
                            color = lockFill,
                            topLeft = Offset(0f, bodyTop),
                            size = Size(w, h - bodyTop),
                            cornerRadius = CornerRadius(w * 0.18f, w * 0.18f),
                        )
                    }
                    if (deviceSecure) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .offset(x = (-2).dp, y = (-2).dp)
                                .size(54.dp)
                                .shadow(10.dp, CircleShape)
                                .clip(CircleShape)
                                .background(if (colors.isDark) Color(0xFF1C1C1E) else Color.White)
                                .clickable(onClick = triggerDevicePrompt),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Fingerprint,
                                contentDescription = "指纹解锁",
                                tint = PhotosPalette.HeartPink,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                    }
                }

                Text(
                    text = "「$title」已锁定",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.content,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = when {
                        hasPasscode -> "输入隐私密码${if (deviceSecure) "，或使用指纹 / 锁屏密码" else ""}以查看"
                        deviceSecure -> "需要通过指纹、面容或锁屏密码验证身份"
                        else -> "当前设备未开启锁屏密码，请先设置独立隐私密码以保护「$title」"
                    },
                    style = IosTypography.subheadline,
                    color = colors.secondaryContent,
                    textAlign = TextAlign.Center,
                )

                if (hasPasscode) {
                    Spacer(Modifier.height(4.dp))
                    GlasmioGroupedList {
                        GlasmioTextField(
                            value = password,
                            onValueChange = {
                                password = it
                                errorText = null
                            },
                            placeholder = "输入隐私密码",
                            showTopSeparator = false,
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            trailing = {
                                Text(
                                    text = if (showPassword) "隐藏" else "显示",
                                    style = IosTypography.footnote,
                                    color = PhotosPalette.Terracotta,
                                    modifier = Modifier
                                        .clickable { showPassword = !showPassword }
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                )
                            },
                        )
                    }
                }

                errorText?.let { msg ->
                    Text(
                        text = msg,
                        style = IosTypography.footnote,
                        color = PhotosPalette.DestructiveRed,
                        textAlign = TextAlign.Center,
                    )
                }

                Spacer(Modifier.height(4.dp))
                val baseColors = LocalGlassColors.current
                CompositionLocalProvider(
                    LocalGlassColors provides baseColors.copy(prominentContainer = PhotosPalette.Terracotta),
                ) {
                    GlasmioButton(
                        onClick = {
                            when {
                                hasPasscode -> {
                                    if (PrivateVaultPrefs.verifyPasscode(context, password)) {
                                        password = ""
                                        errorText = null
                                        onUnlocked()
                                    } else {
                                        errorText = "密码不正确，请重试"
                                    }
                                }
                                deviceSecure -> triggerDevicePrompt()
                                else -> showSetupPasscodeDialog = true
                            }
                        },
                        enabled = !hasPasscode || password.isNotBlank(),
                        size = GlasmioButtonSize.Large,
                        emphasis = GlassEmphasis.Prominent,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = when {
                                hasPasscode -> "验证密码并解锁"
                                deviceSecure -> "使用指纹 / 锁屏密码解锁"
                                else -> "设置隐私密码"
                            },
                            color = PhotosPalette.TerracottaOnPrimary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                if (hasPasscode && deviceSecure) {
                    GlasmioButton(
                        onClick = triggerDevicePrompt,
                        size = GlasmioButtonSize.Medium,
                        style = GlassSurfaceStyle.Navigation,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fingerprint,
                            contentDescription = null,
                            tint = colors.content,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("使用指纹 / 锁屏密码", color = colors.content, fontWeight = FontWeight.Medium)
                    }
                } else if (!hasPasscode && deviceSecure) {
                    GlasmioButton(
                        onClick = { showSetupPasscodeDialog = true },
                        size = GlasmioButtonSize.Medium,
                        style = GlassSurfaceStyle.Navigation,
                    ) {
                        Text("改为设置独立隐私密码", color = colors.secondaryContent, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }

        VaultPasscodeSetupDialog(
            visible = showSetupPasscodeDialog,
            hasExistingPasscode = hasPasscode,
            onSaved = {
                hasPasscode = true
                showSetupPasscodeDialog = false
                errorText = null
            },
            onCleared = {
                hasPasscode = false
                showSetupPasscodeDialog = false
            },
            onDismiss = { showSetupPasscodeDialog = false },
        )
    }
}

/**
 * GlasmioAlertDialog for configuring or clearing the optional private vault passcode.
 */
@Composable
fun VaultPasscodeSetupDialog(
    visible: Boolean,
    hasExistingPasscode: Boolean,
    onSaved: () -> Unit,
    onCleared: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var pin1 by remember(visible) { mutableStateOf(TextFieldValue("")) }
    var pin2 by remember(visible) { mutableStateOf(TextFieldValue("")) }
    var err by remember(visible) { mutableStateOf<String?>(null) }

    val buttons = buildList {
        add(
            GlasmioAlertButtonSpec(
                label = "取消",
                role = GlasmioAlertButtonRole.Cancel,
                onClick = onDismiss,
            ),
        )
        if (hasExistingPasscode) {
            add(
                GlasmioAlertButtonSpec(
                    label = "移除密码",
                    role = GlasmioAlertButtonRole.Destructive,
                    onClick = {
                        PrivateVaultPrefs.clearPasscode(context)
                        onCleared()
                    },
                ),
            )
        }
        add(
            GlasmioAlertButtonSpec(
                label = "保存",
                role = GlasmioAlertButtonRole.Default,
                enabled = pin1.text.length >= 4 && pin2.text.isNotEmpty(),
                onClick = {
                    when {
                        pin1.text.trim().length < 4 -> err = "密码至少需要 4 位"
                        pin1.text != pin2.text -> err = "两次输入的密码不一致"
                        else -> {
                            PrivateVaultPrefs.setPasscode(context, pin1.text)
                            onSaved()
                        }
                    }
                },
            ),
        )
    }

    GlasmioAlertDialog(
        visible = visible,
        onDismissRequest = onDismiss,
        title = if (hasExistingPasscode) "修改隐私密码" else "设置隐私密码",
        message = err ?: "用于解锁「已隐藏」与「最近删除」（至少 4 位）。",
        buttonLayout = if (buttons.size == 2) GlasmioAlertButtonLayout.SideBySide else GlasmioAlertButtonLayout.Stacked,
        buttons = buttons,
    ) {
        GlasmioAlertFieldGroup {
            GlasmioTextField(
                value = pin1.text,
                onValueChange = { pin1 = TextFieldValue(it); err = null },
                placeholder = "输入新密码（至少 4 位）",
                showTopSeparator = false,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            )
            GlasmioTextField(
                value = pin2.text,
                onValueChange = { pin2 = TextFieldValue(it); err = null },
                placeholder = "再次确认密码",
                showTopSeparator = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            )
        }
    }
}
