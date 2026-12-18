package com.cozooo.keycloak.socialcn.protocol;

import static org.junit.jupiter.api.Assertions.*;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class WeChatApiClientTest {
    private static final String APP = "WXAPP123";
    private static final String SECRET = "wechat-secret-value";
    private static final String REDIRECT = "https://auth.example.test/realms/master/broker/wechat/endpoint";
    private static WeChatApiClient client(RecordingTransport t) {
        return new WeChatApiClient(APP, SECRET, REDIRECT, "https://open.weixin.qq.com/connect/qrconnect", "https://api.weixin.qq.com/sns/oauth2/access_token", "https://api.weixin.qq.com/sns/userinfo", t);
    }
    private static Map<String,String> query(URI uri) {
        Map<String,String> out = new HashMap<>();
        for (String pair : uri.getRawQuery().split("&")) {
            int i = pair.indexOf('=');
            out.put(URLDecoder.decode(pair.substring(0, i), StandardCharsets.UTF_8), URLDecoder.decode(pair.substring(i + 1), StandardCharsets.UTF_8));
        }
        return out;
    }

    @Test void isWebsiteQrConnectNotOfficialAccountOrWeCom() {
        URI uri = client(new RecordingTransport()).authorizationUri("snsapi_login", "s t&+=");
        assertEquals("https://open.weixin.qq.com/connect/qrconnect", uri.getScheme() + "://" + uri.getHost() + uri.getPath());
        assertEquals("wechat_redirect", uri.getFragment());
        Map<String,String> q = query(uri);
        assertEquals(APP, q.get("appid"));
        assertNull(q.get("client_id"));
        assertEquals(REDIRECT, q.get("redirect_uri"));
        assertEquals("code", q.get("response_type"));
        assertEquals("snsapi_login", q.get("scope"));
        assertEquals("s t&+=", q.get("state"));
        assertFalse(uri.toString().contains(SECRET));
    }

    @Test void happyPathIncludesUnionIdAvatarAndOnlyReturnedOptionalFields() {
        RecordingTransport t = new RecordingTransport();
        t.enqueue("{\"access_token\":\"wx-token-1\",\"expires_in\":7200,\"refresh_token\":\"wx-refresh-1\",\"openid\":\"OPEN_WX_1\",\"scope\":\"snsapi_login\",\"unionid\":\"UNION_WX_1\"}");
        t.enqueue("{\"openid\":\"OPEN_WX_1\",\"nickname\":\"微信\\uD83D\\uDE00用户\",\"sex\":1,\"province\":\"广东\",\"city\":\"深圳\",\"country\":\"中国\",\"headimgurl\":\"https://thirdwx.qlogo.cn/x.png\",\"privilege\":[\"a\",{\"x\":1},\" b \\u0000\"],\"unionid\":\"UNION_WX_1\"}");
        WeChatApiClient c = client(t);
        OAuthToken token = c.exchangeCode("auth-code", REDIRECT);
        assertEquals("OPEN_WX_1", token.openId());
        assertEquals("UNION_WX_1", token.unionId());
        assertEquals(7200L, token.expiresIn());
        assertEquals("wx-refresh-1", token.refreshToken());
        SocialProfile p = c.fetchProfile(token);
        assertEquals("OPEN_WX_1", p.openId());
        assertEquals("UNION_WX_1", p.unionId());
        assertEquals("微信😀用户", p.nickname());
        assertEquals("https://thirdwx.qlogo.cn/x.png", p.avatarUrl());
        assertEquals(1, p.mapperProfile().get("sex").asInt());
        assertEquals("广东", p.mapperProfile().get("province").asText());
        assertEquals(1, p.mapperProfile().get("privilege").size());
        assertEquals("a", p.mapperProfile().get("privilege").get(0).asText());
        assertFalse(p.mapperProfile().has("email"));
        Map<String,String> tokenQ = query(t.requests.get(0));
        assertEquals(APP, tokenQ.get("appid")); assertEquals("authorization_code", tokenQ.get("grant_type"));
        Map<String,String> infoQ = query(t.requests.get(1));
        assertEquals("wx-token-1", infoQ.get("access_token")); assertEquals("OPEN_WX_1", infoQ.get("openid"));
        assertEquals("zh_CN", infoQ.get("lang"));
    }

    @Test void missingUnionIdAndAvatarAreAllowedAndNotSynthesised() {
        RecordingTransport t = new RecordingTransport();
        t.enqueue("{\"access_token\":\"wx-token-1\",\"expires_in\":7200,\"openid\":\"OPEN_WX_1\"}");
        t.enqueue("{\"openid\":\"OPEN_WX_1\",\"nickname\":\"nick\"}");
        WeChatApiClient c = client(t);
        OAuthToken token = c.exchangeCode("auth-code", REDIRECT);
        assertNull(token.unionId());
        SocialProfile p = c.fetchProfile(token);
        assertNull(p.unionId()); assertNull(p.avatarUrl());
        assertFalse(p.mapperProfile().has("unionid")); assertFalse(p.mapperProfile().has("headimgurl"));
        assertFalse(p.mapperProfile().has("sex")); assertFalse(p.mapperProfile().has("privilege"));
        assertEquals("nick", p.nickname());
    }

    @Test void unionIdConflictIsNotGuessed() {
        RecordingTransport t = new RecordingTransport();
        t.enqueue("{\"access_token\":\"t\",\"openid\":\"OPEN\",\"unionid\":\"U_TOKEN\"}");
        t.enqueue("{\"openid\":\"OPEN\",\"unionid\":\"U_PROFILE\"}");
        SocialProfile p = client(t).fetchProfile(client(t).exchangeCode("c", REDIRECT));
        assertNull(p.unionId()); assertFalse(p.mapperProfile().has("unionid"));
        RecordingTransport t2 = new RecordingTransport();
        t2.enqueue("{\"access_token\":\"t\",\"openid\":\"OPEN\",\"unionid\":\"U_TOKEN\"}");
        t2.enqueue("{\"openid\":\"OPEN\"}");
        SocialProfile p2 = client(t2).fetchProfile(client(t2).exchangeCode("c", REDIRECT));
        assertEquals("U_TOKEN", p2.unionId());
        assertEquals("U_TOKEN", p2.mapperProfile().get("unionid").asText());
    }

    @Test void tokenErrorCodesAreStrictlyMapped() {
        assertWechatError("{\"errcode\":40029,\"errmsg\":\"invalid code\"}", SocialMessages.INVALID_CODE);
        assertWechatError("{\"errcode\":40163,\"errmsg\":\"code been used\"}", SocialMessages.INVALID_CODE);
        assertWechatError("{\"errcode\":40029,\"errmsg\":\"code expired\"}", SocialMessages.EXPIRED_CODE);
        assertWechatError("{\"errcode\":40001,\"errmsg\":\"invalid credential, access_token is invalid\"}", SocialMessages.TOKEN_FAILED);
        assertWechatError("{\"errcode\":50001,\"errmsg\":\"upstream unavailable\"}", SocialMessages.TOKEN_FAILED);
        assertWechatError("{\"errcode\":0,\"errmsg\":\"ok\"}", SocialMessages.TOKEN_FAILED);
        assertWechatError("{\"access_token\":\"token-without-openid\"}", SocialMessages.TOKEN_FAILED);
    }
    private static void assertWechatError(String body, String expected) {
        RecordingTransport t = new RecordingTransport(); t.enqueue(body);
        SocialAuthException e = assertThrows(SocialAuthException.class, () -> client(t).exchangeCode("CODE_SHOULD_NOT_LEAK", REDIRECT));
        assertEquals(expected, e.getMessageKey());
        assertFalse(e.toString().contains("CODE_SHOULD_NOT_LEAK"));
        assertFalse(e.toString().contains("access_token"));
        assertNull(e.getCause());
    }

    @Test void profileRequiresSameOpenIdAndMapsErrorsSafely() {
        RecordingTransport mismatch = new RecordingTransport();
        mismatch.enqueue("{\"access_token\":\"t\",\"openid\":\"OPEN\"}");
        mismatch.enqueue("{\"openid\":\"OTHER\",\"nickname\":\"attacker\"}");
        WeChatApiClient c = client(mismatch);
        OAuthToken token = c.exchangeCode("c", REDIRECT);
        assertEquals(SocialMessages.PROFILE_FAILED, assertThrows(SocialAuthException.class, () -> c.fetchProfile(token)).getMessageKey());
        for (String body : new String[]{"{\"errcode\":40001,\"errmsg\":\"bad token\"}", "{\"errcode\":40003,\"errmsg\":\"bad openid\"}", "{\"errcode\":99999,\"errmsg\":\"no\"}", "{\"errcode\":0,\"errmsg\":\"ok\"}"}) {
            RecordingTransport t = new RecordingTransport(); t.enqueue(body);
            assertEquals(SocialMessages.PROFILE_FAILED, assertThrows(SocialAuthException.class, () -> client(t).fetchProfile(new OAuthToken("t", null, null, "OPEN", null))).getMessageKey());
        }
    }

    @Test void invalidOptionalTypesAreDroppedInsteadOfCoerced() {
        RecordingTransport t = new RecordingTransport();
        t.enqueue("{\"openid\":\"OPEN\",\"sex\":9,\"province\":{\"bad\":1},\"city\":true,\"country\":\"中国\",\"nickname\":42,\"headimgurl\":\"ftp://bad/x\",\"privilege\":\"not-array\"}");
        SocialProfile p = client(t).fetchProfile(new OAuthToken("t", null, null, "OPEN", null));
        assertNull(p.nickname()); assertNull(p.avatarUrl());
        assertFalse(p.mapperProfile().has("sex")); assertFalse(p.mapperProfile().has("province"));
        assertFalse(p.mapperProfile().has("city")); assertFalse(p.mapperProfile().has("privilege"));
        assertEquals("中国", p.mapperProfile().get("country").asText());
    }
}
