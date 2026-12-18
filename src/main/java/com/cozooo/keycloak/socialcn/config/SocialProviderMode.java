package com.cozooo.keycloak.socialcn.config;

import java.util.Locale;

/** Administrator-controlled capability. Only ACTIVE may contact a platform. */
public enum SocialProviderMode {
    DISABLED("DISABLED"),
    REVIEW("REVIEW"),
    ACTIVE("ACTIVE");

    private final String configValue;

    SocialProviderMode(String configValue) { this.configValue = configValue; }
    public String configValue() { return configValue; }

    /** Missing mode means ACTIVE; unknown values fail closed to REVIEW rather than becoming ACTIVE. */
    public static SocialProviderMode fromConfig(String raw) {
        if (raw == null || raw.isBlank()) return ACTIVE;
        SocialProviderMode parsed = recognized(raw);
        return parsed == null ? REVIEW : parsed;
    }

    public static SocialProviderMode parseStrict(String raw) {
        if (raw == null || raw.isBlank()) return ACTIVE;
        SocialProviderMode parsed = recognized(raw);
        if (parsed == null) throw new IllegalArgumentException("Unsupported provider mode");
        return parsed;
    }

    /** Parse the current, language-neutral config values. */
    private static SocialProviderMode recognized(String raw) {
        String v = raw.trim().toLowerCase(Locale.ROOT);
        return switch (v) {
            case "active" -> ACTIVE;
            case "review" -> REVIEW;
            case "disabled" -> DISABLED;
            default -> null;
        };
    }
}
