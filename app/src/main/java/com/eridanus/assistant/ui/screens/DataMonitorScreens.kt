package com.eridanus.assistant.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eridanus.assistant.net.EridanusGson
import com.eridanus.assistant.net.CoreUserItem
import com.eridanus.assistant.net.DbOverviewResponse
import com.eridanus.assistant.net.DbRowsResponse
import com.eridanus.assistant.net.DbSqlResult
import com.eridanus.assistant.net.DbTableInfo
import com.eridanus.assistant.net.LogEntry
import com.eridanus.assistant.net.UserProfileDetailResponse
import com.eridanus.assistant.ui.components.AppSession
import com.eridanus.assistant.ui.theme.EmptyPlaceholder
import com.eridanus.assistant.ui.theme.EridanusCard
import com.eridanus.assistant.ui.theme.EridanusColorsCurrent
import com.eridanus.assistant.ui.theme.EridanusTile
import com.eridanus.assistant.ui.theme.GhostPillButton
import com.eridanus.assistant.ui.theme.PrimaryPillButton
import com.eridanus.assistant.ui.theme.StatusPill
import com.eridanus.assistant.util.Formatters
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.launch

@Composable
fun LogsScreen(
    session: AppSession,
    onBack: () -> Unit
) {
    val c = EridanusColorsCurrent
    val scope = rememberCoroutineScope()
    val gson = remember { EridanusGson.instance }

    var tab by remember { mutableStateOf("live") } // live | archive
    var logs by remember { mutableStateOf<List<LogEntry>>(emptyList()) }
    var connected by remember { mutableStateOf(false) }
    var paused by remember { mutableStateOf(false) }
    var level by remember { mutableStateOf("ALL") }
    var keyword by remember { mutableStateOf("") }

    var archiveFiles by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectedArchive by remember { mutableStateOf("") }
    var archiveMenuOpen by remember { mutableStateOf(false) }
    var archiveText by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        val listType = object : TypeToken<List<LogEntry>>() {}.type
        val es = session.api.openSseStream(
            path = "/api/logs/stream",
            onOpen = { scope.launch { connected = true } },
            onError = { scope.launch { connected = false } },
            onEvent = { type, data ->
                when (type) {
                    "snapshot" -> try {
                        val arr: List<LogEntry> = gson.fromJson(data, listType)
                        scope.launch { logs = arr.takeLast(500) }
                    } catch (_: Exception) {}
                    "log" -> if (!paused) {
                        try {
                            val item = gson.fromJson(data, LogEntry::class.java)
                            scope.launch { logs = (logs + item).takeLast(600) }
                        } catch (_: Exception) {}
                    }
                }
            }
        )
        onDispose { es.cancel() }
    }

    LaunchedEffect(tab) {
        if (tab == "archive" && archiveFiles.isEmpty()) {
            session.api.getLogFiles().onSuccess { res ->
                val list = res.files.reversed()
                archiveFiles = list
                if (list.isNotEmpty() && selectedArchive.isBlank()) {
                    selectedArchive = list.first()
                }
            }.onFailure { session.handleApiError(it) }
        }
    }

    LaunchedEffect(tab, selectedArchive) {
        if (tab == "archive" && selectedArchive.isNotBlank()) {
            session.api.getLogFileContent(selectedArchive).onSuccess { archiveText = it }
                .onFailure { session.handleApiError(it) }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(c.bg)) {
        Surface(color = c.card, shadowElevation = 1.dp) {
            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "返回", tint = c.ink) }
                    Text("实时日志", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = c.ink, modifier = Modifier.weight(1f))
                    StatusPill(
                        text = if (connected) "SSE LIVE" else "重连中",
                        dotColor = if (connected) c.ok else c.warn,
                        bgColor = if (connected) c.okSoft else c.warnSoft,
                        fgColor = if (connected) c.ok else c.warn
                    )
                    if (tab == "live") {
                        IconButton(onClick = { paused = !paused }) {
                            Icon(if (paused) Icons.Default.PlayArrow else Icons.Default.Pause, contentDescription = null, tint = c.ink)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("live" to "实时流", "archive" to "历史文件").forEach { (k, lbl) ->
                        val sel = tab == k
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (sel) c.solid else c.tile)
                                .clickable { tab = k }
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Text(lbl, fontSize = 12.sp, color = if (sel) c.solidFg else c.ink)
                        }
                    }
                    OutlinedTextField(
                        value = keyword,
                        onValueChange = { keyword = it },
                        placeholder = { Text("过滤关键词…", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("ALL", "INFO", "WARNING", "ERROR", "FUNC", "SERVER").forEach { lv ->
                        val sel = level == lv
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (sel) c.solid else c.tile)
                                .clickable { level = lv }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(lv, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = if (sel) c.solidFg else c.muted)
                        }
                    }
                }
            }
        }

        if (tab == "live") {
            val filtered = remember(logs, level, keyword) {
                val kw = keyword.trim().lowercase()
                logs.filter { l ->
                    val lvlOk = when (level) {
                        "ALL" -> true
                        "FUNC" -> l.category == "func" || l.message.contains("[FUNC]")
                        "SERVER" -> l.category == "server" || l.message.contains("[SERVER]") || l.message.contains("WebUI")
                        else -> l.level.equals(level, ignoreCase = true)
                    }
                    lvlOk && (kw.isEmpty() || l.message.lowercase().contains(kw) || l.module.lowercase().contains(kw))
                }.reversed()
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filtered) { row ->
                    val col = when (row.level.uppercase()) {
                        "ERROR", "CRITICAL" -> c.err
                        "WARNING" -> c.warn
                        else -> c.ink
                    }
                    EridanusTile(modifier = Modifier.fillMaxWidth(), padding = 10.dp) {
                        Text(
                            text = "${row.time.ifBlank { row.timestamp }} · ${row.level} · ${row.module}",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = c.muted
                        )
                        Text(row.message, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = col)
                    }
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    EridanusTile(modifier = Modifier.fillMaxWidth(), onClick = { archiveMenuOpen = true }) {
                        Text(selectedArchive.ifBlank { "选择日志文件" }, fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = c.ink)
                    }
                    DropdownMenu(expanded = archiveMenuOpen, onDismissRequest = { archiveMenuOpen = false }) {
                        archiveFiles.forEach { fn ->
                            DropdownMenuItem(
                                text = { Text(fn, fontSize = 12.sp, fontFamily = FontFamily.Monospace) },
                                onClick = {
                                    selectedArchive = fn
                                    archiveMenuOpen = false
                                }
                            )
                        }
                    }
                }
                val kw = keyword.trim().lowercase()
                val lines = remember(archiveText, kw, level) {
                    archiveText.lineSequence()
                        .filter { it.isNotBlank() }
                        .filter { level == "ALL" || it.contains(level, ignoreCase = true) }
                        .filter { kw.isEmpty() || it.lowercase().contains(kw) }
                        .toList()
                        .takeLast(500)
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(lines) { ln ->
                        Text(ln, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = c.ink)
                    }
                }
            }
        }
    }
}

