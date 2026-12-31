package com.todo.app

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.content.Context
import android.os.Build
import android.os.ParcelUuid
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

@SuppressLint("MissingPermission")
internal object BleSyncServer {
    private const val TAG = "BleSyncServer"
    val SERVICE_UUID: UUID = UUID.fromString("0000c0de-0000-1000-8000-00805f9b34fb")
    val RX_CHAR_UUID: UUID = UUID.fromString("0000c0df-0000-1000-8000-00805f9b34fb")
    val TX_CHAR_UUID: UUID = UUID.fromString("0000c0e0-0000-1000-8000-00805f9b34fb")
    private val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    @Volatile var isRunning: Boolean = false
        private set

    private var scope: CoroutineScope? = null
    private var gattServer: BluetoothGattServer? = null
    private var advertiser: BluetoothLeAdvertiser? = null
    private var txChar: BluetoothGattCharacteristic? = null
    private val tokens = ConcurrentHashMap<String, Long>()
    private val tokenClients = ConcurrentHashMap<String, String>()
    private val deviceMtus = ConcurrentHashMap<String, Int>()
    private val rxBuffers = ConcurrentHashMap<String, ByteArrayOutputStream>()
    private val sendMutex = Mutex()
    @Volatile private var notifyWaiter: CompletableDeferred<Unit>? = null
    private val rng = SecureRandom()

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings) {
            Log.d(TAG, "BLE advertising started")
        }

        override fun onStartFailure(errorCode: Int) {
            Log.w(TAG, "BLE advertising failed: $errorCode")
        }
    }

    fun start(
        context: Context,
        deviceName: String,
        syncWeb: suspend (clientKey: String, remote: TodoBackup) -> AppSnapshot,
        onConfirm: suspend (peerName: String, code: String) -> Boolean,
    ): Boolean {
        if (isRunning) return true
        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager ?: return false
        val adapter = btManager.adapter ?: return false
        if (!adapter.isEnabled) return false

        val s = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = s

        val callback = object : BluetoothGattServerCallback() {
            override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    rxBuffers.remove(device.address)
                    deviceMtus.remove(device.address)
                }
            }

            override fun onMtuChanged(device: BluetoothDevice, mtu: Int) {
                deviceMtus[device.address] = mtu
            }

            override fun onDescriptorWriteRequest(
                device: BluetoothDevice,
                requestId: Int,
                descriptor: BluetoothGattDescriptor,
                preparedWrite: Boolean,
                responseNeeded: Boolean,
                offset: Int,
                value: ByteArray?,
            ) {
                if (responseNeeded) {
                    gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null)
                }
            }

            override fun onNotificationSent(device: BluetoothDevice, status: Int) {
                notifyWaiter?.complete(Unit)
            }

            override fun onCharacteristicWriteRequest(
                device: BluetoothDevice,
                requestId: Int,
                characteristic: BluetoothGattCharacteristic,
                preparedWrite: Boolean,
                responseNeeded: Boolean,
                offset: Int,
                value: ByteArray?,
            ) {
                if (characteristic.uuid != RX_CHAR_UUID || value == null || value.isEmpty()) {
                    if (responseNeeded) {
                        gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_FAILURE, 0, null)
                    }
                    return
                }
                val flag = value[0].toInt() and 0xFF
                val buf = rxBuffers.getOrPut(device.address) { ByteArrayOutputStream() }
                if (value.size > 1) {
                    buf.write(value, 1, value.size - 1)
                }
                if (responseNeeded) {
                    gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null)
                }
                if (flag == 0x02) {
                    val text = buf.toByteArray().toString(Charsets.UTF_8)
                    buf.reset()
                    s.launch {
                        handleFrame(device, text, deviceName, syncWeb, onConfirm)
                    }
                }
            }
        }

        val server = runCatching { btManager.openGattServer(context.applicationContext, callback) }.getOrNull()
            ?: run {
                s.cancel()
                return false
            }
        gattServer = server

        val rx = BluetoothGattCharacteristic(
            RX_CHAR_UUID,
            BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
            BluetoothGattCharacteristic.PERMISSION_WRITE,
        )
        val tx = BluetoothGattCharacteristic(
            TX_CHAR_UUID,
            BluetoothGattCharacteristic.PROPERTY_NOTIFY,
            BluetoothGattCharacteristic.PERMISSION_READ,
        )
        tx.addDescriptor(
            BluetoothGattDescriptor(
                CCCD_UUID,
                BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE,
            )
        )
        txChar = tx

        val service = BluetoothGattService(SERVICE_UUID, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        service.addCharacteristic(rx)
        service.addCharacteristic(tx)
        server.addService(service)

        val adv = adapter.bluetoothLeAdvertiser
        advertiser = adv
        if (adv != null) {
            val settings = AdvertiseSettings.Builder()
                .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
                .setConnectable(true)
                .setTimeout(0)
                .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
                .build()
            val data = AdvertiseData.Builder()
                .setIncludeDeviceName(true)
                .addServiceUuid(ParcelUuid(SERVICE_UUID))
                .build()
            runCatching { adv.startAdvertising(settings, data, advertiseCallback) }
        }
        isRunning = true
        return true
    }

    fun stop() {
        isRunning = false
        runCatching { advertiser?.stopAdvertising(advertiseCallback) }
        advertiser = null
        runCatching { gattServer?.close() }
        gattServer = null
        txChar = null
        rxBuffers.clear()
        deviceMtus.clear()
        tokens.clear()
        scope?.cancel()
        scope = null
    }

    private suspend fun handleFrame(
        device: BluetoothDevice,
        text: String,
        deviceName: String,
        syncWeb: suspend (clientKey: String, remote: TodoBackup) -> AppSnapshot,
        onConfirm: suspend (peerName: String, code: String) -> Boolean,
    ) {
        val obj = runCatching { JSONObject(text) }.getOrNull()
        if (obj == null) {
            sendJson(device, JSONObject().put("t", "err").put("error", "invalid_json"))
            return
        }
        when (obj.optString("t")) {
            "pair" -> {
                val peerName = obj.optString("peer", "Chrono Web").ifBlank { "Chrono Web" }
                val code = obj.optString("code").takeIf { c -> c.length == 6 && c.all { it.isDigit() } }
                    ?: (100000 + rng.nextInt(900000)).toString()
                val allowed = withTimeoutOrNull(60_000L) { onConfirm(peerName, code) } ?: false
                if (!allowed) {
                    sendJson(device, JSONObject().put("t", "err").put("error", "denied"))
                    return
                }
                val bytes = ByteArray(24)
                rng.nextBytes(bytes)
                val token = bytes.joinToString("") { "%02x".format(it) }
                tokens[token] = System.currentTimeMillis() + 30 * 60 * 1000L
                tokenClients[token] = LanHttpServer.webClientKey(obj.optString("clientId"), peerName)
                sendJson(
                    device,
                    JSONObject()
                        .put("t", "pair_ok")
                        .put("token", token)
                        .put("name", deviceName),
                )
            }
            "sync" -> {
                val token = obj.optString("token", "")
                val exp = tokens[token]
                if (token.isEmpty() || exp == null || exp < System.currentTimeMillis()) {
                    sendJson(device, JSONObject().put("t", "err").put("error", "unauthorized"))
                    return
                }
                val rawData = obj.optString("data", "")
                val remote = runCatching { BackupCodec.decode(rawData, expectMediaIncluded = false) }.getOrNull()
                if (remote == null) {
                    sendJson(device, JSONObject().put("t", "err").put("error", "invalid_backup"))
                    return
                }
                val clientKey = tokenClients[token] ?: LanHttpServer.webClientKey("", "")
                val merged = try {
                    syncWeb(clientKey, remote)
                } catch (error: LanPeerException) {
                    sendJson(device, JSONObject().put("t", "err").put("error", "changed"))
                    return
                }
                val encoded = BackupCodec.encode("chrono-ble", Instant.now(), merged, includeMedia = false)
                    .let { BackupCodec.retainingPeerSections(it, rawData) }
                sendJson(device, JSONObject().put("t", "sync_ok").put("data", encoded))
            }
            else -> sendJson(device, JSONObject().put("t", "err").put("error", "unknown_type"))
        }
    }

    private suspend fun sendJson(device: BluetoothDevice, json: JSONObject) {
        val bytes = json.toString().toByteArray(Charsets.UTF_8)
        val server = gattServer ?: return
        val ch = txChar ?: return
        val mtu = deviceMtus[device.address] ?: 23
        val maxPayload = (mtu - 4).coerceIn(18, 240)

        sendMutex.withLock {
            var offset = 0
            while (offset < bytes.size) {
                val end = minOf(offset + maxPayload, bytes.size)
                val isLast = end >= bytes.size
                val packet = ByteArray(1 + (end - offset))
                packet[0] = if (isLast) 0x02.toByte() else 0x01.toByte()
                System.arraycopy(bytes, offset, packet, 1, end - offset)

                val waiter = CompletableDeferred<Unit>()
                notifyWaiter = waiter
                val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    server.notifyCharacteristicChanged(device, ch, false, packet) == BluetoothGatt.GATT_SUCCESS
                } else {
                    @Suppress("DEPRECATION")
                    run {
                        ch.value = packet
                        server.notifyCharacteristicChanged(device, ch, false)
                    }
                }
                if (ok) {
                    withTimeoutOrNull(1500L) { waiter.await() }
                }
                offset = end
            }
        }
    }
}
