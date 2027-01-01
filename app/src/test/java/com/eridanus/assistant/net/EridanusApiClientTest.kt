package com.eridanus.assistant.net

import com.eridanus.assistant.crypto.Sha3
import com.google.gson.JsonObject
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class EridanusApiClientTest {

    private lateinit var server: MockWebServer
    private lateinit var client: EridanusApiClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val baseUrl = server.url("/").toString().trimEnd('/')
        client = EridanusApiClient(serverBaseUrl = baseUrl, allowInsecureSsl = false)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun loginHashesPasswordWithSha3AndPersistsSessionToken() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"auth_token":"tok_abc123","message":"ok","must_change_password":true}""")
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"account":"eridanus","must_change_password":true,"is_default_account":true}""")
        )

        val loginRes = client.login("eridanus", "eridanus")
        assertTrue(loginRes.isSuccess)
        val loginBody = loginRes.getOrThrow()
        assertEquals("tok_abc123", loginBody.authToken)
        assertTrue(loginBody.mustChangePassword)
        assertEquals("tok_abc123", client.activeToken())

        val req1 = server.takeRequest()
        assertEquals("/api/login", req1.path)
        assertEquals("POST", req1.method)
        assertTrue(req1.body.readUtf8().contains(Sha3.sha3_256("eridanus")))

        val profileRes = client.getProfile()
        assertTrue(profileRes.isSuccess)
        assertEquals("eridanus", profileRes.getOrThrow().account)
        assertTrue(profileRes.getOrThrow().isDefaultAccount)

        val req2 = server.takeRequest()
        assertEquals("/api/profile", req2.path)
        assertEquals("Bearer tok_abc123", req2.getHeader("Authorization"))
        assertEquals("tok_abc123", req2.getHeader("X-Auth-Token"))
    }

    @Test
    fun error428DefaultCredentialsBlockedThrowsTypedApiException() = runTest {
        client.updateConfig(client.getServerBaseUrl(), newSessionToken = "tok_default")
        server.enqueue(
            MockResponse()
                .setResponseCode(428)
                .setBody("""{"error":"请先修改默认账号密码","code":"DEFAULT_CREDENTIALS_BLOCKED"}""")
        )

        val res = client.getWebQQConversations()
        assertTrue(res.isFailure)
        val err = res.exceptionOrNull()
        assertTrue(err is ApiException)
        val apiErr = err as ApiException
        assertEquals(428, apiErr.statusCode)
        assertEquals("DEFAULT_CREDENTIALS_BLOCKED", apiErr.errorCode)
        assertTrue(apiErr.message.contains("修改默认"))
    }

    @Test
    fun error401UnauthorizedReturnsApiException() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(401)
                .setBody("""{"error":"Unauthorized"}""")
        )

        val res = client.getTelemetry()
        assertTrue(res.isFailure)
        val apiErr = res.exceptionOrNull() as ApiException
        assertEquals(401, apiErr.statusCode)
    }

    @Test
    fun urlNormalizationAndMediaResolutionWork() {
        client.updateConfig("http://10.0.0.5:5007/", newSessionToken = "sec_tok")
        assertEquals(
            "http://10.0.0.5:5007/api/logs/stream?auth_token=sec_tok",
            client.buildAuthUrl("/api/logs/stream")
        )
        assertEquals(
            "http://10.0.0.5:5007/api/chat/file?path=data%2Fimg.png&auth_token=sec_tok",
            client.resolveMediaUrl("data/img.png")
        )
        assertEquals("https://cdn.example.com/a.jpg", client.resolveMediaUrl("https://cdn.example.com/a.jpg"))
        assertEquals("data:image/png;base64,AAAA", client.resolveMediaUrl("base64://AAAA"))
    }

    @Test
    fun androidCompanionEndpointsWorkEndToEnd() = runTest {
        client.updateConfig(client.getServerBaseUrl(), newSessionToken = "sess_1")
        server.enqueue(MockResponse().setBody("""{"status":"ok","bot_connected":true,"default_qq_id":88888,"active_clients":1}"""))
        server.enqueue(MockResponse().setBody("""{"status":"ok","messages":[{"id":101,"is_user":false,"text":"你好||世界","images":["/api/chat/media/a.png"],"time":1700000000}]}"""))
        server.enqueue(MockResponse().setBody("""{"status":"ok","reply":"收到啦","images":[]}"""))

        val status = client.checkStatus().getOrThrow()
        assertTrue(status.botConnected)
        assertEquals(88888L, status.defaultQqId)
        assertEquals(1, status.activeClients)

        val hist = client.getChatHistory(limit = 30, sinceId = 100L).getOrThrow()
        assertEquals(1, hist.size)
        assertEquals(101L, hist[0].id)
        assertFalse(hist[0].isUser)
        assertEquals("你好||世界", hist[0].text)

        val ask = client.askAssistant(prompt = "测试", bindQqId = 88888L).getOrThrow()
        assertEquals("收到啦", ask.reply)

        assertEquals("/api/android/status", server.takeRequest().path)
        assertEquals("/api/android/history?since_id=100&limit=30&chat_mode=private", server.takeRequest().path)
        val askReq = server.takeRequest()
        assertEquals("/api/android/ask", askReq.path)
        val askBody = askReq.body.readUtf8()
        assertTrue(askBody.contains("88888"))
        assertTrue(askBody.contains("\"chat_mode\":\"private\""))
        assertTrue(askBody.contains("\"at_bot\":false"))
    }

    @Test
    fun dashboardProtocolAndTelemetryParsingMatchesWebUiNext() = runTest {
        client.updateConfig(client.getServerBaseUrl(), newSessionToken = "sess_2")
        server.enqueue(
            MockResponse().setBody(
                """{
                    "connected":true,
                    "protocol_type":"milky",
                    "protocol_label":"Milky",
                    "impl_name":"Yogurt",
                    "impl_version":"v0.1.0",
                    "transport_mode":"WS 长连接",
                    "uin":"3552663628",
                    "nickname":"yucca",
                    "group_count":179,
                    "friend_count":1099,
                    "connected_seconds":3665,
                    "rtt_ms":18.5
                }"""
            )
        )
        server.enqueue(
            MockResponse().setBody(
                """{
                    "today_received":10782,
                    "today_sent":42,
                    "today_func_calls":15,
                    "loaded_plugins_count":24,
                    "total_tokens":6372083,
                    "legacy_tokens":584841,
                    "token_usage":{"prompt_tokens":6140000,"completion_tokens":232083,"total_tokens":6372083,"today_prompt":4500000,"today_completion":200000,"today_total":4700000,"api_tokens":1720000,"estimated_tokens":4652083},
                    "system":{"cpu_percent":14.2,"memory_percent":48.0,"memory_used":4294967296,"memory_total":8589934592,"disk_percent":55.0,"disk_used":1000,"disk_total":2000},
                    "hourly":[{"hour":"00","received":10,"sent":2,"func_calls":1,"token_prompt":400,"token_completion":100,"token_total":500}]
                }"""
            )
        )

        val proto = client.getProtocolInfo(refresh = true).getOrThrow()
        assertEquals("Yogurt", proto.implName)
        assertEquals(3665L, proto.connectedSeconds)
        assertEquals(179, proto.groupCount)

        val tel = client.getTelemetry().getOrThrow()
        assertEquals(10782L, tel.todayReceived)
        assertEquals(42L, tel.todaySent)
        assertEquals(6372083L, tel.totalTokens)
        assertEquals(4700000L, tel.tokenUsage?.todayTotal)
        assertEquals(24, tel.loadedPluginsCount)
        assertEquals(1, tel.hourly?.size)

        assertEquals("/api/protocol/info?refresh=1", server.takeRequest().path)
        assertEquals("/api/stats/telemetry", server.takeRequest().path)
    }

    @Test
    fun webqqAndCliEndpointsSerializeRequestsCorrectly() = runTest {
        client.updateConfig(client.getServerBaseUrl(), newSessionToken = "sess_3")
        server.enqueue(
            MockResponse().setBody(
                """{
                    "groups":[{"peer_type":"group","peer_id":"12345","name":"测试群","unread":3,"last_message":"hi"}],
                    "friends":[{"peer_type":"friend","peer_id":"99999","name":"好友A","unread":0,"last_message":"ok"}]
                }"""
            )
        )
        server.enqueue(
            MockResponse().setBody(
                """{"messages":[{"id":"1","message_id":"m1","sender_id":"100","sender_name":"Alice","raw_text":"hello","is_self":false,"timestamp":1700000001}]}"""
            )
        )
        server.enqueue(MockResponse().setBody("""{"message":"sent"}"""))
        server.enqueue(
            MockResponse().setBody(
                """{"sessions":[{"session_id":"s1","provider":"codex","title":"重构任务","cwd":"/workspace","is_running":true,"reasoning_effort":"high"}]}"""
            )
        )
        server.enqueue(MockResponse().setBody("""{"session":{"session_id":"s1"},"ok":true}"""))
        server.enqueue(MockResponse().setBody("""{"ok":true}"""))

        val convs = client.getWebQQConversations().getOrThrow()
        assertEquals(1, convs.groups.size)
        assertEquals(1, convs.friends.size)
        assertEquals("测试群", convs.groups[0].name)

        val msgs = client.getWebQQMessages("group", "12345", limit = 40, pullRemote = true).getOrThrow()
        assertEquals(1, msgs.messages.size)
        assertEquals("hello", msgs.messages[0].rawText)

        val sendRes = client.sendWebQQMessage("group", "12345", text = "收到", replyId = "m1").getOrThrow()
        assertEquals("sent", sendRes.message)

        val sessions = client.getCliSessions("codex").getOrThrow()
        assertEquals(1, sessions.sessions.size)
        assertEquals("high", sessions.sessions[0].reasoningEffort)

        val patchRes = client.updateCliSession("s1", reasoningEffort = "xhigh", mode = "full-auto").getOrThrow()
        assertTrue(patchRes.get("ok").asBoolean)

        val promptRes = client.sendCliPrompt(
            sessionId = "s1",
            prompt = "检查截图",
            images = listOf("shot.jpg" to byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()))
        ).getOrThrow()
        assertTrue(promptRes.get("ok").asBoolean)

        assertEquals("/api/webqq/conversations", server.takeRequest().path)
        assertEquals("/api/webqq/messages?type=group&id=12345&limit=40&pull_remote=1", server.takeRequest().path)
        assertEquals("/api/webqq/send", server.takeRequest().path)
        assertEquals("/api/cli/sessions?provider=codex", server.takeRequest().path)
        val patchReq = server.takeRequest()
        assertEquals("PATCH", patchReq.method)
        assertEquals("/api/cli/sessions/s1", patchReq.path)
        assertTrue(patchReq.body.readUtf8().contains("xhigh"))
        val multiReq = server.takeRequest()
        assertEquals("POST", multiReq.method)
        assertTrue(multiReq.getHeader("Content-Type")!!.startsWith("multipart/form-data"))
    }

    @Test
    fun configCenterDatabasesSchedulesModelsUsersAndOpsWork() = runTest {
        client.updateConfig(client.getServerBaseUrl(), newSessionToken = "sess_4")
        server.enqueue(MockResponse().setBody("""{"files":["core_reply.yaml","basic_config.yaml"]}"""))
        server.enqueue(MockResponse().setBody("""{"data":{"enable":true,"llm":{"model":"gpt-5"}},"comments":{"enable":"总开关"}}"""))
        server.enqueue(MockResponse().setBody("""{"message":"saved"}"""))
        server.enqueue(MockResponse().setBody("""{"columns":["id","name"],"rows":[[1,"eridanus"]],"row_count":1}"""))
        server.enqueue(MockResponse().setBody("""{"static_tasks":[],"dynamic_tasks":[{"task_id":"t1","description":"每日早安","status":"active","recur_type":"daily"}]}"""))
        server.enqueue(MockResponse().setBody("""{"pid":1024,"python_version":"3.11","git":{"branch":"master","commit":"abc1234"},"sources":["https://github.com/AOrbitron/Eridanus.git","https://gitcode.com/faasf/Eridanus.git"],"loaded_plugins":["core_reply","cli_bridge"]}"""))
        server.enqueue(MockResponse().setBody("""{"active_provider":"openai","main_model":"gpt-5","trigger_model":"gpt-4o-mini","models":[{"id":"gpt-5"},{"id":"claude-4"}]}"""))
        server.enqueue(MockResponse().setBody("""{"data":[{"user_id":10001,"nickname":"Master","permission":999,"speeches":50,"token_total":12345,"has_impression":true,"slot_count":3,"rag_count":5}],"total":1}"""))

        val files = client.getYamlFiles().getOrThrow()
        assertEquals(2, files.files.size)

        val loaded = client.loadYamlFile("core_reply.yaml").getOrThrow()
        assertNotNull(loaded.data)
        assertEquals("总开关", loaded.comments?.get("enable"))

        val patch = JsonObject().apply { addProperty("enable", false) }
        val saved = client.saveYamlFile("core_reply.yaml", patch).getOrThrow()
        assertEquals("saved", saved.message)

        val sql = client.runDbQuery("main.db", "SELECT * FROM users", allowWrite = false).getOrThrow()
        assertEquals(1, sql.rowCount)
        assertFalse(sql.columns.isEmpty())

        val scheds = client.getSchedules().getOrThrow()
        assertEquals(1, scheds.dynamicTasks.size)
        assertEquals("每日早安", scheds.dynamicTasks[0].description)

        val ops = client.getOpsStatus().getOrThrow()
        assertEquals("master", ops.git?.branch)
        assertEquals(2, ops.sources.size)
        assertTrue(ops.sources[0].contains("github.com"))

        val models = client.getModels(provider = "openai", refresh = true).getOrThrow()
        assertEquals("gpt-5", models.mainModel)
        assertEquals(2, models.models.size)

        val users = client.getCoreUserList(page = 1, pageSize = 20, query = "Master").getOrThrow()
        assertEquals(1, users.total)
        assertEquals(999, users.data[0].permission)
    }

    @Test
    fun lenientGsonParsesPythonFloatTimestampsWithoutNumberFormatException() = runTest {
        client.updateConfig(client.getServerBaseUrl(), newSessionToken = "sess_5")
        server.enqueue(
            MockResponse().setBody(
                """{
                    "groups":[
                        {"peer_type":"group","peer_id":"219999181","name":"测试群","unread":3,"last_message":"hi","last_timestamp":1798570773.326877}
                    ],
                    "friends":[
                        {"peer_type":"private","peer_id":"302827812","name":"好友","unread":1,"last_message":"hey","last_timestamp":"1798570800.91"}
                    ]
                }"""
            )
        )
        server.enqueue(
            MockResponse().setBody(
                """{"messages":[{"id":"m1","message_id":"100","sender_id":"302827812","sender_name":"A","raw_text":"hello","is_self":false,"timestamp":1798570773.987}]}"""
            )
        )
        server.enqueue(
            MockResponse().setBody(
                """{"connected":true,"uin":"3552663628","nickname":"yucca","connected_seconds":3665.82}"""
            )
        )

        val convs = client.getWebQQConversations().getOrThrow()
        assertEquals(1798570773L, convs.groups[0].lastTimestamp)
        assertEquals(1798570800L, convs.friends[0].lastTimestamp)

        val msgs = client.getWebQQMessages("group", "219999181").getOrThrow()
        assertEquals(1798570773L, msgs.messages[0].timestamp)

        val proto = client.getProtocolInfo().getOrThrow()
        assertEquals(3665L, proto.connectedSeconds)
        assertEquals("3552663628", proto.uin)
    }
}
