package com.cozooo.keycloak.socialcn.config;

import org.keycloak.models.IdentityProviderModel;

public class WeChatIdentityProviderConfig extends AbstractChineseSocialIdentityProviderConfig {
    public WeChatIdentityProviderConfig() { super(); }
    public WeChatIdentityProviderConfig(IdentityProviderModel model) { super(model); }
}
