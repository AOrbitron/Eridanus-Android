package com.eridanus.assistant.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowOutward
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eridanus.assistant.R
import com.eridanus.assistant.net.EridanusGson
import com.eridanus.assistant.net.DbOverviewResponse
import com.eridanus.assistant.net.HourlyStat
import com.eridanus.assistant.net.LogEntry
import com.eridanus.assistant.net.ModelsListResponse
import com.eridanus.assistant.net.PersonasListResponse
import com.eridanus.assistant.net.ProtocolInfo
import com.eridanus.assistant.net.QZoneOverviewResponse
import com.eridanus.assistant.net.SchedulesResponse
import com.eridanus.assistant.net.TelemetryResponse
import com.eridanus.assistant.ui.components.AppSession
import com.eridanus.assistant.ui.theme.EridanusCard
import com.eridanus.assistant.ui.theme.EridanusColorsCurrent
import com.eridanus.assistant.ui.theme.EridanusTile
import com.eridanus.assistant.ui.theme.GhostPillButton
import com.eridanus.assistant.ui.theme.PrimaryPillButton
import com.eridanus.assistant.ui.theme.SectionHeader
import com.eridanus.assistant.ui.theme.StatusPill
import com.eridanus.assistant.util.Formatters
import com.google.gson.Gson
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
fun DashboardScreen(
    session: AppSession,
    onNavigate: (String) -> Unit
) {
    val c = EridanusColorsCurrent
    val scope = rememberCoroutineScope()
    val gson = remember { EridanusGson.instance }

    var proto by remember { mutableStateOf<ProtocolInfo?>(null) }
    var protoSyncedAtMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var clockMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var tel by remember { mutableStateOf<TelemetryResponse?>(null) }
    var modelsInfo by remember { mutableStateOf<ModelsListResponse?>(null) }
    var personas by remember { mutableStateOf<PersonasListResponse?>(null) }
    var dbOverview by remember { mutableStateOf<DbOverviewResponse?>(null) }
    var schedules by remember { mutableStateOf<SchedulesResponse?>(null) }
    var qzone by remember { mutableStateOf<QZoneOverviewResponse?>(null) }
    var liveLogs by remember { mutableStateOf<List<LogEntry>>(emptyList()) }
    var chartTab by remember { mutableStateOf("messages") } // messages | funcs | tokens
    var refreshing by remember { mutableStateOf(false) }

    fun loadAll(forceRefresh: Boolean = false) {
        scope.launch {
            refreshing = true
            // Progressive non-blocking load matching WebUI Next
            val jobs = listOf(
                async {
                    session.api.getProtocolInfo(forceRefresh).onSuccess {
                        proto = it
                        session.updateProtocolInfo(it)
                        protoSyncedAtMs = System.currentTimeMillis()
                    }
                },
                async { session.api.getTelemetry().onSuccess { tel = it } },
                async { session.api.getModels(localOnly = true).onSuccess { modelsInfo = it } },
                async { session.api.getPersonas().onSuccess { personas = it } },
                async { session.api.getDbOverview(forceRefresh).onSuccess { dbOverview = it } },
                async { session.api.getSchedules().onSuccess { schedules = it } },
                async { session.api.getQZoneOverview().onSuccess { qzone = it } },
                async {
                    session.api.getRecentLogs(8).onSuccess {
                        liveLogs = it.logs.takeLast(6).reversed()
                    }
                }
            )
            jobs.forEach { it.await() }
            refreshing = false
        }
    }

    LaunchedEffect(Unit) {
        loadAll(false)
        // Live ticking uptime clock
        launch {
            while (isActive) {
                delay(1000L)
                clockMs = System.currentTimeMillis()
            }
        }
        // Periodic telemetry refresh (10s)
        launch {
            while (isActive) {
                delay(10_000L)
                session.api.getTelemetry().onSuccess { tel = it }
            }
        }
        // Periodic DB refresh (60s)
        launch {
            while (isActive) {
                delay(60_000L)
                session.api.getDbOverview(false).onSuccess { dbOverview = it }
            }
        }
    }

    // Live SSE mini-log stream
    DisposableEffect(Unit) {
        val es = session.api.openSseStream(
            path = "/api/logs/stream",
            onEvent = { type, data ->
                if (type == "log") {
                    try {
                        val item = gson.fromJson(data, LogEntry::class.java)
                        scope.launch {
                            liveLogs = (listOf(item) + liveLogs).take(6)
                        }
                    } catch (_: Exception) {
                    }
                }
            }
        )
        onDispose { es.cancel() }
    }

    val protoElapsed = ((clockMs - protoSyncedAtMs) / 1000L).coerceAtLeast(0L)
    val protoConnectedSec = if (proto?.connected == true && ((proto?.connectedSeconds ?: 0L) > 0L || proto?.connectedAt != null)) {
        (proto?.connectedSeconds ?: 0L) + protoElapsed
    } else 0L

    val tok = tel?.tokenUsage
    val tokPrompt = tok?.promptTokens ?: 0L
    val tokComp = tok?.completionTokens ?: 0L
    val tokTotal = maxOf(tok?.totalTokens ?: tel?.totalTokens ?: 0L, tokPrompt + tokComp)
    val tokTodayPrompt = tok?.todayPrompt ?: 0L
    val tokTodayComp = tok?.todayCompletion ?: 0L
    val tokTodayTotal = maxOf(tok?.todayTotal ?: 0L, tokTodayPrompt + tokTodayComp)
    val tokApi = tok?.apiTokens ?: 0L
    val tokEst = tok?.estimatedTokens ?: 0L
    val tokSourceBadge = when {
        tokTotal <= 0L -> "API 优先 / 本地估算"
        tokApi > 0L && tokEst > 0L -> "API ${(tokApi * 100 / tokTotal)}% · 估算"
        tokApi > 0L -> "上游 API 精确"
        else -> "本地估算"
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Top header bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Image(
                        painter = painterResource(
                            id = if (c.isDark) R.drawable.eridanus_starwing_dark else R.drawable.eridanus_starwing_light
                        ),
                        contentDescription = "Eridanus",
                        modifier = Modifier.size(28.dp)
                    )
                    Column {
                        Text("总览", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = c.ink)
                        Text(
                            text = "${session.accountName} · ${session.config.serverUrl}",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = c.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        session.applyTheme(if (c.isDark) "light" else "dark")
                    }) {
                        Icon(
                            if (c.isDark) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = "切换深浅主题",
                            tint = c.ink
                        )
                    }
                    IconButton(onClick = { loadAll(true) }, enabled = !refreshing) {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新", tint = c.ink)
                    }
                }
            }
        }

        // Protocol Status Command Card
        item {
            EridanusCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("协议端状态", fontSize = 12.sp, color = c.muted)
                    StatusPill(
                        text = if (proto?.connected == true) {
                            val mode = proto?.transportMode?.ifBlank { "在线" } ?: "在线"
                            if (protoConnectedSec > 0) "$mode · 已连 ${Formatters.formatDuration(protoConnectedSec)}"
                            else mode
                        } else "离线",
                        dotColor = if (proto?.connected == true) c.ok else c.err,
                        bgColor = if (proto?.connected == true) c.okSoft else c.errSoft,
                        fgColor = if (proto?.connected == true) c.ok else c.err
                    )
                }
                Spacer(Modifier.height(6.dp))
                val protoTitle = proto?.let { p ->
                    buildString {
                        append(p.protocolLabel.ifBlank { p.protocolType.ifBlank { "协议端" } })
                        if (p.implName.isNotBlank()) append(" · ${p.implName}")
                    }
                } ?: "正在读取协议端…"
                Text(protoTitle, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.ink)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = buildString {
                        if (!proto?.nickname.isNullOrBlank()) append("${proto!!.nickname} · ")
                        append("群 ${proto?.groupCount ?: 0} · 好友 ${proto?.friendCount ?: 0}")
                        if (!proto?.implVersion.isNullOrBlank()) append(" · v${proto!!.implVersion}")
                    },
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    color = c.muted
                )

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Persona quick card
                    EridanusTile(
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate("personas") }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("当前人设", fontSize = 11.sp, color = c.muted)
                            Text(
                                text = "快切",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = c.ink,
                                modifier = Modifier.clickable {
                                    val list = personas?.items ?: emptyList()
                                    if (list.size >= 2) {
                                        val idx = list.indexOfFirst { it.filename == personas?.activeFile }
                                        val next = list[(idx + 1) % list.size]
                                        scope.launch {
                                            session.api.switchPersona(next.filename).onSuccess {
                                                session.showToast(it.message ?: "已切换人设：${next.filename}")
                                                session.api.getPersonas().onSuccess { updated -> personas = updated }
                                            }.onFailure { session.handleApiError(it) }
                                        }
                                    } else {
                                        onNavigate("personas")
                                    }
                                }
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = personas?.activeFile?.ifBlank { "未指定" } ?: "读取中…",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = c.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "共 ${personas?.items?.size ?: 0} 份人设 / PNG",
                            fontSize = 11.sp,
                            color = c.muted
                        )
                    }

                    // Model quick card
                    EridanusTile(
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate("models") }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("主对话模型", fontSize = 11.sp, color = c.muted)
                            Icon(Icons.Default.ArrowOutward, null, modifier = Modifier.size(14.dp), tint = c.muted)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = modelsInfo?.mainModel?.ifBlank { "未配置" } ?: "读取中…",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = c.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${modelsInfo?.activeProvider ?: "openai"}${modelsInfo?.triggerModel?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""}",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = c.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Native Floating Screen Copilot Quick Strip
        item {
            EridanusCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (session.floatingRunning) c.okSoft else c.tile),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.PictureInPictureAlt,
                                contentDescription = null,
                                tint = if (session.floatingRunning) c.ok else c.ink,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text("屏幕悬浮助理 (Android 原生)", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
                            Text(
                                text = if (session.floatingRunning) "悬浮球运行中 · 支持离线 OCR 及跨应用识屏" else "一键开启全局悬浮球识屏翻译及建议",
                                fontSize = 11.sp,
                                color = c.muted
                            )
                        }
                    }
                    if (session.floatingRunning) {
                        GhostPillButton(
                            text = "停止",
                            textColor = c.err,
                            onClick = { session.onRequestStopFloating() }
                        )
                    } else {
                        PrimaryPillButton(
                            text = "开启",
                            onClick = { session.onRequestStartFloating() }
                        )
                    }
                }
            }
        }

        // 2x2 KPI Cards Grid
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EridanusCard(modifier = Modifier.weight(1f), padding = 14.dp) {
                    Text("今日消息收发", fontSize = 11.sp, color = c.muted)
                    Spacer(Modifier.height(4.dp))
                    val totalMsg = (tel?.todayReceived ?: 0L) + (tel?.todaySent ?: 0L)
                    Text(Formatters.formatCompact(totalMsg), fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = c.ink)
                    Spacer(Modifier.height(2.dp))
                    Text("收 ${tel?.todayReceived ?: 0} · 发 ${tel?.todaySent ?: 0}", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = c.muted)
                }
                EridanusCard(modifier = Modifier.weight(1f), padding = 14.dp) {
                    Text("今日功能调用", fontSize = 11.sp, color = c.muted)
                    Spacer(Modifier.height(4.dp))
                    Text(Formatters.formatCompact(tel?.todayFuncCalls ?: 0L), fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = c.ink)
                    Spacer(Modifier.height(2.dp))
                    Text("已加载 ${tel?.loadedPluginsCount ?: 0} 个插件", fontSize = 11.sp, color = c.muted)
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EridanusCard(modifier = Modifier.weight(1f), padding = 14.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("累计 Token", fontSize = 11.sp, color = c.muted)
                        Text(tokSourceBadge, fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = c.muted, maxLines = 1)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(Formatters.formatCompact(tokTotal), fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = c.ink)
                    Text("累计 入 ${Formatters.formatCompact(tokPrompt)} / 出 ${Formatters.formatCompact(tokComp)}", fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = c.muted, maxLines = 1)
                    Text("今日 ${Formatters.formatCompact(tokTodayTotal)} (入 ${Formatters.formatCompact(tokTodayPrompt)} / 出 ${Formatters.formatCompact(tokTodayComp)})", fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = c.muted, maxLines = 1)
                }
                EridanusCard(
                    modifier = Modifier.weight(1f),
                    padding = 14.dp,
                    onClick = { onNavigate("databases") }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("数据库实时总量", fontSize = 11.sp, color = c.muted)
                        Icon(Icons.Default.ArrowOutward, null, modifier = Modifier.size(14.dp), tint = c.muted)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(Formatters.formatCompact(dbOverview?.totalRows ?: 0L), fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = c.ink)
                    Spacer(Modifier.height(4.dp))
                    Text("${dbOverview?.totalDbs ?: 0} 库 · ${Formatters.formatBytes(dbOverview?.totalSizeBytes ?: 0L)}", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = c.muted)
                }
            }
        }

        // System Resources (CPU / MEM / DISK)
        item {
            val sys = tel?.system
            EridanusCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
                ResourceBarRow("CPU 负载", (sys?.cpuPercent ?: 0.0).toFloat() / 100f, "${(sys?.cpuPercent ?: 0.0).toInt()}%")
                Spacer(Modifier.height(8.dp))
                ResourceBarRow(
                    "内存占用",
                    (sys?.memoryPercent ?: 0.0).toFloat() / 100f,
                    "${Formatters.formatBytes(sys?.memoryUsed ?: 0L)} / ${Formatters.formatBytes(sys?.memoryTotal ?: 0L)} (${(sys?.memoryPercent ?: 0.0).toInt()}%)"
                )
                Spacer(Modifier.height(8.dp))
                ResourceBarRow(
                    "磁盘空间",
                    (sys?.diskPercent ?: 0.0).toFloat() / 100f,
                    "${Formatters.formatBytes(sys?.diskUsed ?: 0L)} / ${Formatters.formatBytes(sys?.diskTotal ?: 0L)} (${(sys?.diskPercent ?: 0.0).toInt()}%)"
                )
            }
        }

        // 24h Activity Chart
        item {
            EridanusCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("24 小时活跃曲线", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(c.tile)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        listOf("messages" to "消息", "funcs" to "调用", "tokens" to "Token").forEach { (key, label) ->
                            val active = chartTab == key
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (active) c.solid else Color.Transparent)
                                    .clickable { chartTab = key }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    color = if (active) c.solidFg else c.muted,
                                    fontWeight = if (active) FontWeight.Medium else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (chartTab) {
                        "messages" -> {
                            LegendDot(c.ok, "接收")
                            LegendDot(c.qqSelf, "发送")
                        }
                        "tokens" -> {
                            LegendDot(c.ok, "输入 Token")
                            LegendDot(c.qqSelf, "输出 Token")
                        }
                        else -> LegendDot(c.ink, "功能调用")
                    }
                }
                Spacer(Modifier.height(10.dp))
                HourlyLineChart(
                    hourly = tel?.hourly ?: emptyList(),
                    tab = chartTab,
                    primaryColor = if (chartTab == "funcs") c.ink else c.ok,
                    secondaryColor = c.qqSelf,
                    gridColor = c.border,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                )
            }
        }

        // Quick Overview: Schedules & QZone
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EridanusCard(
                    modifier = Modifier.weight(1f),
                    padding = 14.dp,
                    onClick = { onNavigate("schedules") }
                ) {
                    SectionHeader("定时计划表") {
                        Icon(Icons.Default.ArrowOutward, null, modifier = Modifier.size(15.dp), tint = c.muted)
                    }
                    Spacer(Modifier.height(6.dp))
                    val activeDyn = schedules?.dynamicTasks?.count { it.status == "active" } ?: 0
                    val enabledStatic = schedules?.staticTasks?.count { it.enable } ?: 0
                    Text("静态开启 $enabledStatic · 动态运行 $activeDyn", fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = c.ink)
                    Text("共 ${(schedules?.staticTasks?.size ?: 0) + (schedules?.dynamicTasks?.size ?: 0)} 项任务", fontSize = 11.sp, color = c.muted)
                }

                EridanusCard(
                    modifier = Modifier.weight(1f),
                    padding = 14.dp,
                    onClick = { onNavigate("qzone") }
                ) {
                    SectionHeader("QQ 空间") {
                        Icon(Icons.Default.ArrowOutward, null, modifier = Modifier.size(15.dp), tint = c.muted)
                    }
                    Spacer(Modifier.height(6.dp))
                    val okCk = qzone?.cookie?.exists == true
                    Text(
                        text = if (okCk) "Cookie 已就绪" else "未检测到 Cookie",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (okCk) c.ok else c.warn
                    )
                    Text(
                        text = "历史动态 ${qzone?.posts?.size ?: 0} · 评论 ${qzone?.repliedCommentsCount ?: 0}",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = c.muted
                    )
                }
            }
        }

        // Mini Live Logs Feed
        item {
            EridanusCard(
                modifier = Modifier.fillMaxWidth(),
                padding = 14.dp,
                onClick = { onNavigate("logs") }
            ) {
                SectionHeader("实时日志 · SSE LIVE") {
                    Text("全部日志 ↗", fontSize = 11.sp, color = c.muted)
                }
                Spacer(Modifier.height(8.dp))
                if (liveLogs.isEmpty()) {
                    Text("等待实时日志事件…", fontSize = 12.sp, color = c.muted)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        liveLogs.forEach { log ->
                            val lvlColor = when (log.level.uppercase()) {
                                "ERROR", "CRITICAL" -> c.err
                                "WARNING" -> c.warn
                                else -> c.muted
                            }
                            Text(
                                text = "[${log.time.ifBlank { log.timestamp.takeLast(8) }}] ${log.level} ${log.message}",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = lvlColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResourceBarRow(label: String, progress: Float, detail: String) {
    val c = EridanusColorsCurrent
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, fontSize = 12.sp, color = c.muted)
            Text(detail, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = c.ink)
        }
        Spacer(Modifier.height(5.dp))
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp)),
            color = when {
                progress > 0.88f -> c.err
                progress > 0.72f -> c.warn
                else -> c.solid
            },
            trackColor = c.tile
        )
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    val c = EridanusColorsCurrent
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(label, fontSize = 11.sp, color = c.muted)
    }
}

