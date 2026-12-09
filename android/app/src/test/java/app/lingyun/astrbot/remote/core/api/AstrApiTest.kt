package app.lingyun.astrbot.remote.core.api

import app.lingyun.astrbot.remote.core.net.AstrBaseUrl
import app.lingyun.astrbot.remote.core.net.AstrClient
import app.lingyun.astrbot.remote.core.net.AstrCredential
import app.lingyun.astrbot.remote.core.net.AstrException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** 契约样本直接照抄 AstrBot 4.30.3 的真实返回结构（见 dashboard/api 与 openspec/openapi-v1.yaml）。 */
class AstrApiTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun api(credential: AstrCredential = AstrCredential.ApiKey("abk_test")) = AstrApi(
        AstrClient(
            baseUrl = AstrBaseUrl.parse(server.url("/").toString()),
            credential = credential,
        ),
    )

    private fun json(body: String, code: Int = 200) = MockResponse()
        .setResponseCode(code)
        .setHeader("Content-Type", "application/json")
        .setBody(body)

    @Test
    fun `plugins payload is a bare array with snake case fields`() {
        server.enqueue(
            json(
                """
                {"status":"ok","message":"","data":[
                  {"name":"astrbot_plugin_essential","display_name":"基础功能","version":"1.0.2",
                   "author":"Soulter","desc":"必备功能","activated":true,"online_version":"1.1.0",
                   "updates_enabled":true,"failed":false,"pages":["overview"],
                   "repo":"https://github.com/Soulter/astrbot_plugin_essential",
                   "install_source":{"type":"github"}},
                  {"name":"astrbot_plugin_broken","version":"0.1.0","activated":false,
                   "failed":true,"error":"ImportError: No module named x"}
                ]}
                """.trimIndent(),
            ),
        )

        val plugins = runBlocking { api().plugins() }

        assertEquals(2, plugins.size)
        assertEquals("基础功能", plugins[0].title)
        assertEquals("1.0.2", plugins[0].version)
        assertTrue(plugins[0].hasUpdate)
        assertFalse(plugins[0].failed)
        assertEquals("astrbot_plugin_broken", plugins[1].title)
        assertTrue(plugins[1].failed)
        assertEquals("ImportError: No module named x", plugins[1].error)
        assertFalse(plugins[1].hasUpdate)

        assertEquals("/api/v1/plugins", server.takeRequest().path)
    }

    @Test
    fun `bots stats gives running and error counts`() {
        server.enqueue(
            json(
                """
                {"status":"ok","message":null,"data":{
                  "platforms":[
                    {"id":"aiocqhttp","type":"aiocqhttp","display_name":"QQ","status":"running",
                     "error_count":0,"started_at":"2026-12-07T10:00:00+08:00"},
                    {"id":"telegram","type":"telegram","display_name":"Telegram","status":"error",
                     "error_count":3,"started_at":null}
                  ],
                  "summary":{"total":2,"running":1,"error":1,"total_errors":3}
                }}
                """.trimIndent(),
            ),
        )

        val stats = runBlocking { api().botsStats() }

        assertEquals(2, stats.platforms.size)
        assertEquals("QQ", stats.platforms[0].displayName)
        assertEquals("running", stats.platforms[0].status)
        assertEquals(3, stats.platforms[1].errorCount)
        assertEquals(1, stats.summary.running)
        assertEquals(3, stats.summary.totalErrors)
    }

    @Test
    fun `version needs system scope and allows missing dashboard version`() {
        server.enqueue(
            json(
                """
                {"status":"ok","message":null,"data":{
                  "version":"4.30.3","dashboard_version":null,"change_pwd_hint":false,
                  "md5_pwd_hint":false,"password_upgrade_required":false,
                  "runtime":{"os":"linux","arch":"x64","sandbox":{"backend":null,"status":"disabled"}}
                }}
                """.trimIndent(),
            ),
        )

        val info = runBlocking { api(AstrCredential.Session("jwt")).version() }

        assertEquals("4.30.3", info.version)
        assertNull(info.dashboardVersion)
        assertFalse(info.passwordUpgradeRequired)
        assertEquals("/api/v1/stats/version", server.takeRequest().path)
    }

    @Test
    fun `start time endpoint carries no required credential`() {
        server.enqueue(json("""{"status":"ok","message":null,"data":{"start_time":1765000000}}"""))

        val start = runBlocking { api().startTime() }

        assertEquals(1765000000L, start)
        val recorded = server.takeRequest()
        assertEquals("/api/v1/stats/start-time", recorded.path)
    }

    @Test
    fun `system stats feed the deck without decoding the whole payload`() {
        server.enqueue(
            json(
                """
                {"status":"ok","message":null,"data":{
                  "message_count":1234,
                  "running":{"hours":12,"minutes":30,"seconds":5},
                  "start_time":1765000000,
                  "cpu_percent":3.4,
                  "memory":{"process":128,"system":2048},
                  "thread_count":27,
                  "platform_count":2,
                  "plugin_count":9,
                  "system":{"uptime_seconds":45000,"cpu_percent":7.5,
                    "memory":{"used":1024,"total":4096,"percent":25.0},
                    "disk":{"used":10,"total":100,"percent":10.0}},
                  "daily_usage":{"today":{"tokens":100,"messages":5,"active_sessions":2},
                                 "yesterday":{"tokens":80,"messages":4,"active_sessions":1}}
                }}
                """.trimIndent(),
            ),
        )

        val stats = runBlocking { api(AstrCredential.Session("jwt")).stats() }

        assertEquals(45005L, stats.running.totalSeconds)
        assertEquals(3.4, stats.cpuPercent, 0.001)
        assertEquals(27, stats.threadCount)
        assertEquals(128L, stats.memory.process)
        assertEquals(25.0, stats.system?.memory?.percent ?: 0.0, 0.001)
        assertEquals(100L, stats.dailyUsage?.today?.tokens)
        assertEquals("/api/v1/stats", server.takeRequest().path)
    }

    @Test
    fun `bots list and toggle round trip through the bot scope`() {
        server.enqueue(
            json(
                """
                {"status":"ok","message":null,"data":{"bots":[
                  {"id":"qq-main","type":"aiocqhttp","enable":true,"name":"主号"},
                  {"id":"tg","type":"telegram","enable":false}
                ]}}
                """.trimIndent(),
            ),
        )
        server.enqueue(
            json(
                """
                {"status":"ok","message":null,"data":{"bot_types":[
                  {"type":"aiocqhttp","id":"aiocqhttp","display_name":"QQ","description":"OneBot"},
                  {"type":"telegram","id":"telegram","display_name":"Telegram","description":"Bot API"}
                ]}}
                """.trimIndent(),
            ),
        )
        server.enqueue(json("""{"status":"ok","message":"更新平台配置成功~","data":{}}"""))

        runBlocking {
            val api = api()
            val bots = api.bots()
            val types = api.botTypes()

            assertEquals(2, bots.size)
            assertEquals("主号", bots[0].title)
            assertTrue(bots[0].enable)
            assertEquals("tg", bots[1].title)
            assertFalse(bots[1].enable)
            assertEquals("QQ", types.first { it.type == "aiocqhttp" }.title)

            api.setBotEnabled("tg", true)
        }

        server.takeRequest()
        server.takeRequest()
        val patch = server.takeRequest()
        assertEquals("PATCH", patch.method)
        assertEquals("/api/v1/bots/tg/enabled", patch.path)
        assertTrue(patch.body.readUtf8().contains("\"enabled\":true"))
    }

    @Test
    fun `providers merge their source and mask the key`() {
        server.enqueue(
            json(
                """
                {"status":"ok","message":null,"data":{"providers":[
                  {"id":"deepseek-responses/deepseek-flash","model":"deepseek-flash","provider":"deepseek",
                   "type":"openai_responses","provider_type":"chat_completion","provider_source_id":"deepseek-responses",
                   "enable":true,"api_base":"https://api.deepseek.com/v1","key":["sk-1234567890abcdef"],
                   "modalities":["text"],"custom_extra_body":{}}
                ],"model_metadata":{}}}
                """.trimIndent(),
            ),
        )
        server.enqueue(
            json(
                """
                {"status":"ok","message":null,"data":{"provider_sources":[
                  {"id":"deepseek-responses","provider":"deepseek","type":"openai_responses",
                   "provider_type":"chat_completion","api_base":"https://api.deepseek.com/v1",
                   "key":["sk-1234567890abcdef"],"enable":true}
                ]}}
                """.trimIndent(),
            ),
        )

        runBlocking {
            val providers = api().providers()
            val sources = api().providerSources()

            assertEquals(1, providers.size)
            assertEquals("deepseek-flash", providers[0].title)
            assertEquals("deepseek-responses", providers[0].sourceId)
            assertEquals("sk-1…cdef", providers[0].maskedKey)
            assertEquals(1, sources.size)
            assertEquals("deepseek-responses", sources[0].id)
        }
    }

    @Test
    fun `provider test result and model pull carry the provider scope`() {
        server.enqueue(
            json(
                """{"status":"ok","message":null,"data":{"id":"s/m","model":"m","type":"chat_completion","name":"s/m","status":"available","error":null}}""",
            ),
        )
        server.enqueue(
            json("""{"status":"ok","message":null,"data":{"models":["m-1","m-2"],"provider_source_id":"s"}}"""),
        )
        server.enqueue(json("""{"status":"ok","message":"更新成功","data":{}}"""))

        runBlocking {
            val api = api()
            val probe = api.testProvider("s/m")
            val models = api.sourceModels("s")

            assertTrue(probe.available)
            assertEquals(listOf("m-1", "m-2"), models)

            api.setProviderEnabled("s/m", false)
        }

        server.takeRequest()
        server.takeRequest()
        val patch = server.takeRequest()
        assertEquals("PATCH", patch.method)
        assertEquals("/api/v1/providers/enabled", patch.path)
        val body = patch.body.readUtf8()
        assertTrue(body.contains("\"provider_id\":\"s/m\""))
        assertTrue(body.contains("\"enabled\":false"))
    }

    @Test
    fun `plugin config exposes the schema under metadata items`() {
        server.enqueue(
            json(
                """
                {"status":"ok","message":null,"data":{
                  "plugin_name":"astrbot_plugin_showcase",
                  "log_level":null,
                  "metadata":{"astrbot_plugin_showcase":{
                    "description":"showcase 配置","type":"object",
                    "items":{
                      "enabled":{"description":"启用插件","type":"bool","default":true},
                      "log_level":{"description":"日志级别","type":"string",
                        "options":["debug","info"],"labels":["调试","信息"],"default":"info"},
                      "cooldown":{"description":"冷却","type":"int","slider":{"min":0,"max":60,"step":5},"default":5},
                      "advanced":{"description":"高级","type":"object","collapsed":true,
                        "items":{"strict":{"description":"严格","type":"bool","default":false}}}
                    }}},
                  "config":{"enabled":true,"log_level":"info","cooldown":5,"advanced":{"strict":false}}
                }}
                """.trimIndent(),
            ),
        )
        server.enqueue(json("""{"status":"ok","message":"保存插件成功","data":{}}"""))

        runBlocking {
            val api = api()
            val payload = api.pluginConfig("astrbot_plugin_showcase")
            val schema = payload.schema()

            assertEquals("astrbot_plugin_showcase", payload.pluginName)
            assertTrue(schema != null && schema.containsKey("enabled"))
            assertEquals("info", JsonTree.stringOf(payload.config?.get("log_level")))
            assertFalse(
                JsonTree.booleanOf(
                    (payload.config?.get("advanced") as? JsonObject)?.get("strict"),
                ),
            )

            api.savePluginConfig("astrbot_plugin_showcase", JsonObject(emptyMap()))
        }

        server.takeRequest() // GET /config
        val put = server.takeRequest()
        assertEquals("PUT", put.method)
        assertEquals("/api/v1/plugins/astrbot_plugin_showcase/config", put.path)
        assertTrue(put.body.readUtf8().contains("\"config\""))
    }

    @Test
    fun `plugin docs and actions stay on the plugin scope`() {
        server.enqueue(json("""{"status":"ok","message":"成功获取README内容","data":{"content":"# hi"}}"""))
        server.enqueue(json("""{"status":"ok","message":"该插件没有更新日志文件","data":{"content":null}}"""))
        server.enqueue(json("""{"status":"ok","message":"更新成功","data":{}}"""))
        server.enqueue(json("""{"status":"ok","message":"重载成功","data":{}}"""))

        runBlocking {
            val api = api()
            assertEquals("# hi", api.pluginReadme("p"))
            assertNull(api.pluginChangelog("p"))
            api.updatePlugin("p")
            api.reloadPlugin("p")
        }

        assertEquals("/api/v1/plugins/p/readme", server.takeRequest().path)
        assertEquals("/api/v1/plugins/p/changelog", server.takeRequest().path)
        val update = server.takeRequest()
        assertEquals("POST", update.method)
        assertEquals("/api/v1/plugins/p/update", update.path)
        val reload = server.takeRequest()
        assertEquals("POST", reload.method)
        assertEquals("/api/v1/plugins/p/reload", reload.path)
    }

    @Test
    fun `plugin sources and personas decode their wrappers`() {
        server.enqueue(
            json(
                """
                {"status":"ok","message":null,"data":{
                  "sources":[{"id":"custom-1","url":"https://example.com/plugins.json","name":"内部源"}],
                  "default_registry_url":"https://cloud.astrbot.app/plugins.json"
                }}
                """.trimIndent(),
            ),
        )
        server.enqueue(
            json(
                """
                {"status":"ok","message":null,"data":[
                  {"persona_id":"default","system_prompt":"你是一个助手","folder_id":null}
                ]}
                """.trimIndent(),
            ),
        )

        runBlocking {
            val api = api()
            val sources = api.pluginSources()
            val personas = api.personas()

            assertEquals(1, sources.sources.size)
            assertEquals("内部源", sources.sources[0].title)
            assertEquals("https://cloud.astrbot.app/plugins.json", sources.defaultRegistryUrl)
            assertEquals("default", personas[0].id)
            assertEquals("你是一个助手", personas[0].prompt)
        }
    }

    @Test
    fun `market registry follows the published json spec`() {
        val raw = AstrClient.json.parseToJsonElement(
            """
            {
              "${'$'}meta": {
                "schema_version": 1,
                "name": "Test Market",
                "categories": [
                  {"id": "utility", "display_name": "实用工具"}
                ]
              },
              "owner/astrbot_plugin_foo": {
                "author": "owner",
                "name": "astrbot_plugin_foo",
                "version": "1.0.0",
                "repo": "https://github.com/owner/astrbot_plugin_foo",
                "desc": "Plugin description",
                "display_name": "Foo",
                "category": "utility",
                "stars": 12
              },
              "astrbot_plugin_bar": {
                "author": "someone",
                "version": "2.0.0",
                "repo": "https://github.com/someone/astrbot_plugin_bar",
                "desc": "Legacy key"
              }
            }
            """.trimIndent(),
        )

        val registry = MarketParser.parse(raw)

        assertEquals(2, registry.plugins.size)
        assertEquals("utility", registry.meta.categories[0].id)
        val foo = registry.plugins.first { it.name == "astrbot_plugin_foo" }
        assertEquals("owner/astrbot_plugin_foo", foo.pluginId)
        assertEquals("Foo", foo.title)
        assertEquals(12, foo.stars)
        val legacy = registry.plugins.first { it.name == "astrbot_plugin_bar" }
        assertEquals("someone/astrbot_plugin_bar", legacy.pluginId)
        assertTrue(foo.matches("foo"))
        assertFalse(foo.matches("zzz"))
    }

    @Test
    fun `chat configs keep the built-in default profile`() {
        server.enqueue(
            json(
                """
                {"status":"ok","message":null,"data":{"info_list":[
                  {"id":"abconf-1","name":"工作用","path":"data/abconf_1.json"},
                  {"id":"default","name":"default","path":"data/cmd_config.json"}
                ]}}
                """.trimIndent(),
            ),
        )

        val configs = runBlocking { api(AstrCredential.Session("jwt")).chatConfigs() }

        assertEquals(2, configs.size)
        assertEquals("工作用", configs[0].title)
        assertEquals("default", configs[1].id)
        assertEquals("default", configs[1].title)
        assertEquals("/api/v1/chat/configs", server.takeRequest().path)
    }

    @Test
    fun `im bots and push use the umo form`() {
        server.enqueue(json("""{"status":"ok","message":null,"data":{"bot_ids":["qq-main"]}}"""))
        server.enqueue(json("""{"status":"ok","message":null,"data":{}}"""))

        runBlocking {
            val api = api()
            assertEquals(listOf("qq-main"), api.imBots())
            api.sendImMessage("qq-main:GroupMessage:123456", "hi")
        }

        assertEquals("/api/v1/im/bots", server.takeRequest().path)
        val post = server.takeRequest()
        assertEquals("POST", post.method)
        assertEquals("/api/v1/im/messages", post.path)
        val body = post.body.readUtf8()
        assertTrue(body.contains("\"umo\":\"qq-main:GroupMessage:123456\""))
        assertTrue(body.contains("\"message\":\"hi\""))
    }

    @Test
    fun `umo joins platform type and session without spaces`() {
        assertEquals(
            "qq-main:GroupMessage:123456",
            ImUmo.of(" qq-main ", ImUmo.GROUP, " 123456 "),
        )
        assertEquals(
            "qq-main:FriendMessage:42",
            ImUmo.of("qq-main", ImUmo.FRIEND, "42"),
        )
    }

    @Test
    fun `conversations list sends paging and filters without history`() {
        server.enqueue(
            json(
                """
                {"status":"ok","message":null,"data":{
                  "conversations":[
                    {"platform_id":"aiocqhttp","user_id":"aiocqhttp:GroupMessage:123",
                     "cid":"c1","title":"群聊","token_usage":12,
                     "created_at":1765000000,"updated_at":1765000100,
                     "umo_info":{"umo":"aiocqhttp:GroupMessage:123","display_name":"测试群"}}
                  ],
                  "pagination":{"page":1,"page_size":20,"total":1,"total_pages":1}
                }}
                """.trimIndent(),
            ),
        )

        val page = runBlocking {
            api().conversations(page = 1, platform = "aiocqhttp", keyword = "你好")
        }

        assertEquals(1, page.conversations.size)
        assertEquals("群聊", page.conversations[0].label)
        assertEquals("测试群", page.conversations[0].source)
        assertEquals(1, page.pagination.totalPages)

        val path = server.takeRequest().path.orEmpty()
        assertTrue(path.startsWith("/api/v1/conversations?"))
        assertTrue(path.contains("include_history=false"))
        assertTrue(path.contains("platforms=aiocqhttp"))
        assertTrue(path.contains("keyword="))
    }

    @Test
    fun `system config writes the raw config object`() {
        server.enqueue(
            json(
                """
                {"status":"ok","message":null,"data":{
                  "config":{"timezone":"Asia/Shanghai","dashboard":{"ssl":{"enable":false}}},
                  "metadata":{"system_group":{"name":"系统配置"}},
                  "server_utc_time":"2026-12-09T14:00:00+00:00",
                  "server_utc_offset_minutes":480
                }}
                """.trimIndent(),
            ),
        )
        server.enqueue(json("""{"status":"ok","message":"保存成功~","data":{}}"""))

        runBlocking {
            val api = api()
            val payload = api.systemConfig()
            assertEquals("Asia/Shanghai", JsonTree.stringOf(payload.config["timezone"]))
            assertEquals(1, payload.metadata?.size)
            api.saveSystemConfig(payload.config)
        }

        assertEquals("/api/v1/system-config", server.takeRequest().path)
        val put = server.takeRequest()
        assertEquals("PUT", put.method)
        assertEquals("/api/v1/system-config", put.path)
        val body = put.body.readUtf8()
        assertTrue(body.contains("\"timezone\":\"Asia/Shanghai\""))
        assertFalse(body.contains("\"config\":{"))
    }

    @Test
    fun `plugin scope rejection keeps the scope for the locked screen`() {
        server.enqueue(json("""{"status":"error","message":"Insufficient API key scope"}""", code = 403))

        val error = assertThrows(AstrException.Forbidden::class.java) {
            runBlocking { api().plugins() }
        }
        assertEquals("plugin", error.scope)
    }

    @Test
    fun `plugin service failure arrives as 200 with status error`() {
        server.enqueue(json("""{"status":"error","message":"插件加载失败：缺少依赖"}"""))

        val error = assertThrows(AstrException.ApiError::class.java) {
            runBlocking { api().plugins() }
        }
        assertEquals("插件加载失败：缺少依赖", error.message)
    }
}
