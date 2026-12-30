package id.nggr.familycontrol

import android.content.pm.PackageManager
import id.nggr.familycontrol.domain.BedtimeWindow
import id.nggr.familycontrol.domain.InvitationCheck
import id.nggr.familycontrol.domain.Role
import id.nggr.familycontrol.domain.SessionState
import java.net.InetAddress
import java.net.ServerSocket
import java.time.LocalTime
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProdAppTest {
    private val requests = mutableListOf<Triple<String, String?, String>>()

    /** Answers one request. Android's unit test classpath has no ready-made HTTP server. */
    private fun withServer(status: Int, answer: String, action: suspend (ApiClient) -> Unit) {
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            val worker = thread {
                server.accept().use { socket ->
                    val input = socket.getInputStream()
                    fun line() = buildString {
                        while (true) {
                            val char = input.read()
                            if (char < 0 || char == 10) break
                            if (char != 13) append(char.toChar())
                        }
                    }
                    val path = line().split(" ")[1]
                    val headers = generateSequence { line().ifEmpty { null } }
                        .associate { it.substringBefore(": ").lowercase() to it.substringAfter(": ") }
                    val body = ByteArray(headers.getValue("content-length").toInt())
                    var read = 0
                    while (read < body.size) read += input.read(body, read, body.size - read)
                    requests += Triple(path, headers["authorization"], String(body))
                    val head = "HTTP/1.1 $status x\r\nLocation: /elsewhere\r\n" +
                        "Content-Length: ${answer.length}\r\nConnection: close\r\n\r\n"
                    socket.getOutputStream().write((head + answer).toByteArray())
                }
            }
            runBlocking { action(ApiClient("http://127.0.0.1:${server.localPort}/")) }
            worker.join(5_000)
        }
    }

    @Test
    fun apiSendsTokenAndReadsAnswer() = withServer(200, """{"result":"VALID"}""") { api ->
        val answer = api.post("/v1/self/unlink", JSONObject().put("code", "123456"), "token")
        assertEquals("VALID", answer.getString("result"))
        assertEquals(
            listOf(Triple("/v1/self/unlink", "Bearer token", """{"code":"123456"}""")),
            requests,
        )
    }

    @Test
    fun apiReportsRefusals() = withServer(403, """{"error":"FORBIDDEN"}""") { api ->
        val error = attempt { api.post("/v1/x", JSONObject()) }.exceptionOrNull()
        assertEquals("FORBIDDEN", (error as ApiException).code)
        assertNull(requests.single().second)
    }

    @Test
    fun apiDoesNotFollowRedirects() = withServer(302, "") { api ->
        assertTrue(attempt { api.post("/v1/x", JSONObject(), "token") }.isFailure)
        assertEquals(1, requests.size)
    }

    @Test
    fun rulesFromTheServerAreValidated() {
        assertEquals(NoRules, parsePolicy(null, null, null, null))
        assertEquals(
            BedtimeWindow(LocalTime.of(21, 0), LocalTime.of(5, 30)),
            parsePolicy(3, 120, "21:00", "05:30")?.bedtime,
        )
        assertNull(parsePolicy(3, 1, null, null))
        assertNull(parsePolicy(3, null, "21:00", "21:00"))
        assertNull(parsePolicy(3, null, "late", "05:30"))
    }

    /** CI builds without configuration, and such a build must refuse to enroll. */
    @Test
    fun withoutConfigurationNothingCanBeEnrolled() = runBlocking {
        val environment = createEnvironment(RuntimeEnvironment.getApplication())
        val services = environment.services
        assertNull(environment.demo)
        assertFalse(services.isConfigured)
        assertTrue(services.enrollment.signInGuardian().isFailure)
        assertEquals(InvitationCheck.Unavailable, services.enrollment.inspectInvitation("482913"))
        assertNull(services.parent(SessionState.Enrolling(Role.PARENT)))
    }

    /** Release gate: usage, the visible notification and sync. Nothing captures, listens or locates. */
    @Test
    fun manifestRequestsOnlyKnownPermissions() {
        val app = RuntimeEnvironment.getApplication()
        val info = app.packageManager
            .getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
        assertEquals(
            setOf(
                "android.permission.INTERNET",
                "android.permission.ACCESS_NETWORK_STATE",
                "android.permission.PACKAGE_USAGE_STATS",
                "android.permission.POST_NOTIFICATIONS",
                // WorkManager: finish a running sync, and continue syncing after a restart.
                "android.permission.WAKE_LOCK",
                "android.permission.RECEIVE_BOOT_COMPLETED",
                // Added by Firebase Authentication to read Google Play services settings.
                "com.google.android.providers.gsf.permission.READ_GSERVICES",
            ),
            info.requestedPermissions.orEmpty()
                .filterNot { it.endsWith(".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION") }.toSet(),
        )
    }
}
