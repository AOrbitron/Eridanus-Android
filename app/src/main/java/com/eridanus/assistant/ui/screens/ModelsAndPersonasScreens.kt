package com.eridanus.assistant.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import com.eridanus.assistant.net.ModelsListResponse
import com.eridanus.assistant.net.PersonaItem
import com.eridanus.assistant.ui.components.AppSession
import com.eridanus.assistant.ui.theme.EmptyPlaceholder
import com.eridanus.assistant.ui.theme.EridanusCard
import com.eridanus.assistant.ui.theme.EridanusColorsCurrent
import com.eridanus.assistant.ui.theme.GhostPillButton
import com.eridanus.assistant.ui.theme.PrimaryPillButton
import com.eridanus.assistant.ui.theme.StatusPill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ModelsScreen(
    session: AppSession,
    onBack: () -> Unit
) {
    val c = EridanusColorsCurrent
    val scope = rememberCoroutineScope()

    var provider by remember { mutableStateOf("openai") }
    var data by remember { mutableStateOf<ModelsListResponse?>(null) }
    var loading by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var manualModel by remember { mutableStateOf("") }
    var switching by remember { mutableStateOf("") }

    fun load(prov: String? = null, refresh: Boolean = false) {
        scope.launch {
            loading = true
            session.api.getModels(provider = prov, refresh = refresh, localOnly = false)
                .onSuccess { res ->
                    data = res
                    if (prov == null && res.activeProvider.isNotBlank()) {
                        provider = if (res.activeProvider == "gemini") "gemini" else "openai"
                    }
                    if (refresh && res.error.isNullOrBlank()) {
                        session.showToast("已拉取 ${res.models.size} 个上游模型")
                    }
                }
                .onFailure { session.handleApiError(it) }
            loading = false
        }
    }

    fun doSwitch(target: String, modelId: String) {
        val mid = modelId.trim()
        if (mid.isEmpty()) return
        switching = "$target:$mid"
        scope.launch {
            session.api.switchModel(target, provider, mid)
                .onSuccess {
                    session.showToast(it.message ?: "已切换为 $mid")
                    load(provider, false)
                }
                .onFailure { session.handleApiError(it) }
            switching = ""
        }
    }

    LaunchedEffect(Unit) { load(null, false) }

    val filtered = remember(data, search) {
        val kw = search.trim().lowercase()
        (data?.models ?: emptyList()).filter {
            kw.isEmpty() || it.id.lowercase().contains(kw) || (it.ownedBy ?: "").lowercase().contains(kw)
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(c.bg)) {
        Surface(color = c.card, shadowElevation = 1.dp) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "返回", tint = c.ink) }
                Text("动态模型快切", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = c.ink, modifier = Modifier.weight(1f))
                IconButton(enabled = !loading, onClick = { load(provider, true) }) {
                    Icon(Icons.Default.Refresh, contentDescription = "刷新 /models", tint = c.ink)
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
                        listOf("openai" to "OpenAI 兼容", "gemini" to "Gemini").forEach { (k, lbl) ->
                            val sel = provider == k
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (sel) c.solid else c.tile)
                                    .clickable {
                                        provider = k
                                        load(k, false)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text(lbl, fontSize = 12.sp, color = if (sel) c.solidFg else c.ink)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("主对话模型：${data?.mainModel?.ifBlank { "—" } ?: "读取中…"}", fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = c.ink)
                    Text("触发模型：${data?.triggerModel?.ifBlank { "未设置" } ?: "—"} · 上游：${data?.baseHost?.ifBlank { "未配置" } ?: "—"}", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = c.muted)
                    if (!data?.error.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(data!!.error!!, fontSize = 11.sp, color = c.warn)
                    }
                }
            }

            item {
                EridanusCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        placeholder = { Text("筛选 ${data?.models?.size ?: 0} 个模型…") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = manualModel,
                            onValueChange = { manualModel = it },
                            placeholder = { Text("手动输入模型 ID…", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        PrimaryPillButton(
                            text = "设为主",
                            enabled = manualModel.isNotBlank() && switching.isEmpty(),
                            onClick = { doSwitch("main", manualModel) }
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                item { EmptyPlaceholder(if (loading) "正在拉取上游 /models…" else "暂无匹配模型") }
            } else {
                items(filtered, key = { it.id }) { m ->
                    val isMain = m.id == data?.mainModel
                    val isTrig = m.id == data?.triggerModel
                    EridanusCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp, cornerRadius = 14.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(m.id, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (!m.ownedBy.isNullOrBlank()) {
                                    Text(m.ownedBy, fontSize = 11.sp, color = c.muted)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (isMain) {
                                    StatusPill("主模型", bgColor = c.okSoft, fgColor = c.ok)
                                } else {
                                    PrimaryPillButton(
                                        text = "主",
                                        enabled = switching.isEmpty(),
                                        onClick = { doSwitch("main", m.id) },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                                if (isTrig) {
                                    StatusPill("触发", bgColor = c.qqBlueSoft, fgColor = c.qqSelf)
                                } else {
                                    GhostPillButton(
                                        text = "触发",
                                        enabled = switching.isEmpty(),
                                        onClick = { doSwitch("trigger", m.id) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PersonasScreen(
    session: AppSession,
    onBack: () -> Unit
) {
    val c = EridanusColorsCurrent
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var items by remember { mutableStateOf<List<PersonaItem>>(emptyList()) }
    var activeFile by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("all") } // all | text | png_card
    var loading by remember { mutableStateOf(false) }

    var editDialogOpen by remember { mutableStateOf(false) }
    var editIsNew by remember { mutableStateOf(false) }
    var editName by remember { mutableStateOf("") }
    var editContent by remember { mutableStateOf("") }

    fun load() {
        scope.launch {
            loading = true
            session.api.getPersonas().onSuccess {
                items = it.items
                activeFile = it.activeFile
            }.onFailure { session.handleApiError(it) }
            loading = false
        }
    }

    val uploadLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
            val ext = if (mime.contains("png")) ".png" else ".txt"
            val bytes = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }
            if (bytes != null && bytes.isNotEmpty()) {
                session.api.uploadPersona("persona_${System.currentTimeMillis()}$ext", bytes, mime)
                    .onSuccess {
                        session.showToast(it.message ?: "人设导入成功")
                        load()
                    }
                    .onFailure { session.handleApiError(it) }
            }
        }
    }

    LaunchedEffect(Unit) { load() }

    val visible = remember(items, filter) {
        items.filter {
            when (filter) {
                "png_card" -> it.kind == "png_card"
                "text" -> it.kind != "png_card"
                else -> true
            }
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
                    Text("人设卡仓库", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = c.ink)
                    Text("当前生效：${activeFile.ifBlank { "未设置" }}", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = c.muted, maxLines = 1)
                }
                IconButton(onClick = { uploadLauncher.launch("*/*") }) {
                    Icon(Icons.Default.Upload, contentDescription = "上传人设/PNG", tint = c.ink)
                }
                IconButton(onClick = {
                    editIsNew = true
                    editName = ""
                    editContent = ""
                    editDialogOpen = true
                }) {
                    Icon(Icons.Default.Add, contentDescription = "新建文本人设", tint = c.ink)
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("all" to "全部 (${items.size})", "text" to "文本人设", "png_card" to "PNG 角色卡").forEach { (k, lbl) ->
                        val sel = filter == k
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (sel) c.solid else c.card)
                                .clickable { filter = k }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(lbl, fontSize = 12.sp, color = if (sel) c.solidFg else c.ink)
                        }
                    }
                }
            }

            if (visible.isEmpty()) {
                item { EmptyPlaceholder(if (loading) "加载人设中…" else "暂无人设文件") }
            } else {
                items(visible, key = { it.filename }) { p ->
                    val isActive = p.filename == activeFile
                    EridanusCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (p.kind == "png_card" && !p.previewUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = session.api.buildAuthUrl(p.previewUrl),
                                    imageLoader = session.imageLoader,
                                    contentDescription = p.filename,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { session.openImage(url = p.previewUrl) }
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(p.filename, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (isActive) StatusPill("生效中", bgColor = c.okSoft, fgColor = c.ok)
                                }
                                if (p.preview.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(p.preview, fontSize = 11.sp, color = c.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (!isActive) {
                                PrimaryPillButton(
                                    text = "立即热切换",
                                    onClick = {
                                        scope.launch {
                                            session.api.switchPersona(p.filename).onSuccess {
                                                session.showToast(it.message ?: "已切换人设：${p.filename}")
                                                load()
                                            }.onFailure { session.handleApiError(it) }
                                        }
                                    }
                                )
                            }
                            if (p.kind != "png_card") {
                                GhostPillButton(
                                    text = "编辑",
                                    onClick = {
                                        scope.launch {
                                            session.api.getPersonaContent(p.filename).onSuccess { r ->
                                                editIsNew = false
                                                editName = r.filename
                                                editContent = r.content
                                                editDialogOpen = true
                                            }.onFailure { session.handleApiError(it) }
                                        }
                                    }
                                )
                            }
                            if (!isActive) {
                                IconButton(onClick = {
                                    scope.launch {
                                        session.api.deletePersona(p.filename).onSuccess {
                                            session.showToast("已删除 ${p.filename}")
                                            load()
                                        }.onFailure { session.handleApiError(it) }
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

    if (editDialogOpen) {
        AlertDialog(
            onDismissRequest = { editDialogOpen = false },
            title = { Text(if (editIsNew) "新建文本人设" else "编辑 $editName") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (editIsNew) {
                        OutlinedTextField(
                            value = editName,
                            onValueChange = { editName = it },
                            label = { Text("文件名（如 assistant.txt）") },
                            singleLine = true
                        )
                    }
                    OutlinedTextField(
                        value = editContent,
                        onValueChange = { editContent = it },
                        label = { Text("人设提示词正文") },
                        minLines = 6,
                        maxLines = 12,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val fn = editName.trim()
                    if (fn.isEmpty()) return@TextButton
                    editDialogOpen = false
                    scope.launch {
                        session.api.savePersona(fn, editContent).onSuccess {
                            session.showToast(it.message ?: "人设已保存")
                            load()
                        }.onFailure { session.handleApiError(it) }
                    }
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { editDialogOpen = false }) { Text("取消") } }
        )
    }
}
