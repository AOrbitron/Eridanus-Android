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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eridanus.assistant.net.OpsStatusResponse
import com.eridanus.assistant.net.OpsUpdateState
import com.eridanus.assistant.ui.components.AppSession
import com.eridanus.assistant.ui.theme.EridanusCard
import com.eridanus.assistant.ui.theme.EridanusColorsCurrent
import com.eridanus.assistant.ui.theme.EridanusTile
import com.eridanus.assistant.ui.theme.GhostPillButton
import com.eridanus.assistant.ui.theme.PrimaryPillButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OpsScreen(
    session: AppSession,
    onBack: () -> Unit
) {
    val c = EridanusColorsCurrent
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var status by remember { mutableStateOf<OpsStatusResponse?>(null) }
    var updateState by remember { mutableStateOf<OpsUpdateState?>(null) }
    var sourceIdx by remember { mutableIntStateOf(0) }
    var sourceMenuOpen by remember { mutableStateOf(false) }
    var autoRestart by remember { mutableStateOf(false) }

    var reloading by remember { mutableStateOf(false) }
    var restarting by remember { mutableStateOf(false) }
    var confirmRestart by remember { mutableStateOf(false) }
    var updating by remember { mutableStateOf(false) }

    fun loadStatus() {
        scope.launch {
            session.api.getOpsStatus().onSuccess {
                status = it
                updateState = it.updateState
            }.onFailure { session.handleApiError(it) }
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
            val up = session.api.uploadChatFile("ops_import_${System.currentTimeMillis()}.zip", bytes, "application/zip")
            val uploadedName = up.getOrNull()?.files?.firstOrNull()?.name
            if (uploadedName.isNullOrBlank()) {
                session.showToast(up.exceptionOrNull()?.message ?: "上传失败")
                return@launch
            }
            session.api.importYamlZip(uploadedName)
                .onSuccess { session.showToast(it.message ?: "配置包已智能合并导入") }
                .onFailure { session.handleApiError(it) }
        }
    }

    LaunchedEffect(Unit) { loadStatus() }

    LaunchedEffect(updateState?.running) {
        if (updateState?.running != true) return@LaunchedEffect
        while (isActive) {
            delay(1500L)
            val st = session.api.getUpdateStatus().getOrNull() ?: continue
            updateState = st
            if (!st.running) {
                updating = false
                loadStatus()
                break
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
                Text("系统运维", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = c.ink, modifier = Modifier.weight(1f))
                IconButton(onClick = { loadStatus() }) { Icon(Icons.Default.Refresh, contentDescription = "刷新", tint = c.ink) }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Core action cards
            item {
                EridanusCard(modifier = Modifier.fillMaxWidth()) {
                    Text("进程及插件控制", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "PID ${status?.pid ?: "—"} · Python ${status?.pythonVersion?.ifBlank { "—" } ?: "—"}",
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        color = c.muted
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        PrimaryPillButton(
                            text = if (reloading) "重载中…" else "插件热重载",
                            enabled = !reloading,
                            onClick = {
                                reloading = true
                                scope.launch {
                                    session.api.reloadPlugins()
                                        .onSuccess {
                                            session.showToast(it.message ?: "全部插件热重载完成")
                                            loadStatus()
                                        }
                                        .onFailure { session.handleApiError(it) }
                                    reloading = false
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        GhostPillButton(
                            text = if (restarting) "重启中…" else "重启主进程",
                            enabled = !restarting,
                            textColor = c.err,
                            onClick = { confirmRestart = true },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Config ZIP Migration
            item {
                EridanusCard(modifier = Modifier.fillMaxWidth()) {
                    Text("配置文件整包迁移（智能合并）", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
                    Spacer(Modifier.height(4.dp))
                    Text("一键导出全部插件 YAML 备份包，导入时保留新版本新增配置项和注释。", fontSize = 12.sp, color = c.muted)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        GhostPillButton(
                            text = "导出 ZIP",
                            onClick = {
                                scope.launch {
                                    session.api.exportYamlZip().onSuccess { res ->
                                        val fname = res.file
                                        if (!fname.isNullOrBlank()) {
                                            val url = session.api.buildAuthUrl("/api/chat/file?name=$fname&download=1")
                                            try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) {}
                                            session.showToast("正在下载配置备份包")
                                        }
                                    }.onFailure { session.handleApiError(it) }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        GhostPillButton(
                            text = "导入 ZIP",
                            onClick = { importZipLauncher.launch("application/zip") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Git Smart Update
            item {
                val sources = status?.sources.orEmpty()
                fun sourceLabel(idx: Int, url: String): String {
                    val low = url.lowercase()
                    val tag = when {
                        idx == 0 && low.startsWith("https://github.com/") -> "首选 · GitHub 官方源"
                        low.contains("gitcode.com/") -> "次选 · GitCode 镜像源"
                        else -> "镜像加速源 #${idx + 1}"
                    }
                    return "$tag · $url"
                }

                EridanusCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Git 智能拉取更新", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "当前分支：${status?.git?.branch?.ifBlank { "未知" } ?: "未知"} · ${status?.git?.commit ?: "—"} · ${status?.git?.subject ?: ""}",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = c.muted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(10.dp))

                    Box {
                        EridanusTile(
                            modifier = Modifier.fillMaxWidth(),
                            padding = 12.dp,
                            onClick = { if (sources.isNotEmpty()) sourceMenuOpen = true }
                        ) {
                            Text(
                                text = sources.getOrNull(sourceIdx)?.let { sourceLabel(sourceIdx, it) } ?: "加载更新源中…",
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                color = c.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        DropdownMenu(expanded = sourceMenuOpen, onDismissRequest = { sourceMenuOpen = false }) {
                            sources.forEachIndexed { idx, s ->
                                DropdownMenuItem(
                                    text = { Text(sourceLabel(idx, s), fontSize = 12.sp) },
                                    onClick = {
                                        sourceIdx = idx
                                        sourceMenuOpen = false
                                    }
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { autoRestart = !autoRestart }
                        ) {
                            Checkbox(checked = autoRestart, onCheckedChange = { autoRestart = it })
                            Text("更新成功后自动重启", fontSize = 12.sp, color = c.ink)
                        }
                        PrimaryPillButton(
                            text = if (updating || updateState?.running == true) "更新中…" else "执行智能更新",
                            enabled = !updating && updateState?.running != true,
                            onClick = {
                                updating = true
                                scope.launch {
                                    session.api.runGitUpdate(sourceIdx, autoRestart)
                                        .onSuccess {
                                            session.showToast(it.message ?: "已启动智能更新")
                                            session.api.getUpdateStatus().onSuccess { st -> updateState = st }
                                        }
                                        .onFailure {
                                            updating = false
                                            session.handleApiError(it)
                                        }
                                }
                            }
                        )
                    }

                    val logs = updateState?.logs.orEmpty()
                    if (logs.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        EridanusTile(modifier = Modifier.fillMaxWidth(), padding = 10.dp) {
                            Text(
                                text = logs.takeLast(25).joinToString("\n"),
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = c.ink
                            )
                        }
                    }
                }
            }

            // Loaded Plugins
            item {
                val plugins = status?.loadedPlugins.orEmpty()
                EridanusCard(modifier = Modifier.fillMaxWidth()) {
                    Text("已加载插件 (${plugins.size})", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
                    Spacer(Modifier.height(10.dp))
                    if (plugins.isEmpty()) {
                        Text("主 Bot 插件列表尚未同步", fontSize = 12.sp, color = c.muted)
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            plugins.forEach { p ->
                                Text(
                                    text = p,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = c.ink,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(c.tile)
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmRestart) {
        AlertDialog(
            onDismissRequest = { confirmRestart = false },
            title = { Text("确认重启后端？") },
            text = { Text("重启 Eridanus 主进程期间约 3~8 秒会短暂断连，不会拉取代码。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmRestart = false
                    restarting = true
                    scope.launch {
                        session.api.restartBackend()
                            .onSuccess { session.showToast(it.message ?: "重启指令已提交") }
                            .onFailure { session.handleApiError(it) }
                        restarting = false
                    }
                }) { Text("确认重启", color = c.err) }
            },
            dismissButton = { TextButton(onClick = { confirmRestart = false }) { Text("取消") } }
        )
    }
}
