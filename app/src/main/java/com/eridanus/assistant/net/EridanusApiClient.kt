package com.eridanus.assistant.net

import android.content.Context
import coil.ImageLoader
import com.eridanus.assistant.crypto.Sha3
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import java.net.URLEncoder
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

class EridanusApiClient(
    serverBaseUrl: String,
    sessionToken: String = "",
    staticAuthToken: String = "",
    private val allowInsecureSsl: Boolean = true
) {

    @Volatile
    private var serverBaseUrl: String = serverBaseUrl.trim().trimEnd('/')

    @Volatile
    private var sessionToken: String = sessionToken.trim()

    @Volatile
    private var staticAuthToken: String = staticAuthToken.trim()

    private val gson = EridanusGson.instance
    private val jsonMediaType = "application/json; charset=utf-8".toMediaTypeOrNull()

    val okHttpClient: OkHttpClient = buildHttpClient(readTimeoutSec = 70L, allowInsecureSsl = allowInsecureSsl)
    private val sseHttpClient: OkHttpClient = buildHttpClient(readTimeoutSec = 0L, allowInsecureSsl = allowInsecureSsl)

    fun updateConfig(
        newUrl: String,
        newSessionToken: String? = null,
        newStaticAuthToken: String? = null
    ) {
        serverBaseUrl = newUrl.trim().trimEnd('/')
        if (newSessionToken != null) sessionToken = newSessionToken.trim()
        if (newStaticAuthToken != null) staticAuthToken = newStaticAuthToken.trim()
    }

    fun getServerBaseUrl(): String = serverBaseUrl

    fun activeToken(): String = sessionToken.ifBlank { staticAuthToken }

    fun createImageLoader(context: Context): ImageLoader {
        val authedClient = okHttpClient.newBuilder()
            .addInterceptor { chain ->
                val orig = chain.request()
                val reqUrl = orig.url.toString()
                val builder = orig.newBuilder()
                // Only attach Eridanus credentials to requests targeting our Eridanus server
                if (serverBaseUrl.isNotBlank() && reqUrl.startsWith(serverBaseUrl)) {
                    val tok = activeToken()
                    if (tok.isNotBlank()) {
                        builder.header("Authorization", "Bearer $tok")
                        builder.header("X-Auth-Token", tok)
                    }
                }
                chain.proceed(builder.build())
            }
            .build()
        return ImageLoader.Builder(context)
            .okHttpClient(authedClient)
            .crossfade(true)
            .build()
    }

    private fun buildHttpClient(readTimeoutSec: Long, allowInsecureSsl: Boolean): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(readTimeoutSec, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
        if (allowInsecureSsl) {
            try {
                val trustAll = arrayOf<TrustManager>(
                    object : X509TrustManager {
                        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                        override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
                    }
                )
                val ctx = SSLContext.getInstance("TLS")
                ctx.init(null, trustAll, SecureRandom())
                builder.sslSocketFactory(ctx.socketFactory, trustAll[0] as X509TrustManager)
                builder.hostnameVerifier { _, _ -> true }
            } catch (_: Exception) {
            }
        }
        return builder.build()
    }

    private fun Request.Builder.withAuthHeaders(): Request.Builder {
        val tok = activeToken()
        if (tok.isNotBlank()) {
            header("Authorization", "Bearer $tok")
            header("X-Auth-Token", tok)
        }
        return this
    }

    fun normalizeUrl(path: String): String {
        val p = path.trim()
        if (p.startsWith("http://") || p.startsWith("https://")) return p
        val base = serverBaseUrl.trimEnd('/')
        val rel = p.trimStart('/')
        return "$base/$rel"
    }

    fun buildAuthUrl(path: String): String {
        val url = normalizeUrl(path)
        val tok = activeToken()
        if (tok.isBlank()) return url
        val sep = if (url.contains("?")) "&" else "?"
        return "$url${sep}auth_token=${encodeParam(tok)}"
    }

    fun resolveMediaUrl(raw: String): String {
        val v = raw.trim()
        if (v.isEmpty()) return ""
        if (v.startsWith("http://") || v.startsWith("https://") || v.startsWith("data:")) return v
        if (v.startsWith("base64://")) return "data:image/png;base64,${v.removePrefix("base64://")}"
        if (v.startsWith("/api/")) return buildAuthUrl(v)
        return buildAuthUrl("/api/chat/file?path=${encodeParam(v)}")
    }

    private fun encodeParam(v: String): String = URLEncoder.encode(v, "UTF-8")

    private fun encodeSegment(v: String): String =
        URLEncoder.encode(v, "UTF-8").replace("+", "%20")

    private suspend fun <T> executeJson(
        path: String,
        method: String = "GET",
        bodyObj: Any? = null,
        multipartBody: RequestBody? = null,
        clazz: Class<T>
    ): Result<T> = withContext(Dispatchers.IO) {
        try {
            val builder = Request.Builder()
                .url(normalizeUrl(path))
                .withAuthHeaders()

            when (method.uppercase()) {
                "GET" -> builder.get()
                "DELETE" -> {
                    val rb = bodyObj?.let { gson.toJson(it).toRequestBody(jsonMediaType) }
                    builder.delete(rb)
                }
                "PATCH" -> {
                    val rb = multipartBody
                        ?: (bodyObj?.let { gson.toJson(it) } ?: "{}").toRequestBody(jsonMediaType)
                    builder.patch(rb)
                }
                else -> {
                    val rb = multipartBody
                        ?: (bodyObj?.let { gson.toJson(it) } ?: "{}").toRequestBody(jsonMediaType)
                    builder.post(rb)
                }
            }

            okHttpClient.newCall(builder.build()).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val parsedErr = parseErrorPayload(raw)
                    val msg = parsedErr.first ?: "HTTP ${resp.code}: ${raw.take(240)}"
                    return@withContext Result.failure(ApiException(resp.code, msg, parsedErr.second))
                }
                if (clazz == String::class.java) {
                    @Suppress("UNCHECKED_CAST")
                    return@withContext Result.success(raw as T)
                }
                val parsed = gson.fromJson(raw.ifBlank { "{}" }, clazz)
                Result.success(parsed)
            }
        } catch (e: ApiException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(Exception("网络请求异常: ${e.message ?: e.javaClass.simpleName}", e))
        }
    }

    private fun parseErrorPayload(raw: String): Pair<String?, String?> {
        return try {
            val obj = gson.fromJson(raw, JsonObject::class.java)
            val msg = obj?.get("error")?.takeIf { !it.isJsonNull }?.asString
                ?: obj?.get("message")?.takeIf { !it.isJsonNull }?.asString
            val code = obj?.get("code")?.takeIf { !it.isJsonNull }?.asString
            msg to code
        } catch (_: Exception) {
            null to null
        }
    }

    suspend fun downloadBytes(rawUrl: String): ByteArray? = withContext(Dispatchers.IO) {
        val fullUrl = resolveMediaUrl(rawUrl)
        if (fullUrl.isBlank()) return@withContext null
        try {
            val req = Request.Builder()
                .url(fullUrl)
                .apply {
                    if (serverBaseUrl.isNotBlank() && fullUrl.startsWith(serverBaseUrl)) {
                        withAuthHeaders()
                    }
                }
                .get()
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.bytes() else null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun openSseStream(
        path: String,
        onEvent: (eventType: String?, data: String) -> Unit,
        onOpen: (() -> Unit)? = null,
        onError: ((Throwable?) -> Unit)? = null
    ): EventSource {
        val req = Request.Builder()
            .url(buildAuthUrl(path))
            .withAuthHeaders()
            .header("Accept", "text/event-stream")
            .get()
            .build()
        return EventSources.createFactory(sseHttpClient).newEventSource(
            req,
            object : EventSourceListener() {
                override fun onOpen(eventSource: EventSource, response: Response) {
                    onOpen?.invoke()
                }

                override fun onEvent(
                    eventSource: EventSource,
                    id: String?,
                    type: String?,
                    data: String
                ) {
                    onEvent(type, data)
                }

                override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                    onError?.invoke(t)
                }
            }
        )
    }

    // ==================== Auth & Profile ====================

    suspend fun login(account: String, rawPassword: String): Result<LoginResponse> {
        val payload = mapOf(
            "account" to account.trim(),
            "password" to Sha3.sha3_256(rawPassword)
        )
        val res = executeJson("/api/login", "POST", payload, clazz = LoginResponse::class.java)
        return res.fold(
            onSuccess = { body ->
                if (!body.authToken.isNullOrBlank()) {
                    sessionToken = body.authToken
                    Result.success(body)
                } else {
                    Result.failure(ApiException(401, body.error ?: "账号或密码错误"))
                }
            },
            onFailure = { Result.failure(it) }
        )
    }

    suspend fun logout(): Result<SimpleMessageResponse> {
        val res = executeJson("/api/logout", "POST", emptyMap<String, Any>(), clazz = SimpleMessageResponse::class.java)
        sessionToken = ""
        return res
    }

    suspend fun getProfile(): Result<ProfileResponse> =
        executeJson("/api/profile", "GET", clazz = ProfileResponse::class.java)

    suspend fun updateProfile(account: String, rawPassword: String): Result<SimpleMessageResponse> {
        val payload = mapOf(
            "account" to account.trim(),
            "password" to if (rawPassword.isNotEmpty()) Sha3.sha3_256(rawPassword) else ""
        )
        return executeJson("/api/profile", "POST", payload, clazz = SimpleMessageResponse::class.java)
    }

    // ==================== Android Companion ====================

    suspend fun checkStatus(): Result<AndroidStatusResponse> =
        executeJson("/api/android/status", "GET", clazz = AndroidStatusResponse::class.java)

    suspend fun getChatHistory(
        limit: Int = 50,
        sinceId: Long? = null,
        chatMode: String = "private"
    ): Result<List<AndroidHistoryItem>> {
        val modeParam = encodeParam(chatMode)
        val query = if (sinceId != null && sinceId > 0) {
            "/api/android/history?since_id=$sinceId&limit=$limit&chat_mode=$modeParam"
        } else {
            "/api/android/history?limit=$limit&chat_mode=$modeParam"
        }
        return executeJson(query, "GET", clazz = AndroidHistoryResponse::class.java)
            .map { it.messages ?: emptyList() }
    }

    suspend fun askAssistant(
        prompt: String,
        imageBase64: String? = null,
        bindQqId: Long = 0L,
        atBot: Boolean = false,
        chatMode: String = "private",
        timeoutSeconds: Int = 60
    ): Result<AskResponse> {
        val normalizedMode = if (chatMode == "group") "group" else "private"
        val payload = mutableMapOf<String, Any>(
            "text" to prompt,
            "nickname" to "主人",
            "chat_mode" to normalizedMode,
            "at_bot" to (normalizedMode == "group" && atBot),
            "timeout" to timeoutSeconds
        )
        if (bindQqId > 0L) payload["user_id"] = bindQqId
        if (!imageBase64.isNullOrBlank()) payload["image_base64"] = imageBase64
        val tok = activeToken()
        if (tok.isNotBlank()) payload["auth_token"] = tok
        return executeJson("/api/android/ask", "POST", payload, clazz = AskResponse::class.java)
    }

    // ==================== Dashboard & Telemetry ====================

    suspend fun getProtocolInfo(refresh: Boolean = false): Result<ProtocolInfo> =
        executeJson(
            if (refresh) "/api/protocol/info?refresh=1" else "/api/protocol/info",
            "GET",
            clazz = ProtocolInfo::class.java
        )

    suspend fun getTelemetry(): Result<TelemetryResponse> =
        executeJson("/api/stats/telemetry", "GET", clazz = TelemetryResponse::class.java)

    suspend fun getRecentLogs(limit: Int = 100): Result<RecentLogsResponse> =
        executeJson("/api/logs/recent?limit=$limit", "GET", clazz = RecentLogsResponse::class.java)

    // ==================== Models ====================

    suspend fun getModels(
        provider: String? = null,
        refresh: Boolean = false,
        localOnly: Boolean = false
    ): Result<ModelsListResponse> {
        val params = mutableListOf<String>()
        if (!provider.isNullOrBlank()) params += "provider=${encodeParam(provider)}"
        if (refresh) params += "refresh=1"
        if (localOnly) params += "local_only=1"
        val qs = if (params.isEmpty()) "" else "?${params.joinToString("&")}"
        return executeJson("/api/models/list$qs", "GET", clazz = ModelsListResponse::class.java)
    }

    suspend fun switchModel(target: String, provider: String, model: String): Result<SimpleMessageResponse> =
        executeJson(
            "/api/models/switch",
            "POST",
            mapOf("target" to target, "provider" to provider, "model" to model),
            clazz = SimpleMessageResponse::class.java
        )

    // ==================== Personas ====================

    suspend fun getPersonas(): Result<PersonasListResponse> =
        executeJson("/api/personas/list", "GET", clazz = PersonasListResponse::class.java)

    suspend fun getPersonaContent(name: String): Result<PersonaContentResponse> =
        executeJson(
            "/api/personas/content?name=${encodeParam(name)}",
            "GET",
            clazz = PersonaContentResponse::class.java
        )

    suspend fun switchPersona(filename: String): Result<SimpleMessageResponse> =
        executeJson(
            "/api/personas/switch",
            "POST",
            mapOf("filename" to filename),
            clazz = SimpleMessageResponse::class.java
        )

    suspend fun savePersona(filename: String, content: String): Result<SimpleMessageResponse> =
        executeJson(
            "/api/personas/save",
            "POST",
            mapOf("filename" to filename, "content" to content),
            clazz = SimpleMessageResponse::class.java
        )

    suspend fun uploadPersona(filename: String, bytes: ByteArray, mimeType: String): Result<SimpleMessageResponse> {
        val mp = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("files", filename, bytes.toRequestBody(mimeType.toMediaTypeOrNull()))
            .build()
        return executeJson("/api/personas/upload", "POST", multipartBody = mp, clazz = SimpleMessageResponse::class.java)
    }

    suspend fun deletePersona(filename: String): Result<SimpleMessageResponse> =
        executeJson(
            "/api/personas/delete",
            "POST",
            mapOf("filename" to filename),
            clazz = SimpleMessageResponse::class.java
        )

    // ==================== WebQQ ====================

    suspend fun getWebQQConversations(): Result<WebQQConversationsResponse> =
        executeJson("/api/webqq/conversations", "GET", clazz = WebQQConversationsResponse::class.java)

    suspend fun getWebQQMessages(
        type: String,
        id: String,
        limit: Int = 50,
        beforeTs: Long? = null,
        pullRemote: Boolean = false
    ): Result<WebQQMessagesResponse> {
        val params = mutableListOf(
            "type=${encodeParam(type)}",
            "id=${encodeParam(id)}",
            "limit=$limit"
        )
        if (beforeTs != null && beforeTs > 0) params += "before_ts=$beforeTs"
        if (pullRemote) params += "pull_remote=1"
        return executeJson(
            "/api/webqq/messages?${params.joinToString("&")}",
            "GET",
            clazz = WebQQMessagesResponse::class.java
        )
    }

    suspend fun markWebQQRead(type: String, id: String): Result<SimpleMessageResponse> =
        executeJson(
            "/api/webqq/mark_read",
            "POST",
            mapOf("type" to type, "id" to id),
            clazz = SimpleMessageResponse::class.java
        )

    suspend fun getWebQQGroupDetail(groupId: String): Result<WebQQGroupDetailResponse> =
        executeJson(
            "/api/webqq/group_detail?group_id=${encodeParam(groupId)}",
            "GET",
            clazz = WebQQGroupDetailResponse::class.java
        )

    suspend fun sendWebQQMessage(
        type: String,
        id: String,
        text: String? = null,
        replyId: String? = null,
        imagePath: String? = null,
        mfaceName: String? = null
    ): Result<SimpleMessageResponse> {
        val payload = mutableMapOf<String, Any>("type" to type, "id" to id)
        if (!text.isNullOrBlank()) payload["text"] = text
        if (!replyId.isNullOrBlank()) payload["reply_id"] = replyId
        if (!imagePath.isNullOrBlank()) payload["image_path"] = imagePath
        if (!mfaceName.isNullOrBlank()) payload["mface_name"] = mfaceName
        return executeJson("/api/webqq/send", "POST", payload, clazz = SimpleMessageResponse::class.java)
    }

    suspend fun recallWebQQMessage(type: String, id: String, messageId: String): Result<SimpleMessageResponse> =
        executeJson(
            "/api/webqq/recall",
            "POST",
            mapOf("type" to type, "id" to id, "message_id" to messageId),
            clazz = SimpleMessageResponse::class.java
        )

    suspend fun uploadChatFile(filename: String, bytes: ByteArray, mimeType: String): Result<UploadChatFileResponse> {
        val mp = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", filename, bytes.toRequestBody(mimeType.toMediaTypeOrNull()))
            .build()
        return executeJson("/api/chat/uploadFile", "POST", multipartBody = mp, clazz = UploadChatFileResponse::class.java)
    }

    // ==================== CLI Workbench ====================

    suspend fun getCliStatus(): Result<CliStatusResponse> =
        executeJson("/api/cli/status", "GET", clazz = CliStatusResponse::class.java)

    suspend fun getCliSessions(provider: String? = null): Result<CliSessionsResponse> {
        val qs = if (!provider.isNullOrBlank()) "?provider=${encodeParam(provider)}" else ""
        return executeJson("/api/cli/sessions$qs", "GET", clazz = CliSessionsResponse::class.java)
    }

    suspend fun createCliSession(
        provider: String,
        cwd: String = "",
        mode: String = "full-auto",
        model: String = "",
        reasoningEffort: String = "",
        title: String = ""
    ): Result<JsonObject> {
        val payload = mutableMapOf<String, Any>("provider" to provider, "mode" to mode)
        if (cwd.isNotBlank()) payload["cwd"] = cwd
        if (model.isNotBlank()) payload["model"] = model
        if (reasoningEffort.isNotBlank()) payload["reasoning_effort"] = reasoningEffort
        if (title.isNotBlank()) payload["title"] = title
        return executeJson("/api/cli/sessions", "POST", payload, clazz = JsonObject::class.java)
    }

    suspend fun updateCliSession(
        sessionId: String,
        cwd: String? = null,
        mode: String? = null,
        model: String? = null,
        reasoningEffort: String? = null,
        title: String? = null
    ): Result<JsonObject> {
        val payload = mutableMapOf<String, Any>()
        if (cwd != null) payload["cwd"] = cwd
        if (mode != null) payload["mode"] = mode
        if (model != null) payload["model"] = model
        if (reasoningEffort != null) payload["reasoning_effort"] = reasoningEffort
        if (title != null) payload["title"] = title
        return executeJson(
            "/api/cli/sessions/${encodeSegment(sessionId)}",
            "PATCH",
            payload,
            clazz = JsonObject::class.java
        )
    }

    suspend fun deleteCliSession(sessionId: String): Result<SimpleMessageResponse> =
        executeJson(
            "/api/cli/sessions/${encodeSegment(sessionId)}",
            "DELETE",
            clazz = SimpleMessageResponse::class.java
        )

    suspend fun getCliSessionDetail(sessionId: String): Result<CliSessionDetailResponse> =
        executeJson(
            "/api/cli/sessions/${encodeSegment(sessionId)}/detail",
            "GET",
            clazz = CliSessionDetailResponse::class.java
        )

    suspend fun sendCliPrompt(
        sessionId: String,
        prompt: String,
        images: List<Pair<String, ByteArray>> = emptyList()
    ): Result<JsonObject> {
        val path = "/api/cli/sessions/${encodeSegment(sessionId)}/send"
        if (images.isNotEmpty()) {
            val mp = MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart("prompt", prompt)
            for ((fname, bytes) in images) {
                mp.addFormDataPart("images", fname, bytes.toRequestBody("image/jpeg".toMediaTypeOrNull()))
            }
            return executeJson(path, "POST", multipartBody = mp.build(), clazz = JsonObject::class.java)
        }
        return executeJson(path, "POST", mapOf("prompt" to prompt), clazz = JsonObject::class.java)
    }

    suspend fun interruptCliSession(sessionId: String): Result<SimpleMessageResponse> =
        executeJson(
            "/api/cli/sessions/${encodeSegment(sessionId)}/interrupt",
            "POST",
            emptyMap<String, Any>(),
            clazz = SimpleMessageResponse::class.java
        )

    suspend fun respondCliInteraction(
        requestId: String,
        decision: String? = null,
        freeText: String? = null
    ): Result<SimpleMessageResponse> {
        val payload = mutableMapOf<String, Any>()
        if (!decision.isNullOrBlank()) payload["decision"] = decision
        if (!freeText.isNullOrBlank()) payload["free_text"] = freeText
        return executeJson(
            "/api/cli/interactions/${encodeSegment(requestId)}/respond",
            "POST",
            payload,
            clazz = SimpleMessageResponse::class.java
        )
    }

    suspend fun browseCliDirs(path: String = ""): Result<CliDirBrowseResponse> {
        val qs = if (path.isNotBlank()) "?path=${encodeParam(path)}" else ""
        return executeJson("/api/cli/fs/browse$qs", "GET", clazz = CliDirBrowseResponse::class.java)
    }

    // ==================== Config Center ====================

    suspend fun getYamlFiles(): Result<YamlFilesResponse> =
        executeJson("/api/files", "GET", clazz = YamlFilesResponse::class.java)

    suspend fun loadYamlFile(fileName: String): Result<YamlLoadResponse> =
        executeJson("/api/load/${encodeSegment(fileName)}", "GET", clazz = YamlLoadResponse::class.java)

    suspend fun saveYamlFile(fileName: String, data: JsonObject): Result<SimpleMessageResponse> =
        executeJson(
            "/api/save/${encodeSegment(fileName)}",
            "POST",
            mapOf("data" to data),
            clazz = SimpleMessageResponse::class.java
        )

    suspend fun getYamlRaw(fileName: String): Result<YamlRawResponse> =
        executeJson("/api/yaml_raw/${encodeSegment(fileName)}", "GET", clazz = YamlRawResponse::class.java)

    suspend fun saveYamlRaw(fileName: String, content: String): Result<SimpleMessageResponse> =
        executeJson(
            "/api/yaml_raw/${encodeSegment(fileName)}",
            "POST",
            mapOf("content" to content),
            clazz = SimpleMessageResponse::class.java
        )

    suspend fun searchYamlFull(query: String): Result<YamlSearchResponse> =
        executeJson(
            "/api/search_yaml_full",
            "POST",
            mapOf("search" to query),
            clazz = YamlSearchResponse::class.java
        )

    suspend fun exportYamlZip(): Result<SimpleMessageResponse> =
        executeJson("/api/tools/export_yaml", "GET", clazz = SimpleMessageResponse::class.java)

    suspend fun importYamlZip(fileName: String): Result<SimpleMessageResponse> =
        executeJson(
            "/api/tools/import_yaml",
            "POST",
            mapOf("file" to fileName),
            clazz = SimpleMessageResponse::class.java
        )

    // ==================== Functions & Skills ====================

    suspend fun getFunctionList(): Result<FunctionsListResponse> =
        executeJson("/api/functions/list", "GET", clazz = FunctionsListResponse::class.java)

    suspend fun saveDisabledFunctions(disabled: List<String>): Result<SimpleMessageResponse> =
        executeJson(
            "/api/functions/save",
            "POST",
            mapOf("disabled" to disabled),
            clazz = SimpleMessageResponse::class.java
        )

    suspend fun getSkillList(): Result<SkillsListResponse> =
        executeJson("/api/skills/list", "GET", clazz = SkillsListResponse::class.java)

    suspend fun saveDisabledSkills(disabled: List<String>): Result<SimpleMessageResponse> =
        executeJson(
            "/api/skills/save",
            "POST",
            mapOf("disabled" to disabled),
            clazz = SimpleMessageResponse::class.java
        )

    // ==================== Mface Workshop ====================

    suspend fun getMfaceList(): Result<MfaceListResponse> =
        executeJson("/api/mface/list", "GET", clazz = MfaceListResponse::class.java)

    suspend fun batchUploadMface(
        files: List<Triple<String, ByteArray, String>>,
        wrapBrackets: Boolean = true,
        dedupe: Boolean = true,
        prefix: String = ""
    ): Result<SimpleMessageResponse> {
        val mp = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("wrap_brackets", wrapBrackets.toString())
            .addFormDataPart("dedupe", dedupe.toString())
        if (prefix.isNotBlank()) mp.addFormDataPart("prefix", prefix.trim())
        for ((name, bytes, mime) in files) {
            mp.addFormDataPart("files", name, bytes.toRequestBody(mime.toMediaTypeOrNull()))
        }
        return executeJson("/api/mface/batch_upload", "POST", multipartBody = mp.build(), clazz = SimpleMessageResponse::class.java)
    }

    suspend fun renameMface(oldName: String, newName: String, wrapBrackets: Boolean = true): Result<SimpleMessageResponse> =
        executeJson(
            "/api/mface/rename",
            "POST",
            mapOf("old_name" to oldName, "new_name" to newName, "wrap_brackets" to wrapBrackets),
            clazz = SimpleMessageResponse::class.java
        )

    suspend fun batchDeleteMface(names: List<String>): Result<SimpleMessageResponse> =
        executeJson(
            "/api/mface/batch_delete",
            "POST",
            mapOf("names" to names),
            clazz = SimpleMessageResponse::class.java
        )

    // ==================== Sandbox ====================

    suspend fun sendSandbox(
        mode: String,
        text: String,
        userId: Long,
        groupId: Long,
        nickname: String,
        role: String,
        atBot: Boolean
    ): Result<SandboxResponse> =
        executeJson(
            "/api/sandbox/send",
            "POST",
            mapOf(
                "mode" to mode,
                "text" to text,
                "user_id" to userId,
                "group_id" to groupId,
                "nickname" to nickname,
                "role" to role,
                "at_bot" to atBot
            ),
            clazz = SandboxResponse::class.java
        )

    // ==================== Logs Archive ====================

    suspend fun getLogFiles(): Result<LogFilesResponse> =
        executeJson("/api/diagnosis", "GET", clazz = LogFilesResponse::class.java)

    suspend fun getLogFileContent(file: String): Result<String> =
        executeJson("/api/diagnosis", "POST", mapOf("file" to file), clazz = String::class.java)

    // ==================== Databases ====================

    suspend fun getDbOverview(refresh: Boolean = false): Result<DbOverviewResponse> =
        executeJson(
            if (refresh) "/api/db/overview?refresh=1" else "/api/db/overview",
            "GET",
            clazz = DbOverviewResponse::class.java
        )

    suspend fun getDbTables(db: String): Result<DbTablesResponse> =
        executeJson("/api/db/tables?db=${encodeParam(db)}", "GET", clazz = DbTablesResponse::class.java)

    suspend fun getDbRows(
        db: String,
        table: String,
        page: Int = 1,
        pageSize: Int = 25,
        search: String = ""
    ): Result<DbRowsResponse> {
        val params = mutableListOf(
            "db=${encodeParam(db)}",
            "table=${encodeParam(table)}",
            "page=$page",
            "pageSize=$pageSize"
        )
        if (search.isNotBlank()) params += "search=${encodeParam(search)}"
        return executeJson(
            "/api/db/rows?${params.joinToString("&")}",
            "GET",
            clazz = DbRowsResponse::class.java
        )
    }

    suspend fun insertDbRow(db: String, table: String, values: Map<String, Any?>): Result<SimpleMessageResponse> =
        executeJson(
            "/api/db/row/insert",
            "POST",
            mapOf("db" to db, "table" to table, "values" to values),
            clazz = SimpleMessageResponse::class.java
        )

    suspend fun updateDbRow(
        db: String,
        table: String,
        rowid: Long?,
        pk: Map<String, Any?>?,
        values: Map<String, Any?>
    ): Result<SimpleMessageResponse> {
        val payload = mutableMapOf<String, Any>("db" to db, "table" to table, "values" to values)
        if (rowid != null) payload["rowid"] = rowid
        if (!pk.isNullOrEmpty()) payload["pk"] = pk
        return executeJson("/api/db/row/update", "POST", payload, clazz = SimpleMessageResponse::class.java)
    }

    suspend fun deleteDbRows(
        db: String,
        table: String,
        rowids: List<Long>? = null,
        pk: Map<String, Any?>? = null
    ): Result<SimpleMessageResponse> {
        val payload = mutableMapOf<String, Any>("db" to db, "table" to table)
        if (!rowids.isNullOrEmpty()) payload["rowids"] = rowids
        if (!pk.isNullOrEmpty()) payload["pk"] = pk
        return executeJson("/api/db/row/delete", "POST", payload, clazz = SimpleMessageResponse::class.java)
    }

    suspend fun runDbQuery(db: String, sql: String, allowWrite: Boolean = false): Result<DbSqlResult> =
        executeJson(
            "/api/db/query",
            "POST",
            mapOf("db" to db, "sql" to sql, "allow_write" to allowWrite),
            clazz = DbSqlResult::class.java
        )

    suspend fun vacuumDb(db: String): Result<SimpleMessageResponse> =
        executeJson("/api/db/vacuum", "POST", mapOf("db" to db), clazz = SimpleMessageResponse::class.java)

    // ==================== Users ====================

    suspend fun getCoreUserList(
        page: Int = 1,
        pageSize: Int = 20,
        query: String = "",
        sortBy: String = "permission",
        sortOrder: String = "desc"
    ): Result<CoreUserListResponse> {
        val params = mutableListOf(
            "current=$page",
            "pageSize=$pageSize",
            "sortBy=${encodeParam(sortBy)}",
            "sortOrder=${encodeParam(sortOrder)}"
        )
        if (query.isNotBlank()) params += "q=${encodeParam(query)}"
        return executeJson(
            "/api/usermgr/core_list?${params.joinToString("&")}",
            "GET",
            clazz = CoreUserListResponse::class.java
        )
    }

    suspend fun getUserProfileDetail(userId: Long): Result<UserProfileDetailResponse> =
        executeJson(
            "/api/usermgr/profile_detail?user_id=$userId",
            "GET",
            clazz = UserProfileDetailResponse::class.java
        )

    suspend fun saveUserImpression(userId: Long, content: String): Result<SimpleMessageResponse> =
        executeJson(
            "/api/usermgr/impression/save",
            "POST",
            mapOf("user_id" to userId, "content" to content),
            clazz = SimpleMessageResponse::class.java
        )

    suspend fun saveUserSlot(userId: Long, slotId: Int, category: String, content: String): Result<SimpleMessageResponse> =
        executeJson(
            "/api/usermgr/slot/save",
            "POST",
            mapOf("user_id" to userId, "slot_id" to slotId, "category" to category, "content" to content),
            clazz = SimpleMessageResponse::class.java
        )

    suspend fun deleteUserSlot(userId: Long, slotId: Int): Result<SimpleMessageResponse> =
        executeJson(
            "/api/usermgr/slot/delete",
            "POST",
            mapOf("user_id" to userId, "slot_id" to slotId),
            clazz = SimpleMessageResponse::class.java
        )

    suspend fun deleteUserRagFact(id: Long): Result<SimpleMessageResponse> =
        executeJson(
            "/api/usermgr/rag_fact/delete",
            "POST",
            mapOf("id" to id),
            clazz = SimpleMessageResponse::class.java
        )

    suspend fun modUserPermission(userId: Long, permission: Int): Result<SimpleMessageResponse> =
        executeJson(
            "/api/usermgr/modUser",
            "POST",
            mapOf("user_id" to userId, "permission" to permission),
            clazz = SimpleMessageResponse::class.java
        )

    // ==================== Schedules ====================

    suspend fun getSchedules(): Result<SchedulesResponse> =
        executeJson("/api/schedules/list", "GET", clazz = SchedulesResponse::class.java)

    suspend fun updateStaticSchedule(
        name: String,
        enable: Boolean,
        time: String? = null,
        text: String? = null
    ): Result<SimpleMessageResponse> {
        val payload = mutableMapOf<String, Any>("name" to name, "enable" to enable)
        if (time != null) payload["time"] = time
        if (text != null) payload["text"] = text
        return executeJson("/api/schedules/static/update", "POST", payload, clazz = SimpleMessageResponse::class.java)
    }

    suspend fun createDynamicSchedule(payload: Map<String, Any>): Result<SimpleMessageResponse> =
        executeJson("/api/schedules/dynamic/create", "POST", payload, clazz = SimpleMessageResponse::class.java)

    suspend fun toggleDynamicSchedule(taskId: String, active: Boolean): Result<SimpleMessageResponse> =
        executeJson(
            "/api/schedules/dynamic/toggle",
            "POST",
            mapOf("task_id" to taskId, "active" to active),
            clazz = SimpleMessageResponse::class.java
        )

    suspend fun deleteDynamicSchedule(taskId: String): Result<SimpleMessageResponse> =
        executeJson(
            "/api/schedules/dynamic/delete",
            "POST",
            mapOf("task_id" to taskId),
            clazz = SimpleMessageResponse::class.java
        )

    suspend fun batchDeleteDynamicSchedules(preset: String): Result<SimpleMessageResponse> =
        executeJson(
            "/api/schedules/dynamic/batch_delete",
            "POST",
            mapOf("preset" to preset),
            clazz = SimpleMessageResponse::class.java
        )

    // ==================== QZone ====================

    suspend fun getQZoneOverview(): Result<QZoneOverviewResponse> =
        executeJson("/api/qzone/overview", "GET", clazz = QZoneOverviewResponse::class.java)

    suspend fun saveQZoneConfig(patch: JsonObject): Result<SimpleMessageResponse> =
        executeJson("/api/qzone/config", "POST", patch, clazz = SimpleMessageResponse::class.java)

    suspend fun publishQZone(content: String): Result<SimpleMessageResponse> =
        executeJson(
            "/api/qzone/publish",
            "POST",
            mapOf("content" to content),
            clazz = SimpleMessageResponse::class.java
        )

    // ==================== System Ops ====================

    suspend fun getOpsStatus(): Result<OpsStatusResponse> =
        executeJson("/api/ops/status", "GET", clazz = OpsStatusResponse::class.java)

    suspend fun reloadPlugins(): Result<SimpleMessageResponse> =
        executeJson("/api/ops/reload_plugins", "POST", emptyMap<String, Any>(), clazz = SimpleMessageResponse::class.java)

    suspend fun restartBackend(): Result<SimpleMessageResponse> =
        executeJson("/api/ops/restart", "POST", emptyMap<String, Any>(), clazz = SimpleMessageResponse::class.java)

    suspend fun runGitUpdate(sourceIdx: Int, autoRestart: Boolean): Result<SimpleMessageResponse> =
        executeJson(
            "/api/ops/update",
            "POST",
            mapOf("source_idx" to sourceIdx, "auto_restart" to autoRestart),
            clazz = SimpleMessageResponse::class.java
        )

    suspend fun getUpdateStatus(): Result<OpsUpdateState> =
        executeJson("/api/ops/update/status", "GET", clazz = OpsUpdateState::class.java)
}
