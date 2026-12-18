# QQ and WeChat sign-in for Keycloak

This standalone Keycloak extension adds two social identity providers:

- `qq` — QQ Connect for a website application, requesting `get_user_info`.
- `wechat` — WeChat Open Platform website application sign-in with the QR flow, requesting `snsapi_login`.

Both are native Keycloak `SocialIdentityProvider` implementations. The login page, first broker login, account linking and unlinking, default groups, and default roles remain owned by Keycloak. The extension does not patch Keycloak core or depend on a gateway or an external sign-in aggregator. Password, passkey, email, and administrator authentication are untouched.

Built against Keycloak 26.8.2 and Java 21, and exercised on a local Phase Two Keycloak image. Those checks use protocol mocks. They do not establish production acceptance by QQ or WeChat: register a real application, configure its callback URL, and test with your own credentials before rollout.

## Install

```bash
mvn clean package
cp target/keycloak-social-cn.jar /path/to/keycloak/providers/
```

Run `kc.sh build`, then restart Keycloak. QQ and WeChat are independent providers; enable either one alone if needed. See [docs/INSTALL.md](docs/INSTALL.md) (Chinese) for the complete setup.

## Configuration notes

- Providers start enabled in `ACTIVE` mode. Turn on the Platform review mode switch while waiting for platform approval. Turn off Enabled to disable the provider. Labels and help follow the language of the signed-in administrator.
- Client ID and Client Secret must be non-empty. Use the real values in Active mode. During review, any non-empty placeholder values are accepted when Platform review mode is on; the provider makes no platform request and creates no user or login session.
- The callback URL is derived from Keycloak's Hostname setting, the realm, and the provider alias: `/realms/{realm}/broker/{qq|wechat}/endpoint`. Do not hardcode an example host.
- The `cn-social-profile-attribute-mapper` maps nickname, avatar, and unionid to user attributes. No email address or `emailVerified` value is generated, and existing users are not matched by nickname.
- Login visibility, linking-only, Display order, Scopes, and Account Console visibility (`Always`, `When linked`, `Never`) use native provider fields. Platform review mode is the only custom switch and is off by default. Provider text is shown in the administrator's language (Chinese or English), not in both languages at once.

## Applications and mapping

See [docs/APPLICATIONS.md](docs/APPLICATIONS.md) (Chinese) for QQ Connect and WeChat Open Platform setup. The suggested mappings are `nickname → name`, `figureurl_qq_2 → picture`, and `unionid → qq_unionid` for QQ; `nickname → name`, `headimgurl → picture`, and `unionid → wechat_unionid` for WeChat. The QQ avatar has a fallback chain. Save unionid only when the platform returns it; enabling that mapping is optional.

## Theme and icons

The JAR ships the QQ and WeChat SVG icons from the sibling `keycloak-custom-theme` repository's fixed theme assets. That theme already renders both providers on the login page, so no separate patch is included. See [docs/THEME_ACCOUNT.md](docs/THEME_ACCOUNT.md) (Chinese) and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Documentation

- [Installation and configuration](docs/INSTALL.md)
- [QQ / WeChat application registration](docs/APPLICATIONS.md)
- [Theme and Account Console](docs/THEME_ACCOUNT.md)
- [Security and known limits](docs/SECURITY.md)
