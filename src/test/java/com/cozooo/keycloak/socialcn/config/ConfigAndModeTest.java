package com.cozooo.keycloak.socialcn.config;

import static org.junit.jupiter.api.Assertions.*;
import java.lang.reflect.Proxy;
import org.junit.jupiter.api.Test;
import org.keycloak.models.IdentityProviderModel;
import org.keycloak.models.IdentityProviderSyncMode;
import org.keycloak.models.RealmModel;
import com.cozooo.keycloak.socialcn.provider.QQIdentityProviderFactory;
import com.cozooo.keycloak.socialcn.provider.WeChatIdentityProviderFactory;

class ConfigAndModeTest {
    private static final RealmModel REALM = (RealmModel) Proxy.newProxyInstance(RealmModel.class.getClassLoader(), new Class<?>[]{RealmModel.class}, (p,m,a) -> {
        if (m.getReturnType() == boolean.class) return false;
        if (m.getReturnType() == int.class) return 0;
        if (m.getReturnType() == long.class) return 0L;
        return null;
    });

    @Test void activeIsDefaultAndCredentialsAreRequired() {
        QQIdentityProviderConfig c = new QQIdentityProviderFactory().createConfig();
        assertEquals(SocialProviderMode.ACTIVE, c.mode());
        assertEquals("", c.getClientId()); assertEquals("", c.getClientSecret());
        assertFalse(c.hasCredentials());
        assertThrows(IllegalArgumentException.class, () -> c.validate(REALM));
        assertEquals("https://graph.qq.com/oauth2.0/authorize", c.getAuthorizationUrl());
        assertEquals("https://graph.qq.com/oauth2.0/token", c.getTokenUrl());
        assertEquals("https://graph.qq.com/user/get_user_info", c.getUserInfoUrl());
        assertEquals("get_user_info", c.getDefaultScope());
        assertFalse(c.isStoreToken()); assertFalse(c.isTrustEmail());
        assertEquals(IdentityProviderSyncMode.IMPORT, c.getSyncMode());
        assertEquals("qq", c.getProviderId());
        c.setClientId("placeholder-app"); c.setClientSecret("placeholder-secret");
        assertDoesNotThrow(() -> c.validate(REALM));
        assertTrue(c.isEnabled());
        WeChatIdentityProviderConfig w = new WeChatIdentityProviderFactory().createConfig();
        assertEquals(SocialProviderMode.ACTIVE, w.mode());
        assertEquals("snsapi_login", w.getDefaultScope());
        assertEquals("wechat", w.getProviderId());
        assertEquals("https://open.weixin.qq.com/connect/qrconnect", w.getAuthorizationUrl());
        assertThrows(IllegalArgumentException.class, () -> w.validate(REALM));
        w.setMode(SocialProviderMode.REVIEW);
        assertThrows(IllegalArgumentException.class, () -> w.validate(REALM));
        w.setClientId("any-value"); w.setClientSecret("any-other-value");
        assertDoesNotThrow(() -> w.validate(REALM));
    }

    @Test void everyModeRequiresBothTrimmedCredentialsAndInvalidModesAreRejected() {
        QQIdentityProviderConfig c = new QQIdentityProviderFactory().createConfig();
        c.setMode(SocialProviderMode.ACTIVE);
        assertThrows(IllegalArgumentException.class, () -> c.validate(REALM));
        c.setClientId("APP"); assertThrows(IllegalArgumentException.class, () -> c.validate(REALM));
        c.setClientId("   "); c.setClientSecret("SECRET"); assertThrows(IllegalArgumentException.class, () -> c.validate(REALM));
        c.setClientId("APP"); c.setClientSecret("SECRET"); assertDoesNotThrow(() -> c.validate(REALM));
        c.setMode(SocialProviderMode.REVIEW);
        c.setClientId("placeholder-app"); c.setClientSecret("placeholder-secret");
        assertDoesNotThrow(() -> c.validate(REALM));
        c.setClientSecret("  "); assertThrows(IllegalArgumentException.class, () -> c.validate(REALM));
        c.setMode(SocialProviderMode.DISABLED); assertThrows(IllegalArgumentException.class, () -> c.validate(REALM));
        c.setMode(SocialProviderMode.ACTIVE); c.setClientSecret("SECRET");
        for (String bad : new String[]{"inactive", "super-active", "disabled-please", "review2", "garbage"}) {
            c.getConfig().put(AbstractChineseSocialIdentityProviderConfig.MODE_KEY, bad);
            assertThrows(IllegalArgumentException.class, () -> c.validate(REALM));
            assertEquals(SocialProviderMode.REVIEW, c.mode());
        }
    }

