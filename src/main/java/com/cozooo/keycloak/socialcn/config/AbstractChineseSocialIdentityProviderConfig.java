package com.cozooo.keycloak.socialcn.config;

import com.cozooo.keycloak.socialcn.admin.AdminUiText;
import java.util.Locale;
import org.keycloak.broker.oidc.OAuth2IdentityProviderConfig;
import org.keycloak.models.IdentityProviderShowInAccountConsole;
import org.keycloak.models.IdentityProviderModel;
import org.keycloak.models.IdentityProviderSyncMode;
import org.keycloak.models.RealmModel;

/** Shared persisted configuration. Secrets remain ordinary Keycloak secret config values. */
public abstract class AbstractChineseSocialIdentityProviderConfig extends OAuth2IdentityProviderConfig {
    public static final String MODE_KEY = "providerMode";
    public static final String REVIEW_MODE_KEY = "providerReviewMode";
    /** QQ OpenID endpoint override; defaults to the official QQ Connect endpoint. */
    public static final String QQ_OPENID_URL_KEY = "openidUrl";

    protected AbstractChineseSocialIdentityProviderConfig() { super(); }
    protected AbstractChineseSocialIdentityProviderConfig(IdentityProviderModel model) { super(model); }

    public SocialProviderMode mode() { return SocialProviderMode.fromConfig(getConfig().get(MODE_KEY)); }
    public void setMode(SocialProviderMode mode) {
        getConfig().put(MODE_KEY, mode.configValue());
        getConfig().put(REVIEW_MODE_KEY, Boolean.toString(mode == SocialProviderMode.REVIEW));
        if (mode == SocialProviderMode.DISABLED) setEnabled(false);
    }
    public boolean hasCredentials() {
        return trimToNull(super.getClientId()) != null && trimToNull(super.getClientSecret()) != null;
    }

    /** DISABLED is an additional server-side capability switch; native enabled remains authoritative too. */
    @Override
    public boolean isEnabled() { return super.isEnabled() && mode() != SocialProviderMode.DISABLED; }

    private boolean booleanConfig(String key, boolean fallback) {
        String raw = getConfig().get(key);
        if (raw == null || raw.isBlank()) return fallback;
        String value = raw.trim().toLowerCase(Locale.ROOT);
        if ("true".equals(value)) return true;
        if ("false".equals(value)) return false;
        throw new IllegalArgumentException(AdminUiText.invalidBoolean(key));
    }

    @Override
    public void validate(RealmModel realm) {
        super.validate(realm);
        final SocialProviderMode parsed;
        try {
            parsed = SocialProviderMode.parseStrict(getConfig().get(MODE_KEY));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(AdminUiText.invalidProviderMode());
        }
        final boolean review;
        try {
            // The native Admin Console switch is authoritative when it is present.
            review = booleanConfig(REVIEW_MODE_KEY, parsed == SocialProviderMode.REVIEW);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(AdminUiText.invalidReviewMode());
        }
        SocialProviderMode effective = !super.isEnabled() ? SocialProviderMode.DISABLED
                : (review ? SocialProviderMode.REVIEW : SocialProviderMode.ACTIVE);
        getConfig().put(MODE_KEY, effective.configValue());
        getConfig().put(REVIEW_MODE_KEY, Boolean.toString(review));
        if (effective == SocialProviderMode.DISABLED) {
            // getForLogin reads the persisted native enabled flag, not this subclass predicate.
            setEnabled(false);
        }
        if (!hasCredentials()) throw new IllegalArgumentException(AdminUiText.credentialsRequired());
    }

    /**
     * QQ OpenID endpoint. The default is applied by the QQ factory/provider; this
     * optional persisted override exists for private test deployments only.
     */
    public String getQqOpenIdUrl() { return getConfig().get(QQ_OPENID_URL_KEY); }
    public void setQqOpenIdUrl(String value) { getConfig().put(QQ_OPENID_URL_KEY, value); }

    public void applyDefaults(String authorisation, String token, String userInfo, String defaultScope) {
        if (getAuthorizationUrl() == null || getAuthorizationUrl().isBlank()) setAuthorizationUrl(authorisation);
        if (getTokenUrl() == null || getTokenUrl().isBlank()) setTokenUrl(token);
        if (getUserInfoUrl() == null || getUserInfoUrl().isBlank()) setUserInfoUrl(userInfo);
        if (getDefaultScope() == null || getDefaultScope().isBlank()) setDefaultScope(defaultScope);
        if (getConfig().get(MODE_KEY) == null || getConfig().get(MODE_KEY).isBlank()) setMode(SocialProviderMode.ACTIVE);
        if (getConfig().get("syncMode") == null || getConfig().get("syncMode").isBlank()) setSyncMode(IdentityProviderSyncMode.IMPORT);
        if (getConfig().get(IdentityProviderModel.SHOW_IN_ACCOUNT_CONSOLE) == null
                || getConfig().get(IdentityProviderModel.SHOW_IN_ACCOUNT_CONSOLE).isBlank()) {
            getConfig().put(IdentityProviderModel.SHOW_IN_ACCOUNT_CONSOLE, IdentityProviderShowInAccountConsole.ALWAYS.name());
        }
        if (super.getClientId() == null) setClientId("");
        if (super.getClientSecret() == null) setClientSecret("");
    }

    protected static String trimToNull(String s) {
        if (s == null) return null;
        String t = s.trim(); return t.isEmpty() ? null : t;
    }
}
