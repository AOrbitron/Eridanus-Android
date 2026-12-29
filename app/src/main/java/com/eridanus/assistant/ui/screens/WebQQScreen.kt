package com.eridanus.assistant.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.eridanus.assistant.R
import com.eridanus.assistant.net.EridanusGson
import com.eridanus.assistant.net.MfaceItem
import com.eridanus.assistant.net.ProtocolInfo
import com.eridanus.assistant.net.WebQQGroupMember
import com.eridanus.assistant.net.WebQQMessage
import com.eridanus.assistant.net.WebQQPeer
import com.eridanus.assistant.ui.components.AppSession
import com.eridanus.assistant.ui.theme.EmptyPlaceholder
import com.eridanus.assistant.ui.theme.EridanusColorsCurrent
import com.eridanus.assistant.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val QQRedBadge = Color(0xFFFF4D4F)
private val QQOwnerBg = Color(0x29F59E0B)
private val QQOwnerFg = Color(0xFFD97706)
private val QQAdminBg = Color(0x2410B981)
private val QQAdminFg = Color(0xFF059669)

private enum class ComposerDrawer { NONE, MFACE, TOOLS }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun WebQQScreen(session: AppSession) {
    val c = EridanusColorsCurrent
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val gson = remember { EridanusGson.instance }

    var proto by remember { mutableStateOf(session.protocolInfo) }
    var groups by remember { mutableStateOf<List<WebQQPeer>>(emptyList()) }
    var friends by remember { mutableStateOf<List<WebQQPeer>>(emptyList()) }
    var tab by remember { mutableStateOf("all") } // all | group | private
    var search by remember { mutableStateOf("") }
    var loadingPeers by remember { mutableStateOf(false) }

    var activePeer by remember { mutableStateOf<WebQQPeer?>(null) }
    var messages by remember { mutableStateOf<List<WebQQMessage>>(emptyList()) }
    var loadingMsgs by remember { mutableStateOf(false) }
    var pullingRemote by remember { mutableStateOf(false) }

