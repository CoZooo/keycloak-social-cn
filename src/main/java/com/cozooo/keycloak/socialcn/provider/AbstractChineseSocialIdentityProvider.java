package com.cozooo.keycloak.socialcn.provider;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Cookie;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriBuilder;
import jakarta.ws.rs.core.UriInfo;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import org.jboss.logging.Logger;
import org.keycloak.authentication.AuthenticationProcessor;
import org.keycloak.broker.oidc.AbstractOAuth2IdentityProvider;
import org.keycloak.OAuth2Constants;
import org.keycloak.broker.provider.AuthenticationRequest;
import org.keycloak.broker.provider.UserAuthenticationIdentityProvider.AuthenticationCallback;
import org.keycloak.broker.provider.BrokeredIdentityContext;
import org.keycloak.broker.provider.IdentityBrokerException;
import org.keycloak.broker.social.SocialIdentityProvider;
import org.keycloak.common.util.Time;
import org.keycloak.events.EventBuilder;
import org.keycloak.forms.login.LoginFormsProvider;
import org.keycloak.sessions.AuthenticationSessionModel;
import org.keycloak.locale.LocaleSelectorProvider;
import org.keycloak.models.RealmModel;
import org.keycloak.services.Urls;
import com.cozooo.keycloak.socialcn.config.AbstractChineseSocialIdentityProviderConfig;
import com.cozooo.keycloak.socialcn.config.SocialProviderMode;
import com.cozooo.keycloak.socialcn.protocol.HttpTransport;
import com.cozooo.keycloak.socialcn.protocol.OAuthToken;
import com.cozooo.keycloak.socialcn.protocol.SocialAuthException;
import com.cozooo.keycloak.socialcn.protocol.SocialMessages;
import com.cozooo.keycloak.socialcn.protocol.SocialProfile;
import org.keycloak.util.JsonSerialization;

/**
 * Shared native-broker integration. Visibility is native Keycloak metadata; this mode is an
 * additional server-side capability switch and is never read from a request parameter.
 */