    @Test void storeTokenTrustEmailAndSyncAreNotOverwritten() {
        QQIdentityProviderConfig c = new QQIdentityProviderFactory().createConfig();
        c.setStoreToken(true); c.setTrustEmail(true); c.setSyncMode(IdentityProviderSyncMode.FORCE);
        c.applyDefaults("https://graph.qq.com/oauth2.0/authorize", "https://graph.qq.com/oauth2.0/token", "https://graph.qq.com/user/get_user_info", "get_user_info");
        assertTrue(c.isStoreToken()); assertTrue(c.isTrustEmail()); assertEquals(IdentityProviderSyncMode.FORCE, c.getSyncMode());
        // Runtime copy used by the provider must preserve persisted settings as well.
        IdentityProviderModel m = new IdentityProviderModel(c);
        QQIdentityProviderConfig copy = new QQIdentityProviderConfig(m);
        copy.applyDefaults("https://graph.qq.com/oauth2.0/authorize", "https://graph.qq.com/oauth2.0/token", "https://graph.qq.com/user/get_user_info", "get_user_info");
        assertTrue(copy.isStoreToken()); assertTrue(copy.isTrustEmail()); assertEquals(IdentityProviderSyncMode.FORCE, copy.getSyncMode());
    }

    @Test void disabledAndNativeVisibilityFlagsRemainAuthoritative() {
        QQIdentityProviderConfig c = new QQIdentityProviderFactory().createConfig();
        assertTrue(c.isEnabled());
        c.setMode(SocialProviderMode.DISABLED); assertFalse(c.isEnabled());
        c.setMode(SocialProviderMode.REVIEW); c.setEnabled(false); assertFalse(c.isEnabled());
        c.setEnabled(true); c.setHideOnLogin(true); assertEquals(Boolean.TRUE, c.isHideOnLogin());
        assertTrue(c.isEnabled());
        c.setLinkOnly(true); assertEquals(Boolean.TRUE, c.isLinkOnly());
    }

    @Test void disabledValidationPersistsNativeFalseWithoutOverridingAdminHiddenOrDisabled() {
        QQIdentityProviderConfig c = new QQIdentityProviderFactory().createConfig();
        c.setClientId("APP"); c.setClientSecret("SECRET");
        c.setMode(SocialProviderMode.DISABLED);
        c.validate(REALM);
        assertFalse(c.isEnabled(), "validated server-side lock must hide DISABLED from native getForLogin");
        c.setMode(SocialProviderMode.REVIEW);
        c.setEnabled(false); c.validate(REALM); assertFalse(c.isEnabled());
        c.setEnabled(true); c.validate(REALM); assertTrue(c.isEnabled());
        c.setHideOnLogin(true); c.validate(REALM); assertTrue(c.isHideOnLogin());
        c.setMode(SocialProviderMode.ACTIVE); c.setClientId("APP"); c.setClientSecret("SECRET"); c.setEnabled(true); c.validate(REALM);
        assertTrue(c.isEnabled()); assertTrue(c.isHideOnLogin());
        c.setMode(SocialProviderMode.REVIEW); c.setStoreToken(true); c.setTrustEmail(true);
        c.validate(REALM); assertTrue(c.isStoreToken()); assertTrue(c.isTrustEmail());
    }

