package com.cozooo.keycloak.socialcn.protocol;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import java.net.URI;
import java.util.regex.Pattern;

/** Treat every profile field as untrusted external input. No HTML interpretation occurs here. */
public final class ProfileSanitizer {
    private static final Pattern ID = Pattern.compile("[A-Za-z0-9_-]{1,256}");
    private ProfileSanitizer() {}

    public static String text(JsonNode object, String field, int maxCodePoints) {
        if (object == null) return null;
        JsonNode n = object.get(field);
        if (n == null || !n.isTextual()) return null;
        return cleanText(n.asText(), maxCodePoints);
    }

    /** Remove control/bidi formatting, collapse whitespace and cap by Unicode code points. */
    public static String cleanText(String s, int maxCodePoints) {
        if (s == null) return null;
        StringBuilder b = new StringBuilder();
        int count = 0;
        for (int i = 0; i < s.length();) {
            int cp = s.codePointAt(i); i += Character.charCount(cp);
            if (Character.isISOControl(cp) || cp == 0x2028 || cp == 0x2029 || cp == 0x202A || cp == 0x202E) continue;
            if (cp == '\t' || cp == '\n' || cp == '\r') { b.append(' '); count++; }
            else { b.appendCodePoint(cp); count++; }
            if (count >= maxCodePoints) break;
        }
        String value = b.toString().replaceAll(" {2,}", " ").trim();
        return value.isEmpty() ? null : value;
    }

    public static String identifier(JsonNode object, String field) {
        if (object == null) return null;
        JsonNode n = object.get(field);
        if (n == null || !n.isTextual()) return null;
        String s = n.asText().trim();
        return ID.matcher(s).matches() ? s : null;
    }

    public static String avatar(JsonNode object, String field) {
        String value = text(object, field, 2048);
        if (value == null || value.contains(" ") || value.contains("\\")) return null;
        try {
            URI uri = URI.create(value);
            String scheme = uri.getScheme();
            if (scheme == null || !(scheme.equalsIgnoreCase("https") || scheme.equalsIgnoreCase("http"))) return null;
            if (uri.getHost() == null || uri.getHost().isBlank() || uri.getUserInfo() != null) return null;
            return value;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public static Long number(JsonNode object, String field) {
        if (object == null || !object.has(field)) return null;
        JsonNode n = object.get(field);
        if (n.isIntegralNumber()) return n.asLong();
        if (n.isTextual()) try { return Long.parseLong(n.asText().trim()); } catch (NumberFormatException ignored) { return null; }
        return null;
    }

    public static String validToken(String token) {
        if (token == null || token.isBlank() || token.length() > 8192) return null;
        for (int i = 0; i < token.length(); i++) {
            char c = token.charAt(i);
            if (c <= 0x20 || c >= 0x7f) return null;
        }
        return token;
    }

    public static ArrayNode privileges(JsonNode object) {
        if (object == null || !object.has("privilege") || !object.get("privilege").isArray()) return null;
        ArrayNode out = JsonNodeFactory.instance.arrayNode();
        for (JsonNode item : object.get("privilege")) {
            if (out.size() >= 20) break;
            if (!item.isTextual()) continue;
            String raw = item.asText();
            boolean invalid = false;
            for (int i = 0; i < raw.length(); i++) {
                char c = raw.charAt(i);
                if (Character.isISOControl(c) || c == 0x2028 || c == 0x2029 || c == 0x202A || c == 0x202E) invalid = true;
            }
            if (invalid) continue;
            String safe = cleanText(raw, 128);
            if (safe != null) out.add(safe);
        }
        return out.size() == 0 ? null : out;
    }
}
