package com.eridanus.assistant.ui.screens

import android.content.Intent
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
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eridanus.assistant.net.YamlSearchHit
import com.eridanus.assistant.ui.components.AppSession
import com.eridanus.assistant.ui.theme.EmptyPlaceholder
import com.eridanus.assistant.ui.theme.EridanusCard
import com.eridanus.assistant.ui.theme.EridanusColorsCurrent
import com.eridanus.assistant.ui.theme.EridanusTile
import com.eridanus.assistant.ui.theme.GhostPillButton
import com.eridanus.assistant.ui.theme.PrimaryPillButton
import com.eridanus.assistant.util.Formatters
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ConfigCenterScreen(
    session: AppSession,
    onBack: () -> Unit
) {
    val c = EridanusColorsCurrent
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var files by remember { mutableStateOf<List<String>>(emptyList()) }
    var currentFile by remember { mutableStateOf("") }
    var fileMenuOpen by remember { mutableStateOf(false) }

    var viewMode by remember { mutableStateOf("form") } // form | raw
    var yamlRoot by remember { mutableStateOf<JsonObject?>(null) }
    var comments by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var keyOrder by remember { mutableStateOf<Map<String, List<String>>>(emptyMap()) }
    var rawYaml by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    val validationErrors = remember { mutableStateMapOf<String, String>() }
    val collapsedGroups = remember { mutableStateMapOf<String, Boolean>() }
    val revealedSecrets = remember { mutableStateMapOf<String, Boolean>() }
    var formVersion by remember { mutableStateOf(0) }

    // Global cross-file search modal
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchHits by remember { mutableStateOf<List<YamlSearchHit>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }

    fun loadFile(name: String) {
        if (name.isBlank()) return
        scope.launch {
            loading = true
            validationErrors.clear()
            collapsedGroups.clear()
            session.api.loadYamlFile(name).onSuccess { res ->
                if (!res.error.isNullOrBlank()) {
                    session.showToast(res.error)
                } else {
                    yamlRoot = res.data?.deepCopy() ?: JsonObject()
                    comments = res.comments ?: emptyMap()
                    keyOrder = res.order ?: emptyMap()
                    formVersion++
                }
            }.onFailure { session.handleApiError(it) }
            session.api.getYamlRaw(name).onSuccess { r ->
                rawYaml = r.content
            }
            loading = false
        }
    }

    val importZipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }
            if (bytes == null || bytes.isEmpty()) return@launch
            val up = session.api.uploadChatFile("config_import_${System.currentTimeMillis()}.zip", bytes, "application/zip")
            val uploadedName = up.getOrNull()?.files?.firstOrNull()?.name
            if (uploadedName.isNullOrBlank()) {
                session.showToast(up.exceptionOrNull()?.message ?: "上传配置包失败")
                return@launch
            }
            session.api.importYamlZip(uploadedName)
                .onSuccess {
                    session.showToast(it.message ?: "配置包已智能合并导入")
                    loadFile(currentFile)
                }
                .onFailure { session.handleApiError(it) }
        }
    }

    LaunchedEffect(Unit) {
        session.api.getYamlFiles().onSuccess { res ->
            files = res.files
            if (res.files.isNotEmpty() && currentFile.isBlank()) {
                currentFile = res.files.first()
                loadFile(currentFile)
            }
        }.onFailure { session.handleApiError(it) }
    }

    Column(modifier = Modifier.fillMaxSize().background(c.bg)) {
        // Top bar
        Surface(color = c.card, shadowElevation = 1.dp) {
            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "返回", tint = c.ink)
                    }
                    Text("配置中心", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = c.ink, modifier = Modifier.weight(1f))
                    IconButton(onClick = { searchOpen = true }) {
                        Icon(Icons.Default.Search, contentDescription = "全局搜索", tint = c.ink)
                    }
                    IconButton(onClick = {
                        scope.launch {
                            session.api.exportYamlZip().onSuccess { res ->
                                val fname = res.file
                                if (!fname.isNullOrBlank()) {
                                    val url = session.api.buildAuthUrl("/api/chat/file?name=$fname&download=1")
                                    try {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    } catch (_: Exception) {}
                                    session.showToast("已打包配置 ZIP：$fname")
                                }
                            }.onFailure { session.handleApiError(it) }
                        }
                    }) {
                        Icon(Icons.Default.Download, contentDescription = "导出配置 ZIP", tint = c.ink)
                    }
                    IconButton(onClick = { importZipLauncher.launch("application/zip") }) {
                        Icon(Icons.Default.Upload, contentDescription = "导入配置 ZIP", tint = c.ink)
                    }
                }

                // File selector + Mode switch + Save
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        EridanusTile(padding = 10.dp, onClick = { fileMenuOpen = true }) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = currentFile.ifBlank { "选择配置文件" },
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = c.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(Icons.Default.ExpandMore, contentDescription = null, modifier = Modifier.size(16.dp), tint = c.muted)
                            }
                        }
                        DropdownMenu(expanded = fileMenuOpen, onDismissRequest = { fileMenuOpen = false }) {
                            files.forEach { fname ->
                                DropdownMenuItem(
                                    text = { Text(fname, fontSize = 12.sp, fontFamily = FontFamily.Monospace) },
                                    onClick = {
                                        fileMenuOpen = false
                                        currentFile = fname
                                        loadFile(fname)
                                    }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(c.tile)
                            .padding(3.dp)
                    ) {
                        listOf("form" to "表单", "raw" to "源码").forEach { (k, lbl) ->
                            val sel = viewMode == k
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (sel) c.solid else Color.Transparent)
                                    .clickable { viewMode = k }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(lbl, fontSize = 11.sp, color = if (sel) c.solidFg else c.muted)
                            }
                        }
                    }

                    IconButton(
                        enabled = !saving && currentFile.isNotBlank(),
                        onClick = {
                            if (viewMode == "form") {
                                if (validationErrors.isNotEmpty()) {
                                    session.showToast("存在 ${validationErrors.size} 处类型校验错误，请修正后再保存")
                                    return@IconButton
                                }
                                val data = yamlRoot ?: return@IconButton
                                saving = true
                                scope.launch {
                                    session.api.saveYamlFile(currentFile, data)
                                        .onSuccess {
                                            session.showToast(it.message ?: "配置已保存（保留原注释）")
                                            session.api.getYamlRaw(currentFile).onSuccess { r -> rawYaml = r.content }
                                        }
                                        .onFailure { session.handleApiError(it) }
                                    saving = false
                                }
                            } else {
                                saving = true
                                scope.launch {
                                    session.api.saveYamlRaw(currentFile, rawYaml)
                                        .onSuccess {
                                            session.showToast(it.message ?: "YAML 源码校验通过并已保存")
                                            loadFile(currentFile)
                                        }
                                        .onFailure { session.handleApiError(it) }
                                    saving = false
                                }
                            }
                        }
                    ) {
                        Icon(Icons.Default.Save, contentDescription = "保存", tint = c.ink)
                    }
                }
            }
        }

        if (loading) {
            EmptyPlaceholder("读取配置文件中…")
        } else if (viewMode == "raw") {
            Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                OutlinedTextField(
                    value = rawYaml,
                    onValueChange = { rawYaml = it },
                    textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            val rootObj = yamlRoot
            if (rootObj == null) {
                EmptyPlaceholder("请选择要编辑的配置文件")
            } else {
                val topKeys = remember(rootObj, keyOrder, formVersion) {
                    orderedKeys(rootObj, "", keyOrder)
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(topKeys, key = { "$currentFile:$it:$formVersion" }) { key ->
                        val elem = rootObj.get(key) ?: JsonNull.INSTANCE
                        EridanusCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
                            YamlFieldEditor(
                                key = key,
                                path = key,
                                element = elem,
                                comments = comments,
                                keyOrder = keyOrder,
                                collapsedGroups = collapsedGroups,
                                revealedSecrets = revealedSecrets,
                                validationErrors = validationErrors,
                                onUpdate = { newElem ->
                                    rootObj.add(key, newElem)
                                    formVersion++
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // Cross-file Search Modal
    if (searchOpen) {
        AlertDialog(
            onDismissRequest = { searchOpen = false },
            title = { Text("全局跨文件搜索配置") },
            text = {
                Column(modifier = Modifier.height(380.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("键名 / 注释 / 值…") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        PrimaryPillButton(
                            text = if (searching) "…" else "搜",
                            enabled = !searching && searchQuery.isNotBlank(),
                            onClick = {
                                searching = true
                                scope.launch {
                                    session.api.searchYamlFull(searchQuery.trim())
                                        .onSuccess { searchHits = it.results }
                                        .onFailure { session.handleApiError(it) }
                                    searching = false
                                }
                            }
                        )
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(searchHits) { hit ->
                            EridanusTile(
                                padding = 10.dp,
                                onClick = {
                                    searchOpen = false
                                    currentFile = hit.file
                                    loadFile(hit.file)
                                }
                            ) {
                                Text(hit.file, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = c.qqSelf)
                                Text(hit.path.ifBlank { hit.key }, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace, color = c.ink)
                                if (hit.comment.isNotBlank()) {
                                    Text(hit.comment, fontSize = 11.sp, color = c.muted, maxLines = 2)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { searchOpen = false }) { Text("关闭") } }
        )
    }
}

private fun orderedKeys(obj: JsonObject, path: String, orderMap: Map<String, List<String>>): List<String> {
    val specified = orderMap[path].orEmpty()
    val present = obj.keySet()
    val result = mutableListOf<String>()
    specified.forEach { if (it in present) result += it }
    present.forEach { if (it !in result) result += it }
    return result
}

@Composable
private fun YamlFieldEditor(
    key: String,
    path: String,
    element: JsonElement,
    comments: Map<String, String>,
    keyOrder: Map<String, List<String>>,
    collapsedGroups: MutableMap<String, Boolean>,
    revealedSecrets: MutableMap<String, Boolean>,
    validationErrors: MutableMap<String, String>,
    onUpdate: (JsonElement) -> Unit
) {
    val c = EridanusColorsCurrent
    val comment = comments[path].orEmpty()

    when {
        element.isJsonObject -> {
            val obj = element.asJsonObject
            val collapsed = collapsedGroups[path] == true
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { collapsedGroups[path] = !collapsed },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("$key (${obj.size()} 项)", fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = c.ink)
                    if (comment.isNotBlank()) {
                        Text(comment, fontSize = 11.sp, color = c.muted)
                    }
                }
                Icon(if (collapsed) Icons.Default.ExpandMore else Icons.Default.ExpandLess, contentDescription = null, tint = c.muted)
            }
            if (!collapsed) {
                Spacer(Modifier.height(10.dp))
                Column(
                    modifier = Modifier.padding(start = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    orderedKeys(obj, path, keyOrder).forEach { childKey ->
                        val childPath = "$path.$childKey"
                        YamlFieldEditor(
                            key = childKey,
                            path = childPath,
                            element = obj.get(childKey) ?: JsonNull.INSTANCE,
                            comments = comments,
                            keyOrder = keyOrder,
                            collapsedGroups = collapsedGroups,
                            revealedSecrets = revealedSecrets,
                            validationErrors = validationErrors,
                            onUpdate = { nextChild ->
                                obj.add(childKey, nextChild)
                                onUpdate(obj)
                            }
                        )
                    }
                }
            }
        }

        element.isJsonArray -> {
            val arr = element.asJsonArray
            Text("$key  list (${arr.size()})", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace, color = c.ink)
            if (comment.isNotBlank()) Text(comment, fontSize = 11.sp, color = c.muted)
            Spacer(Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (idx in 0 until arr.size()) {
                    val item = arr.get(idx)
                    var itemDraft by remember(path, idx, item) {
                        mutableStateOf(if (item.isJsonPrimitive) item.asString else item.toString())
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = itemDraft,
                            onValueChange = { v ->
                                itemDraft = v
                                val nextArr = arr.deepCopy()
                                nextArr.set(idx, if (item.isJsonPrimitive && item.asJsonPrimitive.isNumber) {
                                    v.toLongOrNull()?.let { JsonPrimitive(it) }
                                        ?: v.toDoubleOrNull()?.let { JsonPrimitive(it) }
                                        ?: JsonPrimitive(v)
                                } else JsonPrimitive(v))
                                onUpdate(nextArr)
                            },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = {
                            val nextArr = JsonArray()
                            for (j in 0 until arr.size()) if (j != idx) nextArr.add(arr.get(j))
                            onUpdate(nextArr)
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = "删除", tint = c.err, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                GhostPillButton(
                    text = "+ 添加一项",
                    onClick = {
                        val nextArr = arr.deepCopy()
                        nextArr.add(JsonPrimitive(""))
                        onUpdate(nextArr)
                    }
                )
            }
        }

        element.isJsonPrimitive && element.asJsonPrimitive.isBoolean -> {
            val checked = element.asBoolean
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("$key  bool", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace, color = c.ink)
                    if (comment.isNotBlank()) Text(comment, fontSize = 11.sp, color = c.muted)
                }
                Switch(
                    checked = checked,
                    onCheckedChange = { onUpdate(JsonPrimitive(it)) }
                )
            }
        }

        element.isJsonPrimitive && element.asJsonPrimitive.isNumber -> {
            val rawNum = element.asJsonPrimitive.asString
            val expectInt = !rawNum.contains(".")
            var textDraft by remember(path) { mutableStateOf(rawNum) }
            val errMsg = validationErrors[path]

            Column {
                Text("$key  ${if (expectInt) "int" else "float"}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace, color = c.ink)
                if (comment.isNotBlank()) Text(comment, fontSize = 11.sp, color = c.muted)
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = textDraft,
                    onValueChange = { next ->
                        textDraft = next
                        val (parsed, err) = Formatters.validateNumeric(next, expectInt)
                        if (err != null) {
                            validationErrors[path] = err
                        } else {
                            validationErrors.remove(path)
                            if (parsed != null) onUpdate(JsonPrimitive(parsed))
                        }
                    },
                    isError = errMsg != null,
                    supportingText = if (errMsg != null) { { Text(errMsg, color = c.err, fontSize = 11.sp) } } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        else -> {
            val initial = if (element.isJsonNull) "" else element.asString
            var textDraft by remember(path) { mutableStateOf(initial) }
            val secret = Formatters.isSensitiveKey(key)
            val revealed = revealedSecrets[path] == true

            Column {
                Text(key, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace, color = c.ink)
                if (comment.isNotBlank()) Text(comment, fontSize = 11.sp, color = c.muted)
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = textDraft,
                    onValueChange = { next ->
                        textDraft = next
                        onUpdate(JsonPrimitive(next))
                    },
                    visualTransformation = if (secret && !revealed) PasswordVisualTransformation() else VisualTransformation.None,
                    trailingIcon = if (secret) {
                        {
                            IconButton(onClick = { revealedSecrets[path] = !revealed }) {
                                Icon(if (revealed) Icons.Default.VisibilityOff else Icons.Default.Visibility, contentDescription = null)
                            }
                        }
                    } else null,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
