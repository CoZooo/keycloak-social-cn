# 安装与配置

## 环境

- Keycloak 26.8.2。当前构建也已在 `quay.io/phasetwo/phasetwo-keycloak:latest` 上部署验证。
- 构建需要 JDK 21 和 Maven。
- 管理脚本只需要 Python 3 标准库；不使用脚本时可以完全通过 Keycloak 管理控制台配置。

## 安装插件

```bash
mvn clean package
cp target/keycloak-social-cn.jar /path/to/keycloak/providers/
```

在 Keycloak 安装目录执行 `bin/kc.sh build`，然后重启。JAR 自带两个提供者和 `cn-social-profile-attribute-mapper`，不需要额外的 SPI 配置。

## 添加身份提供商

在管理控制台的 **Identity providers** 中选择 **QQ** 或 **WeChat**。

表单中的字段沿用 Keycloak 原生含义：

- **Client ID**：QQ 的 APP ID 或微信的 AppID。
- **Client Secret**：QQ 的 APP Key 或微信的 AppSecret。
- **开放平台审核模式**：本插件新增的唯一开关，默认关闭。打开后，提供者保持启用和可见，但点击登录只显示审核提示，不联系平台。这是审核期的 `REVIEW` 状态。
- **Scopes**：Keycloak 原生的授权作用域字段，默认分别为 `get_user_info` 和 `snsapi_login`；只有开放平台确实支持时才修改。
- **Show in Account console**（在帐号控制台中显示）：Keycloak 原生的下拉框，选项 `Always` / `When linked` / `Never` 对应 `showInAccountConsole=ALWAYS` / `WHEN_LINKED` / `NEVER`，默认 `Always`。插件不再提供重复的账号控制台开关。
- **Enabled**：Keycloak 自带的启用开关。默认启用；关闭后为 `DISABLED`，不出现在适用登录入口，服务端也拒绝。
- **Store Tokens**、**Trust Email** 默认关闭；**Sync Mode** 默认 `IMPORT`。
- 登录页隐藏、仅绑定、显示顺序、首次登录流与登录后流，都是 Keycloak 原生设置。原生 **Display order** 字段只出现一次，插件没有额外的显示顺序字段。

原生字段及选项由 Keycloak 按管理员当前的后台语言显示；插件提供的提供商名称、说明、映射器文案和“开放平台审核模式”文案也只返回当前语言（中文或英文，其他语言回退英文），不会中英文同时显示。语言切换只影响管理界面，不能改变服务端保存的模式或登录行为。

**Client ID 和 Client Secret 必须非空。** 正式登录请填写平台签发的真实值。如果应用还未通过开放平台审核，可以填写任意非空占位值并打开“开放平台审核模式”；插件不会生成默认值，也不会把占位值当成真实凭据去请求平台。审核模式下点击按钮只会显示对应语言的审核提示。

## 回调地址

回调地址不是配置字段。Keycloak 根据自己的 Hostname、realm 和身份提供商 alias 生成：

```text
https://<当前 Keycloak 对外地址>/realms/<realm>/broker/<alias>/endpoint
```

alias 默认是 `qq` 或 `wechat`。例如对外地址为 `https://sso.example.com`、realm 为 `master` 时，QQ 的回调是 `https://sso.example.com/realms/master/broker/qq/endpoint`。请把这个实际地址登记到对应开放平台；修改 Hostname、realm 或 alias 后，也要同步修改应用登记。不要使用示例域名代替当前环境的真实地址。

## 切换模式

模式保存在提供者配置里，由服务端校验，修改后立即生效，不需要重新编译、重启或重建回调地址。同一 alias 的名称、图标、顺序、scope、回调和配置可以保留。

配置只接受当前值（`ACTIVE`、`REVIEW`、`DISABLED`）。该版本不转换或迁移旧版本保存的双语标签；遇到旧值请在管理界面重新填写配置，或使用脚本的 `--mode` 明确指定当前模式后保存。

审核通过后，把占位 APP ID 和密钥换成正式值，再关闭“开放平台审核模式”，即恢复 `ACTIVE`。等待审核时打开开关即进入 `REVIEW`，会立即阻止新的平台请求和登录会话创建；已有用户、绑定关系及其它登录方式不受影响。需要完全停用提供者时，关闭原生 **Enabled** 开关（`DISABLED`）。

## 管理脚本（可选）

`scripts/social_provider.py` 封装的是 Keycloak 原生 Admin REST API，适合自动化、批量配置和安装映射。它不会保存管理员账号或密码。

