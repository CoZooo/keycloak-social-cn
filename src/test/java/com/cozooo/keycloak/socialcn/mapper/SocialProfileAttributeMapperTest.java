package com.cozooo.keycloak.socialcn.mapper;

import static org.junit.jupiter.api.Assertions.*;
import com.cozooo.keycloak.socialcn.config.QQIdentityProviderConfig;
import com.cozooo.keycloak.socialcn.config.SocialProviderMode;
import com.cozooo.keycloak.socialcn.provider.AbstractChineseSocialIdentityProvider;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.keycloak.broker.oidc.OIDCIdentityProvider;
import org.keycloak.broker.provider.BrokeredIdentityContext;
import org.keycloak.models.IdentityProviderMapperModel;
import org.keycloak.models.IdentityProviderSyncMode;
import org.keycloak.models.UserModel;

class SocialProfileAttributeMapperTest {
    private final SocialProfileAttributeMapper mapper = new SocialProfileAttributeMapper();

    private static String attr(BrokeredIdentityContext ctx, String name) {
        List<String> values = ctx.getAttributes().get(name);
        return values == null || values.isEmpty() ? null : values.get(0);
    }

    private static BrokeredIdentityContext context(ObjectNode profile) {
        QQIdentityProviderConfig config = new QQIdentityProviderConfig();
        config.setProviderId("qq"); config.setAlias("qq"); config.setMode(SocialProviderMode.ACTIVE); config.setEnabled(true);
        config.setClientId("APP");
        BrokeredIdentityContext ctx = new BrokeredIdentityContext("APP:OPEN", config);
        ctx.getContextData().put(AbstractChineseSocialIdentityProvider.PROFILE_CONTEXT_KEY, profile);
        ctx.getContextData().put(OIDCIdentityProvider.USER_INFO, profile);
        return ctx;
    }
    private static IdentityProviderMapperModel model(String field, String attr) {
        IdentityProviderMapperModel m = new IdentityProviderMapperModel();
        m.setIdentityProviderMapper(SocialProfileAttributeMapper.PROVIDER_ID);
        m.setConfig(new HashMap<>(Map.of("jsonField", field, "userAttribute", attr)));
        return m;
    }

    @Test void metadataAndNativeSyncModes() {
        assertEquals(SocialProfileAttributeMapper.PROVIDER_ID, mapper.getId());
        assertArrayEquals(new String[]{"qq", "wechat"}, mapper.getCompatibleProviders());
        for (IdentityProviderSyncMode mode : IdentityProviderSyncMode.values()) assertTrue(mapper.supportsSyncMode(mode));
        assertTrue(mapper.getConfigProperties().stream().anyMatch(p -> "jsonField".equals(p.getName())));
        assertTrue(mapper.getConfigProperties().stream().anyMatch(p -> "userAttribute".equals(p.getName())));
    }

    @Test void mapsQqAndWeChatRecommendedFieldsWithoutInventingData() {
        ObjectNode qq = JsonNodeFactory.instance.objectNode();
        qq.put("nickname", "小明🚀"); qq.put("figureurl_qq_2", "https://qlogo/a.png"); qq.put("unionid", "UQ");
        BrokeredIdentityContext ctx = context(qq);
        mapper.preprocessFederatedIdentity(null, null, model("nickname", "name"), ctx);
        mapper.preprocessFederatedIdentity(null, null, model("figureurl_qq_2", "picture"), ctx);
        mapper.preprocessFederatedIdentity(null, null, model("unionid", "qq_unionid"), ctx);
        assertEquals("小明🚀", attr(ctx, "name"));
        assertEquals("https://qlogo/a.png", attr(ctx, "picture"));
        assertEquals("UQ", attr(ctx, "qq_unionid"));
        assertNull(ctx.getEmail()); assertFalse(ctx.isEmailVerified());
        assertNull(ctx.getFirstName()); assertNull(ctx.getLastName());

        ObjectNode wx = JsonNodeFactory.instance.objectNode();
        wx.put("nickname", "微信用户"); wx.put("headimgurl", "https://wx/a.png"); wx.put("unionid", "UW");
        BrokeredIdentityContext wctx = context(wx);
        mapper.preprocessFederatedIdentity(null, null, model("nickname", "name"), wctx);
        mapper.preprocessFederatedIdentity(null, null, model("headimgurl", "picture"), wctx);
        mapper.preprocessFederatedIdentity(null, null, model("unionid", "wechat_unionid"), wctx);
        assertEquals("微信用户", attr(wctx, "name"));
        assertEquals("https://wx/a.png", attr(wctx, "picture"));
        assertEquals("UW", attr(wctx, "wechat_unionid"));
    }

