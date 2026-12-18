package com.cozooo.keycloak.socialcn.protocol;

import java.util.Locale;
import java.util.Map;

/** Literal fallback messages work without modifying the deployed login theme bundles. */
public final class SocialMessages {
    public static final String REVIEW = "review";
    public static final String DISABLED = "disabled";
    public static final String CREDENTIALS_MISSING = "credentials.missing";
    public static final String UNAVAILABLE = "unavailable";
    public static final String INVALID_CODE = "code.invalid";
    public static final String EXPIRED_CODE = "code.expired";
    public static final String STATE_INVALID = "state.invalid";
    public static final String TOKEN_FAILED = "token.failed";
    public static final String OPENID_FAILED = "openid.failed";
    public static final String PROFILE_FAILED = "profile.failed";
    public static final String SERVICE_UNAVAILABLE = "service.unavailable";
    public static final String CANCELLED = "cancelled";
    public static final String ALREADY_LINKED = "account.already-linked";
    public static final String BINDING_CONFLICT = "account.binding-conflict";
    public static final String ACCOUNT_NOT_ALLOWED = "account.not-allowed";

    private static final Map<String,String> ZH = Map.ofEntries(
        Map.entry(REVIEW, "该登录方式正在进行开放平台审核，暂未正式开放。请选择其他登录方式。"),
        Map.entry(DISABLED, "该登录方式已禁用。请选择其他登录方式。"),
        Map.entry(CREDENTIALS_MISSING, "该登录方式尚未配置应用凭据，请选择其他登录方式。"),
        Map.entry(UNAVAILABLE, "该登录方式暂不可用。请选择其他登录方式。"),
        Map.entry(INVALID_CODE, "授权码无效，请重新登录。"),
        Map.entry(EXPIRED_CODE, "授权码已过期，请重新登录。"),
        Map.entry(STATE_INVALID, "登录请求已失效，请返回登录页面重试。"),
        Map.entry(TOKEN_FAILED, "获取访问令牌失败，请重新登录。"),
        Map.entry(OPENID_FAILED, "获取用户身份标识失败，请重新登录。"),
        Map.entry(PROFILE_FAILED, "获取用户信息失败，请重新登录。"),
        Map.entry(SERVICE_UNAVAILABLE, "第三方登录服务暂时不可用，请稍后再试或选择其他登录方式。"),
        Map.entry(CANCELLED, "您已取消授权，请选择其他登录方式。"),
        Map.entry(ALREADY_LINKED, "该账户已经绑定此身份提供商。"),
        Map.entry(BINDING_CONFLICT, "该外部身份已绑定其他账户，存在身份绑定冲突。"),
        Map.entry(ACCOUNT_NOT_ALLOWED, "当前账户不允许使用该认证方式。")
    );
    private static final Map<String,String> EN = Map.ofEntries(
        Map.entry(REVIEW, "This sign-in method is pending platform approval and is not yet available. Please use another sign-in method."),
        Map.entry(DISABLED, "This sign-in method is disabled. Please use another sign-in method."),
        Map.entry(CREDENTIALS_MISSING, "This sign-in method has not been configured yet. Please use another sign-in method."),
        Map.entry(UNAVAILABLE, "This sign-in method is temporarily unavailable. Please use another sign-in method."),
        Map.entry(INVALID_CODE, "The authorization code is invalid. Please sign in again."),
        Map.entry(EXPIRED_CODE, "The authorization code has expired. Please sign in again."),
        Map.entry(STATE_INVALID, "Your sign-in request is no longer valid. Please return to the sign-in page and try again."),
        Map.entry(TOKEN_FAILED, "Could not obtain an access token. Please sign in again."),
        Map.entry(OPENID_FAILED, "Could not obtain your identity from the provider. Please sign in again."),
        Map.entry(PROFILE_FAILED, "Could not obtain your profile from the provider. Please sign in again."),
        Map.entry(SERVICE_UNAVAILABLE, "The third-party sign-in service is temporarily unavailable. Please try again later or use another sign-in method."),
        Map.entry(CANCELLED, "You cancelled authorization. Please choose another sign-in method."),
        Map.entry(ALREADY_LINKED, "This account is already linked to this identity provider."),
        Map.entry(BINDING_CONFLICT, "This external identity is already linked to another account."),
        Map.entry(ACCOUNT_NOT_ALLOWED, "The current account is not allowed to use this sign-in method.")
    );

    private SocialMessages() {}
    public static String get(String key, Locale locale) {
        boolean zh = locale != null && "zh".equalsIgnoreCase(locale.getLanguage());
        return (zh ? ZH : EN).getOrDefault(key, EN.getOrDefault(key, EN.get(UNAVAILABLE)));
    }
}
