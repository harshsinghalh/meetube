package inc.fun.joyride.skydive;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import org.junit.Test;
import static org.junit.Assert.*;

public final class SignalingStatusTest {
    private static String classify(int status, String body) {
        return new SkydiveSignaling.Status(status,
            new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8))).category;
    }

    @Test public void echoedOfferNeverChoosesTheFailureCategory() {
        String offer = "\"request\":{\"computer\":{\"platform\":\"android\"},\"key\":\"sentinel\"}";
        assertEquals("transport", classify(400, "{\"error\":{\"code\":\"missing_required_parameter\","
            + "\"param\":\"transport.sdp\",\"message\":\"android platform sentinel\"}," + offer + "}"));
        assertEquals("unknown", classify(400, "{\"error\":{\"code\":\"invalid_session\"}," + offer + "}"));
        assertEquals("unknown", classify(400, "{\"message\":\"platform access denied android\"}"));
        assertEquals("unknown", classify(400, "{\"error\":{\"param\":\"session.computer.platform\"}}"));
    }

    @Test public void onlyExplicitServiceCodesAreActionable() {
        assertEquals("platform", classify(400, "{\"error\":{\"code\":\"unsupported_platform\"}}"));
        assertEquals("entitlement", classify(400, "{\"error\":{\"code\":\"permission_denied\"}}"));
        assertEquals("usage_limit", classify(429, "{\"error\":{\"type\":\"usage_limit_reached\"}}"));
        assertEquals("throttle", classify(429, "{\"error\":{\"code\":\"rate_limit_exceeded\"}}"));
        assertEquals("unknown", classify(400, "{\"code\":\"input_size_limit_exceeded\"}"));
        assertEquals("authentication", classify(401, ""));
        assertEquals("forbidden", classify(403, ""));
    }

    @Test public void httpAndChannelAgreeOnOptionalFieldsWithoutRetainingPrivatePaths() {
        for (int http : new int[] {400, 422}) {
            for (String path : new String[] {"session.computer.keyboard.keys", "computer.keyboard", "keyboard", "private"}) {
                String text = """
                    {"error":{"code":"unknown_parameter","param":"%s","message":"sensitive"}}
                    """.formatted(path);
                var status = new SkydiveSignaling.Status(http,
                    new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
                assertEquals("schema", status.category);
                assertEquals("unknown_parameter", status.validation);
                assertEquals("private".equals(path) ? "other" : "keyboard", status.field);
            }
        }
        assertEquals("authentication", classify(400, """
            {"error":{"code":"invalid_token"}}
            """));
        assertEquals("authentication", classify(422, """
            {"error":{"type":"unauthorized"}}
            """));
    }

    @Test public void malformedOrOversizedInputHasNoPolicyMeaning() {
        assertEquals("unknown", classify(400, "<html>forbidden android platform</html>"));
        assertEquals("unknown", classify(400, "{\"code\":\"unsupported_platform\""));
        assertEquals("unknown", classify(400, "{\"code\":\"unsupported_platform\"}" + " ".repeat(8192)));
        assertEquals("unknown", classify(400, "{\"code\":\"unsupported_platform\"}junk"));
        assertEquals("unknown", classify(400, "[".repeat(4000) + "]".repeat(4000)));
    }
}
