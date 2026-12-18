package com.cozooo.keycloak.socialcn.protocol;

/** An expected, user-safe authentication failure. Never carries a platform response or token. */
public class SocialAuthException extends RuntimeException {
    private final String messageKey;
    public SocialAuthException(String messageKey) { super(messageKey, null, false, false); this.messageKey = messageKey; }
    public String getMessageKey() { return messageKey; }
}
