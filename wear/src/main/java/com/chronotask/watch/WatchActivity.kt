package com.chronotask.watch

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.speech.RecognizerIntent
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts
import com.chronotask.wear.model.*
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.*
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class WatchActivity : ComponentActivity(), DataClient.OnDataChangedListener {
    private val io = Executors.newSingleThreadExecutor()
    private val data by lazy { Wearable.getDataClient(this) }
    private lateinit var list: ListView
    private var snapshot: WatchListsSnapshot? = null
    private var selected: String? = null
    private var showDone = false
    private var busy = false
    private var inputActive = false
    private var error = 0
    private val store by lazy { getSharedPreferences("watch_edits", MODE_PRIVATE) }
    private var outbox = WatchOutbox()
    private var source: String? = null
    private var acknowledgedVersion = 0L
    private val connected = CapabilityClient.OnCapabilityChangedListener { capability ->
        runOnUiThread {
            if (!isDestroyed && !busy && !inputActive && capability.nodes.any { it.isNearby }) retryPending()
        }
    }
    private val blue = Color.rgb(88, 171, 255)
    private val speech = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        inputActive = false
        it.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(::edit)
    }
    private val back by lazy {
        onBackPressedDispatcher.addCallback(this, false) {
            selected = null
            render(reset = true)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        outbox = WatchOutbox.decode(store.getString("pending", null))
        selected = savedInstanceState?.getString("list")
        list = ListView(this).apply {
            setBackgroundColor(Color.BLACK)
            setPadding(dp(12), dp(34), dp(12), dp(40))
            clipToPadding = false
            divider = null
            dividerHeight = dp(4)
            isVerticalScrollBarEnabled = false
            setOnItemClickListener { _, _, pos, _ -> (getItemAtPosition(pos) as Entry).tap?.invoke() }
        }
        setContentView(list)
        render()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("list", selected)
        super.onSaveInstanceState(outState)
    }

    override fun onStart() {
        super.onStart()
        data.addListener(this)
        Wearable.getCapabilityClient(this).addListener(connected, WearPaths.CAPABILITY_PHONE)
        loadCache()
        if (!inputActive && !busy) {
            if (outbox.pending.isEmpty()) send(WatchListRequest(WatchListAction.refresh)) else retryPending()
        }
    }

    override fun onStop() {
        data.removeListener(this)
        Wearable.getCapabilityClient(this).removeListener(connected, WearPaths.CAPABILITY_PHONE)
        super.onStop()
    }

    override fun onDestroy() {
        io.shutdownNow()
        super.onDestroy()
    }

    override fun onDataChanged(events: DataEventBuffer) {
        if (!isDestroyed && events.any { it.dataItem.uri.path == WearPaths.SNAPSHOT }) loadCache()
    }

    private fun <T> Task<T>.await(): T = Tasks.await(this, 20, TimeUnit.SECONDS)

    private fun loadCache() {
        io.execute {
            runCatching {
                val buffer = data.dataItems.await()
                val map = try {
                    buffer.filter { it.uri.path == WearPaths.SNAPSHOT }
                        .map { DataMapItem.fromDataItem(it.freeze()) }
                        .maxByOrNull { it.dataMap.getLong(WearPaths.VERSION) }
                } finally { buffer.release() }
                val asset = map?.dataMap?.getAsset(WearPaths.PAYLOAD) ?: return@execute
                val response = data.getFdForAsset(asset).await()
                val next = try { decodeSnapshot(response.inputStream) } finally { response.release() }
                runOnUiThread {
                    if (!isDestroyed && next.version >= acknowledgedVersion &&
                        (source != map.uri.host || next.version > (snapshot?.version ?: 0L))) {
                        source = map.uri.host
                        snapshot = next
                        map.uri.host?.let { node ->
                            Wearable.getMessageClient(this).sendMessage(node, WearPaths.RECEIVED, byteArrayOf())
                        }
                        render()
                    }
                }
            }.onFailure { runOnUiThread { if (!isDestroyed) { error = R.string.offline; render() } } }
        }
    }

    private fun persist(next: WatchOutbox): Boolean {
        if (!store.edit().putString("pending", next.encode()).commit()) {
            error = R.string.storage_failed
            render()
            return false
        }
        outbox = next
        return true
    }

    private fun retryPending() {
        outbox.pending.firstOrNull()?.let(::send)
    }

    private fun send(input: WatchListRequest) {
        if (busy) return
        val req = if (input.action != WatchListAction.refresh && input.operationID == null) {
            val numbered = input.copy(operationID = UUID.randomUUID().toString(), phoneNode = source)
            if (!persist(outbox.enqueue(numbered))) return
            numbered
        } else input
        busy = true
        error = 0
        render()
        io.execute {
            val answer = runCatching {
                val phone = Wearable.getCapabilityClient(this)
                    .getCapability(WearPaths.CAPABILITY_PHONE, CapabilityClient.FILTER_REACHABLE).await()
                    .nodes.filter { req.phoneNode == null || it.id == req.phoneNode }.maxByOrNull { it.isNearby } ?: error("offline")
                val bytes = WearJson.encodeToString(WatchListRequest.serializer(), req).encodeToByteArray()
                val reply = Wearable.getMessageClient(this).sendRequest(phone.id, WearPaths.REQUEST, bytes).await()
                WearJson.decodeFromString(WatchListReply.serializer(), reply.decodeToString())
            }.getOrNull()
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                busy = false
                if (answer?.accepted == true) {
                    acknowledgedVersion = answer.version ?: acknowledgedVersion
                    if (req.operationID != null && !persist(outbox.remove(req))) return@runOnUiThread
                }
                error = when {
                    answer == null -> R.string.offline
                    !answer.accepted -> R.string.rejected
                    else -> 0
                }
                render()
                if (answer != null) loadCache()
                if (answer?.accepted == true && req.operationID != null && outbox.pending.isNotEmpty()) retryPending()
            }
        }
    }

    private fun edit(initial: String = "") {
        val id = selected ?: return
        val input = EditText(this).apply { setText(initial); hint = getString(R.string.new_item); setSingleLine() }
        inputActive = true
        AlertDialog.Builder(this).setView(input).setOnDismissListener { inputActive = false }
            .setPositiveButton(R.string.add) { _, _ ->
                val title = input.text.toString().trim()
                if (title.isNotEmpty()) send(WatchListRequest(WatchListAction.add, id,
                    WatchReminderRow(UUID.randomUUID().toString(), title, false, sourceListID = id)))
            }.setNegativeButton(android.R.string.cancel, null).show()
    }

    private data class Entry(val label: String, val color: Int = Color.WHITE, val tap: (() -> Unit)? = null)
    private fun dp(n: Int) = (resources.displayMetrics.density * n).toInt()

    private fun render(reset: Boolean = false) {
        val page = snapshot?.lists?.find { it.id == selected }
        if (snapshot != null && page == null) selected = null
        back.isEnabled = selected != null
        val entries = buildList {
            add(Entry(page?.name ?: getString(R.string.app_name), blue))
            if (busy) add(Entry(getString(R.string.syncing), Color.LTGRAY))
            if (error != 0) add(Entry(getString(error), Color.rgb(255, 160, 80)))
            outbox.pending.forEach { request ->
                add(Entry(getString(R.string.retry) + " · " + request.row?.title, blue) { send(request) })
                add(Entry(getString(R.string.discard), Color.LTGRAY) {
                    AlertDialog.Builder(this@WatchActivity).setMessage(request.row?.title)
                        .setPositiveButton(R.string.discard) { _, _ -> persist(outbox.remove(request)); render() }
                        .setNegativeButton(android.R.string.cancel, null).show()
                })
            }
            if (page == null) {
                snapshot?.lists?.forEach { group ->
                    val count = group.rows.count { !it.completed && it.parentID == null }
                    add(Entry(group.name + "   " + count, group.colorArgb) {
                        selected = group.id
                        showDone = false
                        render(reset = true)
                    })
                }
            } else {
                if (!page.smart) {
                    add(Entry("＋ " + getString(R.string.new_item), blue) { edit() })
                    add(Entry(getString(R.string.dictate), blue) {
                        runCatching {
                            inputActive = true
                            speech.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM))
                        }.onFailure {
                            inputActive = false
                            Toast.makeText(this@WatchActivity, R.string.no_voice, Toast.LENGTH_SHORT).show()
                        }
                    })
                }
                val done = page.rows.filter { it.completed }.mapTo(hashSetOf()) { it.id }
                val visible = page.rows.filter { showDone || (!it.completed && it.parentID !in done) }
                if (visible.isEmpty()) add(Entry(getString(R.string.empty), Color.LTGRAY))
                for (row in visible) {
                    val mark = if (row.completed) "✓ " else "○ "
                    val whenDue = row.dueAt?.let {
                        val date = java.util.Date(it)
                        "\n" + android.text.format.DateFormat.getDateFormat(this@WatchActivity).format(date) +
                            if (row.timed) " " + android.text.format.DateFormat.getTimeFormat(this@WatchActivity).format(date) else ""
                    }.orEmpty()
                    val prefix = (if (row.parentID == null) "" else "↳ ") + if (row.flagged) "⚑ " else ""
                    add(Entry(prefix + mark + row.title + whenDue, if (row.completed) Color.GRAY else Color.WHITE) {
                        send(WatchListRequest(WatchListAction.toggle, row.sourceListID, row))
                    })
                }
                if (done.isNotEmpty()) add(Entry(getString(if (showDone) R.string.hide_completed else R.string.completed), blue) {
                    showDone = !showDone
                    render()
                })
                add(Entry(getString(R.string.back), blue) { selected = null; render(true) })
            }
            add(Entry(getString(R.string.sync), blue) { send(WatchListRequest(WatchListAction.refresh)) })
        }
        val pos = if (reset) 0 else list.firstVisiblePosition.coerceAtLeast(0)
        val top = if (reset) 0 else (list.getChildAt(0)?.top ?: list.paddingTop) - list.paddingTop
        list.adapter = object : BaseAdapter() {
            override fun getCount() = entries.size
            override fun getItem(position: Int) = entries[position]
            override fun getItemId(position: Int) = position.toLong()
            override fun areAllItemsEnabled() = false
            override fun isEnabled(position: Int) = !busy && entries[position].tap != null
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val entry = entries[position]
                return (convertView as? TextView ?: TextView(this@WatchActivity)).apply {
                    gravity = Gravity.CENTER
                    textSize = if (position == 0) 18f else 15f
                    text = entry.label
                    setTextColor(entry.color)
                    minHeight = dp(46)
                    setPadding(dp(12), dp(7), dp(12), dp(7))
                    background = if (entry.tap == null) null else GradientDrawable().apply {
                        setColor(Color.rgb(32, 33, 36))
                        cornerRadius = dp(23).toFloat()
                    }
                }
            }
        }
        if (pos > 0) list.setSelectionFromTop(pos.coerceAtMost(entries.lastIndex), top)
    }
}
