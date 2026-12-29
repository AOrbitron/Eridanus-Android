package com.eridanus.assistant.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.eridanus.assistant.net.MfaceItem
import com.eridanus.assistant.net.ProtocolInfo
import com.eridanus.assistant.net.WebQQGroupMember
import com.eridanus.assistant.net.WebQQMessage
import com.eridanus.assistant.net.WebQQPeer
import com.eridanus.assistant.ui.components.AppSession
import com.eridanus.assistant.ui.theme.EmptyPlaceholder
import com.eridanus.assistant.ui.theme.EridanusColorsCurrent
import com.eridanus.assistant.ui.theme.GhostPillButton
import com.eridanus.assistant.util.Formatters
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun WebQQScreen(session: AppSession) {
    val c = EridanusColorsCurrent
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val gson = remember { Gson() }

    var proto by remember { mutableStateOf<ProtocolInfo?>(null) }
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

    var showMfaceSheet by remember { mutableStateOf(false) }
    var mfaces by remember { mutableStateOf<List<MfaceItem>>(emptyList()) }
    var mfaceSearch by remember { mutableStateOf("") }

    var showGroupSheet by remember { mutableStateOf(false) }
    var groupMembers by remember { mutableStateOf<List<WebQQGroupMember>>(emptyList()) }

    var actionMessage by remember { mutableStateOf<WebQQMessage?>(null) }

    val msgListState = rememberLazyListState()

    fun loadConversations() {
        scope.launch {
            loadingPeers = true
            session.api.getProtocolInfo().onSuccess { proto = it }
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
                                        unread = if (cur?.peerId == p.peerId) 0 else p.unread + 1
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
    if (peer == null) {
        // Conversation List View
        val allPeers = remember(groups, friends, tab, search) {
            val base = when (tab) {
                "group" -> groups
                "private" -> friends
                else -> groups + friends
            }
            val kw = search.trim().lowercase()
            base.filter { kw.isEmpty() || it.name.lowercase().contains(kw) || it.peerId.contains(kw) }
                .sortedByDescending { it.lastTimestamp }
        }

        Column(modifier = Modifier.fillMaxSize().background(c.qqBg)) {
            Surface(color = c.qqPanel, shadowElevation = 1.dp) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("WebQQ", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.ink)
                            Text(
                                text = proto?.let { "${it.protocolLabel} · ${it.nickname.ifBlank { it.uin }}" } ?: "连接协议端中…",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = c.qqMuted
                            )
                        }
                        IconButton(onClick = { loadConversations() }, enabled = !loadingPeers) {
                            Icon(Icons.Default.Refresh, contentDescription = "刷新", tint = c.ink)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("搜索群名、好友或 QQ 号…", fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("all" to "全部", "group" to "群聊 (${groups.size})", "private" to "好友 (${friends.size})").forEach { (k, lbl) ->
                            val selected = tab == k
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (selected) c.qqSelf else c.tile)
                                    .clickable { tab = k }
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                Text(lbl, fontSize = 12.sp, color = if (selected) Color.White else c.muted)
                            }
                        }
                    }
                }
            }

            if (allPeers.isEmpty()) {
                EmptyPlaceholder(if (loadingPeers) "正在同步群聊和好友列表…" else "暂无会话（协议端连上后自动同步）")
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(allPeers, key = { "${it.peerType}:${it.peerId}" }) { p ->
                        val avatar = p.avatar?.takeIf { it.isNotBlank() } ?: if (p.peerType == "group") {
                            "https://p.qlogo.cn/gh/${p.peerId}/${p.peerId}/100/"
                        } else {
                            "https://q1.qlogo.cn/g?b=qq&nk=${p.peerId}&s=100"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(c.qqPanel)
                                .clickable { activePeer = p }
                                .padding(horizontal = 16.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(
                                model = avatar,
                                imageLoader = session.imageLoader,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(44.dp)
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
                                    Text(
                                        text = p.name.ifBlank { p.peerId },
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = c.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = Formatters.formatShortTime(p.lastTimestamp),
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = c.qqMuted
                                    )
                                }
                                Spacer(Modifier.height(3.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = buildString {
                                            if (p.lastSender.isNotBlank()) append("${p.lastSender}: ")
                                            append(p.lastMessage.ifBlank { if (p.peerType == "group") "群号 ${p.peerId}" else "QQ ${p.peerId}" })
                                        },
                                        fontSize = 12.sp,
                                        color = c.qqMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (p.unread > 0) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(c.err)
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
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
                        HorizontalDivider(color = c.qqBorder, thickness = 0.5.dp)
                    }
                }
            }
        }
    } else {
        // Chat Room View
        Column(modifier = Modifier.fillMaxSize().background(c.qqBg).imePadding()) {
            Surface(color = c.qqPanel, shadowElevation = 1.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { activePeer = null }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "返回", tint = c.ink)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = peer.name.ifBlank { peer.peerId },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (peer.peerType == "group") "群 ${peer.peerId}${if (peer.memberCount > 0) " (${peer.memberCount}人)" else ""}" else "私聊 · ${peer.peerId}",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = c.qqMuted
                        )
                    }
                    IconButton(
                        enabled = !pullingRemote,
                        onClick = { loadPeerMessages(peer, pullRemote = true) }
                    ) {
                        Icon(Icons.Default.History, contentDescription = "同步云端历史", tint = if (pullingRemote) c.qqSelf else c.ink)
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
                            Icon(Icons.Default.Group, contentDescription = "群成员", tint = c.ink)
                        }
                    }
                }
            }

            LazyColumn(
                state = msgListState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        GhostPillButton(
                            text = if (pullingRemote) "正在同步云端历史…" else "加载更早缓存记录",
                            onClick = {
                                val oldestTs = messages.firstOrNull()?.timestamp
                                if (oldestTs != null && oldestTs > 0) {
                                    scope.launch {
                                        session.api.getWebQQMessages(peer.peerType, peer.peerId, limit = 40, beforeTs = oldestTs)
                                            .onSuccess { res ->
                                                if (res.messages.isNotEmpty()) {
                                                    val existingIds = messages.map { it.id }.toSet()
                                                    messages = res.messages.filter { it.id !in existingIds } + messages
                                                } else {
                                                    session.showToast("没有更早的本地缓存，可点右上角同步云端历史")
                                                }
                                            }
                                    }
                                } else {
                                    loadPeerMessages(peer, pullRemote = true)
                                }
                            }
                        )
                    }
                }

                if (loadingMsgs) {
                    item { EmptyPlaceholder("读取本地缓存消息中…") }
                } else {
                    items(messages, key = { it.id.ifBlank { "${it.timestamp}-${it.senderId}-${it.rawText.hashCode()}" } }) { m ->
                        if (m.recalled) {
                            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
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
                            val avatarUrl = if (m.isSelf && !proto?.uin.isNullOrBlank()) {
                                "https://q1.qlogo.cn/g?b=qq&nk=${proto!!.uin}&s=100"
                            } else {
                                "https://q1.qlogo.cn/g?b=qq&nk=${m.senderId}&s=40"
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
                                        contentDescription = null,
                                        modifier = Modifier.size(34.dp).clip(CircleShape).background(c.tile)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                }
                                Column(
                                    horizontalAlignment = if (m.isSelf) Alignment.End else Alignment.Start,
                                    modifier = Modifier.widthIn(max = 275.dp)
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (m.senderRole == "owner" || m.senderRole == "admin") {
                                            Text(
                                                text = if (m.senderRole == "owner") "群主" else "管理",
                                                fontSize = 9.sp,
                                                color = if (m.senderRole == "owner") c.warn else c.qqSelf,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(if (m.senderRole == "owner") c.warnSoft else c.qqBlueSoft)
                                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                                            )
                                        }
                                        Text(m.senderName.ifBlank { m.senderId }, fontSize = 11.sp, color = c.qqMuted)
                                        Text(Formatters.formatShortTime(m.timestamp), fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = c.qqMuted)
                                    }
                                    Spacer(Modifier.height(3.dp))
                                    Column(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (m.isSelf) c.qqSelf else c.qqBubble)
                                            .border(
                                                width = if (m.isSelf) 0.dp else 1.dp,
                                                color = if (m.isSelf) Color.Transparent else c.qqBorder,
                                                shape = RoundedCornerShape(14.dp)
                                            )
                                            .combinedClickable(
                                                onClick = {},
                                                onLongClick = { if (m.messageId.isNotBlank()) actionMessage = m }
                                            )
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        val segs = m.segments
                                        if (segs.isNullOrEmpty()) {
                                            Text(m.rawText, fontSize = 14.sp, color = if (m.isSelf) Color.White else c.ink)
                                        } else {
                                            segs.forEach { seg ->
                                                val d = seg.data
                                                when (seg.type) {
                                                    "text" -> {
                                                        val t = d?.get("text")?.asString ?: ""
                                                        if (t.isNotEmpty()) {
                                                            Text(t, fontSize = 14.sp, color = if (m.isSelf) Color.White else c.ink)
                                                        }
                                                    }
                                                    "at" -> {
                                                        val target = d?.get("name")?.asString?.takeIf { it.isNotBlank() }
                                                            ?: d?.get("qq")?.asString ?: ""
                                                        Text(
                                                            text = "@$target",
                                                            fontSize = 12.sp,
                                                            color = if (m.isSelf) Color.White else c.qqSelf,
                                                            fontWeight = FontWeight.Medium
                                                        )
                                                    }
                                                    "reply" -> {
                                                        val rid = d?.get("id")?.asString ?: ""
                                                        Text(
                                                            text = "引用消息 #$rid",
                                                            fontSize = 11.sp,
                                                            color = if (m.isSelf) Color.White.copy(alpha = 0.85f) else c.qqMuted,
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(6.dp))
                                                                .background(if (m.isSelf) Color.White.copy(alpha = 0.16f) else c.tile)
                                                                .padding(horizontal = 6.dp, vertical = 3.dp)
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
                                                                    .size(width = 190.dp, height = 170.dp)
                                                                    .clip(RoundedCornerShape(8.dp))
                                                                    .clickable { session.openImage(url = rawSrc) }
                                                            )
                                                        }
                                                    }
                                                    else -> Text("[${seg.type}]", fontSize = 11.sp, color = if (m.isSelf) Color.White.copy(alpha = 0.8f) else c.qqMuted)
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
                                        contentDescription = null,
                                        modifier = Modifier.size(34.dp).clip(CircleShape).background(c.tile)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Reply banner
            if (replyTarget != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(c.tile)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "引用 ${replyTarget!!.senderName}: ${replyTarget!!.rawText.take(40)}",
                        fontSize = 12.sp,
                        color = c.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { replyTarget = null }, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp), tint = c.muted)
                    }
                }
            }

            // Composer
            Surface(color = c.qqPanel, shadowElevation = 4.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(onClick = { pickImageLauncher.launch("image/*") }) {
                        Icon(Icons.Default.Image, contentDescription = "发图", tint = c.ink)
                    }
                    IconButton(onClick = { showMfaceSheet = true }) {
                        Icon(Icons.Default.EmojiEmotions, contentDescription = "Mface 表情", tint = c.ink)
                    }
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = { Text("输入 QQ 消息…", fontSize = 13.sp) },
                        maxLines = 4,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        enabled = !sending && draft.isNotBlank(),
                        onClick = { sendNow(text = draft.trim()) }
                    ) {
                        Icon(Icons.Default.Send, contentDescription = "发送", tint = if (!sending && draft.isNotBlank()) c.qqSelf else c.muted)
                    }
                }
            }
        }
    }

    // Message long-press dialog (Reply / Recall)
    actionMessage?.let { target ->
        AlertDialog(
            onDismissRequest = { actionMessage = null },
            title = { Text("消息操作", fontSize = 16.sp) },
            text = { Text(target.rawText.take(80).ifBlank { "[媒体消息]" }, fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = {
                    replyTarget = target
                    actionMessage = null
                }) { Text("引用回复") }
            },
            dismissButton = {
                if (target.isSelf && peer != null) {
                    TextButton(onClick = {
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
                    }) { Text("撤回", color = c.err) }
                } else {
                    TextButton(onClick = { actionMessage = null }) { Text("关闭") }
                }
            }
        )
    }

    // Mface picker sheet
    if (showMfaceSheet) {
        val filtered = remember(mfaces, mfaceSearch) {
            val kw = mfaceSearch.trim().lowercase()
            mfaces.filter { kw.isEmpty() || it.filename.lowercase().contains(kw) || it.label.lowercase().contains(kw) }
        }
        ModalBottomSheet(onDismissRequest = { showMfaceSheet = false }) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).height(380.dp)) {
                OutlinedTextField(
                    value = mfaceSearch,
                    onValueChange = { mfaceSearch = it },
                    placeholder = { Text("搜索 Mface 表情 (${mfaces.size})…") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered.take(80), key = { it.filename }) { mf ->
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.tile)
                                .clickable {
                                    showMfaceSheet = false
                                    sendNow(mfaceName = mf.filename)
                                }
                                .padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            AsyncImage(
                                model = session.api.buildAuthUrl(mf.url),
                                imageLoader = session.imageLoader,
                                contentDescription = mf.label,
                                modifier = Modifier.size(56.dp)
                            )
                            Text(mf.label.ifBlank { mf.filename }, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = c.muted)
                        }
                    }
                }
            }
        }
    }

    // Group members sheet
    if (showGroupSheet && peer != null) {
        ModalBottomSheet(onDismissRequest = { showGroupSheet = false }) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).height(420.dp)) {
                Text("群成员 (${groupMembers.size})", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.ink)
                Spacer(Modifier.height(10.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(groupMembers, key = { it.userId }) { m ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(m.card.ifBlank { m.nickname }.ifBlank { m.userId }, fontSize = 13.sp, color = c.ink)
                                Text(m.userId, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = c.muted)
                            }
                            if (m.role == "owner" || m.role == "admin") {
                                Text(
                                    if (m.role == "owner") "群主" else "管理员",
                                    fontSize = 11.sp,
                                    color = if (m.role == "owner") c.warn else c.qqSelf
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
