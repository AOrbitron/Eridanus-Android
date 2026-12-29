package com.eridanus.assistant.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.eridanus.assistant.R
import com.eridanus.assistant.net.AndroidHistoryItem
import com.eridanus.assistant.ui.ChatMessage
import com.eridanus.assistant.ui.components.AppSession
import com.eridanus.assistant.ui.theme.EridanusColorsCurrent
import com.eridanus.assistant.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.random.Random

@Composable
fun MasterChatScreen(session: AppSession) {
    val c = EridanusColorsCurrent
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var messages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var draft by remember { mutableStateOf("") }
    var atBot by remember { mutableStateOf(session.config.atBotDefault) }
    var sending by remember { mutableStateOf(false) }

    var selectedImageB64 by remember { mutableStateOf<String?>(null) }
    var selectedThumb by remember { mutableStateOf<Bitmap?>(null) }

    var lastSyncId by remember { mutableLongStateOf(0L) }
    val displayedIds = remember { HashSet<Long>() }
    var placeholderId by remember { mutableStateOf<Long?>(null) }
    var pendingUserText by remember { mutableStateOf<String?>(null) }
    var pendingUserTime by remember { mutableLongStateOf(0L) }

    fun scrollToEnd() {
        scope.launch {
            if (messages.isNotEmpty()) {
                listState.scrollToItem(messages.lastIndex)
            }
        }
    }

    val pickImageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val orig = BitmapFactory.decodeStream(stream) ?: return@use
                    val maxDim = 1280
                    val scale = if (orig.width > maxDim || orig.height > maxDim) {
                        minOf(maxDim.toFloat() / orig.width, maxDim.toFloat() / orig.height)
                    } else 1f
                    val scaled = if (scale < 1f) {
                        Bitmap.createScaledBitmap(
                            orig,
                            (orig.width * scale).toInt().coerceAtLeast(1),
                            (orig.height * scale).toInt().coerceAtLeast(1),
                            true
                        )
                    } else orig
                    val bos = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 82, bos)
                    val b64 = Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
                    withContext(Dispatchers.Main) {
                        selectedImageB64 = b64
                        selectedThumb = scaled
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    session.showToast("图片读取失败: ${e.message}")
                }
            }
        }
    }

    suspend fun ingestIncremental(items: List<AndroidHistoryItem>) {
        for (item in items) {
            val rawId = item.rawMsgId ?: item.id
            if (rawId > lastSyncId) lastSyncId = rawId
            val imgs = item.images ?: emptyList()

            if (item.isUser) {
                val isEcho = pendingUserText != null &&
                    pendingUserText == item.text &&
                    System.currentTimeMillis() - pendingUserTime < 30_000L
                if (!isEcho && displayedIds.add(item.id)) {
                    messages = messages + ChatMessage(id = item.id, text = item.text, imageUrls = imgs, isFromUser = true)
                    scrollToEnd()
                } else {
                    displayedIds.add(item.id)
                }
            } else {
                val segments = Formatters.splitByMessageDelimiters(item.text)
                val pId = placeholderId
                val hasPlaceholder = pId != null && messages.any { it.id == pId }
                if (hasPlaceholder && pId != null) {
                    placeholderId = null
                    sending = false
                    displayedIds.add(item.id)
                    val firstText = segments.firstOrNull() ?: if (imgs.isNotEmpty()) "" else item.text
                    val firstImgs = if (segments.size <= 1) imgs else emptyList()
                    messages = messages.map {
                        if (it.id == pId) it.copy(id = item.id, text = firstText, imageUrls = firstImgs) else it
                    }
                    for (si in 1 until segments.size) {
                        val segId = item.id + si
                        displayedIds.add(segId)
                        val attachImgs = if (si == segments.lastIndex) imgs else emptyList()
                        delay((segments[si].length * 30L).coerceIn(300L, 1100L) + Random.nextLong(80, 220))
                        messages = messages + ChatMessage(id = segId, text = segments[si], imageUrls = attachImgs, isFromUser = false)
                        scrollToEnd()
                    }
                    scrollToEnd()
                } else {
                    if (segments.size <= 1) {
                        if (displayedIds.add(item.id)) {
                            messages = messages + ChatMessage(
                                id = item.id,
                                text = segments.firstOrNull() ?: if (imgs.isNotEmpty()) "" else item.text,
                                imageUrls = imgs,
                                isFromUser = false
                            )
                            scrollToEnd()
                        }
                    } else {
                        for (si in segments.indices) {
                            val segId = item.id + si
                            if (displayedIds.add(segId)) {
                                val attachImgs = if (si == segments.lastIndex) imgs else emptyList()
                                messages = messages + ChatMessage(id = segId, text = segments[si], imageUrls = attachImgs, isFromUser = false)
                                scrollToEnd()
                                if (si < segments.lastIndex) {
                                    delay((segments[si].length * 25L).coerceIn(250L, 900L))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Initial history load + 1.5s incremental polling
    LaunchedEffect(Unit) {
        launch { session.refreshBotIdentity() }
        session.api.getChatHistory(limit = 50).onSuccess { hist ->
            val list = mutableListOf<ChatMessage>()
            for (item in hist) {
                val rawId = item.rawMsgId ?: item.id
                if (rawId > lastSyncId) lastSyncId = rawId
                val imgs = item.images ?: emptyList()
                if (item.isUser) {
                    displayedIds.add(item.id)
                    list += ChatMessage(id = item.id, text = item.text, imageUrls = imgs, isFromUser = true)
                } else {
                    val segs = Formatters.splitByMessageDelimiters(item.text)
                    if (segs.size <= 1) {
                        displayedIds.add(item.id)
                        list += ChatMessage(
                            id = item.id,
                            text = segs.firstOrNull() ?: if (imgs.isNotEmpty()) "" else item.text,
                            imageUrls = imgs,
                            isFromUser = false
                        )
                    } else {
                        for (si in segs.indices) {
                            val segId = item.id + si
                            displayedIds.add(segId)
                            list += ChatMessage(
                                id = segId,
                                text = segs[si],
                                imageUrls = if (si == segs.lastIndex) imgs else emptyList(),
                                isFromUser = false
                            )
                        }
                    }
                }
            }
            messages = if (list.isNotEmpty()) list else listOf(
                ChatMessage(
                    text = "已连接到 ${session.displayBotName} 主人对话通道，共享 QQ 记忆上下文。支持发图、多段自然打字、点击图片缩放保存。",
                    isFromUser = false
                )
            )
            scrollToEnd()
        }

        while (isActive) {
            delay(1500L)
            session.api.getChatHistory(limit = 20, sinceId = lastSyncId).onSuccess { delta ->
                if (delta.isNotEmpty()) ingestIncremental(delta)
            }
        }
    }

    fun sendNow() {
        val text = draft.trim()
        val imgB64 = selectedImageB64
        if (text.isEmpty() && imgB64.isNullOrBlank()) return

        val tempId = System.currentTimeMillis()
        displayedIds.add(tempId)
        pendingUserText = text
        pendingUserTime = tempId

        val pId = tempId + 1
        placeholderId = pId
        sending = true
        draft = ""
        selectedImageB64 = null
        selectedThumb = null

        messages = messages +
            ChatMessage(id = tempId, text = text, localImageBitmap = imgB64, isFromUser = true) +
            ChatMessage(id = pId, text = "思考中…", isFromUser = false)
        scrollToEnd()

        scope.launch {
            val res = session.api.askAssistant(
                prompt = text,
                imageBase64 = imgB64,
                bindQqId = session.config.bindQqId,
                atBot = atBot
            )
            val activePid = placeholderId
            if (res.isSuccess) {
                val ask = res.getOrNull()
                val reply = ask?.reply ?: ask?.message ?: ""
                val imgs = ask?.images ?: emptyList()
                val serverId = ask?.msgId
                if (activePid != null && messages.any { it.id == activePid }) {
                    placeholderId = null
                    val segs = Formatters.splitByMessageDelimiters(reply)
                    val firstTxt = segs.firstOrNull() ?: if (imgs.isNotEmpty()) "" else "（无回复内容）"
                    val firstImgs = if (segs.size <= 1) imgs else emptyList()
                    if (serverId != null && serverId > 0) displayedIds.add(serverId)
                    messages = messages.map {
                        if (it.id == activePid) it.copy(id = serverId ?: it.id, text = firstTxt, imageUrls = firstImgs) else it
                    }
                    for (si in 1 until segs.size) {
                        delay((segs[si].length * 32L).coerceIn(320L, 1200L))
                        val segId = System.currentTimeMillis() + si
                        displayedIds.add(segId)
                        messages = messages + ChatMessage(
                            id = segId,
                            text = segs[si],
                            imageUrls = if (si == segs.lastIndex) imgs else emptyList(),
                            isFromUser = false
                        )
                        scrollToEnd()
                    }
                }
            } else {
                if (activePid != null && messages.any { it.id == activePid }) {
                    placeholderId = null
                    val msg = res.exceptionOrNull()?.message ?: "请求超时或异常"
                    messages = messages.map {
                        if (it.id == activePid) it.copy(text = "（请求失败：$msg）") else it
                    }
                }
            }
            sending = false
            scrollToEnd()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .imePadding()
    ) {
        // Header (Mobile QQ style with real Bot QQ avatar & online dot)
        val botName = session.displayBotName
        val botAvatar = session.botAvatarUrl
        val protoConnected = session.protocolInfo?.connected == true
        Surface(color = c.qqPanel, shadowElevation = 1.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(modifier = Modifier.size(38.dp)) {
                        AsyncImage(
                            model = botAvatar ?: R.drawable.eridanus_starwing_badge,
                            imageLoader = session.imageLoader,
                            placeholder = painterResource(R.drawable.eridanus_starwing_badge),
                            error = painterResource(R.drawable.eridanus_starwing_badge),
                            fallback = painterResource(R.drawable.eridanus_starwing_badge),
                            contentDescription = botName,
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
                                .background(if (protoConnected) c.ok else c.muted)
                        )
                    }
                    Column {
                        Text(botName, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.ink)
                        val sub = buildString {
                            if (protoConnected) append("在线") else append("已连接")
                            if (session.botUin.isNotBlank()) append(" · QQ ${session.botUin}")
                            else append(" · QQ 上下文互通")
                        }
                        Text(sub, fontSize = 11.sp, color = c.qqMuted)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        if (session.floatingRunning) session.onRequestStopFloating()
                        else session.onRequestStartFloating()
                    }) {
                        Icon(
                            Icons.Default.PictureInPictureAlt,
                            contentDescription = "屏幕悬浮助理",
                            tint = if (session.floatingRunning) c.ok else c.muted
                        )
                    }
                    IconButton(onClick = {
                        messages = listOf(ChatMessage(text = "本地视图已清空，新消息会继续同步~", isFromUser = false))
                        displayedIds.clear()
                    }) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "清屏", tint = c.muted)
                    }
                }
            }
        }

        // Message stream
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth().background(c.qqBg),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                MasterChatBubble(
                    msg = msg,
                    botName = botName,
                    botAvatarUrl = botAvatar,
                    masterAvatarUrl = session.masterAvatarUrl,
                    session = session
                )
            }
        }

        // Selected image thumbnail bar
        if (selectedThumb != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.qqPanel)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    Image(
                        bitmap = selectedThumb!!.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    IconButton(
                        onClick = {
                            selectedImageB64 = null
                            selectedThumb = null
                        },
                        modifier = Modifier
                            .size(22.dp)
                            .align(Alignment.TopEnd)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.65f))
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "移除", tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                }
                Spacer(Modifier.width(10.dp))
                Text("已附带 1 张图片", fontSize = 12.sp, color = c.muted)
            }
        }

        // Mobile QQ style compact composer
        Surface(color = c.qqPanel, shadowElevation = 2.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = { pickImageLauncher.launch("image/*") },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.Default.Image, contentDescription = "选图", tint = c.ink, modifier = Modifier.size(22.dp))
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (atBot) c.qqSelf else c.tile)
                        .clickable {
                            atBot = !atBot
                            session.config.atBotDefault = atBot
                        }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "@",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (atBot) Color.White else c.muted
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(c.tile)
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (draft.isEmpty()) {
                        Text("发消息给 $botName…", fontSize = 14.sp, color = c.qqMuted)
                    }
                    BasicTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        maxLines = 4,
                        textStyle = TextStyle(color = c.ink, fontSize = 14.sp),
                        cursorBrush = SolidColor(c.qqSelf),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                val canSend = !sending && (draft.isNotBlank() || selectedImageB64 != null)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (canSend) c.qqSelf else c.tile)
                        .clickable(enabled = canSend) { sendNow() }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (sending) "…" else "发送",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (canSend) Color.White else c.qqMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun MasterChatBubble(
    msg: ChatMessage,
    botName: String,
    botAvatarUrl: String?,
    masterAvatarUrl: String?,
    session: AppSession
) {
    val c = EridanusColorsCurrent
    val bubbleShape = if (msg.isFromUser) {
        RoundedCornerShape(topStart = 16.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
    } else {
        RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (msg.isFromUser) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        if (!msg.isFromUser) {
            AsyncImage(
                model = botAvatarUrl ?: R.drawable.eridanus_starwing_badge,
                imageLoader = session.imageLoader,
                placeholder = painterResource(R.drawable.eridanus_starwing_badge),
                error = painterResource(R.drawable.eridanus_starwing_badge),
                fallback = painterResource(R.drawable.eridanus_starwing_badge),
                contentDescription = botName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(c.tile)
            )
            Spacer(Modifier.width(8.dp))
        }

        Column(
            horizontalAlignment = if (msg.isFromUser) Alignment.End else Alignment.Start,
            modifier = Modifier.widthIn(max = 264.dp)
        ) {
            if (!msg.isFromUser) {
                Text(botName, fontSize = 11.sp, color = c.qqMuted, modifier = Modifier.padding(bottom = 3.dp, start = 2.dp))
            }
            Column(
                modifier = Modifier
                    .clip(bubbleShape)
                    .background(if (msg.isFromUser) c.qqSelf else c.qqBubble)
                    .border(
                        width = if (msg.isFromUser) 0.dp else 0.5.dp,
                        color = if (msg.isFromUser) Color.Transparent else c.qqBorder,
                        shape = bubbleShape
                    )
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (msg.text.isNotBlank()) {
                    Text(
                        text = msg.text,
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                        color = if (msg.isFromUser) Color.White else c.ink
                    )
                }
                if (!msg.localImageBitmap.isNullOrBlank()) {
                    val bmp = remember(msg.localImageBitmap) {
                        try {
                            val bytes = Base64.decode(msg.localImageBitmap, Base64.NO_WRAP)
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                        } catch (_: Exception) {
                            null
                        }
                    }
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = "附带图片",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(180.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { session.openImage(base64 = msg.localImageBitmap) }
                        )
                    }
                }
                msg.imageUrls.forEach { rawUrl ->
                    val resolved = session.api.resolveMediaUrl(rawUrl)
                    AsyncImage(
                        model = resolved,
                        imageLoader = session.imageLoader,
                        contentDescription = "图片",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = 200.dp, height = 180.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { session.openImage(url = rawUrl) }
                    )
                }
            }
        }

        if (msg.isFromUser && !masterAvatarUrl.isNullOrBlank()) {
            Spacer(Modifier.width(8.dp))
            AsyncImage(
                model = masterAvatarUrl,
                imageLoader = session.imageLoader,
                contentDescription = "主人头像",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(c.tile)
            )
        }
    }
}
