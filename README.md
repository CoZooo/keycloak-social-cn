# Keycloak QQ / 微信登录插件

这是给 Keycloak 用的独立社交登录扩展，提供两个身份提供商：

- `qq`：QQ 互联网站应用，使用 QQ Connect，授权 scope 为 `get_user_info`。
- `wechat`：微信开放平台网站应用，使用微信 OAuth 2.0 扫码登录，scope 为 `snsapi_login`。

两者都通过 Keycloak 原生的 `SocialIdentityProvider` SPI 注册。登录页、首次 broker 登录、账户绑定与解绑、默认组和默认角色都沿用 Keycloak 自己的流程；插件不修改 Keycloak 核心，也不需要网关或第三方聚合登录服务。密码、通行密钥、邮箱登录和后台管理员登录不在此插件范围内。

当前版本按 Keycloak 26.8.2、Java 21 构建，并在沿用 Phase Two Keycloak 镜像的本地实例中做过部署验证。

> 本地验证使用协议 mock，不代表已经通过 QQ 或微信开放平台审核。使用真实凭据上线前，请在对应开放平台登记回调地址，并用你自己的应用走一遍正式登录。

## 安装

```bash
mvn clean package
cp target/keycloak-social-cn.jar /path/to/keycloak/providers/
```

重新运行 `kc.sh build` 并重启 Keycloak。QQ 和微信各自是独立的身份提供商，可只启用其中一个。

详细步骤、字段含义和模式切换见 [docs/INSTALL.md](docs/INSTALL.md)。

## 配置要点

- 提供者默认启用，处于 `ACTIVE`（正式登录模式）。需要等待平台审核时，打开“开放平台审核模式”开关。关闭“启用”开关则停用该提供者。表单字段和说明会随管理员当前使用的后台语言显示。
- Client ID 和 Client Secret 必须非空。正式模式请填写平台签发的真实值；审核期间可以填写任意非空占位值并打开审核模式开关。此时插件不会联系平台，也不会创建用户或登录会话。
- 回调地址由 Keycloak 的 Hostname、realm 和 provider alias 动态生成，路径为 `/realms/{realm}/broker/{qq|wechat}/endpoint`。不要把示例域名写死在应用里。
- 昵称、头像和 unionid 通过 `cn-social-profile-attribute-mapper` 映射到用户属性。默认不改写邮箱，不设置 `emailVerified`，也不通过昵称匹配已有用户。
- 账户控制台显示（Always / When linked / Never）、登录页隐藏、仅绑定、作用域和显示顺序都使用 Keycloak 原生字段。唯一的自定义字段是“开放平台审核模式”开关，默认关闭；后台文案只显示管理员当前语言对应的中文或英文，不混排。

## 应用登记与资料映射

QQ 互联和微信开放平台的创建步骤、所需材料与字段对应关系见 [docs/APPLICATIONS.md](docs/APPLICATIONS.md)。建议安装的三条映射如下：

| 提供商 | JSON 字段 | Keycloak 用户属性 |
| --- | --- | --- |
| QQ | `nickname` | `name` |
| QQ | `figureurl_qq_2` | `picture` |
| QQ | `unionid` | `qq_unionid` |
| 微信 | `nickname` | `name` |
| 微信 | `headimgurl` | `picture` |
| 微信 | `unionid` | `wechat_unionid` |

头像若主字段为空，会按响应中实际返回的其他 QQ 头像字段回退。unionid 只在开放平台确实返回时保存，且默认不自动启用，需自行添加映射。

## 主题与图标

JAR 自带 QQ、微信 SVG 图标，直接使用相邻 `keycloak-custom-theme` 仓库修复后的主题资源，不再附带补丁。主题已经支持登录页动态渲染这两个提供者和本地图标。详情见 [docs/THEME_ACCOUNT.md](docs/THEME_ACCOUNT.md) 和 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

## 更多文档

- [安装与配置](docs/INSTALL.md)
- [QQ / 微信应用登记](docs/APPLICATIONS.md)
- [主题与账户控制台](docs/THEME_ACCOUNT.md)
- [安全说明与已知边界](docs/SECURITY.md)
