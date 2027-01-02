package com.todo.app

import android.Manifest
import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioGroupedTableFooter
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioSwitch
import java.text.DateFormat
import java.util.Date

internal fun backgroundGuide(maker: String, brand: String): Int {
    val names = setOf(maker.lowercase(), brand.lowercase())
    return when {
        names.any { it in setOf("xiaomi", "redmi", "poco") } -> R.string.delivery_xiaomi
        "samsung" in names -> R.string.delivery_samsung
        "huawei" in names || "honor" in names -> R.string.delivery_huawei
        "vivo" in names || "iqoo" in names -> R.string.delivery_vivo
        names.any { it in setOf("oppo", "realme", "oneplus") } -> R.string.delivery_oppo
        else -> R.string.delivery_other
    }
}

private fun Context.openDeliverySettings(vararg intents: Intent) {
    val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
    for (candidate in intents.toList() + details) {
        if (runCatching { startActivity(candidate.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
    }
    Toast.makeText(this, R.string.delivery_open_manually, Toast.LENGTH_LONG).show()
}

// Vendor screens vary by OS version. Try only the matching device family, then app details.
private fun Context.openBackgroundSettings(device: Int) {
    fun screen(pkg: String, activity: String) = Intent().setClassName(pkg, activity)
    when (device) {
        R.string.delivery_xiaomi -> openDeliverySettings(
            Intent("miui.intent.action.OP_AUTO_START").setPackage("com.miui.securitycenter"),
            screen("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
        )
        R.string.delivery_samsung -> openDeliverySettings(
            screen("com.samsung.android.lool", "com.samsung.android.sm.ui.battery.BatteryActivity"),
            screen("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"),
        )
        R.string.delivery_huawei -> openDeliverySettings(
            screen("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
        )
        R.string.delivery_oppo -> openDeliverySettings(
            screen("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
            screen("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"),
        )
        R.string.delivery_vivo -> openDeliverySettings(
            screen("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
            screen("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"),
        )
        else -> openDeliverySettings()
    }
}

private fun Context.openNotifications(channel: String? = null) {
    val action = if (channel == null) Settings.ACTION_APP_NOTIFICATION_SETTINGS else Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS
    openDeliverySettings(Intent(action).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        if (channel != null) putExtra(Settings.EXTRA_CHANNEL_ID, channel)
    })
}

private data class DeliveryStatus(
    val appEnabled: Boolean,
    val standard: Int,
    val urgent: Int,
    val exact: Boolean,
    val restricted: Boolean,
    val exempt: Boolean,
)

private fun inspectDelivery(context: Context): DeliveryStatus {
    ReminderAlarmScheduler.ensureNotificationChannels(context)
    val nm = context.getSystemService(NotificationManager::class.java)
    val allowed = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    return DeliveryStatus(
        allowed && nm?.areNotificationsEnabled() == true,
        nm?.getNotificationChannel(ReminderAlarmScheduler.CHANNEL_STANDARD)?.importance ?: NotificationManager.IMPORTANCE_NONE,
        nm?.getNotificationChannel(ReminderAlarmScheduler.CHANNEL_URGENT)?.importance ?: NotificationManager.IMPORTANCE_NONE,
        ReminderDelivery.canExact(context),
        context.getSystemService(ActivityManager::class.java)?.isBackgroundRestricted == true,
        context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true,
    )
}

@Composable
private fun rememberDeliveryStatus(): DeliveryStatus {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var status by remember(context) { mutableStateOf(inspectDelivery(context)) }
    DisposableEffect(context, owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) status = inspectDelivery(context)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    return status
}

// Only local editor saves trigger the guide. Sync, reboot and rescheduling never request UI.
internal val LocalReminderScheduled = staticCompositionLocalOf<(ListReminder, ListReminder?) -> Unit> { { _, _ -> } }
private const val BACKGROUND_GUIDE_SHOWN = "backgroundGuideShown"

internal fun needsBackgroundGuide(reminder: ListReminder, previous: ListReminder?, shown: Boolean): Boolean =
    !shown && reminder.dateEnabled && reminder.timeEnabled && !reminder.completed && reminder.dueAt != null &&
        (previous == null || !previous.dateEnabled || !previous.timeEnabled || previous.dueAt != reminder.dueAt)

internal fun Context.backgroundGuideShown() = ReminderDelivery.prefs(this).getBoolean(BACKGROUND_GUIDE_SHOWN, false)

internal fun shouldOfferBackgroundGuide(
    device: Int, restricted: Boolean, notificationsEnabled: Boolean, channelEnabled: Boolean,
) = notificationsEnabled && channelEnabled && (restricted || device != R.string.delivery_other)

@Composable
internal fun BackgroundGuideDialog(urgent: Boolean?, editorOpen: Boolean, onConsumed: () -> Unit) {
    val context = LocalContext.current
    val device = backgroundGuide(Build.MANUFACTURER.orEmpty(), Build.BRAND.orEmpty())
    var visible by rememberSaveable { mutableStateOf(false) }
    if (urgent != null && !editorOpen) {
        // The editor can remain open while Android asks for notification permission.
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        val state by lifecycle.currentStateFlow.collectAsState()
        LaunchedEffect(state, urgent) {
            if (state != Lifecycle.State.RESUMED) return@LaunchedEffect
            val store = ReminderDelivery.prefs(context)
            val status = inspectDelivery(context)
            val channel = if (urgent) status.urgent else status.standard
            val eligible = shouldOfferBackgroundGuide(
                device, status.restricted, status.appEnabled, channel != NotificationManager.IMPORTANCE_NONE,
            )
            if (eligible && !context.backgroundGuideShown()) {
                store.edit().putBoolean(BACKGROUND_GUIDE_SHOWN, true).apply()
                visible = true
            }
            onConsumed()
        }
    }
    GlasmioAlertDialog(
        visible = visible && !editorOpen,
        onDismissRequest = { visible = false },
        title = stringResource(R.string.delivery_guide_title),
        message = stringResource(device),
        buttons = listOf(
            GlasmioAlertButtonSpec(stringResource(R.string.delivery_guide_skip), { visible = false }, GlasmioAlertButtonRole.Cancel),
            GlasmioAlertButtonSpec(stringResource(R.string.delivery_guide_open), {
                visible = false
                context.openBackgroundSettings(device)
            }),
        ),
    )
}

@Composable
internal fun StandardReminderHint(urgentStatus: UrgentCapabilityStatus) {
    val context = LocalContext.current
    val status = rememberDeliveryStatus()
    val issue = when {
        !urgentStatus.notificationsGranted -> R.string.delivery_hint_app
        status.standard == NotificationManager.IMPORTANCE_NONE -> R.string.delivery_hint_channel
        !urgentStatus.exactAlarmGranted -> R.string.delivery_hint_exact
        status.restricted -> R.string.delivery_hint_background
        else -> return
    }
    Text(
        stringResource(issue), color = NewReminderPalette.accentBlue(), fontSize = 14.sp, lineHeight = 19.sp,
        modifier = Modifier.fillMaxWidth().clickable {
            when (issue) {
                R.string.delivery_hint_app -> context.openNotifications()
                R.string.delivery_hint_channel -> context.openNotifications(ReminderAlarmScheduler.CHANNEL_STANDARD)
                R.string.delivery_hint_exact -> ReminderAlarmScheduler.openExactAlarmSettings(context)
                else -> context.openDeliverySettings()
            }
        }.padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

private fun channelLabel(importance: Int): Int = when {
    importance == NotificationManager.IMPORTANCE_NONE -> R.string.delivery_off
    importance < NotificationManager.IMPORTANCE_DEFAULT -> R.string.delivery_quiet
    else -> R.string.delivery_on
}

@Composable
internal fun ReminderSettingsPage(background: Color) {
    val context = LocalContext.current
    val status = rememberDeliveryStatus()
    val store = remember(context) { ReminderDelivery.prefs(context) }
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(store) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key?.startsWith("pending/") != true) revision++
        }
        store.registerOnSharedPreferenceChangeListener(listener)
        onDispose { store.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val data = remember(revision, store) { store.all }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) context.openNotifications()
    }
    val device = backgroundGuide(Build.MANUFACTURER.orEmpty(), Build.BRAND.orEmpty())
    fun stamp(ms: Long) = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM).format(Date(ms))
    val enabled = stringResource(R.string.delivery_on)
    val disabled = stringResource(R.string.delivery_off)
    val whenExact = if (status.exact) enabled else stringResource(R.string.delivery_inexact)
    val enhanced = data["enhanced"] == true
    AboutPageShell(stringResource(R.string.reminder_alarm_permissions), background) {
        item {
            SecondaryPageSectionTitle(stringResource(R.string.delivery_standard))
            GlasmioGroupedList {
                GlasmioListRow(title = stringResource(R.string.delivery_app), detail = if (status.appEnabled) enabled else disabled,
                    showTopSeparator = false, onClick = {
                        if (Build.VERSION.SDK_INT >= 33 && !status.appEnabled &&
                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        ) launcher.launch(Manifest.permission.POST_NOTIFICATIONS) else context.openNotifications()
                    })
                GlasmioListRow(title = stringResource(R.string.delivery_channel), detail = stringResource(channelLabel(status.standard)),
                    onClick = { context.openNotifications(ReminderAlarmScheduler.CHANNEL_STANDARD) })
                if (Build.VERSION.SDK_INT >= 31) {
                    GlasmioListRow(title = stringResource(R.string.delivery_exact), detail = whenExact,
                        onClick = { ReminderAlarmScheduler.openExactAlarmSettings(context) })
                }
                GlasmioListRow(title = stringResource(R.string.delivery_enhanced),
                    trailing = { GlasmioSwitch(checked = enhanced, onCheckedChange = { value ->
                        if (value && !status.exact) ReminderAlarmScheduler.openExactAlarmSettings(context)
                        else ReminderDelivery.setEnhanced(context, value)
                    }) })
            }
            GlasmioGroupedTableFooter(stringResource(if (status.exact) R.string.delivery_enhanced_note else R.string.delivery_hint_exact))
            Spacer(Modifier.height(20.dp))
        }
        item {
            SecondaryPageSectionTitle(stringResource(R.string.delivery_background))
            GlasmioGroupedList {
                GlasmioListRow(title = stringResource(R.string.delivery_app_battery), showTopSeparator = false,
                    detail = stringResource(if (status.restricted) R.string.delivery_restricted else R.string.delivery_review),
                    onClick = { context.openDeliverySettings() })
                GlasmioListRow(title = stringResource(R.string.delivery_optimization),
                    detail = stringResource(if (status.exempt) R.string.delivery_exempt else R.string.delivery_managed),
                    onClick = { context.openDeliverySettings(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) })
                if (device != R.string.delivery_other) {
                    val label = if (device == R.string.delivery_samsung) R.string.delivery_sleep else R.string.delivery_autostart
                    GlasmioListRow(title = stringResource(label), onClick = { context.openBackgroundSettings(device) })
                }
            }
            GlasmioGroupedTableFooter(stringResource(device))
            Spacer(Modifier.height(20.dp))
        }
        item {
            SecondaryPageSectionTitle(stringResource(R.string.delivery_diagnostics))
            GlasmioGroupedList {
                GlasmioListRow(title = stringResource(R.string.delivery_test), showTopSeparator = false,
                    onClick = {
                        when {
                            !status.appEnabled -> context.openNotifications()
                            status.standard == NotificationManager.IMPORTANCE_NONE -> context.openNotifications(ReminderAlarmScheduler.CHANNEL_STANDARD)
                            else -> {
                                val ok = ReminderDelivery.scheduleTest(context)
                                Toast.makeText(context, if (ok) R.string.delivery_test_started else R.string.delivery_failed, Toast.LENGTH_LONG).show()
                            }
                        }
                    })
                for (test in listOf(true, false)) {
                    val plan = data[if (test) "testAt" else "planned"] as? Long ?: continue
                    if (plan <= 0) continue
                    val received = data[if (test) "testReceived" else "received"] as? Long
                    val result = when {
                        received == null -> R.string.delivery_waiting
                        data[if (test) "testPosted" else "posted"] != true -> R.string.delivery_blocked
                        !test && data["recovered"] == true -> R.string.delivery_recovered
                        else -> R.string.delivery_posted
                    }
                    GlasmioListRow(title = stringResource(if (test) R.string.delivery_last_test else R.string.delivery_last),
                        detail = stringResource(result))
                    Text(
                        stringResource(R.string.delivery_times, stamp(plan), received?.let(::stamp) ?: "—"),
                        color = GlasmioTheme.colors.secondaryContent, fontSize = 14.sp, lineHeight = 20.sp,
                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    )
                }
                (data["failedAt"] as? Long)?.let { at ->
                    GlasmioListRow(title = stringResource(R.string.delivery_last_failure), subtitle = stamp(at))
                }
            }
            GlasmioGroupedTableFooter(stringResource(R.string.delivery_test_note))
            Spacer(Modifier.height(20.dp))
        }
        item {
            SecondaryPageSectionTitle(stringResource(R.string.notification_channel_urgent))
            GlasmioGroupedList {
                GlasmioListRow(title = stringResource(R.string.delivery_channel), detail = stringResource(channelLabel(status.urgent)),
                    showTopSeparator = false, onClick = { context.openNotifications(ReminderAlarmScheduler.CHANNEL_URGENT) })
                GlasmioListRow(title = stringResource(R.string.delivery_urgent_settings), onClick = {
                    ReminderAlarmScheduler.openAlarmOrNotificationSettings(context, ReminderAlarmScheduler.inspectUrgentCapabilities(context))
                })
                GlasmioListRow(title = stringResource(R.string.delivery_dnd), onClick = {
                    context.openDeliverySettings(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                })
            }
            GlasmioGroupedTableFooter(stringResource(R.string.delivery_urgent_note))
            Spacer(Modifier.height(24.dp))
        }
    }
}
