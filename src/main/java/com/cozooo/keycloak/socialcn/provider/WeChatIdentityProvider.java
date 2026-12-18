package com.cozooo.keycloak.socialcn.provider;

import java.net.URI;
import org.keycloak.models.KeycloakSession;
import com.cozooo.keycloak.socialcn.config.WeChatIdentityProviderConfig;
import com.cozooo.keycloak.socialcn.protocol.SocialProfile;
import com.cozooo.keycloak.socialcn.protocol.WeChatApiClient;
import com.cozooo.keycloak.socialcn.protocol.OAuthToken;

public class WeChatIdentityProvider extends AbstractChineseSocialIdentityProvider<WeChatIdentityProviderConfig> {
    public WeChatIdentityProvider(KeycloakSession session, WeChatIdentityProviderConfig config) {
        super(session, config);
        config.applyDefaults(WeChatApiClient.AUTH_URL, WeChatApiClient.TOKEN_URL, WeChatApiClient.USER_INFO_URL, WeChatApiClient.DEFAULT_SCOPE);
    }
    @Override protected String getDefaultScopesOverride() { return WeChatApiClient.DEFAULT_SCOPE; }
    private WeChatApiClient api(String redirectUri) {
        WeChatIdentityProviderConfig c = getConfig();
        return new WeChatApiClient(c.getClientId(), c.getClientSecret(), redirectUri,
                c.getAuthorizationUrl(), c.getTokenUrl(), c.getUserInfoUrl(), http);
    }
    @Override protected String getUsernamePrefix() { return "wechat-"; }
    @Override protected URI buildAuthorizationUri(String scope, String state, String redirectUri) {
        return api(redirectUri).authorizationUri(scope, state);
    }
    @Override protected AuthResult authenticateCode(String code, String redirectUri) {
        WeChatApiClient api = api(redirectUri);
        OAuthToken token = api.exchangeCode(code, redirectUri);
        SocialProfile profile = api.fetchProfile(token);
        return new AuthResult(token, profile);
    }
}
