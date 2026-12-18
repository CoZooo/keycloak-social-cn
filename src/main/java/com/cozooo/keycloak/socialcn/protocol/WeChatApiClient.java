package com.cozooo.keycloak.socialcn.protocol;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.net.URI;
import java.util.Locale;

/** WeChat Open Platform website application (qrconnect) OAuth 2.0 protocol. */
public final class WeChatApiClient {
    public static final String AUTH_URL = "https://open.weixin.qq.com/connect/qrconnect";
    public static final String TOKEN_URL = "https://api.weixin.qq.com/sns/oauth2/access_token";
    public static final String USER_INFO_URL = "https://api.weixin.qq.com/sns/userinfo";
    public static final String DEFAULT_SCOPE = "snsapi_login";

    private final String appId, appSecret, redirectUri;
    private final String authUrl, tokenUrl, userInfoUrl;
    private final HttpTransport http;

    public WeChatApiClient(String appId, String appSecret, String redirectUri, HttpTransport http) {
        this(appId, appSecret, redirectUri, AUTH_URL, TOKEN_URL, USER_INFO_URL, http);
    }
    /** Explicit endpoint variant. Used for config overrides and isolated mock testing. */
    public WeChatApiClient(String appId, String appSecret, String redirectUri, String authUrl, String tokenUrl, String userInfoUrl, HttpTransport http) {
        if (appId == null || appId.isBlank() || appSecret == null || appSecret.isBlank()) throw new SocialAuthException(SocialMessages.CREDENTIALS_MISSING);
        this.appId = appId; this.appSecret = appSecret; this.redirectUri = redirectUri; this.http = http;
        this.authUrl = authUrl; this.tokenUrl = tokenUrl; this.userInfoUrl = userInfoUrl;
    }

    public URI authorizationUri(String scope, String state) {
        return new OAuthUri(authUrl).param("appid", appId).param("redirect_uri", redirectUri)
                .param("response_type", "code").param("scope", scope).param("state", state).fragment("wechat_redirect").build();
    }

    public OAuthToken exchangeCode(String code, String redirectUri) {
        URI uri = new OAuthUri(tokenUrl).param("appid", appId).param("secret", appSecret)
                .param("code", code).param("grant_type", "authorization_code").build();
        ObjectNode n = get(uri);
        checkErrors(n, true);
        String token = ProfileSanitizer.validToken(text(n, "access_token"));
        String openId = ProfileSanitizer.identifier(n, "openid");
        if (token == null || openId == null) throw new SocialAuthException(SocialMessages.TOKEN_FAILED);
        String refresh = ProfileSanitizer.validToken(text(n, "refresh_token"));
        Long expires = ProfileSanitizer.number(n, "expires_in");
        String unionId = ProfileSanitizer.identifier(n, "unionid");
        return new OAuthToken(token, refresh, expires, openId, unionId);
    }

    public SocialProfile fetchProfile(OAuthToken token) {
        URI uri = new OAuthUri(userInfoUrl).param("access_token", token.accessToken())
                .param("openid", token.openId()).param("lang", "zh_CN").build();
        ObjectNode n = get(uri);
        checkErrors(n, false);
        String returnedOpenId = ProfileSanitizer.identifier(n, "openid");
        if (returnedOpenId == null || !returnedOpenId.equals(token.openId())) throw new SocialAuthException(SocialMessages.PROFILE_FAILED);

        ObjectNode profile = JsonNodeFactory.instance.objectNode();
        profile.put("openid", returnedOpenId);
        String nickname = ProfileSanitizer.text(n, "nickname", 256);
        if (nickname != null) profile.put("nickname", nickname);
        String avatar = ProfileSanitizer.avatar(n, "headimgurl");
        if (avatar != null) profile.put("headimgurl", avatar);

        // Only fields actually returned by the authorised userinfo call are copied; no defaults invented.
        for (String field : new String[]{"sex", "province", "city", "country"}) {
            JsonNode value = n.get(field);
            if (value == null || value.isNull()) continue;
            if (field.equals("sex")) {
                Long sex = ProfileSanitizer.number(n, field);
                if (sex != null && sex >= 0 && sex <= 2) profile.put(field, sex.intValue());
            } else {
                String safe = ProfileSanitizer.text(n, field, 128);
                if (safe != null) profile.put(field, safe);
            }
        }
        ArrayNode privilege = ProfileSanitizer.privileges(n);
        if (privilege != null) profile.set("privilege", privilege);

        String profileUnion = ProfileSanitizer.identifier(n, "unionid");
        String unionId = profileUnion != null ? profileUnion : token.unionId();
        if (token.unionId() != null && profileUnion != null && !token.unionId().equals(profileUnion)) unionId = null;
        if (unionId != null) profile.put("unionid", unionId);
        return new SocialProfile(returnedOpenId, unionId, nickname, avatar, profile);
    }

    private void checkErrors(ObjectNode n, boolean tokenPhase) {
        JsonNode errcode = n.get("errcode");
        if (errcode == null || errcode.isNull()) return;
        long code = OAuthResponseParser.code(n, "errcode");
        if (code == 0) return;
        if (tokenPhase && (code == 40029 || code == 40163)) {
            String errmsg = n.path("errmsg").asText("").toLowerCase(Locale.ROOT);
            throw new SocialAuthException(errmsg.contains("expired") ? SocialMessages.EXPIRED_CODE : SocialMessages.INVALID_CODE);
        }
        if (!tokenPhase && (code == 40001 || code == 42001 || code == 42003 || code == 40003)) {
            throw new SocialAuthException(SocialMessages.PROFILE_FAILED);
        }
        throw new SocialAuthException(tokenPhase ? SocialMessages.TOKEN_FAILED : SocialMessages.PROFILE_FAILED);
    }

    private ObjectNode get(URI uri) {
        final HttpTransport.Response response;
        try { response = http.get(uri); }
        catch (IOException e) { throw new SocialAuthException(SocialMessages.SERVICE_UNAVAILABLE); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new SocialAuthException(SocialMessages.SERVICE_UNAVAILABLE); }
        if (response == null || response.status() < 200 || response.status() >= 300) throw new SocialAuthException(SocialMessages.SERVICE_UNAVAILABLE);
        return OAuthResponseParser.parseObject(response.body());
    }
    private static String text(JsonNode n, String field) {
        JsonNode v = n.get(field); return v != null && v.isValueNode() && !v.isNull() ? v.asText() : null;
    }
}
