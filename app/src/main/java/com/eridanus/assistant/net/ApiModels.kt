package com.eridanus.assistant.net

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.annotations.SerializedName

class ApiException(
    val statusCode: Int,
    override val message: String,
    val errorCode: String? = null
) : Exception(message)

// ==================== Auth & Profile ====================

data class LoginResponse(
    val message: String? = null,
    @SerializedName("auth_token") val authToken: String? = null,
    @SerializedName("must_change_password") val mustChangePassword: Boolean = false,
    val error: String? = null
)

data class ProfileResponse(
    val account: String? = null,
    @SerializedName("must_change_password") val mustChangePassword: Boolean = false,
    @SerializedName("is_default_account") val isDefaultAccount: Boolean = false,
    val error: String? = null
)

data class SimpleMessageResponse(
    val message: String? = null,
    val status: String? = null,
    val ok: Boolean? = null,
    val error: String? = null,
    val file: String? = null
)

// ==================== Android Companion ====================

data class AndroidStatusResponse(
    val status: String = "",
    @SerializedName("bot_connected") val botConnected: Boolean = false,
    @SerializedName("default_qq_id") val defaultQqId: Long = 0L,
    @SerializedName("active_clients") val activeClients: Int = 0,
    val message: String? = null
)

data class AskResponse(
    val status: String = "",
    val reply: String? = null,
    val images: List<String>? = null,
    @SerializedName("msg_id") val msgId: Long? = null,
    val message: String? = null,
    @SerializedName("user_id") val userId: Long? = null
)

data class AndroidHistoryResponse(
    val status: String = "",
    val messages: List<AndroidHistoryItem>? = null
)

data class AndroidHistoryItem(
    val id: Long = 0L,
    @SerializedName("raw_msg_id") val rawMsgId: Long? = null,
    val text: String = "",
    val images: List<String>? = null,
    @SerializedName("is_user") val isUser: Boolean = false,
    val time: Long = 0L
)

// ==================== Dashboard, Protocol & Telemetry ====================

data class ProtocolInfo(
    val connected: Boolean = false,
    @SerializedName("protocol_type") val protocolType: String = "",
    @SerializedName("protocol_label") val protocolLabel: String = "",
    @SerializedName("impl_name") val implName: String = "",
    @SerializedName("impl_version") val implVersion: String = "",
    @SerializedName("transport_mode") val transportMode: String = "",
    val uin: String = "",
    val nickname: String = "",
    @SerializedName("group_count") val groupCount: Int = 0,
    @SerializedName("friend_count") val friendCount: Int = 0,
    @SerializedName("connected_seconds") val connectedSeconds: Long = 0L,
    @SerializedName("connected_at") val connectedAt: Double? = null,
    @SerializedName("rtt_ms") val rttMs: Double? = null
)

data class HourlyStat(
    val hour: String = "",
    val received: Int = 0,
    val sent: Int = 0,
    @SerializedName("func_calls") val funcCalls: Int = 0,
    @SerializedName("token_prompt") val tokenPrompt: Long = 0L,
    @SerializedName("token_completion") val tokenCompletion: Long = 0L,
    @SerializedName("token_total") val tokenTotal: Long = 0L
)

data class SystemMetrics(
    @SerializedName("cpu_percent") val cpuPercent: Double = 0.0,
    @SerializedName("memory_percent") val memoryPercent: Double = 0.0,
    @SerializedName("memory_used") val memoryUsed: Long = 0L,
    @SerializedName("memory_total") val memoryTotal: Long = 0L,
    @SerializedName("disk_percent") val diskPercent: Double = 0.0,
    @SerializedName("disk_used") val diskUsed: Long = 0L,
    @SerializedName("disk_total") val diskTotal: Long = 0L
)

data class TokenUsageSummary(
    @SerializedName("prompt_tokens") val promptTokens: Long = 0L,
    @SerializedName("completion_tokens") val completionTokens: Long = 0L,
    @SerializedName("total_tokens") val totalTokens: Long = 0L,
    @SerializedName("today_prompt") val todayPrompt: Long = 0L,
    @SerializedName("today_completion") val todayCompletion: Long = 0L,
    @SerializedName("today_total") val todayTotal: Long = 0L,
    @SerializedName("api_tokens") val apiTokens: Long = 0L,
    @SerializedName("estimated_tokens") val estimatedTokens: Long = 0L
)

data class TelemetryResponse(
    @SerializedName("today_received") val todayReceived: Long = 0L,
    @SerializedName("today_sent") val todaySent: Long = 0L,
    @SerializedName("today_func_calls") val todayFuncCalls: Long = 0L,
    @SerializedName("loaded_plugins_count") val loadedPluginsCount: Int = 0,
    @SerializedName("total_tokens") val totalTokens: Long = 0L,
    @SerializedName("legacy_tokens") val legacyTokens: Long = 0L,
    @SerializedName("token_usage") val tokenUsage: TokenUsageSummary? = null,
    val system: SystemMetrics? = null,
    val hourly: List<HourlyStat>? = null
)