    @Test void canonicalModeCodesAndStrictParsing() {
        assertEquals(SocialProviderMode.DISABLED, SocialProviderMode.parseStrict("DISABLED"));
        assertEquals(SocialProviderMode.REVIEW, SocialProviderMode.parseStrict("REVIEW"));
        assertEquals(SocialProviderMode.ACTIVE, SocialProviderMode.parseStrict("ACTIVE"));
        assertThrows(IllegalArgumentException.class, () -> SocialProviderMode.parseStrict("Disabled / 禁用"));
        assertThrows(IllegalArgumentException.class, () -> SocialProviderMode.parseStrict("Platform review mode / 开放平台审核模式"));
        assertThrows(IllegalArgumentException.class, () -> SocialProviderMode.parseStrict("Active / 正式登录模式"));
        assertEquals(SocialProviderMode.REVIEW, SocialProviderMode.fromConfig("Platform review mode / 开放平台审核模式"));
        assertEquals(SocialProviderMode.ACTIVE, SocialProviderMode.parseStrict(null));
        assertEquals(SocialProviderMode.ACTIVE, SocialProviderMode.parseStrict("  "));
        assertEquals(SocialProviderMode.ACTIVE, SocialProviderMode.fromConfig(null));
        assertEquals(SocialProviderMode.REVIEW, SocialProviderMode.fromConfig("garbage"));
        assertThrows(IllegalArgumentException.class, () -> SocialProviderMode.parseStrict("contains active word"));
    }

    @Test void providerFactoriesExposeLanguageIndependentBooleanSwitches() {
        for (var props : java.util.List.of(new QQIdentityProviderFactory().getConfigProperties(),
                new WeChatIdentityProviderFactory().getConfigProperties())) {
            assertEquals(java.util.List.of("providerReviewMode"),
                    props.stream().map(p -> p.getName()).toList());
            assertEquals(java.util.List.of(org.keycloak.provider.ProviderConfigProperty.BOOLEAN_TYPE),
                    props.stream().map(p -> p.getType()).toList());
            assertEquals(java.util.List.of("false"), props.stream().map(p -> p.getDefaultValue()).toList());
            assertEquals(java.util.List.of("socialCnReviewModeLabel"),
                    props.stream().map(p -> p.getLabel()).toList());
            for (var prop : props) {
                assertNull(prop.getOptions());
                assertTrue(prop.getLabel().startsWith("socialCn"));
                assertTrue(prop.getHelpText().startsWith("socialCn"));
            }
        }
    }

    @Test void reviewSwitchControlsCanonicalModeAndNativeEnabledWins() {
        QQIdentityProviderConfig c = new QQIdentityProviderFactory().createConfig();
        c.setClientId("APP"); c.setClientSecret("SECRET");
        c.getConfig().put(AbstractChineseSocialIdentityProviderConfig.REVIEW_MODE_KEY, "true");
        c.validate(REALM);
        assertEquals(SocialProviderMode.REVIEW, c.mode()); assertTrue(c.isEnabled());
        c.setEnabled(false); c.validate(REALM);
        assertEquals(SocialProviderMode.DISABLED, c.mode()); assertFalse(c.isEnabled());
        assertEquals("true", c.getConfig().get(AbstractChineseSocialIdentityProviderConfig.REVIEW_MODE_KEY));
        c.setEnabled(true); c.validate(REALM);
        assertEquals(SocialProviderMode.REVIEW, c.mode()); assertTrue(c.isEnabled());
        c.getConfig().put(AbstractChineseSocialIdentityProviderConfig.REVIEW_MODE_KEY, "not-a-boolean");
        assertThrows(IllegalArgumentException.class, () -> c.validate(REALM));
    }

    @Test void accountConsoleAndScopeRemainNativeProperties() {
        QQIdentityProviderConfig c = new QQIdentityProviderFactory().createConfig();
        c.setClientId("APP"); c.setClientSecret("SECRET");
        c.validate(REALM);
        assertEquals("ALWAYS", c.getConfig().get(IdentityProviderModel.SHOW_IN_ACCOUNT_CONSOLE));
        assertEquals("get_user_info", c.getConfig().get("defaultScope"));
        c.getConfig().put(IdentityProviderModel.SHOW_IN_ACCOUNT_CONSOLE, "NEVER");
        c.validate(REALM);
        assertEquals("NEVER", c.getConfig().get(IdentityProviderModel.SHOW_IN_ACCOUNT_CONSOLE));
        c.getConfig().put(IdentityProviderModel.SHOW_IN_ACCOUNT_CONSOLE, "WHEN_LINKED");
        c.validate(REALM);
        assertEquals("WHEN_LINKED", c.getConfig().get(IdentityProviderModel.SHOW_IN_ACCOUNT_CONSOLE));
        assertFalse(c.getConfig().containsKey("accountConsoleVisible"));
        assertFalse(c.getConfig().containsKey("accountConsoleWhenLinkedOnly"));
    }
}
