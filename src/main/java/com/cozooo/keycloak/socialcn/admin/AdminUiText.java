package com.cozooo.keycloak.socialcn.admin;

import java.util.Locale;

/** Text shown as provider/mapper metadata and validation messages by the Admin Console. */
public final class AdminUiText {
    private AdminUiText() {}
    private static String text(String key) {
        String resourceKey = "socialCn" + Character.toUpperCase(key.charAt(0)) + key.substring(1);
        return SocialAdminResources.text(resourceKey, AdminUiLocale.current());
    }

    public static String qqName() { return text("qqName"); }
    public static String wechatName() { return text("wechatName"); }
    public static String qqHelp() { return text("qqHelp"); }
    public static String wechatHelp() { return text("wechatHelp"); }
    public static String mapperCategory() { return text("mapperCategory"); }
    public static String mapperDisplayType() { return text("mapperDisplayType"); }
    public static String mapperHelp() { return text("mapperHelp"); }
    public static String invalidProviderMode() { return text("invalidProviderMode"); }
    public static String invalidReviewMode() { return text("invalidReviewMode"); }
    public static String invalidBoolean(String key) { return String.format(text("invalidBoolean"), key); }
    public static String credentialsRequired() { return text("credentialsRequired"); }
}
