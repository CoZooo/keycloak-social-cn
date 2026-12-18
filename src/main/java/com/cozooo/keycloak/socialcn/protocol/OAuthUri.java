package com.cozooo.keycloak.socialcn.protocol;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

final class OAuthUri {
    private final StringBuilder b;
    OAuthUri(String base) { b = new StringBuilder(base); }
    OAuthUri param(String name, String value) {
        if (value != null) {
            b.append(b.indexOf("?") >= 0 ? '&' : '?').append(enc(name)).append('=').append(enc(value));
        }
        return this;
    }
    OAuthUri fragment(String value) { b.append('#').append(value); return this; }
    URI build() { return URI.create(b.toString()); }
    static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }
}