    @Test void qqAvatarFallsBackThroughOfficialFieldsAndWeChatMissingAvatarDoesNot() {
        ObjectNode qq = JsonNodeFactory.instance.objectNode();
        qq.put("figureurl_qq_1", "https://qlogo/qq1.png"); qq.put("figureurl_1", "https://qlogo/1.png");
        BrokeredIdentityContext ctx = context(qq);
        mapper.preprocessFederatedIdentity(null, null, model("figureurl_qq_2", "picture"), ctx);
        assertEquals("https://qlogo/qq1.png", attr(ctx, "picture"));
        BrokeredIdentityContext missing = context(JsonNodeFactory.instance.objectNode());
        mapper.preprocessFederatedIdentity(null, null, model("figureurl_qq_2", "picture"), missing);
        assertNull(attr(missing, "picture"));
        BrokeredIdentityContext wx = context(JsonNodeFactory.instance.objectNode());
        mapper.preprocessFederatedIdentity(null, null, model("headimgurl", "picture"), wx);
        assertNull(attr(wx, "picture"));
    }

    @Test void absentFieldsAndUnknownJsonPathsAreIgnoredAndPrivilegeIsAList() {
        ObjectNode p = JsonNodeFactory.instance.objectNode();
        p.put("nickname", "n");
        p.putArray("privilege").add("a").add("b");
        BrokeredIdentityContext ctx = context(p);
        mapper.preprocessFederatedIdentity(null, null, model("no_such_field", "name"), ctx);
        mapper.preprocessFederatedIdentity(null, null, model("privilege", "privileges"), ctx);
        mapper.preprocessFederatedIdentity(null, null, model("nickname", " "), ctx);
        mapper.preprocessFederatedIdentity(null, null, model("", "blankfield"), ctx);
        assertNull(attr(ctx, "name")); assertNull(attr(ctx, "blankfield"));
        assertEquals(List.of("a", "b"), ctx.getAttributes().get("privileges"));
    }

    @Test void forceSyncUpdatesOrRemovesWhileNoValueDoesNotCreateAttributes() {
        ObjectNode p = JsonNodeFactory.instance.objectNode(); p.put("nickname", "新名字"); p.put("unionid", "U");
        BrokeredIdentityContext ctx = context(p);
        Map<String, List<String>> attrs = new HashMap<>();
        attrs.put("name", new ArrayList<>(List.of("old-name")));
        attrs.put("qq_unionid", new ArrayList<>(List.of("U")));
        UserModel user = (UserModel) Proxy.newProxyInstance(UserModel.class.getClassLoader(), new Class<?>[]{UserModel.class}, (proxy, method, args) -> {
            switch (method.getName()) {
                case "setSingleAttribute": attrs.put((String) args[0], new ArrayList<>(List.of((String) args[1]))); return null;
                case "setAttribute": attrs.put((String) args[0], new ArrayList<>((List<String>) args[1])); return null;
                case "removeAttribute": attrs.remove((String) args[0]); return null;
                default: return null;
            }
        });
        mapper.updateBrokeredUser(null, null, user, model("nickname", "name"), ctx);
        assertEquals(List.of("新名字"), attrs.get("name"));
        mapper.updateBrokeredUser(null, null, user, model("no_such_field", "qq_unionid"), ctx);
        assertFalse(attrs.containsKey("qq_unionid"));
        mapper.preprocessFederatedIdentity(null, null, model("no_such_field", "never"), ctx);
        assertNull(attr(ctx, "never"));
        mapper.updateBrokeredUserLegacy(null, null, user, model("nickname", "name"), ctx);
        assertEquals(List.of("新名字"), attrs.get("name"));
    }
}