@Composable
private fun HourlyLineChart(
    hourly: List<HourlyStat>,
    tab: String,
    primaryColor: Color,
    secondaryColor: Color,
    gridColor: Color,
    modifier: Modifier = Modifier
) {
    val list = if (hourly.isNotEmpty()) hourly else List(24) { HourlyStat(hour = "%02d:00".format(it)) }
    val seriesA = list.map {
        when (tab) {
            "messages" -> it.received.toFloat()
            "tokens" -> it.tokenPrompt.toFloat()
            else -> it.funcCalls.toFloat()
        }
    }
    val seriesB = when (tab) {
        "messages" -> list.map { it.sent.toFloat() }
        "tokens" -> list.map { it.tokenCompletion.toFloat() }
        else -> null
    }
    val maxV = maxOf(
        2f,
        seriesA.maxOrNull() ?: 0f,
        seriesB?.maxOrNull() ?: 0f
    )

    Canvas(modifier = modifier) {
        val pad = 8.dp.toPx()
        val w = size.width - pad * 2
        val h = size.height - pad * 2
        // Horizontal guides
        for (i in 0..3) {
            val y = pad + h * (i / 3f)
            drawLine(gridColor, Offset(pad, y), Offset(pad + w, y), strokeWidth = 1f)
        }

        fun drawSeries(values: List<Float>, color: Color) {
            if (values.size < 2) return
            val path = Path()
            values.forEachIndexed { idx, v ->
                val x = pad + (idx.toFloat() / (values.size - 1)) * w
                val y = pad + h - (v.coerceAtLeast(0f) / maxV) * h
                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color = color, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
        }

        drawSeries(seriesA, primaryColor)
        if (seriesB != null) drawSeries(seriesB, secondaryColor)
    }
}
