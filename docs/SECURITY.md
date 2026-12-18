# 安全说明与已知边界

## 信任边界

realm 管理员可以修改 identity provider 配置、mapper、默认组和默认角色，属于可信管理面。管理员在 Keycloak 表单中操作原生启用开关、Scopes、Account Console 显示等字段，以及插件新增的“开放平台审核模式”开关。插件在保存时由服务端校验并写入当前模式代码和审核标记；启用开关关闭时模式保存为 `DISABLED`。原生字段由 Keycloak 直接保存。运行时只读取已保存的配置，不采用 cookie、查询参数或表单里直接提交的可伪造模式值。非法模式值在保存时被拒绝，运行时按审核模式拒绝登录；缺失或空模式值采用插件的默认值 `ACTIVE`。

- **ACTIVE**：允许向配置的开放平台端点发起授权，并使用原生 broker 流程登录或绑定。
- **REVIEW**：`performLogin` 直接显示审核提示。已有的绑定关系仍在账户控制台可见，但再点登录或绑定仍会被拦截；回调入口只验证原生 state，然后返回提示，不交换 code、不创建用户或认证会话，也不联系平台。
- **DISABLED**：不显示在适用登录入口中，服务端同样拒绝。

目标是在审核模式下不产生授权跳转、token 请求、用户创建、会话或绑定。开放平台侧的“是否已审核”不受插件控制；管理员仍可以选择 `ACTIVE`，所以应由部署方控制管理员权限。

## 登录与回调

- OAuth `state` 使用 Keycloak 原生 authentication session，并由原生回调校验。缺少或错误的 state 不会进入换取 token 的阶段；审核模式也在校验 state 后就直接终止。
- 授权和回调 URL 使用当前请求与 Keycloak Hostname 解析出的地址，不依赖硬编码域名。修改别名不会留下旧的固定回调。
- QQ token 接口的 JSON、`application/x-www-form-urlencoded` 和 JSONP 包装由专门解析器处理；微信只按 JSON 处理。错误响应不直接展示给用户。
- token 响应必须带 access token；QQ 会用 `/oauth2.0/me` 校验返回的 `client_id` 等于当前 APP ID；微信会校验 userinfo 的 `openid` 与 token 响应一致；QQ userinfo 的 `ret` 必须为 0。任一步失败都会中止登录。
- 请求有连接、读取超时和 1 MiB 响应体上限。重定向被禁用，避免 token 或 code 被带到未预期位置。默认只访问官方 HTTPS 端点；`authorizationUrl`、`tokenUrl`、`userInfoUrl`、`openIdUrl` 只供管理员做测试覆盖，Keycloak 的原生 URL 校验会在 realm 要求 SSL 时拒绝非 HTTPS 地址。

## 用户与资料

- 外部身份标识是 `<APP ID>:<OpenID>`，不用 QQ 号、昵称或 unionid 代替。首次登录生成的 username 是带 provider 前缀的 SHA-256 摘要，不含用户昵称。
- 插件不生成邮箱地址、`emailVerified`、`firstName` 或 `lastName`，也不会用昵称查找并自动链接已有本地账号。绑定、解绑、默认组和默认角色由 Keycloak 原生 broker 流程决定。
- 昵称、头像、unionid 等资料只有在管理员配置了 mapper 后才进入声明、令牌或用户属性。QQ 头像只接受 HTTP/HTTPS 且不能带 userinfo 或控制字符；昵称和地区会去掉控制字符、双向文本控制符并截断长度；过大的头像 URL 或非法字段按缺失处理。
- Mapper 同步遵守 Keycloak Sync Mode。`IMPORT` 保留用户之后的手工资料修改；只有 `FORCE` 才在后续登录调用资料覆盖逻辑。自定义属性是否可见、可编辑还受 realm 的 Unmanaged Attributes 策略约束。
- `Store Tokens` 默认关闭。开启后只会在 Keycloak 的 broker 凭据中保存完成后续请求所需的 access/refresh token 与过期时间；它不会在普通日志或错误页中输出。

## 凭据与日志

Client Secret 只用于服务端 token 请求。管理 API 读取时由 Keycloak 返回掩码，管理脚本不会把掩码当真实密钥，也不会打印密钥、访问令牌、授权码或开放平台原始响应。错误页只显示本地化的稳定提示，异常记录不包含响应正文。插件不收集或发送遥测。

部署时仍应限制 Keycloak 管理员、数据库和日志访问，并通过 HTTPS 对外提供服务。本地 mock 测试把 realm 的 SSL 要求和端点覆盖用于 `127.0.0.1`，这不应照搬到生产。

## 已知边界

- 没有使用真实 QQ 或微信凭据做验证。仓库中的本地 mock 只能证明协议实现和 Keycloak 集成，真实应用审核、平台返回字段差异或接口变更仍需上线前实测。
- 不实现公众号网页授权、微信小程序或 QQ 其它终端登录，不生成二维码，也不代替开放平台做身份核验。
- 不改变 Keycloak 的密码、通行密钥、邮箱或管理员登录，不提供管理员角色提升，也不替代通用的防撞库、限速或账号风控。
- 原生 Admin Console 要求凭据非空；等待审核时使用非空占位值并打开“开放平台审核模式”。空白字段没有隐藏的绕过方式。
- QQ、微信图标来自同级 `keycloak-custom-theme` 主题修复后的本地 SVG；预览图是本地渲染，不包含真实平台页面或接口响应。
