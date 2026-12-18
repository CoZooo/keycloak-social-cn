package com.cozooo.keycloak.socialcn.protocol;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.net.URI;

/** QQ Connect website-app OAuth 2.0 protocol. No implicit profile defaults or email claims. */
public final class QQApiClient {
    public static final String AUTH_URL = "https://graph.qq.com/oauth2.0/authorize";
    public static final String TOKEN_URL = "https://graph.qq.com/oauth2.0/token";
    public static final String ME_URL = "https://graph.qq.com/oauth2.0/me";
    public static final String USER_INFO_URL = "https://graph.qq.com/user/get_user_info";
    public static final String DEFAULT_SCOPE = "get_user_info";
    private static final String[] AVATAR_FALLBACKS = {"figureurl_qq_2", "figureurl_qq_1", "figureurl_qq", "figureurl_2", "figureurl_1", "figureurl"};

    private final String appId, appSecret, redirectUri;
    private final String authUrl, tokenUrl, meUrl, userInfoUrl;
    private final HttpTransport http;

    public QQApiClient(String appId, String appSecret, String redirectUri, HttpTransport http) {
        this(appId, appSecret, redirectUri, AUTH_URL, TOKEN_URL, ME_URL, USER_INFO_URL, http);
    }
    /** Explicit endpoint variant. Used for config overrides and isolated mock testing. */
    public QQApiClient(String appId, String appSecret, String redirectUri, String authUrl, String tokenUrl, String meUrl, String userInfoUrl, HttpTransport http) {
        if (appId == null || appId.isBlank() || appSecret == null || appSecret.isBlank()) throw new SocialAuthException(SocialMessages.CREDENTIALS_MISSING);
        this.appId = appId; this.appSecret = appSecret; this.redirectUri = redirectUri; this.http = http;
        this.authUrl = authUrl; this.tokenUrl = tokenUrl; this.meUrl = meUrl; this.userInfoUrl = userInfoUrl;
    }

    public URI authorizationUri(String scope, String state) {
        return new OAuthUri(authUrl).param("response_type", "code").param("client_id", appId)
                .param("redirect_uri", redirectUri).param("state", state).param("scope", scope).build();
    }

    public OAuthToken exchangeCode(String code, String redirectUri) {
        URI uri = new OAuthUri(tokenUrl).param("grant_type", "authorization_code").param("client_id", appId)
                .param("client_secret", appSecret).param("code", code).param("redirect_uri", redirectUri).param("fmt", "json").build();
        ObjectNode n = get(uri);
        if (OAuthResponseParser.isError(n, "error", "errcode")) {
            String error = n.path("error").asText("");
            if ("invalid_grant".equalsIgnoreCase(error) || "access_denied".equalsIgnoreCase(error)) {
                throw new SocialAuthException("access_denied".equalsIgnoreCase(error) ? SocialMessages.CANCELLED : SocialMessages.INVALID_CODE);
            }
            throw new SocialAuthException(SocialMessages.TOKEN_FAILED);
        }
        String token = ProfileSanitizer.validToken(text(n, "access_token"));
        if (token == null) throw new SocialAuthException(SocialMessages.TOKEN_FAILED);
        String refresh = ProfileSanitizer.validToken(text(n, "refresh_token"));
        Long expires = ProfileSanitizer.number(n, "expires_in");
        return new OAuthToken(token, refresh, expires, null, null);
    }

    public String fetchOpenId(OAuthToken token) {
        URI uri = new OAuthUri(meUrl).param("access_token", token.accessToken()).param("fmt", "json").build();
        ObjectNode n = get(uri);
        if (OAuthResponseParser.isError(n, "error", "errcode")) throw new SocialAuthException(SocialMessages.OPENID_FAILED);
        String clientId = text(n, "client_id");
        if (!appId.equals(clientId)) throw new SocialAuthException(SocialMessages.OPENID_FAILED);
        String openId = ProfileSanitizer.identifier(n, "openid");
        if (openId == null) throw new SocialAuthException(SocialMessages.OPENID_FAILED);
        return openId;
    }

    public SocialProfile fetchProfile(OAuthToken token, String openId) {
        URI uri = new OAuthUri(userInfoUrl).param("access_token", token.accessToken())
                .param("oauth_consumer_key", appId).param("openid", openId).param("fmt", "json").build();
        ObjectNode n = get(uri);
        if (!n.has("ret") || OAuthResponseParser.code(n, "ret") != 0) throw new SocialAuthException(SocialMessages.PROFILE_FAILED);

        ObjectNode profile = JsonNodeFactory.instance.objectNode();
        profile.put("openid", openId);
        String nickname = ProfileSanitizer.text(n, "nickname", 256);
        if (nickname != null) profile.put("nickname", nickname);
        String avatar = null;
        for (String field : AVATAR_FALLBACKS) {
            String url = ProfileSanitizer.avatar(n, field);
            if (url != null) { profile.put(field, url); if (avatar == null) avatar = url; }
        }
        String unionId = ProfileSanitizer.identifier(n, "unionid");
        if (unionId != null) profile.put("unionid", unionId);
        return new SocialProfile(openId, unionId, nickname, avatar, profile);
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