@Composable
fun DatabasesScreen(
    session: AppSession,
    onBack: () -> Unit
) {
    val c = EridanusColorsCurrent
    val scope = rememberCoroutineScope()

    var overview by remember { mutableStateOf<DbOverviewResponse?>(null) }
    var selectedDb by remember { mutableStateOf("") }
    var tables by remember { mutableStateOf<List<DbTableInfo>>(emptyList()) }
    var selectedTable by remember { mutableStateOf("") }
    var viewMode by remember { mutableStateOf("table") } // table | sql

    var rowsResp by remember { mutableStateOf<DbRowsResponse?>(null) }
    var page by remember { mutableIntStateOf(1) }
    var search by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }

    var sqlInput by remember { mutableStateOf("") }
    var allowWrite by remember { mutableStateOf(false) }
    var sqlResult by remember { mutableStateOf<DbSqlResult?>(null) }

    // Visual insert / edit row modal
    var editModalMode by remember { mutableStateOf<String?>(null) } // insert | edit
    var editingRow by remember { mutableStateOf<JsonObject?>(null) }
    val formVals = remember { mutableStateMapOf<String, String>() }

    fun loadOverview(refresh: Boolean = false) {
        scope.launch {
            session.api.getDbOverview(refresh).onSuccess { res ->
                overview = res
                if (selectedDb.isBlank() && res.databases.isNotEmpty()) {
                    selectedDb = res.databases.first().name
                }
            }.onFailure { session.handleApiError(it) }
        }
    }

    fun loadRows(p: Int = page) {
        if (selectedDb.isBlank() || selectedTable.isBlank()) return
        scope.launch {
            loading = true
            session.api.getDbRows(selectedDb, selectedTable, page = p, pageSize = 20, search = search)
                .onSuccess { rowsResp = it }
                .onFailure { session.handleApiError(it) }
            loading = false
        }
    }

    LaunchedEffect(Unit) { loadOverview(false) }

    LaunchedEffect(selectedDb) {
        if (selectedDb.isBlank()) return@LaunchedEffect
        session.api.getDbTables(selectedDb).onSuccess { res ->
            tables = res.tables
            selectedTable = res.tables.firstOrNull()?.name ?: ""
            page = 1
            if (selectedTable.isNotBlank()) {
                sqlInput = "SELECT * FROM \"$selectedTable\" LIMIT 50;"
            }
        }.onFailure { session.handleApiError(it) }
    }

    LaunchedEffect(selectedDb, selectedTable, page, viewMode) {
        if (selectedDb.isNotBlank() && selectedTable.isNotBlank() && viewMode == "table") {
            loadRows(page)
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(c.bg)) {
        Surface(color = c.card, shadowElevation = 1.dp) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "返回", tint = c.ink) }
                Column(modifier = Modifier.weight(1f)) {
                    Text("数据库可视化管理", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = c.ink)
                    Text("${overview?.totalDbs ?: 0} 库 · ${Formatters.formatBytes(overview?.totalSizeBytes ?: 0L)}", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = c.muted)
                }
                if (viewMode == "table" && selectedTable.isNotBlank()) {
                    IconButton(onClick = {
                        formVals.clear()
                        rowsResp?.columns?.forEach { formVals[it.name] = "" }
                        editingRow = null
                        editModalMode = "insert"
                    }) { Icon(Icons.Default.Add, contentDescription = "新增行", tint = c.ink) }
                }
                IconButton(onClick = { loadOverview(true) }) { Icon(Icons.Default.Refresh, contentDescription = "刷新", tint = c.ink) }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // DB horizontal chips
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    (overview?.databases ?: emptyList()).forEach { db ->
                        val sel = db.name == selectedDb
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (sel) c.solid else c.card)
                                .clickable { selectedDb = db.name }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("${db.name} (${db.totalRows})", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = if (sel) c.solidFg else c.ink)
                        }
                    }
                }
            }

            // Table chips + mode switch
            item {
                EridanusCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        tables.forEach { t ->
                            val sel = t.name == selectedTable
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) c.solid else c.tile)
                                    .clickable {
                                        selectedTable = t.name
                                        page = 1
                                        sqlInput = "SELECT * FROM \"${t.name}\" LIMIT 50;"
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text("${t.name} (${t.rowCount})", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = if (sel) c.solidFg else c.ink)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("table" to "表格视图", "sql" to "SQL 控制台").forEach { (k, lbl) ->
                                val sel = viewMode == k
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (sel) c.solid else c.tile)
                                        .clickable { viewMode = k }
                                        .padding(horizontal = 12.dp, vertical = 5.dp)
                                ) {
                                    Text(lbl, fontSize = 11.sp, color = if (sel) c.solidFg else c.ink)
                                }
                            }
                        }
                        if (selectedDb.isNotBlank()) {
                            GhostPillButton(text = "VACUUM", onClick = {
                                scope.launch {
                                    session.api.vacuumDb(selectedDb)
                                        .onSuccess { session.showToast(it.message ?: "VACUUM 完成") }
                                        .onFailure { session.handleApiError(it) }
                                }
                            }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp))
                        }
                    }
                }
            }

            if (viewMode == "sql") {
                item {
                    EridanusCard(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = sqlInput,
                            onValueChange = { sqlInput = it },
                            label = { Text("SQL 语句") },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { allowWrite = !allowWrite }) {
                                Checkbox(checked = allowWrite, onCheckedChange = { allowWrite = it })
                                Text("允许写操作", fontSize = 12.sp, color = if (allowWrite) c.err else c.muted)
                            }
                            PrimaryPillButton(text = "执行 SQL", onClick = {
                                scope.launch {
                                    session.api.runDbQuery(selectedDb, sqlInput.trim(), allowWrite)
                                        .onSuccess { sqlResult = it }
                                        .onFailure { session.handleApiError(it) }
                                }
                            })
                        }
                        sqlResult?.let { res ->
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = res.message ?: "返回 ${res.rows.size} 行 / 影响 ${res.affectedRows} 行",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = c.ok
                            )
                            res.rows.take(30).forEach { r ->
                                Text(r.joinToString(" | ") { it.toString() }, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = c.ink)
                            }
                        }
                    }
                }
            } else {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = search,
                            onValueChange = { search = it },
                            placeholder = { Text("搜索当前表数据…", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        PrimaryPillButton(text = "查", onClick = { page = 1; loadRows(1) })
                    }
                }

                val rows = rowsResp?.rows ?: emptyList()
                if (loading) {
                    item { EmptyPlaceholder("读取数据中…") }
                } else if (rows.isEmpty()) {
                    item { EmptyPlaceholder("当前表无匹配记录") }
                } else {
                    items(rows) { row ->
                        EridanusCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp, cornerRadius = 12.dp) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                IconButton(modifier = Modifier.size(28.dp), onClick = {
                                    formVals.clear()
                                    rowsResp?.columns?.forEach { col ->
                                        val v = row.get(col.name)
                                        formVals[col.name] = if (v == null || v.isJsonNull) "" else if (v.isJsonPrimitive) v.asString else v.toString()
                                    }
                                    editingRow = row
                                    editModalMode = "edit"
                                }) { Icon(Icons.Default.Edit, contentDescription = "编辑", modifier = Modifier.size(16.dp), tint = c.ink) }
                                IconButton(modifier = Modifier.size(28.dp), onClick = {
                                    val rowid = row.get("_rowid_")?.takeIf { !it.isJsonNull }?.asLong
                                    val pkMap = rowsResp?.columns?.filter { it.pk > 0 }?.associate { col ->
                                        col.name to row.get(col.name)?.takeIf { !it.isJsonNull }?.asString
                                    }
                                    scope.launch {
                                        session.api.deleteDbRows(
                                            selectedDb,
                                            selectedTable,
                                            rowids = rowid?.let { listOf(it) },
                                            pk = if (rowid == null) pkMap else null
                                        ).onSuccess {
                                            session.showToast("已删除该行")
                                            loadRows(page)
                                        }.onFailure { session.handleApiError(it) }
                                    }
                                }) { Icon(Icons.Default.Delete, contentDescription = "删除", modifier = Modifier.size(16.dp), tint = c.err) }
                            }
                            row.entrySet().filter { it.key != "_rowid_" }.take(8).forEach { (k, v) ->
                                val txt = if (v.isJsonNull) "NULL" else if (v.isJsonPrimitive) v.asString else v.toString()
                                Text(
                                    text = "$k: ${txt.take(140)}",
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = c.ink,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GhostPillButton(text = "上一页", enabled = page > 1, onClick = { page-- })
                            Text("第 $page 页 · 共 ${rowsResp?.total ?: 0} 条", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = c.muted)
                            GhostPillButton(text = "下一页", enabled = (page * 20L) < (rowsResp?.total ?: 0L), onClick = { page++ })
                        }
                    }
                }
            }
        }
    }

    if (editModalMode != null) {
        AlertDialog(
            onDismissRequest = { editModalMode = null },
            title = { Text(if (editModalMode == "insert") "新增行 · $selectedTable" else "编辑行 · $selectedTable") },
            text = {
                Column(modifier = Modifier.height(340.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    (rowsResp?.columns ?: emptyList()).forEach { col ->
                        OutlinedTextField(
                            value = formVals[col.name] ?: "",
                            onValueChange = { formVals[col.name] = it },
                            label = { Text("${col.name} (${col.type})") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val mode = editModalMode
                    val valuesMap = formVals.toMap()
                    val rowObj = editingRow
                    editModalMode = null
                    scope.launch {
                        val res = if (mode == "insert") {
                            session.api.insertDbRow(selectedDb, selectedTable, valuesMap)
                        } else {
                            val rowid = rowObj?.get("_rowid_")?.takeIf { !it.isJsonNull }?.asLong
                            val pkMap = rowsResp?.columns?.filter { it.pk > 0 }?.associate { col ->
                                col.name to rowObj?.get(col.name)?.takeIf { !it.isJsonNull }?.asString
                            }
                            session.api.updateDbRow(selectedDb, selectedTable, rowid, pkMap, valuesMap)
                        }
                        res.onSuccess {
                            session.showToast(it.message ?: "已写入数据库")
                            loadRows(page)
                        }.onFailure { session.handleApiError(it) }
                    }
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { editModalMode = null }) { Text("取消") } }
        )
    }
}

@Composable
fun UsersScreen(
    session: AppSession,
    onBack: () -> Unit
) {
    val c = EridanusColorsCurrent
    val scope = rememberCoroutineScope()

    var users by remember { mutableStateOf<List<CoreUserItem>>(emptyList()) }
    var total by remember { mutableIntStateOf(0) }
    var page by remember { mutableIntStateOf(1) }
    var query by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }

    var detail by remember { mutableStateOf<UserProfileDetailResponse?>(null) }
    var detailUserId by remember { mutableStateOf<Long?>(null) }
    var impDraft by remember { mutableStateOf("") }
    var permDraft by remember { mutableStateOf("") }

    fun load(p: Int = page) {
        scope.launch {
            loading = true
            session.api.getCoreUserList(page = p, pageSize = 20, query = query)
                .onSuccess {
                    users = it.data
                    total = it.total
                }
                .onFailure { session.handleApiError(it) }
            loading = false
        }
    }

    fun openDetail(uid: Long) {
        detailUserId = uid
        scope.launch {
            session.api.getUserProfileDetail(uid).onSuccess { d ->
                detail = d
                impDraft = d.impression?.content ?: ""
                permDraft = d.basic?.get("permission")?.takeIf { !it.isJsonNull }?.asString ?: "0"
            }.onFailure { session.handleApiError(it) }
        }
    }

    LaunchedEffect(page) { load(page) }

    Column(modifier = Modifier.fillMaxSize().background(c.bg)) {
        Surface(color = c.card, shadowElevation = 1.dp) {
            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "返回", tint = c.ink) }
                    Text("用户档案 ($total)", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = c.ink, modifier = Modifier.weight(1f))
                    IconButton(onClick = { load(page) }) { Icon(Icons.Default.Refresh, contentDescription = "刷新", tint = c.ink) }
                }
                Row(modifier = Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        placeholder = { Text("搜 QQ 号或昵称…", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    PrimaryPillButton(text = "搜索", onClick = { page = 1; load(1) })
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (loading && users.isEmpty()) {
                item { EmptyPlaceholder("加载用户档案中…") }
            } else {
                items(users, key = { it.userId }) { u ->
                    EridanusCard(
                        modifier = Modifier.fillMaxWidth(),
                        padding = 12.dp,
                        onClick = { openDetail(u.userId) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(u.nickname.ifBlank { u.userId.toString() }, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
                                Text(
                                    text = "QQ ${u.userId} · 发言 ${u.speeches} · Token ${Formatters.formatCompact(u.tokenTotal)}",
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = c.muted
                                )
                            }
                            StatusPill(Formatters.permLabel(u.permission))
                        }
                        if (u.hasImpression || u.slotCount > 0 || u.ragCount > 0) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "印象:${if (u.hasImpression) "有" else "无"} · 槽位:${u.slotCount} · RAG:${u.ragCount}",
                                fontSize = 11.sp,
                                color = c.muted
                            )
                        }
                    }
                }
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        GhostPillButton("上一页", enabled = page > 1, onClick = { page-- })
                        Text("第 $page 页", fontSize = 12.sp, color = c.muted)
                        GhostPillButton("下一页", enabled = page * 20 < total, onClick = { page++ })
                    }
                }
            }
        }
    }

    // "我的信息" Detail Modal
    if (detailUserId != null && detail != null) {
        val uid = detailUserId!!
        val d = detail!!
        AlertDialog(
            onDismissRequest = { detailUserId = null; detail = null },
            title = { Text("用户档案 · $uid", fontSize = 16.sp) },
            text = {
                Column(modifier = Modifier.height(400.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = permDraft,
                            onValueChange = { permDraft = it.filter { ch -> ch.isDigit() || ch == '-' } },
                            label = { Text("权限等级") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        PrimaryPillButton("改权限", onClick = {
                            val lv = permDraft.toIntOrNull() ?: return@PrimaryPillButton
                            scope.launch {
                                session.api.modUserPermission(uid, lv).onSuccess {
                                    session.showToast("权限已更新为 $lv")
                                    load(page)
                                }.onFailure { session.handleApiError(it) }
                            }
                        })
                    }
                    OutlinedTextField(
                        value = impDraft,
                        onValueChange = { impDraft = it },
                        label = { Text("CoreReply 用户印象") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    GhostPillButton("保存用户印象", onClick = {
                        scope.launch {
                            session.api.saveUserImpression(uid, impDraft).onSuccess {
                                session.showToast("印象已保存")
                                openDetail(uid)
                            }.onFailure { session.handleApiError(it) }
                        }
                    })
                    if (d.slots.isNotEmpty()) {
                        Text("记忆槽位 (${d.slots.size})", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.ink)
                        d.slots.forEach { slot ->
                            EridanusTile(padding = 8.dp) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("[${slot.category}] ${slot.content}", fontSize = 11.sp, color = c.ink, modifier = Modifier.weight(1f))
                                    Icon(Icons.Default.Delete, null, tint = c.err, modifier = Modifier.size(16.dp).clickable {
                                        scope.launch {
                                            session.api.deleteUserSlot(uid, slot.slotId).onSuccess { openDetail(uid) }
                                        }
                                    })
                                }
                            }
                        }
                    }
                    if (d.ragFacts.isNotEmpty()) {
                        Text("RAG 事实 (${d.ragFacts.size})", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.ink)
                        d.ragFacts.take(15).forEach { f ->
                            EridanusTile(padding = 8.dp) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(f.fact.ifBlank { f.content }, fontSize = 11.sp, color = c.ink, modifier = Modifier.weight(1f))
                                    Icon(Icons.Default.Delete, null, tint = c.err, modifier = Modifier.size(16.dp).clickable {
                                        scope.launch {
                                            session.api.deleteUserRagFact(f.id).onSuccess { openDetail(uid) }
                                        }
                                    })
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { detailUserId = null; detail = null }) { Text("关闭") } }
        )
    }
}