```bash
export KEYCLOAK_URL="https://sso.example.com"
export KEYCLOAK_ADMIN="admin"
export KEYCLOAK_ADMIN_PASSWORD='…'

python3 scripts/social_provider.py configure --provider qq --alias qq \
  --app-id '你的 APP ID' --app-secret '你的 APP Key' --mode active

python3 scripts/social_provider.py install-mappers --provider qq --alias qq
```

查看全部参数用 `python3 scripts/social_provider.py configure --help`。`--base-url` 也可代替 `KEYCLOAK_URL`，`--admin-realm`、`--realm` 选择管理认证 realm 和目标 realm。也可以用 `KEYCLOAK_ADMIN_TOKEN` 提供现成访问令牌。

脚本不会把空白值当成可用凭据：APP ID 和密钥必须非空。读取配置时 Keycloak 会返回掩码密钥，脚本只把它当作掩码；在不改变目标地址、延续现有密钥的情况下可以原样交给 Keycloak 复用。启用 `ACTIVE`、更换 APP ID 或更改令牌端点时需要重新提供密钥。`install-mappers` 会安装或更新三条推荐映射，并把 mapper 的 `syncMode` 设为 `INHERIT`。`--mode` 可选 `active`、`review`、`disabled`，写入当前模式代码和审核开关（关闭启用开关对应 `DISABLED`）；`--account-console` 可选 `ALWAYS`、`WHEN_LINKED`、`NEVER`，写入原生 `showInAccountConsole`；`--display-order` 写入原生 **Display order**（Keycloak 保存为 `config.guiOrder`）。如果已有配置无法识别，必须用 `--mode` 明确指定当前模式。

`--authorization-url`、`--token-url`、`--user-info-url`、`--openid-url` 是给本地协议 mock 或特殊部署使用的覆盖项，正式环境保持默认官方地址。QQ 的 OpenID 端点不再显示在管理表单中，需要测试覆盖时通过 `--openid-url` 或 Admin REST 配置。

## 资料映射

原生 **Identity provider mappers** 中选择“QQ、微信资料字段映射器”（英文后台显示 `QQ and WeChat profile field mapper`，type ID 为 `cn-social-profile-attribute-mapper`）。该界面没有下拉代码。配置项只有 `jsonField` 和 `userAttribute` 两个；JSON 字段必须使用平台返回的原始字段名。

推荐映射：

| 提供商 | jsonField | userAttribute |
| --- | --- | --- |
| QQ | `nickname` | `name` |
| QQ | `figureurl_qq_2` | `picture` |
| QQ | `unionid` | `qq_unionid` |
| 微信 | `nickname` | `name` |
| 微信 | `headimgurl` | `picture` |
| 微信 | `unionid` | `wechat_unionid` |

QQ 申请的是 `get_user_info`，头像优先使用 `figureurl_qq_2`；它缺失或不可用时会按 `figureurl_qq_1`、`figureurl_qq`、`figureurl_2`、`figureurl_1`、`figureurl` 的顺序回退。微信只映射响应中真实存在的字段。`unionid` 只在平台返回时存在，需要时自行添加映射。

**Mapper 的 Sync Mode 要设为 `Inherit`。** 它继承身份提供商的 Sync Mode：`IMPORT`（默认）只在首次导入时写入属性，不覆盖用户之后的手工修改；`FORCE` 会在后续登录时重新同步。Mapper 若保留为 `Legacy`，身份提供商即便设为 `FORCE` 也不会覆盖已有属性；`install-mappers` 已显式写入 `INHERIT`。

如果用户配置中尚未启用 **Unmanaged Attributes**，需要把 `unmanagedAttributePolicy` 设为 `ENABLED` 才能保存或显示 `qq_unionid`、`wechat_unionid`、`picture` 等自定义属性。昵称映射到 `name`，不会写入 `firstName`/`lastName`，也不会生成邮箱或 `emailVerified`。

## 确认状态

1. JAR 部署并重启后，管理控制台的 Add provider 列表出现 QQ 和 WeChat。
2. 用非空占位凭据并打开“开放平台审核模式”后点击登录按钮，看到对应语言（后台语言为中文时显示中文）的审核提示，且开放平台没有收到请求。
3. 换成真实配置并关闭审核模式后进入正式登录，确认应用登记的回调与当前环境的实际地址一致。
4. 首次登录后检查用户没有伪造的邮箱、只获得预期默认角色；按需增加 unionid 映射并把 Mapper Sync Mode 设为 `Inherit`。
