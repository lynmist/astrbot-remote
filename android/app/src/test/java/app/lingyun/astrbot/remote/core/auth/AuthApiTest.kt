package app.lingyun.astrbot.remote.core.auth

import app.lingyun.astrbot.remote.core.net.AstrBaseUrl
import app.lingyun.astrbot.remote.core.net.AstrClient
import app.lingyun.astrbot.remote.core.net.AstrCredential
import app.lingyun.astrbot.remote.core.net.AstrException
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AuthApiTest {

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

    private fun auth() = AuthApi(
        AstrClient(
            baseUrl = AstrBaseUrl.parse(server.url("/").toString()),
            credential = AstrCredential.None,
        ),
    )

    private fun json(body: String, code: Int = 200) = MockResponse()
        .setResponseCode(code)
        .setHeader("Content-Type", "application/json")
        .setBody(body)

    @Test
    fun `login returns the token and reads the jwt cookie`() {
        server.enqueue(
            json(
                """
                {"status":"ok","message":null,"data":{
                  "token":"jwt-abc","username":"admin",
                  "change_pwd_hint":false,"password_upgrade_required":false
                }}
                """.trimIndent(),
            ).setHeader(
                "Set-Cookie",
                "astrbot_dashboard_jwt=jwt-abc; Path=/; HttpOnly; Max-Age=604800; SameSite=Strict",
            ),
        )

        val session = runBlocking { auth().login("admin", "pw") }

        assertEquals("jwt-abc", session.token)
        assertEquals("jwt-abc", session.cookie)
        assertEquals("admin", session.username)
        assertNull(session.trustedDeviceToken)

        val recorded = server.takeRequest()
        assertEquals("POST", recorded.method)
        assertEquals("/api/v1/auth/login", recorded.path)
        assertNull(recorded.getHeader("X-API-Key"))
        assertNull(recorded.getHeader("Cookie"))

        val body = recorded.body.readUtf8()
        assertTrue(body.contains("\"username\":\"admin\""))
        assertTrue(body.contains("\"password\":\"pw\""))
        assertTrue(body.contains("\"trust_device_flag\":true"))
    }

    @Test
    fun `trusted device cookie is sent back and refreshed`() {
        server.enqueue(
            json(
                """{"status":"ok","message":null,"data":{"token":"jwt-abc","username":"admin"}}""",
            )
                .addHeader(
                    "Set-Cookie",
                    "astrbot_totp_trusted_device=dev-new; Path=/api/auth; HttpOnly; Max-Age=2592000; SameSite=Strict",
                )
                .addHeader(
                    "Set-Cookie",
                    "astrbot_dashboard_jwt=jwt-abc; Path=/; HttpOnly; Max-Age=604800; SameSite=Strict",
                ),
        )

        val session = runBlocking {
            auth().login("admin", "pw", trustDevice = true, trustedDeviceToken = "dev-old")
        }

        assertEquals("dev-new", session.trustedDeviceToken)
        assertEquals("jwt-abc", session.token)

        val recorded = server.takeRequest()
        assertEquals("astrbot_totp_trusted_device=dev-old", recorded.getHeader("Cookie"))
    }

    @Test
    fun `wrong password stays a 401 with the server message`() {
        server.enqueue(json("""{"status":"error","message":"用户名或密码错误","data":null}""", code = 401))

        val error = assertThrows(AstrException.Unauthorized::class.java) {
            runBlocking { auth().login("admin", "nope") }
        }
        assertEquals("用户名或密码错误", error.message)
    }

    @Test
    fun `totp requirement surfaces as unauthorized`() {
        server.enqueue(
            json(
                """{"status":"error","message":"需要动态验证码","data":{"totp_required":true}}""",
                code = 401,
            ),
        )

        val error = assertThrows(AstrException.Unauthorized::class.java) {
            runBlocking { auth().login("admin", "pw") }
        }
        assertEquals("需要动态验证码", error.message)
    }

    @Test
    fun `setup status is readable without credentials`() {
        server.enqueue(
            json("""{"status":"ok","data":{"setup_required":false,"password_upgrade_required":true}}"""),
        )

        val status = runBlocking { auth().setupStatus() }

        assertEquals(false, status.setupRequired)
        assertEquals(true, status.passwordUpgradeRequired)
    }
}