// ==================== Models ====================

data class ModelEntry(
    val id: String = "",
    @SerializedName("display_name") val displayName: String? = null,
    @SerializedName("owned_by") val ownedBy: String? = null
)

data class ModelsListResponse(
    @SerializedName("active_provider") val activeProvider: String = "openai",
    @SerializedName("main_model") val mainModel: String = "",
    @SerializedName("trigger_model") val triggerModel: String = "",
    @SerializedName("trigger_enabled") val triggerEnabled: Boolean = false,
    @SerializedName("base_host") val baseHost: String = "",
    @SerializedName("fetched_at") val fetchedAt: String = "",
    val models: List<ModelEntry> = emptyList(),
    val error: String? = null
)

// ==================== Personas ====================

data class PersonaItem(
    val filename: String = "",
    val kind: String = "text",
    val size: Long = 0L,
    val preview: String = "",
    val name: String? = null,
    @SerializedName("preview_url") val previewUrl: String? = null
)

data class PersonasListResponse(
    @SerializedName("active_file") val activeFile: String = "",
    val items: List<PersonaItem> = emptyList()
)

data class PersonaContentResponse(
    val filename: String = "",
    val content: String = "",
    val editable: Boolean = true,
    val error: String? = null
)

// ==================== WebQQ ====================

data class WebQQPeer(
    @SerializedName("peer_type") val peerType: String = "group",
    @SerializedName("peer_id") val peerId: String = "",
    val name: String = "",
    @SerializedName("member_count") val memberCount: Int = 0,
    val avatar: String? = null,
    @SerializedName("last_message") val lastMessage: String = "",
    @SerializedName("last_sender") val lastSender: String = "",
    @SerializedName("last_timestamp") val lastTimestamp: Long = 0L,
    val unread: Int = 0
)

data class WebQQConversationsResponse(
    val groups: List<WebQQPeer> = emptyList(),
    val friends: List<WebQQPeer> = emptyList()
)

data class WebQQSegment(
    val type: String = "text",
    val data: JsonObject? = null
)

data class WebQQMessage(
    val id: String = "",
    @SerializedName("message_id") val messageId: String = "",
    @SerializedName("peer_type") val peerType: String = "",
    @SerializedName("peer_id") val peerId: String = "",
    @SerializedName("sender_id") val senderId: String = "",
    @SerializedName("sender_name") val senderName: String = "",
    @SerializedName("sender_role") val senderRole: String = "",
    @SerializedName("is_self") val isSelf: Boolean = false,
    val recalled: Boolean = false,
    @SerializedName("raw_text") val rawText: String = "",
    val segments: List<WebQQSegment>? = null,
    val timestamp: Long = 0L
)

data class WebQQMessagesResponse(
    val messages: List<WebQQMessage> = emptyList()
)

data class WebQQGroupMember(
    @SerializedName("user_id") val userId: String = "",
    val nickname: String = "",
    val card: String = "",
    val role: String = ""
)

data class WebQQGroupDetailResponse(
    val members: List<WebQQGroupMember> = emptyList(),
    val announcements: List<JsonObject> = emptyList()
)

// ==================== CLI Workbench ====================

data class CliBackendInfo(
    val available: Boolean = false,
    val version: String = "",
    @SerializedName("default_model") val defaultModel: String = ""
)

data class CliStatusResponse(
    @SerializedName("default_cwd") val defaultCwd: String = "",
    @SerializedName("default_mode") val defaultMode: String = "full-auto",
    @SerializedName("default_reasoning_effort") val defaultReasoningEffort: String = "",
    val codex: CliBackendInfo? = null,
    val claude: CliBackendInfo? = null
)

data class CliSessionSummary(
    @SerializedName("session_id") val sessionId: String = "",
    val provider: String = "codex",
    val title: String = "",
    val cwd: String = "",
    val mode: String = "full-auto",
    val model: String = "",
    @SerializedName("reasoning_effort") val reasoningEffort: String = "",
    @SerializedName("is_running") val isRunning: Boolean = false,
    @SerializedName("pending_count") val pendingCount: Int = 0,
    @SerializedName("updated_at") val updatedAt: Double = 0.0
)

data class CliSessionsResponse(
    val sessions: List<CliSessionSummary> = emptyList()
)

data class CliCommandRecord(
    val command: String = "",
    @SerializedName("exit_code") val exitCode: Int? = null,
    val status: String = "",
    val output: String = ""
)

data class CliFileChange(
    val path: String = "",
    val kind: String = "update",
    val diff: String = ""
)

