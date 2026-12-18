package com.cozooo.keycloak.socialcn.protocol;

import static org.junit.jupiter.api.Assertions.*;
import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class QQApiClientTest {
    private static final String APP = "QQAPP123";
    private static final String SECRET = "qq-secret-value";
    private static final String REDIRECT = "https://auth.example.test/realms/master/broker/qq/endpoint";

    private static QQApiClient client(RecordingTransport t) {
        return new QQApiClient(APP, SECRET, REDIRECT, "https://graph.qq.com/oauth2.0/authorize", "https://graph.qq.com/oauth2.0/token", "https://graph.qq.com/oauth2.0/me", "https://graph.qq.com/user/get_user_info", t);
    }
    private static Map<String,String> query(URI uri) {
        Map<String,String> out = new HashMap<>();
        for (String pair : uri.getRawQuery().split("&")) {
            int i = pair.indexOf('=');
            out.put(URLDecoder.decode(pair.substring(0, i), StandardCharsets.UTF_8), URLDecoder.decode(pair.substring(i + 1), StandardCharsets.UTF_8));
        }
        return out;
    }

    @Test void authorizationRequestUsesQqEndpointAndNativeState() {
        URI uri = client(new RecordingTransport()).authorizationUri("get_user_info", "state+/=&");
        assertEquals("https://graph.qq.com/oauth2.0/authorize", uri.getScheme() + "://" + uri.getHost() + uri.getPath());
        Map<String,String> q = query(uri);
        assertEquals("code", q.get("response_type"));
        assertEquals(APP, q.get("client_id"));
        assertEquals(REDIRECT, q.get("redirect_uri"));
        assertEquals("state+/=&", q.get("state"));
        assertEquals("get_user_info", q.get("scope"));
        assertFalse(uri.toString().contains(SECRET));
    }

    @Test void happyPathHandlesFormTokenCallbackOpenIdAndUnicodeProfile() {
        RecordingTransport t = new RecordingTransport();
        t.enqueue("access_token=tok%2B1&expires_in=3600&refresh_token=r1");
        t.enqueue("callback( {\"client_id\":\"" + APP + "\",\"openid\":\"OPEN_1\"} );");
        t.enqueue("{\"ret\":0,\"msg\":\"\",\"nickname\":\" 小明🚀 <script>\\n\",\"figureurl_qq_2\":\"https://q.qlogo.cn/a.png\",\"figureurl_qq\":\"http://qlogo.example/b.png\",\"unionid\":\"UNION_1\"}");
        QQApiClient c = client(t);
        OAuthToken token = c.exchangeCode("code-1", REDIRECT);
        assertEquals("tok+1", token.accessToken());
        assertEquals(3600L, token.expiresIn());
        assertEquals("r1", token.refreshToken());
        String openId = c.fetchOpenId(token);
        assertEquals("OPEN_1", openId);
        SocialProfile p = c.fetchProfile(token, openId);
        assertEquals("OPEN_1", p.openId());
        assertEquals("UNION_1", p.unionId());
        assertEquals("小明🚀 <script>", p.nickname());
        assertEquals("https://q.qlogo.cn/a.png", p.avatarUrl());
        assertEquals("https://q.qlogo.cn/a.png", p.mapperProfile().get("figureurl_qq_2").asText());
        assertEquals("http://qlogo.example/b.png", p.mapperProfile().get("figureurl_qq").asText());
        assertFalse(p.mapperProfile().has("email"));
        assertTrue(t.requests.get(0).getRawQuery().contains("grant_type=authorization_code"));
        assertTrue(t.requests.get(0).getRawQuery().contains("fmt=json"));
        assertTrue(t.requests.get(1).getRawQuery().contains("access_token=tok%2B1"));
        Map<String,String> profileQ = query(t.requests.get(2));
        assertEquals(APP, profileQ.get("oauth_consumer_key"));
        assertEquals("OPEN_1", profileQ.get("openid"));
    }

    @Test void missingAvatarOrNicknameIsNotSynthesised() {
        RecordingTransport t = new RecordingTransport();
        t.enqueue("{\"ret\":0,\"openid\":\"OPEN\"}");
        QQApiClient c = client(t);
        SocialProfile p = c.fetchProfile(new OAuthToken("t", null, null, null, null), "OPEN");
        assertNull(p.nickname()); assertNull(p.avatarUrl()); assertNull(p.unionId());
        assertFalse(p.mapperProfile().has("nickname")); assertFalse(p.mapperProfile().has("figureurl"));
    }

    @Test void avatarFallsBackAndRejectsUnsafeUrls() {
        RecordingTransport t = new RecordingTransport();
        t.enqueue("{\"ret\":0,\"figureurl_qq_2\":\"javascript:alert(1)\",\"figureurl_qq_1\":\"https://user:pw@evil.example/x.png\",\"figureurl_qq\":\"https://cdn.example/ok.png\"}");
        SocialProfile p = client(t).fetchProfile(new OAuthToken("t", null, null, null, null), "OPEN");
        assertEquals("https://cdn.example/ok.png", p.avatarUrl());
        assertFalse(p.mapperProfile().has("figureurl_qq_2"));
        assertFalse(p.mapperProfile().has("figureurl_qq_1"));
    }

    @Test void platformErrorsHaveSpecificSafeCodesAndNeverLeakResponseOrToken() {
        RecordingTransport t = new RecordingTransport();
        t.enqueue("{\"error\":\"invalid_grant\",\"error_description\":\"code EXPIRED_SECRET\"}");
        SocialAuthException e = assertThrows(SocialAuthException.class, () -> client(t).exchangeCode("BAD-CODE", REDIRECT));
        assertEquals(SocialMessages.INVALID_CODE, e.getMessageKey());
        assertFalse(e.toString().contains("EXPIRED_SECRET"));
        assertFalse(e.toString().contains("BAD-CODE"));
        assertNull(e.getCause());
        RecordingTransport t2 = new RecordingTransport();
        t2.enqueue("error=100016&error_description=access%20denied");
        assertEquals(SocialMessages.TOKEN_FAILED, assertThrows(SocialAuthException.class, () -> client(t2).exchangeCode("c", REDIRECT)).getMessageKey());
    }

    @Test void openIdClientIdMustMatchConfiguredAppExactly() {
        RecordingTransport t = new RecordingTransport();
        t.enqueue("callback({\"client_id\":\"OTHER_APP\",\"openid\":\"OPEN\"});");
        assertEquals(SocialMessages.OPENID_FAILED, assertThrows(SocialAuthException.class, () -> client(t).fetchOpenId(new OAuthToken("t", null, null, null, null))).getMessageKey());
        RecordingTransport missing = new RecordingTransport();
        missing.enqueue("{\"openid\":\"OPEN\"}");
        assertEquals(SocialMessages.OPENID_FAILED, assertThrows(SocialAuthException.class, () -> client(missing).fetchOpenId(new OAuthToken("t", null, null, null, null))).getMessageKey());
        RecordingTransport badId = new RecordingTransport();
        badId.enqueue("{\"client_id\":\"" + APP + "\",\"openid\":\"has space\"}");
        assertEquals(SocialMessages.OPENID_FAILED, assertThrows(SocialAuthException.class, () -> client(badId).fetchOpenId(new OAuthToken("t", null, null, null, null))).getMessageKey());
    }

    @Test void profileRequiresSuccessRetAndHandlesHttpAndTransportFailures() {
        for (String body : new String[]{"{\"figureurl\":\"https://a.example/a.png\"}", "{\"ret\":1001,\"nickname\":\"x\"}", "{\"ret\":\"bad\"}"}) {
            RecordingTransport t = new RecordingTransport(); t.enqueue(body);
            assertEquals(SocialMessages.PROFILE_FAILED, assertThrows(SocialAuthException.class, () -> client(t).fetchProfile(new OAuthToken("t", null, null, null, null), "OPEN")).getMessageKey());
        }
        RecordingTransport unavailable = new RecordingTransport(); unavailable.enqueue(new HttpTransport.Response(503, "gateway"));
        assertEquals(SocialMessages.SERVICE_UNAVAILABLE, assertThrows(SocialAuthException.class, () -> client(unavailable).exchangeCode("c", REDIRECT)).getMessageKey());
        RecordingTransport io = new RecordingTransport(); io.enqueue(new IOException("secret detail"));
        SocialAuthException e = assertThrows(SocialAuthException.class, () -> client(io).exchangeCode("c", REDIRECT));
        assertEquals(SocialMessages.SERVICE_UNAVAILABLE, e.getMessageKey()); assertNull(e.getCause());
        RecordingTransport truncated = new RecordingTransport(); truncated.enqueue("not-json");
        assertEquals(SocialMessages.SERVICE_UNAVAILABLE, assertThrows(SocialAuthException.class, () -> client(truncated).fetchOpenId(new OAuthToken("t", null, null, null, null))).getMessageKey());
    }

    @Test void credentialsAreRequiredAndTokenToStringIsRedacted() {
        RecordingTransport t = new RecordingTransport();
        assertThrows(SocialAuthException.class, () -> new QQApiClient("", "s", REDIRECT, t));
        OAuthToken token = new OAuthToken("ACCESS_SECRET", "REFRESH_SECRET", 1L, "O", "U");
        assertFalse(token.toString().contains("SECRET"));
        assertEquals("OAuthToken[redacted]", token.toString());
    }
}
