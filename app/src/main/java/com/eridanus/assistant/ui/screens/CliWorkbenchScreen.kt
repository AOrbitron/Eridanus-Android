package com.eridanus.assistant.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eridanus.assistant.net.CliActiveRun
import com.eridanus.assistant.net.CliDirEntry
import com.eridanus.assistant.net.CliMessageItem
import com.eridanus.assistant.net.CliPendingInteraction
import com.eridanus.assistant.net.CliSessionSummary
import com.eridanus.assistant.net.CliStatusResponse
import com.eridanus.assistant.net.EridanusGson
import com.eridanus.assistant.ui.components.AppSession
import com.eridanus.assistant.ui.theme.EmptyPlaceholder
import com.eridanus.assistant.ui.theme.EridanusCard
import com.eridanus.assistant.ui.theme.EridanusColorsCurrent
import com.eridanus.assistant.ui.theme.EridanusTile
import com.eridanus.assistant.ui.theme.GhostPillButton
import com.eridanus.assistant.ui.theme.PrimaryPillButton
import com.eridanus.assistant.ui.theme.StatusPill
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CliWorkbenchScreen(session: AppSession) {
    val c = EridanusColorsCurrent
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val gson = remember { EridanusGson.instance }
    val listState = rememberLazyListState()

    var status by remember { mutableStateOf<CliStatusResponse?>(null) }
    var sessions by remember { mutableStateOf<List<CliSessionSummary>>(emptyList()) }
    var selectedId by remember { mutableStateOf("") }
    var activeSession by remember { mutableStateOf<CliSessionSummary?>(null) }
    var messages by remember { mutableStateOf<List<CliMessageItem>>(emptyList()) }
    var pendingList by remember { mutableStateOf<List<CliPendingInteraction>>(emptyList()) }
    var liveRun by remember { mutableStateOf<CliActiveRun?>(null) }
    var latestDiff by remember { mutableStateOf("") }

    var prompt by remember { mutableStateOf("") }
    var attachedImages by remember { mutableStateOf<List<Pair<String, ByteArray>>>(emptyList()) }
    var sending by remember { mutableStateOf(false) }

    var showSessionsSheet by remember { mutableStateOf(false) }
    var showNewDialog by remember { mutableStateOf(false) }
    var showDiffDialog by remember { mutableStateOf(false) }
    var showConfigDialog by remember { mutableStateOf(false) }

    // Dir browser state
    var showDirBrowser by remember { mutableStateOf(false) }
    var dirBrowserPath by remember { mutableStateOf("") }
    var dirBrowserParent by remember { mutableStateOf("") }
    var dirEntries by remember { mutableStateOf<List<CliDirEntry>>(emptyList()) }
    var onDirSelected by remember { mutableStateOf<(String) -> Unit>({}) }

    fun loadSessions(autoSelect: Boolean = false) {
        scope.launch {
            session.api.getCliSessions().onSuccess { res ->
                sessions = res.sessions
                if (autoSelect && selectedId.isBlank() && res.sessions.isNotEmpty()) {
                    selectedId = res.sessions.first().sessionId
                }
            }.onFailure { session.handleApiError(it) }
        }
    }

    fun loadDetail(sid: String) {
        if (sid.isBlank()) return
        scope.launch {
            session.api.getCliSessionDetail(sid).onSuccess { d ->
                activeSession = d.session
                messages = d.messages
                pendingList = d.pendingInteractions
                liveRun = d.activeRun
                latestDiff = d.latestDiff
                if (d.messages.isNotEmpty()) {
                    listState.scrollToItem(d.messages.lastIndex)
                }
            }.onFailure { session.handleApiError(it) }
        }
    }

    fun openDirBrowser(startPath: String, callback: (String) -> Unit) {
        onDirSelected = callback
        showDirBrowser = true
        scope.launch {
            session.api.browseCliDirs(startPath).onSuccess { r ->
                dirBrowserPath = r.path
                dirBrowserParent = r.parent
                dirEntries = r.entries
            }
        }
    }

    val pickImagesLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            val loaded = uris.take(4).mapNotNull { uri ->
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    "cli_${System.currentTimeMillis()}.jpg" to stream.readBytes()
                }
            }
            withContext(Dispatchers.Main) {
                attachedImages = (attachedImages + loaded).take(4)
            }
        }
    }

    LaunchedEffect(Unit) {
        session.api.getCliStatus().onSuccess { status = it }
        loadSessions(autoSelect = true)
    }

    LaunchedEffect(selectedId) {
        if (selectedId.isNotBlank()) loadDetail(selectedId)
    }

    // Real-time CLI SSE stream (syncs with QQ & WebUI!)
    DisposableEffect(Unit) {
        val es = session.api.openSseStream(
            path = "/api/cli/stream",
            onEvent = { type, data ->
                if (type == "cli") {
                    try {
                        val ev = gson.fromJson(data, JsonObject::class.java)
                        val sid = ev.get("session_id")?.asString ?: ""
                        val kind = ev.get("kind")?.asString ?: ""
                        val payload = ev.getAsJsonObject("payload") ?: JsonObject()
                        scope.launch {
                            if (kind in listOf(
                                    "session_updated", "turn_completed", "turn_interrupted",
                                    "approval_required", "user_input_required", "interaction_resolved"
                                )
                            ) {
                                loadSessions(false)
                            }
                            if (sid != selectedId) return@launch
                            when (kind) {
                                "user_message", "steered", "turn_completed", "turn_interrupted",
                                "approval_required", "user_input_required", "interaction_resolved" -> {
                                    loadDetail(sid)
                                }
                                "turn_started" -> {
                                    liveRun = CliActiveRun(phase = "thinking", currentAction = "模型正在分析上下文…")
                                }
                                "reasoning_delta" -> {
                                    val delta = payload.get("delta")?.asString ?: ""
                                    val prev = liveRun ?: CliActiveRun()
                                    liveRun = prev.copy(
                                        phase = "thinking",
                                        streamingReasoning = prev.streamingReasoning + delta
                                    )
                                }
                                "message_delta" -> {
                                    val delta = payload.get("delta")?.asString ?: ""
                                    val prev = liveRun ?: CliActiveRun()
                                    liveRun = prev.copy(
                                        phase = "responding",
                                        streamingText = prev.streamingText + delta
                                    )
                                }
                                "diff_updated" -> {
                                    val diff = payload.get("diff")?.asString
                                    if (!diff.isNullOrBlank()) latestDiff = diff
                                }
                            }
                        }
                    } catch (_: Exception) {
                    }
                }
            }
        )
        onDispose { es.cancel() }
    }

    Column(modifier = Modifier.fillMaxSize().background(c.bg).imePadding()) {
        // Top Header Bar
        Surface(color = c.card, shadowElevation = 1.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { showSessionsSheet = true }) {
                    Icon(Icons.Default.Menu, contentDescription = "会话列表", tint = c.ink)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeSession?.title?.ifBlank { "CLI 工作台" } ?: "CLI 工作台",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = activeSession?.let { s ->
                            val defaultM = if (s.provider == "codex") status?.codex?.defaultModel else status?.claude?.defaultModel
                            val mLabel = s.model.ifBlank { if (!defaultM.isNullOrBlank()) "默认($defaultM)" else "CLI 默认" }
                            "${s.provider} · ${s.mode} · $mLabel"
                        } ?: "点击左上角或 + 新建 Codex / Claude 会话",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = c.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (latestDiff.isNotBlank()) {
                    IconButton(onClick = { showDiffDialog = true }) {
                        Icon(Icons.Default.Code, contentDescription = "查看 Diff", tint = c.ink)
                    }
                }
                if (activeSession != null) {
                    IconButton(onClick = { showConfigDialog = true }) {
                        Icon(Icons.Default.Tune, contentDescription = "会话参数", tint = c.ink)
                    }
                }
                IconButton(onClick = { showNewDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = "新建会话", tint = c.ink)
                }
            }
        }

        // Pending Interactive Approval / Question Cards
        pendingList.forEach { inter ->
            CliInteractionCard(
                inter = inter,
                onRespond = { decision, freeText ->
                    scope.launch {
                        session.api.respondCliInteraction(inter.requestId, decision, freeText)
                            .onSuccess {
                                session.showToast(it.message ?: "已提交决策")
                                loadDetail(selectedId)
                            }
                            .onFailure { session.handleApiError(it) }
                    }
                }
            )
        }

        // Messages + Live Streaming Area
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (activeSession == null) {
                item {
                    EmptyPlaceholder("暂无选中会话，点击右上角「+」新建 Codex 或 Claude 交互会话。")
                }
            } else if (messages.isEmpty() && liveRun == null) {
                item {
                    EmptyPlaceholder("会话已就绪 · 目录 ${activeSession!!.cwd}\n直接输入需求即可远程驱动 ${activeSession!!.provider}。")
                }
            } else {
                items(messages, key = { it.id }) { m ->
                    val isUser = m.role == "user"
                    EridanusCard(
                        modifier = Modifier.fillMaxWidth(),
                        padding = 12.dp,
                        cornerRadius = 14.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (isUser) "你" else activeSession!!.provider.uppercase(),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = if (isUser) c.qqSelf else c.ink
                            )
                            if (m.durationSec > 0.0) {
                                Text(
                                    text = "%.1fs · %s".format(m.durationSec, m.status),
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = c.muted
                                )
                            }
                        }
                        if (m.reasoning.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            EridanusTile(padding = 8.dp) {
                                Text("思考摘要", fontSize = 10.sp, color = c.muted, fontWeight = FontWeight.Medium)
                                Text(m.reasoning.take(800), fontSize = 11.sp, color = c.muted)
                            }
                        }
                        if (!m.commands.isNullOrEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "执行命令 ${m.commands.size} 次: ${m.commands.take(3).joinToString(" | ") { it.command.take(40) }}",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = c.muted
                            )
                        }
                        if (!m.files.isNullOrEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "改动文件 (${m.files.size}): ${m.files.take(5).joinToString(", ") { it.path.substringAfterLast('/').substringAfterLast('\\') }}",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = c.ok
                            )
                        }
                        if (m.content.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(m.content, fontSize = 13.sp, lineHeight = 19.sp, color = c.ink)
                        }
                    }
                }

                // Active Streaming Card
                liveRun?.let { run ->
                    item(key = "live-run") {
                        EridanusCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusPill(
                                    text = "运行中 · ${run.phase.ifBlank { "执行" }}",
                                    dotColor = c.ok,
                                    bgColor = c.okSoft,
                                    fgColor = c.ok
                                )
                                GhostPillButton(
                                    text = "中止",
                                    textColor = c.err,
                                    onClick = {
                                        scope.launch {
                                            session.api.interruptCliSession(selectedId)
                                                .onSuccess { session.showToast(it.message ?: "已发送中止信号") }
                                                .onFailure { session.handleApiError(it) }
                                        }
                                    }
                                )
                            }
                            if (run.streamingReasoning.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = run.streamingReasoning.takeLast(600),
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = c.muted
                                )
                            }
                            if (run.streamingText.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(run.streamingText, fontSize = 13.sp, color = c.ink)
                            }
                        }
                    }
                }
            }
        }

        // Attached images note
        if (attachedImages.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.tile)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("已附带 ${attachedImages.size} 张截图", fontSize = 12.sp, color = c.ink)
                TextButton(onClick = { attachedImages = emptyList() }) { Text("清空") }
            }
        }

        // Composer
        Surface(color = c.card, shadowElevation = 4.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(onClick = { pickImagesLauncher.launch("image/*") }) {
                    Icon(Icons.Default.Image, contentDescription = "附带截图", tint = c.ink)
                }
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    placeholder = {
                        Text(
                            if (liveRun != null) "输入中途纠偏补充指令…" else "向 Codex / Claude 发送任务…",
                            fontSize = 13.sp
                        )
                    },
                    maxLines = 4,
                    modifier = Modifier.weight(1f)
                )
                if (liveRun != null && prompt.isBlank()) {
                    IconButton(onClick = {
                        scope.launch {
                            session.api.interruptCliSession(selectedId)
                                .onSuccess { session.showToast("已中止任务") }
                                .onFailure { session.handleApiError(it) }
                        }
                    }) {
                        Icon(Icons.Default.Stop, contentDescription = "停止", tint = c.err)
                    }
                } else {
                    IconButton(
                        enabled = !sending && selectedId.isNotBlank() && (prompt.isNotBlank() || attachedImages.isNotEmpty()),
                        onClick = {
                            val textToSend = prompt.trim()
                            val imgsToSend = attachedImages
                            prompt = ""
                            attachedImages = emptyList()
                            sending = true
                            scope.launch {
                                session.api.sendCliPrompt(selectedId, textToSend, imgsToSend)
                                    .onSuccess { loadDetail(selectedId) }
                                    .onFailure { session.handleApiError(it) }
                                sending = false
                            }
                        }
                    ) {
                        Icon(Icons.Default.Send, contentDescription = "发送", tint = c.ink)
                    }
                }
            }
        }
    }

    // Sessions Drawer Bottom Sheet
    if (showSessionsSheet) {
        ModalBottomSheet(onDismissRequest = { showSessionsSheet = false }) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).height(420.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("CLI 会话列表 (${sessions.size})", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.ink)
                    PrimaryPillButton(text = "+ 新建", onClick = {
                        showSessionsSheet = false
                        showNewDialog = true
                    })
                }
                Spacer(Modifier.height(10.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(sessions, key = { it.sessionId }) { s ->
                        val isCur = s.sessionId == selectedId
                        EridanusTile(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = if (isCur) 1.5.dp else 0.dp,
                                    color = if (isCur) c.solid else Color.Transparent,
                                    shape = RoundedCornerShape(12.dp)
                                ),
                            onClick = {
                                selectedId = s.sessionId
                                showSessionsSheet = false
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(s.title.ifBlank { s.sessionId.takeLast(8) }, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.ink, maxLines = 1)
                                    Text("${s.provider} · ${s.mode} · ${s.cwd}", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = {
                                    scope.launch {
                                        session.api.deleteCliSession(s.sessionId).onSuccess {
                                            if (selectedId == s.sessionId) {
                                                selectedId = ""
                                                activeSession = null
                                            }
                                            loadSessions(true)
                                        }
                                    }
                                }) {
                                    Icon(Icons.Default.Delete, contentDescription = "删除", tint = c.err, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Create New Session Dialog
    if (showNewDialog) {
        var newProvider by remember { mutableStateOf("codex") }
        var newMode by remember { mutableStateOf(status?.defaultMode?.ifBlank { "full-auto" } ?: "full-auto") }
        var newCwd by remember { mutableStateOf(status?.defaultCwd ?: "") }
        var newEffort by remember { mutableStateOf(status?.defaultReasoningEffort ?: "") }

        AlertDialog(
            onDismissRequest = { showNewDialog = false },
            title = { Text("新建 CLI 会话") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("codex", "claude").forEach { p ->
                            val sel = newProvider == p
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (sel) c.solid else c.tile)
                                    .clickable { newProvider = p }
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text(p.uppercase(), fontSize = 12.sp, color = if (sel) c.solidFg else c.ink)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("full-auto" to "全自动", "ask" to "双向审批", "readonly" to "只读").forEach { (m, l) ->
                            val sel = newMode == m
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (sel) c.solid else c.tile)
                                    .clickable { newMode = m }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(l, fontSize = 11.sp, color = if (sel) c.solidFg else c.ink)
                            }
                        }
                    }
                    OutlinedTextField(
                        value = newCwd,
                        onValueChange = { newCwd = it },
                        label = { Text("工作目录 (cwd)") },
                        trailingIcon = {
                            IconButton(onClick = { openDirBrowser(newCwd) { picked -> newCwd = picked } }) {
                                Icon(Icons.Default.FolderOpen, contentDescription = "浏览目录")
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newEffort,
                        onValueChange = { newEffort = it },
                        label = { Text("思考深度 (low/medium/high/xhigh，留空跟随默认)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showNewDialog = false
                    scope.launch {
                        session.api.createCliSession(newProvider, newCwd.trim(), newMode, reasoningEffort = newEffort.trim())
                            .onSuccess { obj ->
                                val sid = obj.getAsJsonObject("session")?.get("session_id")?.asString
                                    ?: obj.get("session_id")?.asString ?: ""
                                loadSessions(false)
                                if (sid.isNotBlank()) selectedId = sid
                            }
                            .onFailure { session.handleApiError(it) }
                    }
                }) { Text("创建") }
            },
            dismissButton = { TextButton(onClick = { showNewDialog = false }) { Text("取消") } }
        )
    }

    // Update Active Session Config Dialog
    if (showConfigDialog && activeSession != null) {
        var editMode by remember { mutableStateOf(activeSession!!.mode) }
        var editModel by remember { mutableStateOf(activeSession!!.model) }
        var editEffort by remember { mutableStateOf(activeSession!!.reasoningEffort) }
        var editCwd by remember { mutableStateOf(activeSession!!.cwd) }

        AlertDialog(
            onDismissRequest = { showConfigDialog = false },
            title = { Text("调整会话参数") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("full-auto" to "全自动", "ask" to "双向审批", "readonly" to "只读").forEach { (m, l) ->
                            val sel = editMode == m
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (sel) c.solid else c.tile)
                                    .clickable { editMode = m }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(l, fontSize = 11.sp, color = if (sel) c.solidFg else c.ink)
                            }
                        }
                    }
                    OutlinedTextField(
                        value = editModel,
                        onValueChange = { editModel = it },
                        label = { Text("模型名（留空跟随 CLI 默认）") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = editEffort,
                        onValueChange = { editEffort = it },
                        label = { Text("思考深度（留空跟随默认）") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = editCwd,
                        onValueChange = { editCwd = it },
                        label = { Text("工作目录") },
                        trailingIcon = {
                            IconButton(onClick = { openDirBrowser(editCwd) { editCwd = it } }) {
                                Icon(Icons.Default.FolderOpen, contentDescription = null)
                            }
                        },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showConfigDialog = false
                    scope.launch {
                        session.api.updateCliSession(
                            selectedId,
                            cwd = editCwd.trim(),
                            mode = editMode,
                            model = editModel.trim(),
                            reasoningEffort = editEffort.trim()
                        ).onSuccess {
                            session.showToast("会话配置已更新")
                            loadDetail(selectedId)
                            loadSessions(false)
                        }.onFailure { session.handleApiError(it) }
                    }
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { showConfigDialog = false }) { Text("取消") } }
        )
    }

    // Diff Modal
    if (showDiffDialog) {
        AlertDialog(
            onDismissRequest = { showDiffDialog = false },
            title = { Text("最新代码 Diff") },
            text = {
                Box(modifier = Modifier.height(380.dp).verticalScroll(rememberScrollState())) {
                    Text(latestDiff, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = c.ink)
                }
            },
            confirmButton = { TextButton(onClick = { showDiffDialog = false }) { Text("关闭") } }
        )
    }

    // Remote Directory Browser Modal
    if (showDirBrowser) {
        AlertDialog(
            onDismissRequest = { showDirBrowser = false },
            title = { Text("选择服务端目录", fontSize = 15.sp) },
            text = {
                Column(modifier = Modifier.height(340.dp)) {
                    Text(dirBrowserPath, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = c.muted, maxLines = 2)
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (dirBrowserParent.isNotBlank()) {
                            item {
                                EridanusTile(padding = 10.dp, onClick = {
                                    scope.launch {
                                        session.api.browseCliDirs(dirBrowserParent).onSuccess { r ->
                                            dirBrowserPath = r.path
                                            dirBrowserParent = r.parent
                                            dirEntries = r.entries
                                        }
                                    }
                                }) { Text(".. (返回上级)", fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = c.ink) }
                            }
                        }
                        items(dirEntries, key = { it.path }) { entry ->
                            EridanusTile(padding = 10.dp, onClick = {
                                scope.launch {
                                    session.api.browseCliDirs(entry.path).onSuccess { r ->
                                        dirBrowserPath = r.path
                                        dirBrowserParent = r.parent
                                        dirEntries = r.entries
                                    }
                                }
                            }) { Text("📁 ${entry.name}", fontSize = 12.sp, color = c.ink) }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onDirSelected(dirBrowserPath)
                    showDirBrowser = false
                }) { Text("选定当前目录") }
            },
            dismissButton = { TextButton(onClick = { showDirBrowser = false }) { Text("取消") } }
        )
    }
}

@Composable
private fun CliInteractionCard(
    inter: CliPendingInteraction,
    onRespond: (decision: String?, freeText: String?) -> Unit
) {
    val c = EridanusColorsCurrent
    var freeInput by remember(inter.requestId) { mutableStateOf("") }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        shape = RoundedCornerShape(14.dp),
        color = c.warnSoft
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = if (inter.kind == "user_input") "💬 ${inter.title}" else "🛡️ ${inter.title}",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = c.ink
            )
            if (inter.summary.isNotBlank()) {
                Text(inter.summary.take(500), fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = c.ink)
            }
            if (inter.kind == "user_input") {
                OutlinedTextField(
                    value = freeInput,
                    onValueChange = { freeInput = it },
                    placeholder = { Text("输入选项编号或回答内容…", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                PrimaryPillButton(
                    text = "提交回复",
                    enabled = freeInput.isNotBlank(),
                    onClick = { onRespond(null, freeInput.trim()) }
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    PrimaryPillButton(
                        text = "允许",
                        onClick = { onRespond("accept", null) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    )
                    GhostPillButton(
                        text = "本会话允许",
                        onClick = { onRespond("acceptForSession", null) },
                        modifier = Modifier.weight(1.2f),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    )
                    GhostPillButton(
                        text = "拒绝",
                        textColor = c.err,
                        onClick = { onRespond("decline", null) },
                        modifier = Modifier.weight(0.9f),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    )
                }
            }
        }
    }
}