data class CliMessageItem(
    val id: Long = 0L,
    val role: String = "assistant",
    val content: String = "",
    val reasoning: String = "",
    val commands: List<CliCommandRecord>? = null,
    val files: List<CliFileChange>? = null,
    val status: String = "",
    @SerializedName("duration_sec") val durationSec: Double = 0.0,
    val timestamp: Double = 0.0
)

data class CliInteractionOption(
    val index: Int = 0,
    val label: String = "",
    val description: String = ""
)

data class CliInteractionQuestion(
    val id: String = "",
    val header: String = "",
    val question: String = "",
    val options: List<CliInteractionOption> = emptyList()
)

data class CliPendingInteraction(
    @SerializedName("request_id") val requestId: String = "",
    @SerializedName("session_id") val sessionId: String = "",
    val provider: String = "codex",
    val kind: String = "command_approval",
    val title: String = "",
    val summary: String = "",
    val command: String = "",
    val questions: List<CliInteractionQuestion> = emptyList()
)

data class CliActiveRun(
    val phase: String = "",
    @SerializedName("current_action") val currentAction: String = "",
    @SerializedName("streaming_text") val streamingText: String = "",
    @SerializedName("streaming_reasoning") val streamingReasoning: String = "",
    val commands: List<CliCommandRecord> = emptyList(),
    @SerializedName("files_changed") val filesChanged: List<CliFileChange> = emptyList(),
    @SerializedName("retry_warning") val retryWarning: String = "",
    @SerializedName("elapsed_sec") val elapsedSec: Double = 0.0
)

data class CliSessionDetailResponse(
    val session: CliSessionSummary? = null,
    val messages: List<CliMessageItem> = emptyList(),
    @SerializedName("pending_interactions") val pendingInteractions: List<CliPendingInteraction> = emptyList(),
    @SerializedName("active_run") val activeRun: CliActiveRun? = null,
    @SerializedName("latest_diff") val latestDiff: String = ""
)

data class CliDirEntry(
    val name: String = "",
    val path: String = ""
)

data class CliDirBrowseResponse(
    val path: String = "",
    val parent: String = "",
    val entries: List<CliDirEntry> = emptyList()
)

// ==================== Config Center ====================

data class YamlFilesResponse(
    val files: List<String> = emptyList(),
    val error: String? = null
)

data class YamlLoadResponse(
    val data: JsonObject? = null,
    val comments: Map<String, String>? = null,
    val order: Map<String, List<String>>? = null,
    val error: String? = null
)

data class YamlRawResponse(
    val filename: String = "",
    val content: String = "",
    val error: String? = null
)

data class YamlSearchHit(
    val file: String = "",
    val path: String = "",
    val key: String = "",
    val value: String = "",
    val comment: String = ""
)

data class YamlSearchResponse(
    val results: List<YamlSearchHit> = emptyList()
)

// ==================== Functions & Skills ====================

data class FunctionItem(
    val name: String = "",
    val description: String = "",
    val enabled: Boolean = true
)

data class FunctionPluginGroup(
    val plugin: String = "",
    val description: String = "",
    val functions: List<FunctionItem> = emptyList()
)

data class FunctionsListResponse(
    val plugins: List<FunctionPluginGroup> = emptyList()
)

data class SkillItem(
    val name: String = "",
    val description: String = "",
    val enabled: Boolean = true
)

data class SkillsListResponse(
    val skills: List<SkillItem> = emptyList()
)

// ==================== Mface Workshop ====================

data class MfaceItem(
    val filename: String = "",
    val label: String = "",
    val url: String = "",
    val size: Long = 0L
)

data class MfaceListResponse(
    val items: List<MfaceItem> = emptyList()
)

// ==================== Sandbox ====================

data class SandboxResponse(
    @SerializedName("latency_ms") val latencyMs: Long = 0L,
    @SerializedName("timed_out") val timedOut: Boolean = false,
    val replies: List<JsonElement> = emptyList(),
    val event: JsonElement? = null,
    val error: String? = null
)

// ==================== Logs ====================

data class LogEntry(
    val id: Long = 0L,
    val timestamp: String = "",
    val time: String = "",
    val level: String = "INFO",
    val module: String = "",
    val category: String = "",
    val message: String = ""
)

data class RecentLogsResponse(
    val logs: List<LogEntry> = emptyList()
)

data class LogFilesResponse(
    val files: List<String> = emptyList(),
    val error: String? = null
)

// ==================== Databases ====================

data class DbFileSummary(
    val name: String = "",
    val label: String = "",
    @SerializedName("size_bytes") val sizeBytes: Long = 0L,
    @SerializedName("table_count") val tableCount: Int = 0,
    @SerializedName("total_rows") val totalRows: Long = 0L
)

data class DbOverviewResponse(
    @SerializedName("total_dbs") val totalDbs: Int = 0,
    @SerializedName("total_size_bytes") val totalSizeBytes: Long = 0L,
    @SerializedName("total_rows") val totalRows: Long = 0L,
    val databases: List<DbFileSummary> = emptyList()
)

