package com.todo.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Gold = Color(0xFFFFC857)

@Composable
private fun LoggedOutHome(onSignIn: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        androidx.compose.material3.Button(onClick = onSignIn) {
            Text(stringResource(R.string.copy_logged_out_home_enter))
        }
    }
}

/** Modal: shows this device's Device ID and accepts the license the owner signed for it. */
@Composable
internal fun RedeemCodeDialog(onDismiss: () -> Unit, onRedeemed: () -> Unit) {
    val context = LocalContext.current
    val deviceId = remember { AccessGate.deviceId(context) }
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var copied by remember { mutableStateOf(false) }
    var failures by remember { mutableIntStateOf(0) }
    var lockedUntil by remember { mutableLongStateOf(0L) }

    fun submit() {
        val now = System.currentTimeMillis()
        if (now < lockedUntil) {
            val s = (lockedUntil - now) / 1000 + 1
            error = SharedText.string(R.string.copy_logged_out_home_too_many_tries_wait_s, "${s}")
            return
        }
        val r = AccessGate.redeem(context, text)
        if (r == AccessGate.Result.Valid) {
            onRedeemed()
            return
        }
        failures++
        if (failures >= 5) { lockedUntil = now + 30_000; failures = 0 }
        error = when (r) {
            AccessGate.Result.WrongDevice -> SharedText.string(R.string.copy_logged_out_home_this_license_is_for_another_device)
            AccessGate.Result.RedeemWindowClosed -> SharedText.string(R.string.copy_logged_out_home_redeem_window_24_h_has_closed_request_a_new_o)
            AccessGate.Result.NotYetIssued -> SharedText.string(R.string.copy_logged_out_home_phone_clock_looks_wrong_fix_it_and_retry)
            AccessGate.Result.Expired -> SharedText.string(R.string.copy_logged_out_home_license_has_expired)
            else -> SharedText.string(R.string.copy_logged_out_home_invalid_license)
        }
    }

    BackHandler(onBack = onDismiss)
    Box(
        Modifier.fillMaxSize().background(Color(0xAA000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
            .imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(24.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color(0xFF1C1C1E))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .verticalScroll(rememberScrollState())
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(SharedText.string(R.string.copy_logged_out_home_activate_chrono), color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(14.dp))
            Text(
                SharedText.string(R.string.copy_logged_out_home_1_send_this_device_id_to_the_owner),
                color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF2C2C2E))
                    .clickable {
                        clipboard.setText(androidx.compose.ui.text.AnnotatedString(deviceId))
                        copied = true
                    }
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    deviceId, color = Gold, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f),
                )
                Text(
                    if (copied) (SharedText.string(R.string.copy_logged_out_home_copied)) else (SharedText.string(R.string.copy_logged_out_home_copy)),
                    color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp,
                )
            }
            Spacer(Modifier.height(18.dp))
            Text(
                SharedText.string(R.string.copy_logged_out_home_2_paste_the_license_you_get_back_valid_for_24),
                color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            BasicTextField(
                value = text,
                onValueChange = { text = it; error = null },
                textStyle = TextStyle(color = Color.White, fontSize = 14.sp, fontFamily = FontFamily.Monospace),
                cursorBrush = SolidColor(Gold),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Ascii,
                ),
                decorationBox = { inner ->
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = 96.dp).clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF2C2C2E)).padding(14.dp),
                    ) {
                        if (text.isEmpty()) {
                            Text("XXXXXXXX-XXXXXXXX-…", color = Color.White.copy(alpha = 0.25f), fontSize = 14.sp, fontFamily = FontFamily.Monospace)
                        }
                        inner()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                error ?: " ",
                color = Color(0xFFFF6B6B), fontSize = 13.sp,
                modifier = Modifier.padding(top = 8.dp),
            )
            Spacer(Modifier.height(10.dp))
            val ready = text.length >= 100
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                    .background(if (ready) Gold else Gold.copy(alpha = 0.35f))
                    .clickable(enabled = ready) { submit() }
                    .padding(vertical = 13.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(SharedText.string(R.string.copy_logged_out_home_activate), color = Color(0xFF2A1B00), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** Welcome screen shown before the user enters the app; requires a valid device license to unlock. */
@Composable
internal fun LoggedOutRoot(onUnlocked: () -> Unit) {
    var showRedeem by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        LoggedOutHome(onSignIn = { showRedeem = true })
        if (showRedeem) {
            RedeemCodeDialog(
                onDismiss = { showRedeem = false },
                onRedeemed = {
                    showRedeem = false
                    onUnlocked()
                },
            )
        }
    }
}
