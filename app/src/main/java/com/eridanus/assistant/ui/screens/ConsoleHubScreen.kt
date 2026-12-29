package com.eridanus.assistant.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.ToggleOn
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eridanus.assistant.BuildConfig
import com.eridanus.assistant.ui.components.AppSession
import com.eridanus.assistant.ui.theme.EridanusCard
import com.eridanus.assistant.ui.theme.EridanusColorsCurrent
import com.eridanus.assistant.ui.theme.EridanusTile

private data class HubEntry(
    val route: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector
)

@Composable
fun ConsoleHubScreen(
    session: AppSession,
    onNavigate: (String) -> Unit
) {
    val c = EridanusColorsCurrent

    val sections = listOf(
        "系统配置" to listOf(
            HubEntry("config", "配置中心", "表单/源码编辑 · 全局搜索", Icons.Default.Tune),
            HubEntry("ops", "系统运维", "热重载 · 重启 · 智能更新", Icons.Default.Build),
            HubEntry("settings", "设置与悬浮球", "账号密码 · 主题 · 屏幕助理", Icons.Default.Settings)
        ),
        "能力调度" to listOf(
            HubEntry("models", "模型快切", "动态 /models 拉取切换", Icons.Default.SwapHoriz),
            HubEntry("personas", "人设卡", "TXT / PNG 角色卡热切", Icons.Default.Face),
            HubEntry("functions", "功能开关", "插件函数与 Skill 开关", Icons.Default.ToggleOn),
            HubEntry("sandbox", "测试沙箱", "模拟群聊/私聊免发真群", Icons.Default.Science),
            HubEntry("mface", "表情工坊", "Mface 批量上传与管理", Icons.Default.EmojiEmotions)
        ),
        "数据监控" to listOf(
            HubEntry("logs", "实时日志", "SSE 实时流与历史归档", Icons.Default.Terminal),
            HubEntry("databases", "数据库管理", "可视化 CRUD 与 SQL 查询", Icons.Default.Storage),
            HubEntry("users", "用户档案", "我的信息 · 槽位 · RAG", Icons.Default.People),
            HubEntry("schedules", "定时计划表", "静态与动态任务管理", Icons.Default.Schedule),
            HubEntry("qzone", "QQ 空间", "登录态 · 自动策略 · 发说说", Icons.Default.Public)
        )
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.bg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("控制台", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = c.ink)
                    Text("全部模块已与 WebUI Next 对齐 · v${BuildConfig.VERSION_NAME}", fontSize = 12.sp, color = c.muted)
                }
                EridanusTile(
                    padding = 10.dp,
                    onClick = {
                        if (session.floatingRunning) session.onRequestStopFloating()
                        else session.onRequestStartFloating()
                    }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            Icons.Default.PictureInPictureAlt,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = if (session.floatingRunning) c.ok else c.ink
                        )
                        Text(
                            if (session.floatingRunning) "悬浮球开" else "悬浮球关",
                            fontSize = 11.sp,
                            color = if (session.floatingRunning) c.ok else c.ink
                        )
                    }
                }
            }
        }

        sections.forEach { (sectionTitle, entries) ->
            item {
                EridanusCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
                    Text(sectionTitle, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.muted)
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        entries.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEach { entry ->
                                    EridanusTile(
                                        modifier = Modifier.weight(1f),
                                        padding = 12.dp,
                                        onClick = { onNavigate(entry.route) }
                                    ) {
                                        Icon(entry.icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = c.ink)
                                        Spacer(Modifier.height(8.dp))
                                        Text(entry.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
                                        Spacer(Modifier.height(2.dp))
                                        Text(entry.subtitle, fontSize = 11.sp, color = c.muted, maxLines = 1)
                                    }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}