    var draft by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<WebQQMessage?>(null) }
    var sending by remember { mutableStateOf(false) }
    var drawer by remember { mutableStateOf(ComposerDrawer.NONE) }

    var mfaces by remember { mutableStateOf<List<MfaceItem>>(emptyList()) }
    var mfaceSearch by remember { mutableStateOf("") }

    var showGroupSheet by remember { mutableStateOf(false) }
    var groupMembers by remember { mutableStateOf<List<WebQQGroupMember>>(emptyList()) }

    var showQuickOpenDialog by remember { mutableStateOf(false) }
    var quickOpenType by remember { mutableStateOf("group") }
    var quickOpenId by remember { mutableStateOf("") }

    var actionMessage by remember { mutableStateOf<WebQQMessage?>(null) }

    val msgListState = rememberLazyListState()

    // Hide main bottom navigation bar when inside a chat room (authentic Mobile QQ UX)
    LaunchedEffect(activePeer) {
        session.hideBottomBar = activePeer != null
    }
    DisposableEffect(Unit) {
        onDispose { session.hideBottomBar = false }
    }
    BackHandler(enabled = activePeer != null) {
        if (drawer != ComposerDrawer.NONE) {
            drawer = ComposerDrawer.NONE
        } else {
            activePeer = null
        }
    }

    // Keep global unread count badge synced
    LaunchedEffect(groups, friends) {
        session.webqqUnreadTotal = (groups + friends).sumOf { it.unread.coerceAtLeast(0) }
    }

    fun loadConversations() {
        scope.launch {
            loadingPeers = true
            session.api.getProtocolInfo().onSuccess {
                proto = it
                session.updateProtocolInfo(it)
            }
            session.api.getWebQQConversations()
                .onSuccess {
                    groups = it.groups
                    friends = it.friends
                }
                .onFailure { session.handleApiError(it) }
            loadingPeers = false
        }
    }

    fun loadPeerMessages(peer: WebQQPeer, pullRemote: Boolean = false) {
        scope.launch {
            if (pullRemote) pullingRemote = true else loadingMsgs = true
            session.api.getWebQQMessages(peer.peerType, peer.peerId, limit = 60, pullRemote = pullRemote)
                .onSuccess { res ->
                    messages = res.messages
                    if (res.messages.isNotEmpty()) {
                        msgListState.scrollToItem(res.messages.lastIndex)
                    }
                    session.api.markWebQQRead(peer.peerType, peer.peerId)
                    groups = groups.map { if (it.peerType == peer.peerType && it.peerId == peer.peerId) it.copy(unread = 0) else it }
                    friends = friends.map { if (it.peerType == peer.peerType && it.peerId == peer.peerId) it.copy(unread = 0) else it }
                }
                .onFailure { session.handleApiError(it) }
            loadingMsgs = false
            pullingRemote = false
        }
    }

    fun sendNow(text: String? = null, imagePath: String? = null, mfaceName: String? = null) {
        val peer = activePeer ?: return
        scope.launch {
            sending = true
            session.api.sendWebQQMessage(
                type = peer.peerType,
                id = peer.peerId,
                text = text,
                replyId = replyTarget?.messageId?.takeIf { it.isNotBlank() },
                imagePath = imagePath,
                mfaceName = mfaceName
            ).onSuccess {
                if (text != null) draft = ""
                replyTarget = null
                loadPeerMessages(peer, pullRemote = false)
            }.onFailure { session.handleApiError(it) }
            sending = false
        }
    }

    val pickImageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }
            if (bytes != null && bytes.isNotEmpty()) {
                val up = session.api.uploadChatFile("webqq_${System.currentTimeMillis()}.jpg", bytes, "image/jpeg")
                val uploadedPath = up.getOrNull()?.files?.firstOrNull()?.let { it.path.ifBlank { it.name } }
                if (!uploadedPath.isNullOrBlank()) {
                    drawer = ComposerDrawer.NONE
                    sendNow(imagePath = uploadedPath)
                } else {
                    session.showToast(up.exceptionOrNull()?.message ?: "上传图片失败")
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        loadConversations()
        session.api.getMfaceList().onSuccess { mfaces = it.items }
    }

    LaunchedEffect(activePeer) {
        val peer = activePeer ?: return@LaunchedEffect
        replyTarget = null
        drawer = ComposerDrawer.NONE
        loadPeerMessages(peer, pullRemote = false)
    }

    // Real-time WebQQ SSE
    DisposableEffect(Unit) {
        val es = session.api.openSseStream(
            path = "/api/webqq/stream",
            onEvent = { type, data ->
                if (type == "message") {
                    try {
                        val incoming = gson.fromJson(data, WebQQMessage::class.java)
                        scope.launch {
                            val cur = activePeer
                            if (cur != null && cur.peerType == incoming.peerType && cur.peerId == incoming.peerId) {
                                if (messages.none { it.id == incoming.id }) {
                                    messages = messages + incoming
                                    msgListState.scrollToItem(messages.lastIndex)
                                }
                                session.api.markWebQQRead(cur.peerType, cur.peerId)
                            }
                            fun patch(list: List<WebQQPeer>) = list.map { p ->
                                if (p.peerType == incoming.peerType && p.peerId == incoming.peerId) {
                                    p.copy(
                                        lastMessage = incoming.rawText.ifBlank { "[媒体消息]" },
                                        lastSender = incoming.senderName,
                                        lastTimestamp = incoming.timestamp,
                                        unread = if (cur?.peerId == p.peerId && cur.peerType == p.peerType) 0 else p.unread + 1
                                    )
                                } else p
                            }
                            groups = patch(groups)
                            friends = patch(friends)
                        }
                    } catch (_: Exception) {
                    }
                }
            }
        )
        onDispose { es.cancel() }
    }

    val peer = activePeer
    val botAvatar = session.botAvatarUrl
    val botNick = proto?.nickname?.takeIf { it.isNotBlank() } ?: session.displayBotName
    val isConnected = proto?.connected == true

    if (peer == null) {
        // ==================== Mobile QQ NT Messages List ====================
        val allPeers = remember(groups, friends, tab, search) {
            val base = when (tab) {
                "group" -> groups
                "private" -> friends
                else -> groups + friends
            }
            val kw = search.trim().lowercase()
            base.filter { kw.isEmpty() || it.name.lowercase().contains(kw) || it.peerId.contains(kw) }
                .sortedWith(compareByDescending<WebQQPeer> { it.lastTimestamp }.thenBy { it.name })
        }

        Column(modifier = Modifier.fillMaxSize().background(c.qqPanel)) {
            // Mobile QQ Header Bar: Bot real circular QQ avatar + nickname + online status + actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.qqPanel)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(modifier = Modifier.size(38.dp)) {
                        AsyncImage(
                            model = botAvatar ?: R.drawable.eridanus_starwing_badge,
                            imageLoader = session.imageLoader,
                            placeholder = painterResource(R.drawable.eridanus_starwing_badge),
                            error = painterResource(R.drawable.eridanus_starwing_badge),
                            fallback = painterResource(R.drawable.eridanus_starwing_badge),
                            contentDescription = botNick,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(c.tile)
                        )
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .align(Alignment.BottomEnd)
                                .clip(CircleShape)
                                .background(c.qqPanel)
                                .padding(1.5.dp)
                                .clip(CircleShape)
                                .background(if (isConnected) c.ok else c.muted)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = botNick,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = c.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (isConnected) c.ok else c.muted)
                            )
                            Text(
                                text = proto?.let { p ->
                                    val impl = p.implName.ifBlank { p.protocolLabel }
                                    if (p.connected) "在线 · $impl" else "离线 · $impl"
                                } ?: "同步协议端中…",
                                fontSize = 11.sp,
                                color = c.qqMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { loadConversations() }, enabled = !loadingPeers) {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新", tint = c.ink, modifier = Modifier.size(22.dp))
                    }
                    IconButton(onClick = { showQuickOpenDialog = true }) {
                        Icon(Icons.Default.AddCircleOutline, contentDescription = "打开群/好友", tint = c.ink, modifier = Modifier.size(22.dp))
                    }
                }
            }

            // Mobile QQ Pill Search Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .height(38.dp)
                    .clip(RoundedCornerShape(19.dp))
                    .background(c.tile)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Search, contentDescription = null, tint = c.qqMuted, modifier = Modifier.size(17.dp))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (search.isEmpty()) {
                            Text("搜索群聊、好友或 QQ 号", fontSize = 13.5.sp, color = c.qqMuted)
                        }
                        BasicTextField(
                            value = search,
                            onValueChange = { search = it },
                            singleLine = true,
                            textStyle = TextStyle(color = c.ink, fontSize = 13.5.sp),
                            cursorBrush = SolidColor(c.qqSelf),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (search.isNotEmpty()) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "清除",
                            tint = c.qqMuted,
                            modifier = Modifier.size(16.dp).clickable { search = "" }
                        )
                    }
                }
            }

            // Compact QQ Category Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val tabs = listOf(
                    "all" to "消息",
                    "group" to "群聊 (${groups.size})",
                    "private" to "好友 (${friends.size})"
                )
                tabs.forEach { (key, label) ->
                    val selected = tab == key
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { tab = key }
                    ) {
                        Text(
                            text = label,
                            fontSize = 13.5.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) c.qqSelf else c.qqMuted
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .width(20.dp)
                                .height(2.5.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (selected) c.qqSelf else Color.Transparent)
                        )
                    }
                }
            }
            HorizontalDivider(color = c.qqBorder, thickness = 0.5.dp)

            if (allPeers.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize().background(c.qqBg),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyPlaceholder(
                        if (loadingPeers) "正在同步群聊及好友列表…"
                        else if (search.isNotBlank()) "未找到匹配的群聊或好友"
                        else "暂无会话（协议端连上后自动同步）"
                    )
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize().background(c.qqPanel)) {
                    items(allPeers, key = { "${it.peerType}:${it.peerId}" }) { p ->
                        val avatar = p.avatar?.takeIf { it.isNotBlank() } ?: if (p.peerType == "group") {
                            "https://p.qlogo.cn/gh/${p.peerId}/${p.peerId}/100/"
                        } else {
                            "https://q1.qlogo.cn/g?b=qq&nk=${p.peerId}&s=100"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { activePeer = p }
                                .padding(horizontal = 16.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(
                                model = avatar,
                                imageLoader = session.imageLoader,
                                contentDescription = p.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(CircleShape)
                                    .background(c.tile)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(
                                            text = p.name.ifBlank { p.peerId },
                                            fontSize = 15.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = c.ink,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (p.peerType == "group") {
                                            Text(
                                                text = "群",
                                                fontSize = 9.5.sp,
                                                color = c.qqSelf,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(c.qqBlueSoft)
                                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = Formatters.formatShortTime(p.lastTimestamp),
                                        fontSize = 11.sp,
                                        color = c.qqMuted
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = buildString {
                                            if (p.peerType == "group" && p.lastSender.isNotBlank()) {
                                                append("${p.lastSender}: ")
                                            }
                                            append(
                                                p.lastMessage.ifBlank {
                                                    if (p.peerType == "group") "群号 ${p.peerId}" else "QQ ${p.peerId}"
                                                }
                                            )
                                        },
                                        fontSize = 13.sp,
                                        color = c.qqMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (p.unread > 0) {
                                        Spacer(Modifier.width(8.dp))
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(QQRedBadge)
                                                .padding(horizontal = 6.5.dp, vertical = 1.5.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = if (p.unread > 99) "99+" else "${p.unread}",
                                                fontSize = 10.sp,
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        HorizontalDivider(
                            color = c.qqBorder,
                            thickness = 0.5.dp,
                            modifier = Modifier.padding(start = 78.dp)
                        )
                    }
                }
            }
        }
    } else {
        // ==================== Mobile QQ NT Full-Screen Chat Room ====================
        val msgById = remember(messages) {
            messages.filter { it.messageId.isNotBlank() }.associateBy { it.messageId }
        }
        val otherUnread = remember(groups, friends, peer) {
            (groups + friends)
                .filterNot { it.peerType == peer.peerType && it.peerId == peer.peerId }
                .sumOf { it.unread.coerceAtLeast(0) }
        }

        Column(modifier = Modifier.fillMaxSize().background(c.qqBg).imePadding()) {
            // Mobile QQ Chat Top Bar
            Surface(color = c.qqPanel, shadowElevation = 0.5.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { activePeer = null }
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回",
                            tint = c.ink,
                            modifier = Modifier.size(22.dp)
                        )
                        if (otherUnread > 0) {
                            Spacer(Modifier.width(2.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(c.tile)
                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = if (otherUnread > 99) "99+" else "$otherUnread",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = c.ink
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = buildString {
                                append(peer.name.ifBlank { peer.peerId })
                                if (peer.peerType == "group" && peer.memberCount > 0) {
                                    append(" (${peer.memberCount})")
                                }
                            },
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (peer.peerType != "group") {
                                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(c.ok))
                            }
                            Text(
                                text = if (peer.peerType == "group") "群 ${peer.peerId}" else "在线 · ${peer.peerId}",
                                fontSize = 10.5.sp,
                                color = c.qqMuted,
                                maxLines = 1
                            )
                        }
                    }

                    IconButton(
                        enabled = !pullingRemote,
                        onClick = { loadPeerMessages(peer, pullRemote = true) }
                    ) {
                        Icon(
                            Icons.Default.CloudDownload,
                            contentDescription = "同步云端历史",
                            tint = if (pullingRemote) c.qqSelf else c.ink,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    if (peer.peerType == "group") {
                        IconButton(onClick = {
                            showGroupSheet = true
                            scope.launch {
                                session.api.getWebQQGroupDetail(peer.peerId).onSuccess {
                                    groupMembers = it.members
                                }
                            }
                        }) {
                            Icon(Icons.Default.Menu, contentDescription = "群成员", tint = c.ink, modifier = Modifier.size(22.dp))
                        }
                    } else {
                        Spacer(Modifier.width(8.dp))
                    }
                }
            }
            HorizontalDivider(color = c.qqBorder, thickness = 0.5.dp)

            // Message Stream
            LazyColumn(
                state = msgListState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "load_more_header") {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (pullingRemote) "正在拉取协议端云端历史…" else "查看更早聊天记录",
                            fontSize = 12.sp,
                            color = c.qqSelf,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(enabled = !pullingRemote) {
                                    val oldestTs = messages.firstOrNull()?.timestamp
                                    if (oldestTs != null && oldestTs > 0) {
                                        scope.launch {
                                            session.api.getWebQQMessages(peer.peerType, peer.peerId, limit = 40, beforeTs = oldestTs)
                                                .onSuccess { res ->
                                                    if (res.messages.isNotEmpty()) {
                                                        val existingIds = messages.map { it.id }.toSet()
                                                        messages = res.messages.filter { it.id !in existingIds } + messages
                                                    } else {
                                                        session.showToast("本地缓存已到顶，可点击右上角云端图标同步更早历史")
                                                    }
                                                }
                                        }
                                    } else {
                                        loadPeerMessages(peer, pullRemote = true)
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }

                if (loadingMsgs) {
                    item(key = "loading_placeholder") { EmptyPlaceholder("读取本地缓存消息中…") }
                } else if (messages.isEmpty()) {
                    item(key = "empty_placeholder") {
                        EmptyPlaceholder("暂无缓存消息，可点击右上角云端图标同步历史")
                    }
                } else {
                    itemsIndexed(
                        items = messages,
                        key = { idx, it -> it.id.ifBlank { "${idx}-${it.timestamp}-${it.senderId}" } }
                    ) { index, m ->
                        val prevTs = if (index > 0) messages[index - 1].timestamp else 0L
                        val showTimeDivider = m.timestamp > 0L && (index == 0 || (m.timestamp - prevTs) >= 300L)

                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (showTimeDivider) {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = Formatters.formatChatDividerTime(m.timestamp),
                                        fontSize = 11.sp,
                                        color = c.qqMuted,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(c.qqPanel.copy(alpha = 0.65f))
                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            if (m.recalled) {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${m.senderName.ifBlank { m.senderId }} 撤回了一条消息",
                                        fontSize = 11.sp,
                                        color = c.qqMuted,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(c.tile)
                                            .padding(horizontal = 10.dp, vertical = 3.dp)
                                    )
                                }
                            } else {
                                val avatarUrl = if (m.isSelf) {
                                    botAvatar ?: "https://q1.qlogo.cn/g?b=qq&nk=${m.senderId}&s=100"
                                } else {
                                    "https://q1.qlogo.cn/g?b=qq&nk=${m.senderId}&s=100"
                                }
                                val bubbleShape = if (m.isSelf) {
                                    RoundedCornerShape(topStart = 16.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
                                } else {
                                    RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = if (m.isSelf) Arrangement.End else Arrangement.Start,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    if (!m.isSelf) {
                                        AsyncImage(
                                            model = avatarUrl,
                                            imageLoader = session.imageLoader,
                                            contentDescription = m.senderName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(CircleShape)
                                                .background(c.tile)
                                                .clickable {
                                                    if (peer.peerType == "group") {
                                                        val nick = m.senderName.ifBlank { m.senderId }
                                                        draft = if (draft.isBlank()) "@$nick " else "$draft @$nick "
                                                    }
                                                }
                                        )
                                        Spacer(Modifier.width(8.dp))
                                    }

                                    Column(
                                        horizontalAlignment = if (m.isSelf) Alignment.End else Alignment.Start,
                                        modifier = Modifier.widthIn(max = 264.dp)
                                    ) {
                                        if (peer.peerType == "group" && !m.isSelf) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(bottom = 3.dp, start = 2.dp)
                                            ) {
                                                if (m.senderRole == "owner" || m.senderRole == "admin") {
                                                    Text(
                                                        text = if (m.senderRole == "owner") "群主" else "管理员",
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = if (m.senderRole == "owner") QQOwnerFg else QQAdminFg,
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(4.dp))
                                                            .background(if (m.senderRole == "owner") QQOwnerBg else QQAdminBg)
                                                            .padding(horizontal = 4.5.dp, vertical = 1.dp)
                                                    )
                                                }
                                                Text(
                                                    text = m.senderName.ifBlank { m.senderId },
                                                    fontSize = 11.5.sp,
                                                    color = c.qqMuted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }

                                        Column(
                                            modifier = Modifier
                                                .clip(bubbleShape)
                                                .background(if (m.isSelf) c.qqSelf else c.qqBubble)
                                                .border(
                                                    width = if (m.isSelf) 0.dp else 0.5.dp,
                                                    color = if (m.isSelf) Color.Transparent else c.qqBorder,
                                                    shape = bubbleShape
                                                )
                                                .combinedClickable(
                                                    onClick = {},
                                                    onLongClick = { actionMessage = m }
                                                )
                                                .padding(horizontal = 12.dp, vertical = 9.dp),
                                            verticalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            val segs = m.segments
                                            if (segs.isNullOrEmpty()) {
                                                Text(
                                                    text = m.rawText,
                                                    fontSize = 15.sp,
                                                    lineHeight = 21.sp,
                                                    color = if (m.isSelf) Color.White else c.ink
                                                )
                                            } else {
                                                segs.forEach { seg ->
                                                    val d = seg.data
                                                    when (seg.type) {
                                                        "text" -> {
                                                            val t = d?.get("text")?.asString ?: ""
                                                            if (t.isNotEmpty()) {
                                                                Text(
                                                                    text = t,
                                                                    fontSize = 15.sp,
                                                                    lineHeight = 21.sp,
                                                                    color = if (m.isSelf) Color.White else c.ink
                                                                )
                                                            }
                                                        }
                                                        "at" -> {
                                                            val target = d?.get("name")?.asString?.takeIf { it.isNotBlank() }
                                                                ?: d?.get("qq")?.asString ?: ""
                                                            Text(
                                                                text = "@$target",
                                                                fontSize = 13.5.sp,
                                                                color = if (m.isSelf) Color(0xFFE0F2FE) else c.qqSelf,
                                                                fontWeight = FontWeight.Medium
                                                            )
                                                        }
                                                        "reply" -> {
                                                            val rid = d?.get("id")?.asString ?: ""
                                                            val quoted = msgById[rid]
                                                            val quotePreview = if (quoted != null) {
                                                                "${quoted.senderName.ifBlank { quoted.senderId }}: ${quoted.rawText.ifBlank { "[媒体消息]" }.take(40)}"
                                                            } else {
                                                                "引用消息 #$rid"
                                                            }
                                                            Text(
                                                                text = quotePreview,
                                                                fontSize = 11.5.sp,
                                                                color = if (m.isSelf) Color.White.copy(alpha = 0.88f) else c.qqMuted,
                                                                maxLines = 2,
                                                                overflow = TextOverflow.Ellipsis,
                                                                modifier = Modifier
                                                                    .clip(RoundedCornerShape(6.dp))
                                                                    .background(if (m.isSelf) Color.White.copy(alpha = 0.16f) else c.tile)
                                                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                                            )
                                                        }
                                                        "image", "mface" -> {
                                                            val rawSrc = d?.get("url")?.asString?.takeIf { it.isNotBlank() }
                                                                ?: d?.get("file")?.asString ?: ""
                                                            if (rawSrc.isNotBlank()) {
                                                                AsyncImage(
                                                                    model = session.api.resolveMediaUrl(rawSrc),
                                                                    imageLoader = session.imageLoader,
                                                                    contentDescription = "图片",
                                                                    contentScale = ContentScale.Fit,
                                                                    modifier = Modifier
                                                                        .size(width = 192.dp, height = 172.dp)
                                                                        .clip(RoundedCornerShape(8.dp))
                                                                        .clickable { session.openImage(url = rawSrc) }
                                                                )
                                                            }
                                                        }
                                                        "face" -> {
                                                            val fid = d?.get("id")?.asString ?: ""
                                                            Text(
                                                                text = "[QQ表情 #$fid]",
                                                                fontSize = 12.sp,
                                                                color = if (m.isSelf) Color.White.copy(alpha = 0.88f) else c.qqMuted
                                                            )
                                                        }
                                                        "record" -> Text("[语音消息]", fontSize = 12.sp, color = if (m.isSelf) Color.White.copy(alpha = 0.88f) else c.qqMuted)
                                                        "video" -> Text("[视频消息]", fontSize = 12.sp, color = if (m.isSelf) Color.White.copy(alpha = 0.88f) else c.qqMuted)
                                                        "forward" -> Text("[合并转发聊天记录]", fontSize = 12.sp, color = if (m.isSelf) Color.White.copy(alpha = 0.88f) else c.qqMuted)
                                                        else -> Text("[${seg.type}]", fontSize = 12.sp, color = if (m.isSelf) Color.White.copy(alpha = 0.85f) else c.qqMuted)
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    if (m.isSelf) {
                                        Spacer(Modifier.width(8.dp))
                                        AsyncImage(
                                            model = avatarUrl,
                                            imageLoader = session.imageLoader,
                                            placeholder = painterResource(R.drawable.eridanus_starwing_badge),
                                            error = painterResource(R.drawable.eridanus_starwing_badge),
                                            contentDescription = botNick,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(CircleShape)
                                                .background(c.tile)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Reply Preview Banner
            if (replyTarget != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(c.tile)
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "回复 ${replyTarget!!.senderName.ifBlank { replyTarget!!.senderId }}: ${replyTarget!!.rawText.ifBlank { "[媒体消息]" }.take(48)}",
                        fontSize = 12.sp,
                        color = c.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "取消引用",
                        tint = c.muted,
                        modifier = Modifier.size(18.dp).clickable { replyTarget = null }
                    )
                }
            }

            // Mobile QQ Bottom Composer
            HorizontalDivider(color = c.qqBorder, thickness = 0.5.dp)
            Column(modifier = Modifier.fillMaxWidth().background(c.qqPanel)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(20.dp))
                            .background(c.tile)
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (draft.isEmpty()) {
                            Text("发消息…", fontSize = 14.sp, color = c.qqMuted)
                        }
                        BasicTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            maxLines = 4,
                            textStyle = TextStyle(color = c.ink, fontSize = 14.5.sp),
                            cursorBrush = SolidColor(c.qqSelf),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    IconButton(
                        onClick = {
                            drawer = if (drawer == ComposerDrawer.MFACE) ComposerDrawer.NONE else ComposerDrawer.MFACE
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.Default.EmojiEmotions,
                            contentDescription = "Mface 表情",
                            tint = if (drawer == ComposerDrawer.MFACE) c.qqSelf else c.ink,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    if (draft.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (!sending) c.qqSelf else c.tile)
                                .clickable(enabled = !sending) { sendNow(text = draft.trim()) }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (sending) "…" else "发送",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                    } else {
                        IconButton(
                            onClick = {
                                drawer = if (drawer == ComposerDrawer.TOOLS) ComposerDrawer.NONE else ComposerDrawer.TOOLS
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Default.AddCircleOutline,
                                contentDescription = "更多功能",
                                tint = if (drawer == ComposerDrawer.TOOLS) c.qqSelf else c.ink,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }

                // Inline Expandable Mobile QQ Mface Drawer
                AnimatedVisibility(visible = drawer == ComposerDrawer.MFACE) {
                    val filtered = remember(mfaces, mfaceSearch) {
                        val kw = mfaceSearch.trim().lowercase()
                        mfaces.filter { kw.isEmpty() || it.filename.lowercase().contains(kw) || it.label.lowercase().contains(kw) }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                            .background(c.qqBg)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(34.dp)
                                .clip(RoundedCornerShape(17.dp))
                                .background(c.qqPanel)
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (mfaceSearch.isEmpty()) {
                                Text("搜索 Mface 表情包 (${mfaces.size})…", fontSize = 12.sp, color = c.qqMuted)
                            }
                            BasicTextField(
                                value = mfaceSearch,
                                onValueChange = { mfaceSearch = it },
                                singleLine = true,
                                textStyle = TextStyle(color = c.ink, fontSize = 12.5.sp),
                                cursorBrush = SolidColor(c.qqSelf),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(4),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(filtered.take(80), key = { it.filename }) { mf ->
                                Column(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(c.qqPanel)
                                        .clickable {
                                            drawer = ComposerDrawer.NONE
                                            sendNow(mfaceName = mf.filename)
                                        }
                                        .padding(6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    AsyncImage(
                                        model = session.api.buildAuthUrl(mf.url),
                                        imageLoader = session.imageLoader,
                                        contentDescription = mf.label,
                                        modifier = Modifier.size(54.dp)
                                    )
                                    Text(
                                        text = mf.label.ifBlank { mf.filename },
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = c.qqMuted
                                    )
                                }
                            }
                        }
                    }
                }

                // Inline Expandable Mobile QQ "+" Action Tray
                AnimatedVisibility(visible = drawer == ComposerDrawer.TOOLS) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(c.qqBg)
                            .padding(horizontal = 20.dp, vertical = 20.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        QQToolTile(icon = Icons.Default.Image, label = "相册图片", onClick = {
                            pickImageLauncher.launch("image/*")
                        })
                        QQToolTile(icon = Icons.Default.CloudDownload, label = "同步历史", onClick = {
                            drawer = ComposerDrawer.NONE
                            loadPeerMessages(peer, pullRemote = true)
                        })
                        if (peer.peerType == "group") {
                            QQToolTile(icon = Icons.Default.Group, label = "群成员", onClick = {
                                drawer = ComposerDrawer.NONE
                                showGroupSheet = true
                                scope.launch {
                                    session.api.getWebQQGroupDetail(peer.peerId).onSuccess {
                                        groupMembers = it.members
                                    }
                                }
                            })
                        }
                        QQToolTile(icon = Icons.Default.ArrowDownward, label = "回到底部", onClick = {
                            drawer = ComposerDrawer.NONE
                            scope.launch {
                                if (messages.isNotEmpty()) msgListState.scrollToItem(messages.lastIndex)
                            }
                        })
                    }
                }
            }
        }
    }

    // Quick Open Group / Friend Dialog
    if (showQuickOpenDialog) {
        AlertDialog(
            onDismissRequest = { showQuickOpenDialog = false },
            title = { Text("发起会话 / 打开群聊", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("group" to "群聊", "private" to "好友私聊").forEach { (k, lbl) ->
                            val sel = quickOpenType == k
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (sel) c.qqSelf else c.tile)
                                    .clickable { quickOpenType = k }
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text(lbl, fontSize = 12.sp, color = if (sel) Color.White else c.muted)
                            }
                        }
                    }
                    OutlinedTextField(
                        value = quickOpenId,
                        onValueChange = { quickOpenId = it.filter(Char::isDigit) },
                        label = { Text(if (quickOpenType == "group") "群号" else "好友 QQ 号") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = quickOpenId.isNotBlank(),
                    onClick = {
                        val id = quickOpenId.trim()
                        val existing = (if (quickOpenType == "group") groups else friends).firstOrNull { it.peerId == id }
                        activePeer = existing ?: WebQQPeer(
                            peerType = quickOpenType,
                            peerId = id,
                            name = if (quickOpenType == "group") "群 $id" else "QQ $id"
                        )
                        quickOpenId = ""
                        showQuickOpenDialog = false
                    }
                ) { Text("进入聊天") }
            },
            dismissButton = {
                TextButton(onClick = { showQuickOpenDialog = false }) { Text("取消") }
            }
        )
    }

    // Message Long-Press Action Dialog
    actionMessage?.let { target ->
        AlertDialog(
            onDismissRequest = { actionMessage = null },
            title = { Text(target.senderName.ifBlank { target.senderId }, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        target.rawText.take(100).ifBlank { "[媒体消息]" },
                        fontSize = 13.sp,
                        color = c.muted
                    )
                    HorizontalDivider(color = c.border)
                    if (target.messageId.isNotBlank()) {
                        QQActionOption("引用回复") {
                            replyTarget = target
                            actionMessage = null
                        }
                    }
                    if (target.rawText.isNotBlank()) {
                        QQActionOption("复制文本") {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("webqq_msg", target.rawText))
                            session.showToast("已复制到剪贴板")
                            actionMessage = null
                        }
                    }
                    if (peer?.peerType == "group" && !target.isSelf) {
                        QQActionOption("@TA (${target.senderName.ifBlank { target.senderId }})") {
                            val nick = target.senderName.ifBlank { target.senderId }
                            draft = if (draft.isBlank()) "@$nick " else "$draft @$nick "
                            actionMessage = null
                        }
                    }
                    if (target.isSelf && peer != null && target.messageId.isNotBlank()) {
                        QQActionOption("撤回消息", color = c.err) {
                            val m = target
                            actionMessage = null
                            scope.launch {
                                session.api.recallWebQQMessage(peer.peerType, peer.peerId, m.messageId)
                                    .onSuccess {
                                        session.showToast("已撤回消息")
                                        loadPeerMessages(peer, pullRemote = false)
                                    }
                                    .onFailure { session.handleApiError(it) }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { actionMessage = null }) { Text("关闭") }
            }
        )
    }

    // Group Members Sheet
    if (showGroupSheet && peer != null) {
        ModalBottomSheet(onDismissRequest = { showGroupSheet = false }) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).height(440.dp)) {
                Text("群成员 (${groupMembers.size})", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.ink)
                Spacer(Modifier.height(10.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(groupMembers, key = { it.userId }) { m ->
                        val displayName = m.card.ifBlank { m.nickname }.ifBlank { m.userId }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    draft = if (draft.isBlank()) "@$displayName " else "$draft @$displayName "
                                    showGroupSheet = false
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                AsyncImage(
                                    model = "https://q1.qlogo.cn/g?b=qq&nk=${m.userId}&s=100",
                                    imageLoader = session.imageLoader,
                                    contentDescription = displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(36.dp).clip(CircleShape).background(c.tile)
                                )
                                Column {
                                    Text(displayName, fontSize = 14.sp, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(m.userId, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = c.muted)
                                }
                            }
                            if (m.role == "owner" || m.role == "admin") {
                                Text(
                                    text = if (m.role == "owner") "群主" else "管理员",
                                    fontSize = 10.5.sp,
                                    color = if (m.role == "owner") QQOwnerFg else QQAdminFg,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (m.role == "owner") QQOwnerBg else QQAdminBg)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QQToolTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val c = EridanusColorsCurrent
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(c.qqPanel),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = c.ink, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, fontSize = 11.sp, color = c.qqMuted)
    }
}

@Composable
private fun QQActionOption(
    label: String,
    color: Color? = null,
    onClick: () -> Unit
) {
    val c = EridanusColorsCurrent
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp)
    ) {
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = color ?: c.ink)
    }
}
