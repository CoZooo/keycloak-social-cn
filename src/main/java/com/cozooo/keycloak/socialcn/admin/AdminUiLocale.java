package com.cozooo.keycloak.socialcn.admin;

import java.util.Locale;
import java.util.Optional;
import org.keycloak.models.KeycloakSession;
import org.keycloak.services.resources.admin.AdminAuth;
import org.keycloak.services.resources.admin.AdminRoot;
import org.keycloak.utils.KeycloakSessionUtil;

/** Resolves the language used by the current Admin Console request, when one exists. */
public final class AdminUiLocale {
    private AdminUiLocale() {}

    public static Locale current() {
        try {
            KeycloakSession session = KeycloakSessionUtil.getKeycloakSession();
            if (session == null) return Locale.ENGLISH;
            Optional<AdminAuth> auth = AdminRoot.getRealmAdminAuth(session);
            Locale locale = session.getContext().resolveLocale(auth.map(AdminAuth::getUser).orElse(null));
            return locale == null ? Locale.ENGLISH : locale;
        } catch (RuntimeException ignored) {
            // Startup and non-HTTP callers have no admin request locale.
            return Locale.ENGLISH;
        }
    }

    public static boolean isChinese(Locale locale) {
        return locale != null && "zh".equalsIgnoreCase(locale.getLanguage());
    }
}
