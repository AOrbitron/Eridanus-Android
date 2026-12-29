package com.eridanus.assistant.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eridanus.assistant.BuildConfig
import com.eridanus.assistant.net.DynamicScheduleItem
import com.eridanus.assistant.net.QZoneOverviewResponse
import com.eridanus.assistant.net.StaticScheduleItem
import com.eridanus.assistant.ui.components.AppSession
import com.eridanus.assistant.ui.theme.EmptyPlaceholder
import com.eridanus.assistant.ui.theme.EridanusCard
import com.eridanus.assistant.ui.theme.EridanusColorsCurrent
import com.eridanus.assistant.ui.theme.EridanusTile
import com.eridanus.assistant.ui.theme.GhostPillButton
import com.eridanus.assistant.ui.theme.PrimaryPillButton
import com.eridanus.assistant.ui.theme.StatusPill
import com.eridanus.assistant.util.Formatters
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import kotlinx.coroutines.launch

@Composable
fun SchedulesScreen(
    session: AppSession,
    onBack: () -> Unit
) {
    val c = EridanusColorsCurrent
    val scope = rememberCoroutineScope()

    var staticTasks by remember { mutableStateOf<List<StaticScheduleItem>>(emptyList()) }
    var dynamicTasks by remember { mutableStateOf<List<DynamicScheduleItem>>(emptyList()) }
    var statusTab by remember { mutableStateOf("active") } // active | paused | all
    var loading by remember { mutableStateOf(false) }
    var createOpen by remember { mutableStateOf(false) }

    fun load() {
        scope.launch {
            loading = true
            session.api.getSchedules().onSuccess { res ->
                staticTasks = res.staticTasks
                dynamicTasks = res.dynamicTasks
            }.onFailure { session.handleApiError(it) }
            loading = false
        }
    }

    LaunchedEffect(Unit) { load() }

    val filteredDyn = remember(dynamicTasks, statusTab) {
        dynamicTasks.filter {
            when (statusTab) {
                "active" -> it.status == "active"
                "paused" -> it.status != "active"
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
                Text("定时计划表", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = c.ink, modifier = Modifier.weight(1f))
                IconButton(onClick = { createOpen = true }) { Icon(Icons.Default.Add, contentDescription = "新建任务", tint = c.ink) }
                IconButton(onClick = { load() }) { Icon(Icons.Default.Refresh, contentDescription = "刷新", tint = c.ink) }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Static schedules
            if (staticTasks.isNotEmpty()) {
                item {
                    EridanusCard(modifier = Modifier.fillMaxWidth()) {
                        Text("静态定时任务 (${staticTasks.size})", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.ink)
                        Spacer(Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            staticTasks.forEach { st ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(st.label.ifBlank { st.name }, fontSize = 13.sp, color = c.ink)
                                        Text("时间 ${st.time.ifBlank { "默认" }}", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = c.muted)
                                    }
                                    Switch(
                                        checked = st.enable,
                                        onCheckedChange = { on ->
                                            scope.launch {
                                                session.api.updateStaticSchedule(st.name, on).onSuccess {
                                                    session.showToast("已更新 ${st.label.ifBlank { st.name }}")
                                                    load()
                                                }.onFailure { session.handleApiError(it) }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Dynamic filter bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("active" to "运行中", "paused" to "已暂停", "all" to "全部 (${dynamicTasks.size})").forEach { (k, lbl) ->
                            val sel = statusTab == k
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (sel) c.solid else c.card)
                                    .clickable { statusTab = k }
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                Text(lbl, fontSize = 12.sp, color = if (sel) c.solidFg else c.ink)
                            }
                        }
                    }
                    GhostPillButton(
                        text = "清暂停单次",
                        textColor = c.err,
                        onClick = {
                            scope.launch {
                                session.api.batchDeleteDynamicSchedules("paused_once")
                                    .onSuccess {
                                        session.showToast(it.message ?: "已清理")
                                        load()
                                    }
                                    .onFailure { session.handleApiError(it) }
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (filteredDyn.isEmpty()) {
                item { EmptyPlaceholder(if (loading) "加载计划表中…" else "暂无动态定时任务") }
            } else {
                items(filteredDyn, key = { it.taskId }) { task ->
                    val isActive = task.status == "active"
                    EridanusCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(task.description.ifBlank { task.taskId }, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
                                Text(
                                    text = "${if (task.targetType == "group") "群" else "私聊"} ${task.targetId} · ${Formatters.recurLabel(task.recurType)} · ${task.timeStr}",
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = c.muted
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Switch(
                                    checked = isActive,
                                    onCheckedChange = { on ->
                                        scope.launch {
                                            session.api.toggleDynamicSchedule(task.taskId, on).onSuccess { load() }
                                                .onFailure { session.handleApiError(it) }
                                        }
                                    }
                                )
                                IconButton(onClick = {
                                    scope.launch {
                                        session.api.deleteDynamicSchedule(task.taskId).onSuccess {
                                            session.showToast("已删除任务")
                                            load()
                                        }.onFailure { session.handleApiError(it) }
                                    }
                                }) { Icon(Icons.Default.Delete, null, tint = c.err, modifier = Modifier.size(18.dp)) }
                            }
                        }
                    }
                }
            }
        }
    }

    if (createOpen) {
        var desc by remember { mutableStateOf("") }
        var prompt by remember { mutableStateOf("") }
        var targetType by remember { mutableStateOf("group") }
        var targetId by remember { mutableStateOf("") }
        var timeStr by remember { mutableStateOf("21:00") }
        var recur by remember { mutableStateOf("daily") }

        AlertDialog(
            onDismissRequest = { createOpen = false },
            title = { Text("新建动态定时任务") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("group" to "群聊", "private" to "私聊").forEach { (k, lbl) ->
                            val sel = targetType == k
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (sel) c.solid else c.tile)
                                    .clickable { targetType = k }
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                            ) { Text(lbl, fontSize = 12.sp, color = if (sel) c.solidFg else c.ink) }
                        }
                    }
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("任务描述") }, singleLine = true)
                    OutlinedTextField(value = targetId, onValueChange = { targetId = it }, label = { Text("目标群号 / QQ号") }, singleLine = true)
                    OutlinedTextField(value = timeStr, onValueChange = { timeStr = it }, label = { Text("触发时间 (如 21:00)") }, singleLine = true)
                    OutlinedTextField(value = recur, onValueChange = { recur = it }, label = { Text("周期 (once/daily/workday/weekend)") }, singleLine = true)
                    OutlinedTextField(value = prompt, onValueChange = { prompt = it }, label = { Text("执行提示词 / 文案") }, minLines = 2)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    createOpen = false
                    scope.launch {
                        session.api.createDynamicSchedule(
                            mapOf(
                                "description" to desc.trim(),
                                "prompt" to prompt.trim(),
                                "target_type" to targetType,
                                "target_id" to targetId.trim(),
                                "time_str" to timeStr.trim(),
                                "recur_type" to recur.trim().ifBlank { "once" }
                            )
                        ).onSuccess {
                            session.showToast("任务已创建")
                            load()
                        }.onFailure { session.handleApiError(it) }
                    }
                }) { Text("创建") }
            },
            dismissButton = { TextButton(onClick = { createOpen = false }) { Text("取消") } }
        )
    }
}

