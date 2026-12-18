package com.cozooo.keycloak.socialcn.provider;

import com.cozooo.keycloak.socialcn.admin.AdminUiText;
import com.cozooo.keycloak.socialcn.config.AbstractChineseSocialIdentityProviderConfig;
import com.cozooo.keycloak.socialcn.config.WeChatIdentityProviderConfig;
import com.cozooo.keycloak.socialcn.protocol.WeChatApiClient;
import java.util.List;
import org.keycloak.broker.provider.AbstractIdentityProviderFactory;
import org.keycloak.broker.social.SocialIdentityProviderFactory;
import org.keycloak.models.IdentityProviderModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.provider.ProviderConfigProperty;

public class WeChatIdentityProviderFactory extends AbstractIdentityProviderFactory<WeChatIdentityProvider>
        implements SocialIdentityProviderFactory<WeChatIdentityProvider> {
    public static final String PROVIDER_ID = "wechat";

    @Override public String getId() { return PROVIDER_ID; }
    @Override public String getName() { return AdminUiText.wechatName(); }
    @Override public String getHelpText() { return AdminUiText.wechatHelp(); }

    @Override
    public WeChatIdentityProvider create(KeycloakSession session, IdentityProviderModel model) {
        return new WeChatIdentityProvider(session, new WeChatIdentityProviderConfig(model));
    }
    @Override
    public WeChatIdentityProviderConfig createConfig() {
        WeChatIdentityProviderConfig c = new WeChatIdentityProviderConfig();
        c.setProviderId(PROVIDER_ID);
        c.setAlias(PROVIDER_ID);
        c.applyDefaults(WeChatApiClient.AUTH_URL, WeChatApiClient.TOKEN_URL, WeChatApiClient.USER_INFO_URL, WeChatApiClient.DEFAULT_SCOPE);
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
