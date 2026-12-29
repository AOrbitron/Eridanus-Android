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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.eridanus.assistant.net.FunctionPluginGroup
import com.eridanus.assistant.net.MfaceItem
import com.eridanus.assistant.net.SandboxResponse
import com.eridanus.assistant.net.SkillItem
import com.eridanus.assistant.ui.components.AppSession
import com.eridanus.assistant.ui.theme.EmptyPlaceholder
import com.eridanus.assistant.ui.theme.EridanusCard
import com.eridanus.assistant.ui.theme.EridanusColorsCurrent
import com.eridanus.assistant.ui.theme.EridanusTile
import com.eridanus.assistant.ui.theme.GhostPillButton
import com.eridanus.assistant.ui.theme.PrimaryPillButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun FunctionsScreen(
    session: AppSession,
    onBack: () -> Unit
) {
    val c = EridanusColorsCurrent
    val scope = rememberCoroutineScope()

    var tab by remember { mutableStateOf("functions") } // functions | skills
    var plugins by remember { mutableStateOf<List<FunctionPluginGroup>>(emptyList()) }
    var skills by remember { mutableStateOf<List<SkillItem>>(emptyList()) }
    var disabledFns by remember { mutableStateOf<Set<String>>(emptySet()) }
    var disabledSkills by remember { mutableStateOf<Set<String>>(emptySet()) }
    var search by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    fun loadAll() {
        scope.launch {
            loading = true
            session.api.getFunctionList().onSuccess { res ->
                plugins = res.plugins
                disabledFns = res.plugins.flatMap { it.functions }.filter { !it.enabled }.map { it.name }.toSet()
            }.onFailure { session.handleApiError(it) }
            session.api.getSkillList().onSuccess { res ->
                skills = res.skills
                disabledSkills = res.skills.filter { !it.enabled }.map { it.name }.toSet()
            }
            loading = false
        }
    }

    LaunchedEffect(Unit) { loadAll() }

    Column(modifier = Modifier.fillMaxSize().background(c.bg)) {
        Surface(color = c.card, shadowElevation = 1.dp) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "返回", tint = c.ink) }
                Text("功能与 Skill 开关", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = c.ink, modifier = Modifier.weight(1f))
                IconButton(
                    enabled = !saving,
                    onClick = {
                        saving = true
                        scope.launch {
                            val res = if (tab == "functions") {
                                session.api.saveDisabledFunctions(disabledFns.toList())
                            } else {
                                session.api.saveDisabledSkills(disabledSkills.toList())
                            }
                            res.onSuccess { session.showToast(it.message ?: "开关已热保存生效") }
                                .onFailure { session.handleApiError(it) }
                            saving = false
                        }
                    }
                ) {
                    Icon(Icons.Default.Save, contentDescription = "保存", tint = c.ink)
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                EridanusCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("functions" to "插件函数", "skills" to "Skill (${skills.size})").forEach { (k, lbl) ->
                            val sel = tab == k
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (sel) c.solid else c.tile)
                                    .clickable { tab = k }
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text(lbl, fontSize = 12.sp, color = if (sel) c.solidFg else c.ink)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        placeholder = { Text("搜索函数名、插件名或描述…") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (loading) {
                item { EmptyPlaceholder("正在加载工具开关…") }
            } else if (tab == "functions") {
                val kw = search.trim().lowercase()
                val filtered = plugins.map { g ->
                    g.copy(functions = g.functions.filter {
                        kw.isEmpty() || it.name.lowercase().contains(kw) || it.description.lowercase().contains(kw) || g.description.lowercase().contains(kw)
                    })
                }.filter { it.functions.isNotEmpty() }

                items(filtered, key = { it.plugin }) { group ->
                    EridanusCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
                        Text(group.description.ifBlank { group.plugin }, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.ink)
                        Spacer(Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            group.functions.forEach { fn ->
                                val enabled = fn.name !in disabledFns
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(fn.name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace, color = c.ink)
                                        if (fn.description.isNotBlank()) {
                                            Text(fn.description, fontSize = 11.sp, color = c.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    Switch(
                                        checked = enabled,
                                        onCheckedChange = { on ->
                                            disabledFns = if (on) disabledFns - fn.name else disabledFns + fn.name
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                val kw = search.trim().lowercase()
                val filtered = skills.filter {
                    kw.isEmpty() || it.name.lowercase().contains(kw) || it.description.lowercase().contains(kw)
                }
                items(filtered, key = { it.name }) { sk ->
                    val enabled = sk.name !in disabledSkills
                    EridanusCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sk.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace, color = c.ink)
                                if (sk.description.isNotBlank()) {
                                    Text(sk.description, fontSize = 11.sp, color = c.muted)
                                }
                            }
                            Switch(
                                checked = enabled,
                                onCheckedChange = { on ->
                                    disabledSkills = if (on) disabledSkills - sk.name else disabledSkills + sk.name
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class SandboxLogEntry(
    val id: Long,
    val mode: String,
    val input: String,
    val response: SandboxResponse
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SandboxScreen(
    session: AppSession,
    onBack: () -> Unit
) {
    val c = EridanusColorsCurrent
    val scope = rememberCoroutineScope()

    var mode by remember { mutableStateOf("group") }
    var userId by remember { mutableStateOf("10001") }
    var groupId by remember { mutableStateOf("990001") }
    var nickname by remember { mutableStateOf("测试群员") }
    var atBot by remember { mutableStateOf(true) }
    var draft by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var records by remember { mutableStateOf<List<SandboxLogEntry>>(emptyList()) }

    fun send(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        sending = true
        scope.launch {
            session.api.sendSandbox(
                mode = mode,
                text = clean,
                userId = userId.toLongOrNull() ?: 10001L,
                groupId = groupId.toLongOrNull() ?: 990001L,
                nickname = nickname.ifBlank { "测试用户" },
                role = "member",
                atBot = mode == "group" && atBot
            ).onSuccess { res ->
                records = listOf(SandboxLogEntry(System.currentTimeMillis(), mode, clean, res)) + records
                if (text == draft) draft = ""
            }.onFailure { session.handleApiError(it) }
            sending = false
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
                    Text("功能测试沙箱", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = c.ink)
                    Text("100% 隔离拦截，绝不外发真实 QQ 或污染记忆库", fontSize = 11.sp, color = c.muted)
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                EridanusCard(modifier = Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("group" to "模拟群聊", "private" to "模拟私聊").forEach { (k, lbl) ->
                            val sel = mode == k
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (sel) c.solid else c.tile)
                                    .clickable { mode = k }
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text(lbl, fontSize = 12.sp, color = if (sel) c.solidFg else c.ink)
                            }
                        }
                        if (mode == "group") {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (atBot) c.okSoft else c.tile)
                                    .clickable { atBot = !atBot }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("@Bot ${if (atBot) "开" else "关"}", fontSize = 12.sp, color = if (atBot) c.ok else c.muted)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = userId, onValueChange = { userId = it }, label = { Text("UID") }, singleLine = true, modifier = Modifier.weight(1f))
                        if (mode == "group") {
                            OutlinedTextField(value = groupId, onValueChange = { groupId = it }, label = { Text("群号") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            placeholder = { Text("输入测试指令，如 /status 或 帮助…") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(enabled = !sending && draft.isNotBlank(), onClick = { send(draft) }) {
                            Icon(Icons.Default.Send, contentDescription = "发送", tint = c.ink)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("/status", "帮助", "今天天气怎么样", "查一下定时任务").forEach { preset ->
                            GhostPillButton(text = preset, enabled = !sending, onClick = { send(preset) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp))
                        }
                    }
                }
            }

            items(records, key = { it.id }) { rec ->
                EridanusCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${if (rec.mode == "group") "群聊" else "私聊"} > ${rec.input}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
                        Text("${rec.response.latencyMs}ms", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = c.muted)
                    }
                    Spacer(Modifier.height(6.dp))
                    if (rec.response.replies.isEmpty()) {
                        Text(if (rec.response.timedOut) "超时未产生回复" else "插件未产生输出", fontSize = 12.sp, color = c.muted)
                    } else {
                        rec.response.replies.forEach { rep ->
                            EridanusTile(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), padding = 8.dp) {
                                Text(rep.toString(), fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = c.ink)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MfaceScreen(
    session: AppSession,
    onBack: () -> Unit
) {
    val c = EridanusColorsCurrent
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var items by remember { mutableStateOf<List<MfaceItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var wrapBrackets by remember { mutableStateOf(true) }
    var dedupe by remember { mutableStateOf(true) }
    var uploading by remember { mutableStateOf(false) }

    var renameTarget by remember { mutableStateOf<MfaceItem?>(null) }
    var renameInput by remember { mutableStateOf("") }

    fun load() {
        scope.launch {
            loading = true
            session.api.getMfaceList()
                .onSuccess { items = it.items }
                .onFailure { session.handleApiError(it) }
            loading = false
        }
    }

    val batchPickLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        uploading = true
        scope.launch {
            val payload = withContext(Dispatchers.IO) {
                uris.mapIndexedNotNull { idx, uri ->
                    val mime = context.contentResolver.getType(uri) ?: "image/png"
                    val ext = when {
                        mime.contains("gif") -> ".gif"
                        mime.contains("webp") -> ".webp"
                        mime.contains("jpeg") || mime.contains("jpg") -> ".jpg"
                        mime.contains("zip") -> ".zip"
                        else -> ".png"
                    }
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    if (bytes != null && bytes.isNotEmpty()) Triple("mface_${System.currentTimeMillis()}_$idx$ext", bytes, mime)
                    else null
                }
            }
            if (payload.isNotEmpty()) {
                session.api.batchUploadMface(payload, wrapBrackets, dedupe)
                    .onSuccess {
                        session.showToast(it.message ?: "批量导入完成")
                        load()
                    }
                    .onFailure { session.handleApiError(it) }
            }
            uploading = false
        }
    }

    LaunchedEffect(Unit) { load() }

    val filtered = remember(items, search) {
        val kw = search.trim().lowercase()
        items.filter { kw.isEmpty() || it.filename.lowercase().contains(kw) || it.label.lowercase().contains(kw) }
    }

    Column(modifier = Modifier.fillMaxSize().background(c.bg)) {
        Surface(color = c.card, shadowElevation = 1.dp) {
            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "返回", tint = c.ink) }
                    Text("表情工坊 (${items.size})", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = c.ink, modifier = Modifier.weight(1f))
                    if (selected.isNotEmpty()) {
                        IconButton(onClick = {
                            val del = selected.toList()
                            scope.launch {
                                session.api.batchDeleteMface(del).onSuccess {
                                    session.showToast(it.message ?: "已删除 ${del.size} 枚表情")
                                    selected = emptySet()
                                    load()
                                }.onFailure { session.handleApiError(it) }
                            }
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = "批量删除", tint = c.err)
                        }
                    }
                    IconButton(enabled = !uploading, onClick = { batchPickLauncher.launch("image/*") }) {
                        Icon(Icons.Default.Upload, contentDescription = "批量上传", tint = c.ink)
                    }
                    IconButton(onClick = { load() }) { Icon(Icons.Default.Refresh, contentDescription = "刷新", tint = c.ink) }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("搜索表情名…", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { dedupe = !dedupe }) {
                        Checkbox(checked = dedupe, onCheckedChange = { dedupe = it })
                        Text("去重", fontSize = 11.sp, color = c.muted)
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            EmptyPlaceholder(if (loading) "加载表情库中…" else "暂无表情包，点击右上角上传按钮批量导入")
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filtered, key = { it.filename }) { mf ->
                    val isSel = mf.filename in selected
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.card)
                            .border(
                                width = if (isSel) 2.dp else 1.dp,
                                color = if (isSel) c.solid else c.border,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                selected = if (isSel) selected - mf.filename else selected + mf.filename
                            }
                            .padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AsyncImage(
                            model = session.api.buildAuthUrl(mf.url),
                            imageLoader = session.imageLoader,
                            contentDescription = mf.label,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(76.dp)
                                .clickable { session.openImage(url = mf.url) }
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(mf.label.ifBlank { mf.filename }, fontSize = 10.sp, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = "重命名",
                                tint = c.muted,
                                modifier = Modifier.size(14.dp).clickable {
                                    renameTarget = mf
                                    renameInput = mf.label
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("重命名表情") },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    label = { Text("新描述名") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val nv = renameInput.trim()
                    if (nv.isEmpty()) return@TextButton
                    renameTarget = null
                    scope.launch {
                        session.api.renameMface(target.filename, nv, wrapBrackets)
                            .onSuccess {
                                session.showToast("重命名成功")
                                load()
                            }
                            .onFailure { session.handleApiError(it) }
                    }
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("取消") } }
        )
    }
}
