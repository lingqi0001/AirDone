package com.todo.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioGroupedTableFooter
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioSegmentedControl

private const val WEB_APP_URL = "https://chrono.lmo2027.xyz"
private const val LAN_HOSTNAME = "chrono-sync.local"

private enum class WebSyncAlert { WifiOff, BluetoothOff, BluetoothPermission, BluetoothUnsupported }

/** "与网页端同步": pick Wi-Fi or Bluetooth, then follow the one-line instruction on the computer. */
@Composable
internal fun WebSyncPage(pageBackgroundColor: androidx.compose.ui.graphics.Color) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    val mode = LanSyncManager.webMode
    var alert by remember { mutableStateOf<WebSyncAlert?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        LanSyncManager.refreshWebChannel(context)
        alert = when (LanSyncManager.bluetoothIssue(context)) {
            BleIssue.Permission -> WebSyncAlert.BluetoothPermission
            BleIssue.Off -> WebSyncAlert.BluetoothOff
            BleIssue.Unsupported -> WebSyncAlert.BluetoothUnsupported
            null -> null
        }
    }

    // Checks the selected channel and asks for whatever is missing (permission is requested directly).
    fun check(selected: WebSyncMode) {
        LanSyncManager.refreshWebChannel(context)
        alert = when (selected) {
            WebSyncMode.Wifi -> if (LanSyncManager.localAddress == null) WebSyncAlert.WifiOff else null
            WebSyncMode.Bluetooth -> when (LanSyncManager.bluetoothIssue(context)) {
                BleIssue.Permission -> {
                    permissionLauncher.launch(LanSyncManager.BLE_PERMISSIONS)
                    null
                }
                BleIssue.Off -> WebSyncAlert.BluetoothOff
                BleIssue.Unsupported -> WebSyncAlert.BluetoothUnsupported
                null -> null
            }
        }
    }

    LanSyncKeepScreenOn()
    LaunchedEffect(Unit) {
        check(LanSyncManager.webMode)
    }
    // Coming back from system Settings: pick up the new Wi-Fi / Bluetooth state quietly.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                LanSyncManager.refreshWebChannel(context)
                if (alert == WebSyncAlert.WifiOff && LanSyncManager.localAddress != null) alert = null
                if ((alert == WebSyncAlert.BluetoothOff || alert == WebSyncAlert.BluetoothPermission) &&
                    LanSyncManager.bluetoothIssue(context) == null
                ) alert = null
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val title = stringResource(R.string.web_sync_title)
    AboutPageShell(title, pageBackgroundColor) {
        item {
            GlasmioSegmentedControl(
                items = listOf(
                    WebSyncMode.Wifi to "Wi-Fi",
                    WebSyncMode.Bluetooth to stringResource(R.string.web_sync_mode_bluetooth),
                ),
                selected = mode,
                onSelected = { selected ->
                    if (selected != mode) {
                        LanSyncManager.setWebMode(context, selected)
                        check(selected)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(16.dp))

            GlasmioGroupedList {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                ) {
                    Text(
                        text = stringResource(
                            if (mode == WebSyncMode.Wifi) R.string.web_sync_wifi_open else R.string.web_sync_ble_open,
                        ),
                        style = IosTypography.subheadline,
                        color = colors.secondaryContent,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.web_sync_path),
                        style = IosTypography.body,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.content,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            SecondaryPageSectionTitle(stringResource(R.string.web_sync_addresses))
            val copyLabel = stringResource(R.string.web_sync_copy)
            GlasmioGroupedList {
                when (mode) {
                    WebSyncMode.Wifi -> {
                        val port = LanHttpServer.port.takeIf { it > 0 } ?: 8765
                        val ip = LanSyncManager.localAddress
                        UrlRow("http://$LAN_HOSTNAME:$port", copyLabel, enabled = ip != null, first = true)
                        if (ip != null) {
                            UrlRow("http://$ip:$port", copyLabel, enabled = true, first = false)
                        } else {
                            GlasmioListRow(
                                title = stringResource(R.string.web_sync_no_wifi),
                                titleColor = colors.secondaryContent,
                                showDisclosure = false,
                            )
                        }
                    }
                    WebSyncMode.Bluetooth -> UrlRow(WEB_APP_URL, copyLabel, enabled = true, first = true)
                }
            }
            GlasmioGroupedTableFooter(
                stringResource(
                    if (mode == WebSyncMode.Wifi) R.string.web_sync_wifi_footer else R.string.web_sync_ble_footer,
                ),
            )
        }
    }

    val current = alert
    GlasmioAlertDialog(
        visible = current != null,
        onDismissRequest = { alert = null },
        title = when (current) {
            WebSyncAlert.WifiOff -> stringResource(R.string.web_sync_wifi_off_title)
            WebSyncAlert.BluetoothOff -> stringResource(R.string.web_sync_bt_off_title)
            WebSyncAlert.BluetoothPermission -> stringResource(R.string.web_sync_bt_permission_title)
            WebSyncAlert.BluetoothUnsupported -> stringResource(R.string.web_sync_bt_unsupported_title)
            null -> ""
        },
        message = when (current) {
            WebSyncAlert.WifiOff -> stringResource(R.string.web_sync_wifi_off_message)
            WebSyncAlert.BluetoothOff -> stringResource(R.string.web_sync_bt_off_message)
            WebSyncAlert.BluetoothPermission -> stringResource(R.string.web_sync_bt_permission_message)
            WebSyncAlert.BluetoothUnsupported -> stringResource(R.string.web_sync_bt_unsupported_message)
            null -> ""
        },
        messageColor = colors.secondaryContent,
        buttons = if (current == WebSyncAlert.BluetoothUnsupported) {
            listOf(
                GlasmioAlertButtonSpec(
                    stringResource(R.string.sync_ok),
                    { alert = null },
                    GlasmioAlertButtonRole.Default,
                ),
            )
        } else {
            listOf(
                GlasmioAlertButtonSpec(
                    stringResource(R.string.action_cancel),
                    { alert = null },
                    GlasmioAlertButtonRole.Cancel,
                ),
                GlasmioAlertButtonSpec(
                    stringResource(R.string.web_sync_open_settings),
                    {
                        val which = alert
                        alert = null
                        openSettingsFor(context, which)
                    },
                    GlasmioAlertButtonRole.Default,
                ),
            )
        },
    )
}

@Composable
private fun UrlRow(url: String, copyLabel: String, enabled: Boolean, first: Boolean) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    GlasmioListRow(
        title = url,
        showTopSeparator = !first,
        showDisclosure = false,
        enabled = enabled,
        titleColor = if (enabled) colors.content else colors.secondaryContent,
        onClick = { copyUrl(context, url) },
        trailing = { SfIcon("doc.on.doc", copyLabel, tint = if (enabled) colors.accent else colors.secondaryContent) },
    )
}

private fun copyUrl(context: Context, url: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("Reminders", url))
    // Android 13+ shows its own copied confirmation.
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(context, context.getString(R.string.web_sync_copied), Toast.LENGTH_SHORT).show()
    }
}

private fun openSettingsFor(context: Context, alert: WebSyncAlert?) {
    val intent = when (alert) {
        WebSyncAlert.WifiOff -> Intent(Settings.ACTION_WIFI_SETTINGS)
        WebSyncAlert.BluetoothOff -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
        WebSyncAlert.BluetoothPermission -> Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        )
        else -> return
    }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}
