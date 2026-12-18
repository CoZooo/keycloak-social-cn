package com.cozooo.keycloak.socialcn.admin;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Properties;

/** Bilingual service-provider text. Only the currently resolved language is ever returned. */
public final class SocialAdminResources {
    private static final String BASE = "theme-resources/messages/social-cn-admin_";
    private SocialAdminResources() {}

    public static Properties load(Locale locale) throws IOException {
        String language = AdminUiLocale.isChinese(locale) ? "zh" : "en";
        Properties result = new Properties();
        ClassLoader loader = SocialAdminResources.class.getClassLoader();
        try (InputStream input = loader.getResourceAsStream(BASE + language + ".properties")) {
            if (input == null) throw new IOException("Missing bundled admin text: " + language);
            result.load(new InputStreamReader(input, StandardCharsets.UTF_8));
        }
        return result;
    }

    public static String text(String key, Locale locale) {
        try {
            String value = load(locale).getProperty(key);
            if (value != null && !value.isBlank()) return value;
        } catch (IOException ignored) {
            // Use a stable fallback below if a packaging error removed the bundle.
        }
        return key;
    }
}
