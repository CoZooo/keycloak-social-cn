package com.cozooo.keycloak.socialcn.protocol;

/** In-memory token data. toString never includes the token and it is never logged. */
public final class OAuthToken {
    private final String accessToken;
    private final String refreshToken;
    private final Long expiresIn;
    private final String openId;
    private final String unionId;

    public OAuthToken(String accessToken, String refreshToken, Long expiresIn, String openId, String unionId) {
        this.accessToken = accessToken; this.refreshToken = refreshToken; this.expiresIn = expiresIn;
        this.openId = openId; this.unionId = unionId;
    }
    public String accessToken() { return accessToken; }
    public String refreshToken() { return refreshToken; }
    public Long expiresIn() { return expiresIn; }
    public String openId() { return openId; }
    public String unionId() { return unionId; }
    @Override public String toString() { return "OAuthToken[redacted]"; }
}
