package com.cozooo.keycloak.socialcn.protocol;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** QQ returns JSON, form-urlencoded values, or a JS callback wrapper. Never log the input. */
public final class OAuthResponseParser {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Pattern CALLBACK = Pattern.compile("^\\s*[A-Za-z_$][A-Za-z0-9_$.]*\\s*\\(\\s*(.*?)\\s*\\)\\s*;?\\s*$", Pattern.DOTALL);

    private OAuthResponseParser() {}

    public static ObjectNode parseObject(String body) {
        if (body == null) throw new SocialAuthException(SocialMessages.SERVICE_UNAVAILABLE);
        String text = body.replace("\uFEFF", "").trim();
        if (text.isEmpty() || text.length() > 1_000_000) throw new SocialAuthException(SocialMessages.SERVICE_UNAVAILABLE);
        try {
            if (!text.startsWith("{") && !text.startsWith("[")) {
                Matcher m = CALLBACK.matcher(text);
                if (m.matches()) text = m.group(1).trim();
            }
            JsonNode node;
            if (text.startsWith("{")) {
                node = JSON.readTree(text);
            } else if (text.contains("=")) {
                ObjectNode form = JSON.createObjectNode();
                for (String pair : text.split("&")) {
                    if (pair.isEmpty()) continue;
                    int i = pair.indexOf('=');
                    String k = URLDecoder.decode(i < 0 ? pair : pair.substring(0, i), StandardCharsets.UTF_8);
                    String v = i < 0 ? "" : URLDecoder.decode(pair.substring(i + 1), StandardCharsets.UTF_8);
                    if (!k.isEmpty()) form.put(k, v);
                }
                return form;
            } else {
                throw new SocialAuthException(SocialMessages.SERVICE_UNAVAILABLE);
            }
            if (!(node instanceof ObjectNode object)) throw new SocialAuthException(SocialMessages.SERVICE_UNAVAILABLE);
            return object;
        } catch (SocialAuthException e) {
            throw e;
        } catch (Exception e) {
            throw new SocialAuthException(SocialMessages.SERVICE_UNAVAILABLE);
        }
    }

    public static boolean isError(JsonNode n, String errorField, String codeField) {
        JsonNode e = n.get(errorField);
        if (e != null && !e.isNull() && !(e.isTextual() && e.asText().isBlank()) && !(e.isNumber() && e.asLong() == 0)) return true;
        JsonNode c = n.get(codeField);
        return c != null && !c.isNull() && c.asLong(0) != 0;
    }

    public static long code(JsonNode n, String field) {
        JsonNode c = n.get(field);
        if (c == null || c.isNull()) return 0;
        if (c.isNumber()) return c.asLong();
        try { return Long.parseLong(c.asText().trim()); } catch (NumberFormatException e) { return -1; }
    }
}