data class DbTableInfo(
    val name: String = "",
    @SerializedName("row_count") val rowCount: Long = 0L
)

data class DbTablesResponse(
    val tables: List<DbTableInfo> = emptyList()
)

data class DbColumnInfo(
    val name: String = "",
    val type: String = "",
    val pk: Int = 0
)

data class DbRowsResponse(
    val columns: List<DbColumnInfo> = emptyList(),
    val rows: List<JsonObject> = emptyList(),
    val total: Long = 0L,
    val page: Int = 1,
    @SerializedName("page_size") val pageSize: Int = 25
)

data class DbSqlResult(
    val columns: List<String> = emptyList(),
    val rows: List<List<JsonElement>> = emptyList(),
    @SerializedName("row_count") val rowCount: Int = 0,
    @SerializedName("affected_rows") val affectedRows: Int = 0,
    val message: String? = null,
    val error: String? = null
)

// ==================== Users ====================

data class CoreUserItem(
    @SerializedName("user_id") val userId: Long = 0L,
    val nickname: String = "",
    val permission: Int = 0,
    val speeches: Long = 0L,
    @SerializedName("token_total") val tokenTotal: Long = 0L,
    @SerializedName("has_impression") val hasImpression: Boolean = false,
    @SerializedName("slot_count") val slotCount: Int = 0,
    @SerializedName("rag_count") val ragCount: Int = 0
)

data class CoreUserListResponse(
    val data: List<CoreUserItem> = emptyList(),
    val total: Int = 0
)

data class UserMemorySlot(
    @SerializedName("slot_id") val slotId: Int = 0,
    val category: String = "",
    val content: String = ""
)

data class UserRagFact(
    val id: Long = 0L,
    val fact: String = "",
    val content: String = "",
    val scope: String = "",
    @SerializedName("created_at") val createdAt: Long = 0L
)

data class UserImpressionInfo(
    val content: String = "",
    @SerializedName("updated_at") val updatedAt: Long = 0L
)

data class UserProfileDetailResponse(
    val basic: JsonObject? = null,
    val impression: UserImpressionInfo? = null,
    val slots: List<UserMemorySlot> = emptyList(),
    @SerializedName("rag_facts") val ragFacts: List<UserRagFact> = emptyList()
)

// ==================== Schedules ====================

data class StaticScheduleItem(
    val name: String = "",
    val label: String = "",
    val enable: Boolean = false,
    val time: String = "",
    val text: String = ""
)

data class DynamicScheduleItem(
    @SerializedName("task_id") val taskId: String = "",
    val description: String = "",
    val status: String = "active",
    @SerializedName("target_type") val targetType: String = "group",
    @SerializedName("target_id") val targetId: String = "",
    @SerializedName("time_str") val timeStr: String = "",
    @SerializedName("recur_type") val recurType: String = "once",
    @SerializedName("next_run") val nextRun: String = "",
    @SerializedName("action_payload") val actionPayload: String = ""
)

data class SchedulesResponse(
    @SerializedName("static_tasks") val staticTasks: List<StaticScheduleItem> = emptyList(),
    @SerializedName("dynamic_tasks") val dynamicTasks: List<DynamicScheduleItem> = emptyList()
)

// ==================== QZone ====================

data class QZoneCookieInfo(
    val exists: Boolean = false,
    @SerializedName("has_p_skey") val hasPSkey: Boolean = false,
    @SerializedName("updated_at") val updatedAt: String = "",
    @SerializedName("uin_hint") val uinHint: String = ""
)

data class QZoneOverviewResponse(
    val cookie: QZoneCookieInfo? = null,
    val config: JsonObject? = null,
    val posts: List<JsonObject> = emptyList(),
    @SerializedName("replied_comments_count") val repliedCommentsCount: Int = 0
)

// ==================== System Ops ====================

data class OpsGitInfo(
    val branch: String = "",
    val commit: String = "",
    val subject: String = ""
)

data class OpsUpdateState(
    val running: Boolean = false,
    val status: String = "",
    val logs: List<String> = emptyList()
)

data class OpsStatusResponse(
    val pid: Long = 0L,
    @SerializedName("python_version") val pythonVersion: String = "",
    val git: OpsGitInfo? = null,
    val sources: List<String> = emptyList(),
    @SerializedName("loaded_plugins") val loadedPlugins: List<String> = emptyList(),
    @SerializedName("update_state") val updateState: OpsUpdateState? = null
)

// ==================== File Upload Helper ====================

data class UploadedFileInfo(
    val name: String = "",
    val path: String = "",
    val url: String = ""
)

data class UploadChatFileResponse(
    val files: List<UploadedFileInfo> = emptyList(),
    val error: String? = null
)
