package com.cozooo.keycloak.socialcn.admin;

import static org.junit.jupiter.api.Assertions.*;
import java.util.Locale;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import com.cozooo.keycloak.socialcn.provider.QQIdentityProviderFactory;
import com.cozooo.keycloak.socialcn.provider.WeChatIdentityProviderFactory;
import org.keycloak.provider.ProviderConfigProperty;
import org.keycloak.broker.provider.IdentityProviderMapper;

class AdminMessagesTest {
    @Test void resolvesOnlyTheRequestedLanguage() throws Exception {
        Properties en = new SocialAdminMessagesProvider().getMessages("admin-messages", Locale.ENGLISH);
        Properties zh = new SocialAdminMessagesProvider().getMessages("admin-messages", Locale.SIMPLIFIED_CHINESE);
        assertEquals("Platform review mode", en.getProperty("socialCnReviewModeLabel"));
        assertEquals("开放平台审核模式", zh.getProperty("socialCnReviewModeLabel"));
        assertFalse(en.containsKey("socialCnDefaultScopeLabel"));
        assertFalse(zh.containsKey("socialCnAccountConsoleVisibleLabel"));
        assertEquals("WeChat", en.getProperty("socialCnWechatName"));
        assertEquals("微信", zh.getProperty("socialCnWechatName"));
        assertFalse(en.getProperty("socialCnReviewModeLabel").contains("审核"));
        assertFalse(zh.getProperty("socialCnReviewModeLabel").contains("Platform"));
        for (String key : en.stringPropertyNames()) {
            assertTrue(zh.containsKey(key), key); assertFalse(en.getProperty(key).isBlank(), key); assertFalse(zh.getProperty(key).isBlank(), key);
        }
        assertTrue(new SocialAdminMessagesProvider().getMessages("login", Locale.SIMPLIFIED_CHINESE).isEmpty());
    }

    @Test void everyCustomFormLabelAndHelpResolvesInBothLanguages() throws Exception {
        Properties en = new SocialAdminMessagesProvider().getMessages("admin-messages", Locale.ENGLISH);
        Properties zh = new SocialAdminMessagesProvider().getMessages("admin-messages", Locale.SIMPLIFIED_CHINESE);
        assertPropertiesResolve(en, zh, new QQIdentityProviderFactory().getConfigProperties());
        assertPropertiesResolve(en, zh, new WeChatIdentityProviderFactory().getConfigProperties());
        IdentityProviderMapper mapper = new com.cozooo.keycloak.socialcn.mapper.SocialProfileAttributeMapper();
        for (String text : new String[]{mapper.getDisplayCategory(), mapper.getDisplayType(), mapper.getHelpText()}) assertFalse(text.isBlank());
    }

    @Test void resolvesAdminMetadataWithoutAnHttpRequest() {
        assertEquals("QQ", AdminUiText.qqName());
        assertEquals("WeChat", AdminUiText.wechatName());
        assertTrue(AdminUiText.mapperHelp().contains("QQ"));
        assertTrue(SocialAdminResources.text("socialCnQqHelp", Locale.SIMPLIFIED_CHINESE).contains("APP ID"));
        assertTrue(SocialAdminResources.text("socialCnQqHelp", Locale.ENGLISH).contains("QQ Connect"));
    }
    @Test void servesTheBundleUsedByAdminConsoleResourceMessages() throws Exception {
        Properties zh = new SocialAdminMessagesProvider().getMessages("messages", Locale.SIMPLIFIED_CHINESE);
        assertEquals("开放平台审核模式", zh.getProperty("socialCnReviewModeLabel"));
        assertEquals("微信", zh.getProperty("socialCnWechatName"));
    }
    private static void assertPropertiesResolve(Properties en, Properties zh, java.util.List<ProviderConfigProperty> properties) {
        for (ProviderConfigProperty property : properties) {
            for (String messageKey : new String[]{property.getLabel(), property.getHelpText()}) {
                assertNotNull(messageKey, property.getName());
                assertFalse(en.getProperty(messageKey, "").isBlank(), messageKey);
                assertFalse(zh.getProperty(messageKey, "").isBlank(), messageKey);
            }
        }
    }

}
