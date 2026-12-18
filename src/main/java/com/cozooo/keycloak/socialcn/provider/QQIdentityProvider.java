package com.cozooo.keycloak.socialcn.provider;

import java.net.URI;
import org.keycloak.models.KeycloakSession;
import com.cozooo.keycloak.socialcn.config.QQIdentityProviderConfig;
import com.cozooo.keycloak.socialcn.protocol.QQApiClient;
import com.cozooo.keycloak.socialcn.protocol.SocialProfile;
import com.cozooo.keycloak.socialcn.protocol.OAuthToken;

public class QQIdentityProvider extends AbstractChineseSocialIdentityProvider<QQIdentityProviderConfig> {
    public QQIdentityProvider(KeycloakSession session, QQIdentityProviderConfig config) {
        super(session, config);
        config.applyDefaults(QQApiClient.AUTH_URL, QQApiClient.TOKEN_URL, QQApiClient.USER_INFO_URL, QQApiClient.DEFAULT_SCOPE);
        if (config.getQqOpenIdUrl() == null || config.getQqOpenIdUrl().isBlank()) config.setQqOpenIdUrl(QQApiClient.ME_URL);
    }
    private QQApiClient api(String redirectUri) {
        QQIdentityProviderConfig c = getConfig();
        return new QQApiClient(c.getClientId(), c.getClientSecret(), redirectUri,
                c.getAuthorizationUrl(), c.getTokenUrl(), c.getQqOpenIdUrl(), c.getUserInfoUrl(), http);
    }
    @Override protected String getDefaultScopesOverride() { return QQApiClient.DEFAULT_SCOPE; }
    @Override protected String getUsernamePrefix() { return "qq-"; }
    @Override protected URI buildAuthorizationUri(String scope, String state, String redirectUri) {
        return api(redirectUri).authorizationUri(scope, state);
    }
    @Override protected AuthResult authenticateCode(String code, String redirectUri) {
        QQApiClient api = api(redirectUri);
        OAuthToken token = api.exchangeCode(code, redirectUri);
        String openId = api.fetchOpenId(token);
        SocialProfile profile = api.fetchProfile(token, openId);
        return new AuthResult(token, profile);
    }
}
