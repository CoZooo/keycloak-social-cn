package com.cozooo.keycloak.socialcn.protocol;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

class OAuthResponseParserTest {
    @Test void parsesJsonUrlEncodedAndQqCallback() {
        assertEquals("v", OAuthResponseParser.parseObject("{\"a\":\"v\"}").get("a").asText());
        ObjectNode form = OAuthResponseParser.parseObject("access_token=tok%2B1&expires_in=3600&scope=a+b");
        assertEquals("tok+1", form.get("access_token").asText());
        assertEquals("a b", form.get("scope").asText());
        assertEquals("OPEN", OAuthResponseParser.parseObject("callback( {\"openid\":\"OPEN\"} );").get("openid").asText());
        assertEquals("x", OAuthResponseParser.parseObject("  cb({\"a\":\"x\"});\n").get("a").asText());
    }
    @Test void rejectsMalformedOrNonObjectResponsesWithoutThrowingRawParserErrors() {
        for (String s : new String[]{null, "", "[]", "{\"a\":", "callback({bad});", "<html>error</html>", "callback();"}) {
            SocialAuthException e = assertThrows(SocialAuthException.class, () -> OAuthResponseParser.parseObject(s));
            assertEquals(SocialMessages.SERVICE_UNAVAILABLE, e.getMessageKey());
            assertNull(e.getCause());
        }
    }
    @Test void detectsErrorsButNotZeroOrSuccess() {
        assertTrue(OAuthResponseParser.isError(OAuthResponseParser.parseObject("{\"error\":\"invalid_grant\"}"), "error", "errcode"));
        assertTrue(OAuthResponseParser.isError(OAuthResponseParser.parseObject("{\"errcode\":\"40029\",\"errmsg\":\"x\"}"), "error", "errcode"));
        assertFalse(OAuthResponseParser.isError(OAuthResponseParser.parseObject("{\"errcode\":\"0\"}"), "error", "errcode"));
        assertFalse(OAuthResponseParser.isError(OAuthResponseParser.parseObject("{\"access_token\":\"t\"}"), "error", "errcode"));
        assertEquals(40029, OAuthResponseParser.code(OAuthResponseParser.parseObject("{\"errcode\":\"40029\"}"), "errcode"));
    }
}
