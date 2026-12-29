package inc.`fun`.joyride

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Offline fixtures only. No client token, browser, socket or permission needed. */
class LoginCallbackTest {
    private val state = "session-1_2"
    private fun parse(query: String) = LoginCallback.parse("GET /auth/callback?$query HTTP/1.1\r", state)

    @Test fun acceptsBrowserCallbacksAndDecodesEachPartOnlyOnce() {
        assertEquals("test+code/=", parse("state=$state&code=test%2Bcode%2F%3D&scope=openid+profile"))
        assertEquals("x%2Fy", parse("iss=https%3A%2F%2Fauth.openai.com&code=x%252Fy&state=$state"))
        assertEquals("abc", LoginCallback.parse("GET /auth/callback?code=abc&state=$state HTTP/1.0", state))
    }

    @Test fun onlyAnExplicitDenialForThisSessionMayCancel() {
        assertEquals("", parse("error=access_denied&state=$state&error_description=User+cancelled"))
        for (q in listOf("state=old&error=access_denied", "state=$state&error=",
            "state=$state&error=oops&code=abc", "state=$state&code=", "state=$state",
            "code=abc", "code=abc&state=$state&iss=https%3A%2F%2Fexample.org")) assertNull(parse(q))
    }

    @Test fun rejectsAmbiguousOrMalformedCallbacks() {
        for (query in listOf("code=x&%63ode=y", "code=x&sta%74e=other", "code=truncated%",
            "code=x%00", "code=x%0D%0A", "code=x+y", "code=x%ff", "code=x#frag",
            "code=x&", "code=x&bad", "code=x&=v", "code=x&error=bad", "code=" + "x".repeat(16384),
            "code=x&" + (1..33).joinToString("&") { "extra$it=value" })) assertNull(parse("state=$state&$query"))
    }

    @Test fun requiresOriginFormAndExactHttpRequest() {
        val path = "/auth/callback?state=$state&code=x"
        for (line in listOf("GET $path", "POST $path HTTP/1.1", "GET / HTTP/1.1",
            "GET http://example.org$path HTTP/1.1", "GET $path HTTP/1.1 extra",
            "GET $path HTTP/1.1\r\n", "GET $path HTTP/2.0")) assertNull(LoginCallback.parse(line, state))
    }

    @Test fun interleavedBrowserFlowsNeverAcceptAnotherSessionsResponse() {
        repeat(10_000) { index ->
            val line = "GET /auth/callback?state=s$index&code=c$index HTTP/1.1"
            assertNull(LoginCallback.parse(line, "s${index + 1}"))
            assertEquals("c$index", LoginCallback.parse(line, "s$index"))
        }
    }
}
