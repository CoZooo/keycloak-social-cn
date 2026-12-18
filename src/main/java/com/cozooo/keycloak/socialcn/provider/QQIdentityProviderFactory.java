package com.cozooo.keycloak.socialcn.provider;

import com.cozooo.keycloak.socialcn.config.QQIdentityProviderConfig;
import com.cozooo.keycloak.socialcn.admin.AdminUiText;
import com.cozooo.keycloak.socialcn.config.AbstractChineseSocialIdentityProviderConfig;
import com.cozooo.keycloak.socialcn.protocol.QQApiClient;
import java.util.List;
import org.keycloak.broker.provider.AbstractIdentityProviderFactory;
import org.keycloak.broker.social.SocialIdentityProviderFactory;
import org.keycloak.models.IdentityProviderModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.provider.ProviderConfigProperty;

public class QQIdentityProviderFactory extends AbstractIdentityProviderFactory<QQIdentityProvider>
        implements SocialIdentityProviderFactory<QQIdentityProvider> {
    public static final String PROVIDER_ID = "qq";

    @Override public String getId() { return PROVIDER_ID; }
    @Override public String getName() { return AdminUiText.qqName(); }
    @Override public String getHelpText() { return AdminUiText.qqHelp(); }

    @Override
    public QQIdentityProvider create(KeycloakSession session, IdentityProviderModel model) {
        return new QQIdentityProvider(session, new QQIdentityProviderConfig(model));
    }
    @Override
    public QQIdentityProviderConfig createConfig() {
        QQIdentityProviderConfig c = new QQIdentityProviderConfig();
        c.setProviderId(PROVIDER_ID);
        c.setAlias(PROVIDER_ID);
        c.applyDefaults(QQApiClient.AUTH_URL, QQApiClient.TOKEN_URL, QQApiClient.USER_INFO_URL, QQApiClient.DEFAULT_SCOPE);
        if (c.getQqOpenIdUrl() == null || c.getQqOpenIdUrl().isBlank()) c.setQqOpenIdUrl(QQApiClient.ME_URL);
        c.setEnabled(true);
        c.setStoreToken(false);
        c.setTrustEmail(false);
        return c;
    }
    @Override
    public List<ProviderConfigProperty> getConfigProperties() {
        ProviderConfigProperty review = new ProviderConfigProperty();
        review.setName(AbstractChineseSocialIdentityProviderConfig.REVIEW_MODE_KEY);
        review.setLabel("socialCnReviewModeLabel");
        review.setHelpText("socialCnReviewModeHelp");
        review.setType(ProviderConfigProperty.BOOLEAN_TYPE);
        review.setDefaultValue("false");

        return List.of(review);
    }
}