@Composable
fun QZoneScreen(
    session: AppSession,
    onBack: () -> Unit
) {
    val c = EridanusColorsCurrent
    val scope = rememberCoroutineScope()

    var data by remember { mutableStateOf<QZoneOverviewResponse?>(null) }
    var cfg by remember { mutableStateOf(JsonObject()) }
    var draft by remember { mutableStateOf("") }
    var publishing by remember { mutableStateOf(false) }

    fun load() {
        scope.launch {
            session.api.getQZoneOverview().onSuccess { res ->
                data = res
                cfg = res.config?.deepCopy() ?: JsonObject()
            }.onFailure { session.handleApiError(it) }
        }
    }

    LaunchedEffect(Unit) { load() }

    Column(modifier = Modifier.fillMaxSize().background(c.bg)) {
        Surface(color = c.card, shadowElevation = 1.dp) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "返回", tint = c.ink) }
                Text("QQ 空间", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = c.ink, modifier = Modifier.weight(1f))
                IconButton(onClick = { load() }) { Icon(Icons.Default.Refresh, contentDescription = "刷新", tint = c.ink) }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                val ck = data?.cookie
                EridanusCard(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("登录态 Cookie", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.ink)
                        StatusPill(
                            text = if (ck?.exists == true) "已就绪" else "未登录",
                            dotColor = if (ck?.exists == true) c.ok else c.warn,
                            bgColor = if (ck?.exists == true) c.okSoft else c.warnSoft,
                            fgColor = if (ck?.exists == true) c.ok else c.warn
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (ck?.exists == true) "更新于 ${ck.updatedAt} · p_skey ${if (ck.hasPSkey) "有效" else "缺失"}" else "请先在 Bot 内触发 QQ 空间登录",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = c.muted
                    )
                }
            }

            item {
                EridanusCard(modifier = Modifier.fillMaxWidth()) {
                    Text("手动发布说说", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.ink)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = { Text("输入要发送到 QQ 空间的说说内容…") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        PrimaryPillButton(
                            text = if (publishing) "发布中…" else "立即发布",
                            enabled = !publishing && draft.isNotBlank(),
                            onClick = {
                                publishing = true
                                scope.launch {
                                    session.api.publishQZone(draft.trim()).onSuccess {
                                        session.showToast(it.message ?: "说说已发布")
                                        draft = ""
                                        load()
                                    }.onFailure { session.handleApiError(it) }
                                    publishing = false
                                }
                            }
                        )
                    }
                }
            }

            item {
                fun getBool(section: String, key: String): Boolean =
                    cfg.getAsJsonObject(section)?.get(key)?.takeIf { it.isJsonPrimitive }?.asBoolean ?: false

                fun setBool(section: String, key: String, value: Boolean) {
                    val next = cfg.deepCopy()
                    val sec = next.getAsJsonObject(section) ?: JsonObject().also { next.add(section, it) }
                    sec.add(key, JsonPrimitive(value))
                    cfg = next
                    scope.launch {
                        session.api.saveQZoneConfig(next).onSuccess { session.showToast("QQ 空间配置已保存") }
                            .onFailure { session.handleApiError(it) }
                    }
                }

                EridanusCard(modifier = Modifier.fillMaxWidth()) {
                    Text("自动化策略", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.ink)
                    Spacer(Modifier.height(8.dp))
                    listOf(
                        Triple("定时发空间", "enable", "开启定时自动发说说"),
                        Triple("动态互动", "enable", "开启自动点赞及评论互动")
                    ).forEach { (sec, key, title) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(title, fontSize = 13.sp, color = c.ink)
                            Switch(checked = getBool(sec, key), onCheckedChange = { setBool(sec, key, it) })
                        }
                    }
                }
            }

            val posts = data?.posts ?: emptyList()
            if (posts.isNotEmpty()) {
                item {
                    EridanusCard(modifier = Modifier.fillMaxWidth()) {
                        Text("最近动态 (${posts.size})", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.ink)
                        Spacer(Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            posts.take(15).forEach { post ->
                                val content = post.get("content")?.takeIf { !it.isJsonNull }?.asString ?: post.toString()
                                val time = post.get("time")?.takeIf { !it.isJsonNull }?.asString ?: ""
                                EridanusTile(padding = 10.dp) {
                                    if (time.isNotBlank()) Text(time, fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = c.muted)
                                    Text(content, fontSize = 12.sp, color = c.ink)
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
fun SettingsScreen(
    session: AppSession,
    onBack: () -> Unit
) {
    val c = EridanusColorsCurrent
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var serverUrl by remember { mutableStateOf(session.config.serverUrl) }
    var staticToken by remember { mutableStateOf(session.config.authToken) }
    var bindQq by remember { mutableStateOf(if (session.config.bindQqId > 0L) session.config.bindQqId.toString() else "") }
    var botName by remember { mutableStateOf(session.config.botName) }

    var pwdDialogOpen by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().background(c.bg)) {
        Surface(color = c.card, shadowElevation = 1.dp) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "返回", tint = c.ink) }
                Text("设置与悬浮球", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = c.ink)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Theme selector
            item {
                EridanusCard(modifier = Modifier.fillMaxWidth()) {
                    Text("外观主题", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.ink)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("system" to "跟随系统", "light" to "浅色纸墨", "dark" to "深色暗夜").forEach { (k, lbl) ->
                            val sel = session.themeMode == k
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (sel) c.solid else c.tile)
                                    .clickable { session.applyTheme(k) }
                                    .padding(horizontal = 14.dp, vertical = 7.dp)
                            ) {
                                Text(lbl, fontSize = 12.sp, color = if (sel) c.solidFg else c.ink)
                            }
                        }
                    }
                }
            }

            // Floating Copilot Control
            item {
                EridanusCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Android 屏幕悬浮助理", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.ink)
                    Spacer(Modifier.height(4.dp))
                    Text("开启全局悬浮球后，可在任意 App 截屏并配合离线 ML Kit 中英多语 OCR 获取 AI 翻译及建议。", fontSize = 12.sp, color = c.muted)
                    Spacer(Modifier.height(12.dp))
                    if (session.floatingRunning) {
                        GhostPillButton(
                            text = "停止屏幕悬浮球",
                            textColor = c.err,
                            onClick = { session.onRequestStopFloating() },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        PrimaryPillButton(
                            text = "开启屏幕悬浮球",
                            onClick = { session.onRequestStartFloating() },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Connection & Companion Config
            item {
                EridanusCard(modifier = Modifier.fillMaxWidth()) {
                    Text("服务端与伴侣配置", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.ink)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(value = serverUrl, onValueChange = { serverUrl = it }, label = { Text("服务端地址") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = staticToken, onValueChange = { staticToken = it }, label = { Text("静态 webui.auth_token（可选）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = bindQq,
                        onValueChange = { bindQq = it.filter { ch -> ch.isDigit() } },
                        label = { Text("绑定主人 QQ 号") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = botName, onValueChange = { botName = it }, label = { Text("助理显示名称") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(12.dp))
                    PrimaryPillButton(
                        text = "保存本地配置",
                        onClick = {
                            session.config.serverUrl = serverUrl
                            session.config.authToken = staticToken
                            session.config.bindQqId = bindQq.toLongOrNull() ?: 0L
                            session.config.botName = botName
                            session.syncClientFromConfig()
                            session.showToast("配置已保存")
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Account Security
            item {
                EridanusCard(modifier = Modifier.fillMaxWidth()) {
                    Text("账户安全 (${session.accountName})", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.ink)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        GhostPillButton(
                            text = "修改账号密码",
                            onClick = { pwdDialogOpen = true },
                            modifier = Modifier.weight(1f)
                        )
                        GhostPillButton(
                            text = "退出登录",
                            textColor = c.err,
                            onClick = { scope.launch { session.performLogout() } },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // About
            item {
                EridanusCard(modifier = Modifier.fillMaxWidth()) {
                    Text("关于 Eridanus Android", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.ink)
                    Spacer(Modifier.height(4.dp))
                    Text("版本：v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})", fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = c.muted)
                    Text("组织仓库：github.com/AOrbitron/Eridanus-Android", fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = c.muted)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GhostPillButton(text = "官方文档", onClick = {
                            try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://eridanus-doc.vercel.app"))) } catch (_: Exception) {}
                        })
                        GhostPillButton(text = "GitHub 仓库", onClick = {
                            try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/AOrbitron/Eridanus-Android"))) } catch (_: Exception) {}
                        })
                    }
                }
            }
        }
    }

    if (pwdDialogOpen) {
        var acc by remember { mutableStateOf(session.accountName) }
        var pwd by remember { mutableStateOf("") }
        var pwd2 by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pwdDialogOpen = false },
            title = { Text("修改 WebUI 账号密码") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = acc, onValueChange = { acc = it }, label = { Text("账号") }, singleLine = true)
                    OutlinedTextField(value = pwd, onValueChange = { pwd = it }, label = { Text("新密码") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                    OutlinedTextField(value = pwd2, onValueChange = { pwd2 = it }, label = { Text("确认新密码") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (pwd.length < 6 || pwd != pwd2) {
                        session.showToast("密码至少 6 位且两次输入须一致")
                        return@TextButton
                    }
                    pwdDialogOpen = false
                    scope.launch {
                        session.api.updateProfile(acc.trim(), pwd).onSuccess {
                            session.onPasswordChanged(acc.trim())
                            session.showToast("账号密码已更新")
                        }.onFailure { session.handleApiError(it) }
                    }
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { pwdDialogOpen = false }) { Text("取消") } }
        )
    }
}
