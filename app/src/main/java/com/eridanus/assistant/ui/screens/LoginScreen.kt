package com.eridanus.assistant.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eridanus.assistant.BuildConfig
import com.eridanus.assistant.R
import com.eridanus.assistant.ui.components.AppSession
import com.eridanus.assistant.ui.theme.EridanusCard
import com.eridanus.assistant.ui.theme.EridanusColorsCurrent
import com.eridanus.assistant.ui.theme.GhostPillButton
import com.eridanus.assistant.ui.theme.PrimaryPillButton
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(session: AppSession) {
    val c = EridanusColorsCurrent
    val scope = rememberCoroutineScope()

    var serverUrl by remember { mutableStateOf(session.config.serverUrl) }
    var account by remember { mutableStateOf(session.config.accountName.ifBlank { "eridanus" }) }
    var password by remember { mutableStateOf("") }
    var showPwd by remember { mutableStateOf(false) }

    var showAdvanced by remember { mutableStateOf(false) }
    var staticToken by remember { mutableStateOf(session.config.authToken) }
    var bindQq by remember {
        mutableStateOf(if (session.config.bindQqId > 0L) session.config.bindQqId.toString() else "")
    }
    var botName by remember { mutableStateOf(session.config.botName) }

    var busy by remember { mutableStateOf(false) }
    var statusNote by remember { mutableStateOf<String?>(null) }
    var isErrNote by remember { mutableStateOf(false) }

    fun persistInputs() {
        session.config.serverUrl = serverUrl
        session.config.authToken = staticToken
        bindQq.trim().toLongOrNull()?.let { session.config.bindQqId = it }
        if (botName.isNotBlank()) session.config.botName = botName
        session.syncClientFromConfig()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .statusBarsPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.eridanus_starwing_badge),
                contentDescription = "Eridanus",
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(18.dp))
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Eridanus Console",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = c.ink
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "移动控制台 · 对齐 WebUI Next · v${BuildConfig.VERSION_NAME}",
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                color = c.muted
            )

            Spacer(Modifier.height(24.dp))

            EridanusCard(modifier = Modifier.fillMaxWidth(), padding = 20.dp) {
                Text("服务端地址", fontSize = 12.sp, color = c.muted)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    placeholder = { Text("http://192.168.1.50:5007") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(14.dp))
                Text("WebUI 账号", fontSize = 12.sp, color = c.muted)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = account,
                    onValueChange = { account = it },
                    placeholder = { Text("eridanus") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(14.dp))
                Text("WebUI 密码（默认 eridanus）", fontSize = 12.sp, color = c.muted)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    singleLine = true,
                    visualTransformation = if (showPwd) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPwd = !showPwd }) {
                            Icon(
                                if (showPwd) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = null
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showAdvanced = !showAdvanced }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("高级选项（静态 Token / 绑定 QQ / 昵称）", fontSize = 12.sp, color = c.muted)
                    Icon(
                        if (showAdvanced) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = c.muted
                    )
                }

                if (showAdvanced) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = staticToken,
                        onValueChange = { staticToken = it },
                        label = { Text("静态 webui.auth_token（可选）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = bindQq,
                        onValueChange = { bindQq = it.filter { ch -> ch.isDigit() } },
                        label = { Text("绑定主人 QQ 号（留空自动读取服务端配置）") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = botName,
                        onValueChange = { botName = it },
                        label = { Text("自定义助理显示名") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (!statusNote.isNullOrBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = statusNote!!,
                        fontSize = 12.sp,
                        color = if (isErrNote) c.err else c.ok
                    )
                }

                Spacer(Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GhostPillButton(
                        text = "测速连通",
                        enabled = !busy && serverUrl.isNotBlank(),
                        onClick = {
                            persistInputs()
                            busy = true
                            statusNote = "正在探测服务端…"
                            isErrNote = false
                            scope.launch {
                                val res = session.api.checkStatus()
                                busy = false
                                if (res.isSuccess) {
                                    val st = res.getOrNull()!!
                                    if (st.defaultQqId > 0L && session.config.bindQqId <= 0L) {
                                        session.config.bindQqId = st.defaultQqId
                                        bindQq = st.defaultQqId.toString()
                                    }
                                    statusNote = "服务端在线 · Bot ${if (st.botConnected) "已连接" else "待连接"} · 在线端 ${st.activeClients}"
                                    isErrNote = false
                                } else {
                                    statusNote = res.exceptionOrNull()?.message ?: "无法连接到服务端"
                                    isErrNote = true
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    PrimaryPillButton(
                        text = if (busy) "登录中…" else "登录控制台",
                        enabled = !busy && serverUrl.isNotBlank() && account.isNotBlank() && password.isNotBlank(),
                        onClick = {
                            persistInputs()
                            busy = true
                            statusNote = null
                            scope.launch {
                                val res = session.api.login(account, password)
                                if (res.isSuccess) {
                                    val body = res.getOrNull()!!
                                    session.onLoginSucceeded(
                                        account = account.trim(),
                                        token = body.authToken.orEmpty(),
                                        requirePasswordChange = body.mustChangePassword
                                    )
                                    // Auto-populate bindQqId from backend if unset
                                    if (session.config.bindQqId <= 0L) {
                                        session.api.checkStatus().getOrNull()?.defaultQqId?.let { qq ->
                                            if (qq > 0L) session.config.bindQqId = qq
                                        }
                                    }
                                } else {
                                    statusNote = res.exceptionOrNull()?.message ?: "登录失败"
                                    isErrNote = true
                                }
                                busy = false
                            }
                        },
                        modifier = Modifier.weight(1.4f)
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Text(
                text = "登录一次即可同时解锁 WebUI Next 全部管理能力、WebQQ、CLI 工作台及原生屏幕悬浮助理。",
                fontSize = 11.sp,
                color = c.muted,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }
    }
}

@Composable
fun SecuritySetupScreen(session: AppSession) {
    val c = EridanusColorsCurrent
    val scope = rememberCoroutineScope()

    var newAccount by remember { mutableStateOf(session.accountName.ifBlank { "eridanus" }) }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var errText by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .statusBarsPadding()
            .imePadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        EridanusCard(modifier = Modifier.fillMaxWidth(), padding = 20.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Default.Security, contentDescription = null, tint = c.warn)
                Text("首次安全初始化", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c.ink)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "检测到服务端仍在使用默认密码 eridanus。为防止公网越权操作 WebQQ 或 CLI 工作台，请立即修改登录密码。",
                fontSize = 12.sp,
                color = c.muted
            )

            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = newAccount,
                onValueChange = { newAccount = it },
                label = { Text("新账号名") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = newPassword,
                onValueChange = { newPassword = it },
                label = { Text("新密码（至少 6 位，不能为 eridanus）") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = confirmPassword,
                onValueChange = { confirmPassword = it },
                label = { Text("确认新密码") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )

            if (!errText.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(errText!!, fontSize = 12.sp, color = c.err)
            }

            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GhostPillButton(
                    text = "退出登录",
                    onClick = { scope.launch { session.performLogout() } },
                    modifier = Modifier.weight(1f)
                )
                PrimaryPillButton(
                    text = if (saving) "保存中…" else "更新密码并进入",
                    enabled = !saving,
                    onClick = {
                        val acc = newAccount.trim()
                        when {
                            acc.length < 2 -> errText = "账号长度至少 2 个字符"
                            newPassword.length < 6 -> errText = "新密码长度至少 6 位"
                            newPassword == "eridanus" -> errText = "不能继续使用默认密码 eridanus"
                            newPassword != confirmPassword -> errText = "两次输入的密码不一致"
                            else -> {
                                errText = null
                                saving = true
                                scope.launch {
                                    val res = session.api.updateProfile(acc, newPassword)
                                    saving = false
                                    if (res.isSuccess) {
                                        session.onPasswordChanged(acc)
                                        session.showToast("账户密码已更新，全部高权限功能已解锁")
                                    } else {
                                        errText = res.exceptionOrNull()?.message ?: "修改失败"
                                    }
                                }
                            }
                        }
                    },
                    modifier = Modifier.weight(1.5f)
                )
            }
        }
    }
}
