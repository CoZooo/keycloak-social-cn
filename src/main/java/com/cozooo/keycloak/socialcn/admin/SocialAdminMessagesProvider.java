package com.cozooo.keycloak.socialcn.admin;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.Locale;
import java.util.Properties;
import org.keycloak.Config;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.KeycloakSessionFactory;
import org.keycloak.theme.ThemeResourceProvider;
import org.keycloak.theme.ThemeResourceProviderFactory;

/** Adds the small set of message keys used by this provider's Admin Console controls. */
public class SocialAdminMessagesProvider implements ThemeResourceProviderFactory, ThemeResourceProvider {
    @Override public String getId() { return "social-cn-admin-messages"; }
    @Override public ThemeResourceProvider create(KeycloakSession session) { return this; }
    @Override public void init(Config.Scope config) {}
    @Override public void postInit(KeycloakSessionFactory factory) {}
    @Override public void close() {}

    @Override
    public Properties getMessages(String baseBundlename, Locale locale) throws IOException {
        // The Admin Console fetches its labels from /resources/{realm}/admin/{locale}
        // ("messages"); the console's messages.json endpoint uses "admin-messages".
        if (!"messages".equals(baseBundlename) && !"admin-messages".equals(baseBundlename)) {
            return new Properties();
        }
        return SocialAdminResources.load(locale);
    }
    @Override public URL getTemplate(String name) { return null; }
    @Override public InputStream getResourceAsStream(String path) { return null; }
}
