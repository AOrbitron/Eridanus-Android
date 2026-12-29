package com.eridanus.assistant.ui.components

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import coil.ImageLoader
import com.eridanus.assistant.data.ConfigManager
import com.eridanus.assistant.net.ApiException
import com.eridanus.assistant.net.EridanusApiClient
import com.eridanus.assistant.net.ProtocolInfo

/**
 * Unified runtime state shared across all Compose screens and Activity permission bridges.
 */
class AppSession(
    context: Context,
    val onRequestStartFloating: () -> Unit,
    val onRequestStopFloating: () -> Unit
) {
    val config = ConfigManager(context.applicationContext)
    val api = EridanusApiClient(
        serverBaseUrl = config.serverUrl,
        sessionToken = config.sessionToken,
        staticAuthToken = config.authToken,
        allowInsecureSsl = config.allowInsecureSsl
    )
    val imageLoader: ImageLoader = api.createImageLoader(context.applicationContext)

    var authenticated by mutableStateOf(false)
    var authChecked by mutableStateOf(false)
    var mustChangePassword by mutableStateOf(config.mustChangePassword)
    var accountName by mutableStateOf(config.accountName)
    var themeMode by mutableStateOf(config.themeMode)
    var floatingRunning by mutableStateOf(config.isFloatingRunning)
    var lightboxPayload by mutableStateOf<LightboxPayload?>(null)
    var snackbarMessage by mutableStateOf<String?>(null)

    /** Live Bot identity & protocol state synced from /api/protocol/info */
    var protocolInfo by mutableStateOf<ProtocolInfo?>(null)
    var botUin by mutableStateOf(config.botUin)
    var botNickname by mutableStateOf(config.botNickname)

    /** Unread badge total for WebQQ tab & full-screen chat bar toggle */
    var webqqUnreadTotal by mutableIntStateOf(0)
    var hideBottomBar by mutableStateOf(false)

    val botAvatarUrl: String?
        get() = botUin.trim().takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
            ?.let { "https://q1.qlogo.cn/g?b=qq&nk=$it&s=640" }

    val masterAvatarUrl: String?
        get() = config.bindQqId.takeIf { it > 0L }
            ?.let { "https://q1.qlogo.cn/g?b=qq&nk=$it&s=640" }

    val displayBotName: String
        get() = botNickname.takeIf { it.isNotBlank() } ?: config.botName

    fun updateProtocolInfo(info: ProtocolInfo) {
        protocolInfo = info
        val uin = info.uin.trim()
        if (uin.isNotEmpty() && uin != "0") {
            botUin = uin
            config.botUin = uin
        }
        val nick = info.nickname.trim()
        if (nick.isNotEmpty()) {
            botNickname = nick
            config.botNickname = nick
        }
    }

    suspend fun refreshBotIdentity() {
        if (!authenticated) return
        api.getProtocolInfo().onSuccess { updateProtocolInfo(it) }
        if (config.bindQqId <= 0L) {
            api.checkStatus().getOrNull()?.defaultQqId?.let { qq ->
                if (qq > 0L) config.bindQqId = qq
            }
        }
    }

    fun syncClientFromConfig() {
        api.updateConfig(
            newUrl = config.serverUrl,
            newSessionToken = config.sessionToken,
            newStaticAuthToken = config.authToken
        )
    }

    fun applyTheme(mode: String) {
        themeMode = mode
        config.themeMode = mode
    }

    fun showToast(msg: String) {
        snackbarMessage = msg
    }

    fun clearToast() {
        snackbarMessage = null
    }

    fun openImage(url: String? = null, base64: String? = null) {
        lightboxPayload = LightboxPayload(url = url, base64 = base64)
    }

    fun closeImage() {
        lightboxPayload = null
    }

    suspend fun verifyExistingSession() {
        syncClientFromConfig()
        if (config.serverUrl.isBlank() || config.sessionToken.isBlank()) {
            authenticated = false
            authChecked = true
            return
        }
        val res = api.getProfile()
        if (res.isSuccess) {
            val profile = res.getOrNull()
            if (!profile?.account.isNullOrBlank()) {
                accountName = profile!!.account!!
                config.accountName = accountName
                mustChangePassword = profile.mustChangePassword
                config.mustChangePassword = mustChangePassword
                authenticated = true
                refreshBotIdentity()
            } else {
                authenticated = false
            }
        } else {
            val err = res.exceptionOrNull()
            if (err is ApiException && err.statusCode == 401) {
                config.clearSession()
                authenticated = false
            } else {
                // Keep offline session if token exists and server is merely unreachable
                authenticated = config.sessionToken.isNotBlank()
            }
        }
        authChecked = true
    }

    fun onLoginSucceeded(account: String, token: String, requirePasswordChange: Boolean) {
        config.accountName = account
        config.sessionToken = token
        config.mustChangePassword = requirePasswordChange
        syncClientFromConfig()
        accountName = account
        mustChangePassword = requirePasswordChange
        authenticated = true
        authChecked = true
    }

    fun onPasswordChanged(newAccount: String) {
        config.accountName = newAccount
        config.mustChangePassword = false
        accountName = newAccount
        mustChangePassword = false
    }

    fun handleApiError(err: Throwable?) {
        if (err is ApiException) {
            when (err.statusCode) {
                401 -> {
                    config.clearSession()
                    authenticated = false
                    showToast("登录会话已过期，请重新登录")
                    return
                }
                428 -> {
                    mustChangePassword = true
                    config.mustChangePassword = true
                    showToast("请先修改默认 WebUI 密码以解锁高权限功能")
                    return
                }
            }
        }
        showToast(err?.message ?: "请求失败")
    }

    suspend fun performLogout() {
        try {
            api.logout()
        } catch (_: Exception) {
        }
        config.clearSession()
        syncClientFromConfig()
        authenticated = false
        mustChangePassword = false
        hideBottomBar = false
        webqqUnreadTotal = 0
    }
}