public abstract class AbstractChineseSocialIdentityProvider<C extends AbstractChineseSocialIdentityProviderConfig>
        extends AbstractOAuth2IdentityProvider<C> implements SocialIdentityProvider<C> {
    private static final Logger LOG = Logger.getLogger(AbstractChineseSocialIdentityProvider.class);
    /** Sanitised JSON profile, consumed by the bundled opt-in attribute mapper. */
    public static final String PROFILE_CONTEXT_KEY = "cozooo.social-cn.profile";

    protected final HttpTransport http;

    protected AbstractChineseSocialIdentityProvider(org.keycloak.models.KeycloakSession session, C config) {
        this(session, config, new HttpTransport.Jdk());
    }
    protected AbstractChineseSocialIdentityProvider(org.keycloak.models.KeycloakSession session, C config, HttpTransport http) {
        super(session, config);
        this.http = http;
    }

    protected abstract String getDefaultScopesOverride();
    protected abstract String getUsernamePrefix();
    protected abstract URI buildAuthorizationUri(String scope, String state, String redirectUri);

    @Override protected String getDefaultScopes() { return getDefaultScopesOverride(); }

    protected String scope() {
        String configured = getConfig().getDefaultScope();
        return configured == null || configured.isBlank() ? getDefaultScopes() : configured.trim();
    }

    @Override
    protected UriBuilder createAuthorizationUrl(AuthenticationRequest request) {
        return UriBuilder.fromUri(buildAuthorizationUri(scope(), request.getState().getEncoded(), request.getRedirectUri()));
    }

    @Override
    public Response performLogin(AuthenticationRequest request) {
        SocialProviderMode mode = getConfig().mode();
        if (mode != SocialProviderMode.ACTIVE) {
            return errorPage(request.getAuthenticationSession(), Response.Status.OK, mode == SocialProviderMode.REVIEW ? SocialMessages.REVIEW : SocialMessages.DISABLED);
        }
        if (!getConfig().hasCredentials()) {
            return errorPage(request.getAuthenticationSession(), Response.Status.SERVICE_UNAVAILABLE, SocialMessages.CREDENTIALS_MISSING);
        }
        try {
            URI uri = buildAuthorizationUri(scope(), request.getState().getEncoded(), request.getRedirectUri());
            return Response.seeOther(uri).build();
        } catch (SocialAuthException e) {
            return errorPage(request.getAuthenticationSession(), statusFor(e.getMessageKey()), e.getMessageKey());
        } catch (RuntimeException e) {
            // Never log tokens, authorization codes, raw platform responses, or exception messages here.
            LOG.warnf("Social provider %s could not start authorization (%s)", safeProviderId(), e.getClass().getName());
            return errorPage(request.getAuthenticationSession(), Response.Status.SERVICE_UNAVAILABLE, SocialMessages.SERVICE_UNAVAILABLE);
        }
    }

    private String safeProviderId() { return getConfig().getProviderId() == null ? "social-cn" : getConfig().getProviderId(); }

    protected Response errorPage(AuthenticationSessionModel authSession, Response.Status status, String messageKey) {
        if (authSession != null) session.getContext().setAuthenticationSession(authSession);
        Locale locale = requestedLocale(authSession);
        LoginFormsProvider forms = session.getProvider(LoginFormsProvider.class);
        if (authSession != null) forms.setAuthenticationSession(authSession);
        return forms.setError(SocialMessages.get(messageKey, locale)).createErrorPage(status);
    }

    /** Native locale resolution first; deterministic bilingual fallback when realm i18n is disabled. */
    private Locale requestedLocale(AuthenticationSessionModel authSession) {
        Locale nativeLocale = session.getContext().resolveLocale(null);
        if (session.getContext().getRealm().isInternationalizationEnabled()) return nativeLocale;
        if (authSession != null) {
            if (isChinese(authSession.getAuthNote(LocaleSelectorProvider.USER_REQUEST_LOCALE))
                    || isChinese(authSession.getClientNote(LocaleSelectorProvider.CLIENT_REQUEST_LOCALE))) {
                return Locale.SIMPLIFIED_CHINESE;
            }
        }
        try {
            if (isChinese(session.getContext().getUri().getQueryParameters().getFirst("kc_locale"))) return Locale.SIMPLIFIED_CHINESE;
            Cookie cookie = session.getContext().getRequestHeaders().getCookies().get("KEYCLOAK_LOCALE");
            if (cookie != null && isChinese(cookie.getValue())) return Locale.SIMPLIFIED_CHINESE;
            String acceptLanguage = session.getContext().getRequestHeaders().getRequestHeaders().getFirst("Accept-Language");
            if (acceptLanguage != null) {
                for (String range : acceptLanguage.split(",")) {
                    String language = range.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
                    if (language.equals("zh") || language.startsWith("zh-")) return Locale.SIMPLIFIED_CHINESE;
                    if (language.equals("en") || language.startsWith("en-")) break;
                }
            }
        } catch (RuntimeException ignored) {
            // Best-effort negotiation only; never expose request data or failures to the user.
        }
        return Locale.ENGLISH;
    }

    private static boolean isChinese(String requested) {
        return requested != null && requested.trim().toLowerCase(Locale.ROOT).startsWith("zh");
    }

    protected static Response.Status statusFor(String key) {
        if (SocialMessages.CREDENTIALS_MISSING.equals(key)) return Response.Status.SERVICE_UNAVAILABLE;
        if (SocialMessages.SERVICE_UNAVAILABLE.equals(key) || SocialMessages.TOKEN_FAILED.equals(key)
                || SocialMessages.OPENID_FAILED.equals(key) || SocialMessages.PROFILE_FAILED.equals(key)) return Response.Status.BAD_GATEWAY;
        if (SocialMessages.DISABLED.equals(key) || SocialMessages.CANCELLED.equals(key)
                || SocialMessages.INVALID_CODE.equals(key) || SocialMessages.EXPIRED_CODE.equals(key)
                || SocialMessages.STATE_INVALID.equals(key) || SocialMessages.REVIEW.equals(key)) return Response.Status.BAD_REQUEST;
        return Response.Status.FORBIDDEN;
    }

    protected static final class AuthResult {
        final OAuthToken token;
        final SocialProfile profile;
        AuthResult(OAuthToken token, SocialProfile profile) { this.token = token; this.profile = profile; }
    }
    protected abstract AuthResult authenticateCode(String code, String redirectUri);

    protected BrokeredIdentityContext createContext(AuthResult result, AuthenticationSessionModel authSession) {
        SocialProfile profile = result.profile;
        String appId = getConfig().getClientId();
        String externalId = appId + ":" + profile.openId();
        if (externalId.length() > 255) throw new SocialAuthException(SocialMessages.OPENID_FAILED);
        BrokeredIdentityContext context = new BrokeredIdentityContext(externalId, getConfig());
        context.setIdp(this);
        context.setAuthenticationSession(authSession);
        context.setUsername(getUsernamePrefix() + shortHash(appId + "\u0000" + profile.openId()));
        // Deliberately no email / emailVerified / firstName / lastName: these are not trustworthy
        // platform data. Keycloak's native first-broker-login flow asks the user as configured.
        ObjectNode mapperJson = profile.mapperProfile();
        context.getContextData().put(PROFILE_CONTEXT_KEY, mapperJson);
        context.getContextData().put(org.keycloak.broker.oidc.OIDCIdentityProvider.USER_INFO, mapperJson);
        if (getConfig().isStoreToken()) {
            ObjectNode stored = JsonNodeFactory.instance.objectNode();
            stored.put("access_token", result.token.accessToken());
            stored.put("token_type", "Bearer");
            if (result.token.refreshToken() != null) stored.put("refresh_token", result.token.refreshToken());
            if (result.token.expiresIn() != null) {
                stored.put("expires_in", result.token.expiresIn());
                stored.put("expires_at", Time.currentTime() + result.token.expiresIn());
            }
            try { context.setToken(JsonSerialization.writeValueAsString(stored)); }
            catch (Exception e) { throw new SocialAuthException(SocialMessages.TOKEN_FAILED); }
        }
        return context;
    }

    private static String shortHash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < 12; i++) b.append(String.format("%02x", digest[i]));
            return b.toString();
        } catch (Exception e) { throw new IllegalStateException("SHA-256 unavailable"); }
    }

    @Override
    public Object callback(RealmModel realm, AuthenticationCallback callback, EventBuilder event) {
        return new Endpoint(callback, realm, event, this);
    }

    /** Reuses Keycloak's native state verification and callback lifecycle around custom protocols. */
    protected static class Endpoint extends AbstractOAuth2IdentityProvider.Endpoint {
        private final AbstractChineseSocialIdentityProvider<?> socialProvider;
        public Endpoint(AuthenticationCallback callback, RealmModel realm, EventBuilder event, AbstractChineseSocialIdentityProvider<?> provider) {
            super(callback, realm, event, provider);
            this.socialProvider = provider;
        }

        @Override
        @jakarta.ws.rs.GET
        public Response authResponse(
                @jakarta.ws.rs.QueryParam(AbstractOAuth2IdentityProvider.OAUTH2_PARAMETER_STATE) String state,
                @jakarta.ws.rs.QueryParam(AbstractOAuth2IdentityProvider.OAUTH2_PARAMETER_CODE) String authorizationCode,
                @jakarta.ws.rs.QueryParam(OAuth2Constants.ERROR) String error,
                @jakarta.ws.rs.QueryParam(OAuth2Constants.ERROR_DESCRIPTION) String errorDescription) {
            SocialProviderMode mode = socialProvider.getConfig().mode();
            if (state == null || state.isBlank()) {
                return socialProvider.errorPage(null, Response.Status.BAD_REQUEST, SocialMessages.STATE_INVALID);
            }
            try {
                // Native state verification happens before any mode branch, network I/O, or identity action.
                AuthenticationSessionModel authSession = this.callback.getAndVerifyAuthenticationSession(state);
                if (authSession == null) {
                    return socialProvider.errorPage(null, Response.Status.BAD_REQUEST, SocialMessages.STATE_INVALID);
                }
                session.getContext().setAuthenticationSession(authSession);
                if (mode != SocialProviderMode.ACTIVE) {
                    return socialProvider.errorPage(authSession, Response.Status.OK, mode == SocialProviderMode.REVIEW ? SocialMessages.REVIEW : SocialMessages.DISABLED);
                }
                if (!socialProvider.getConfig().hasCredentials()) {
                    return socialProvider.errorPage(authSession, Response.Status.SERVICE_UNAVAILABLE, SocialMessages.CREDENTIALS_MISSING);
                }
                if (error != null && !error.isBlank()) {
                    if ("access_denied".equals(error)) return callback.cancelled(socialProvider.getConfig());
                    return socialProvider.errorPage(authSession, Response.Status.BAD_REQUEST, SocialMessages.UNAVAILABLE);
                }
                if (authorizationCode == null || authorizationCode.isBlank() || authorizationCode.length() > 2048) {
                    return socialProvider.errorPage(authSession, Response.Status.BAD_REQUEST, SocialMessages.INVALID_CODE);
                }
                String redirectUri = Urls.identityProviderAuthnResponse(session.getContext().getUri().getBaseUri(),
                        socialProvider.getConfig().getAlias(), realm.getName()).toString();
                AuthResult result = socialProvider.authenticateCode(authorizationCode, redirectUri);
                if (result == null || result.profile == null || result.token == null) {
                    return socialProvider.errorPage(authSession, Response.Status.BAD_GATEWAY, SocialMessages.PROFILE_FAILED);
                }
                BrokeredIdentityContext context = socialProvider.createContext(result, authSession);
                return this.callback.authenticated(context);
            } catch (WebApplicationException e) {
                return e.getResponse();
            } catch (SocialAuthException e) {
                return socialProvider.errorPage(session.getContext().getAuthenticationSession(), statusFor(e.getMessageKey()), e.getMessageKey());
            } catch (IdentityBrokerException e) {
                return socialProvider.errorPage(session.getContext().getAuthenticationSession(), Response.Status.FORBIDDEN, SocialMessages.BINDING_CONFLICT);
            } catch (RuntimeException e) {
                LOG.warnf("Social provider %s callback failed (%s)", socialProvider.safeProviderId(), e.getClass().getName());
                return socialProvider.errorPage(session.getContext().getAuthenticationSession(), Response.Status.SERVICE_UNAVAILABLE, SocialMessages.SERVICE_UNAVAILABLE);
            }
        }
    }
}
