package com.cozooo.keycloak.socialcn.mapper;

import com.cozooo.keycloak.socialcn.admin.AdminUiText;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Set;
import org.keycloak.broker.oidc.mappers.AbstractJsonUserAttributeMapper;
import org.keycloak.broker.provider.BrokeredIdentityContext;
import org.keycloak.models.IdentityProviderMapperModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;

/**
 * Opt-in JSON field importer for QQ/WeChat. Only values in the provider's sanitised
 * profile projection are readable. Absent fields are never synthesised.
 */
public class SocialProfileAttributeMapper extends AbstractJsonUserAttributeMapper {
    public static final String PROVIDER_ID = "cn-social-profile-attribute-mapper";
    private static final String[] COMPATIBLE = {"qq", "wechat"};
    private static final String[] QQ_AVATARS = {"figureurl_qq_2", "figureurl_qq_1", "figureurl_qq", "figureurl_2", "figureurl_1", "figureurl"};

    @Override public String[] getCompatibleProviders() { return COMPATIBLE; }
    @Override public String getId() { return PROVIDER_ID; }
    @Override public String getDisplayCategory() { return AdminUiText.mapperCategory(); }
    @Override public String getDisplayType() { return AdminUiText.mapperDisplayType(); }
    @Override public String getHelpText() { return AdminUiText.mapperHelp(); }

    @Override
    public void preprocessFederatedIdentity(KeycloakSession session, RealmModel realm, IdentityProviderMapperModel mapperModel, BrokeredIdentityContext context) {
        Object value = resolveValue(mapperModel, context);
        String attribute = mapperModel.getConfig().get(CONF_USER_ATTRIBUTE);
        if (value != null && attribute != null && !attribute.isBlank()) {
            if (value instanceof List<?> list) context.setUserAttribute(attribute, list.stream().map(Object::toString).toList());
            else context.setUserAttribute(attribute, value.toString());
        }
    }

    @Override
    public void updateBrokeredUser(KeycloakSession session, RealmModel realm, UserModel user, IdentityProviderMapperModel mapperModel, BrokeredIdentityContext context) {
        Object value = resolveValue(mapperModel, context);
        String attribute = mapperModel.getConfig().get(CONF_USER_ATTRIBUTE);
        if (attribute == null || attribute.isBlank()) return;
        if (value == null) user.removeAttribute(attribute);
        else if (value instanceof List<?> list) user.setAttribute(attribute, list.stream().map(Object::toString).toList());
        else user.setSingleAttribute(attribute, value.toString());
    }

    @Override
    public void updateBrokeredUserLegacy(KeycloakSession session, RealmModel realm, UserModel user, IdentityProviderMapperModel mapperModel, BrokeredIdentityContext context) {
        // Preserve explicit user edits on sync modes other than FORCE.
    }

    private static Object resolveValue(IdentityProviderMapperModel mapperModel, BrokeredIdentityContext context) {
        String field = mapperModel.getConfig().get(CONF_JSON_FIELD);
        if (field == null || field.isBlank()) return null;
        Object value = getJsonValue(mapperModel, context);
        if (value != null) return value;
        if (Set.of(QQ_AVATARS).contains(field)) {
            JsonNode profile = (JsonNode) context.getContextData().get(CONTEXT_JSON_NODE);
            for (String candidate : QQ_AVATARS) {
                if (candidate.equals(field)) continue;
                Object fallback = getJsonValue(profile, candidate);
                if (fallback != null) return fallback;
            }
        }
        return null;
    }
}
