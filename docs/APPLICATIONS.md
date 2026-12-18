# QQ 与微信开放平台登记

插件按“网站应用”实现。QQ 互联需要网站应用，微信需要开放平台的网站应用扫码登录，不是公众号网页授权，也没有生成二维码或用假数据模拟真实平台登录。

## QQ 互联

1. 在 [QQ 互联](https://connect.qq.com/) 创建网站应用，完成站点主体和域名审核。
2. 为该应用申请 `get_user_info` 接口权限。
3. 在回调配置中登记当前 Keycloak 的实际回调域名和路径。地址按 `Hostname/realm/alias` 生成，例如 `/realms/master/broker/qq/endpoint`；以当前 Keycloak 控制台和 Hostname 配置显示的地址为准。
4. 把 APP ID 和 APP Key 填入插件。Keycloak 的 Client ID 对应 APP ID，Client Secret 对应 APP Key。

登录时插件会跳转到 `https://graph.qq.com/oauth2.0/authorize`，带上 `client_id`、`redirect_uri`、`response_type=code`、`state` 和 `scope=get_user_info`。随后用 GET 请求换取 token，查询 OpenID，再调用 `get_user_info`。`/oauth2.0/me` 返回的 JSON、表单或 JSONP 包装都可以解析；回调里的 `client_id` 必须等于当前 APP ID，错误码或缺失的 OpenID 会终止登录。

用户的外部标识是 `<APP ID>:<OpenID>`。它不是 QQ 号，也不是昵称。昵称只用于资料映射；默认不会拿昵称去找已有账号，也不会自动绑定到已有账号。

## 微信开放平台

1. 在 [微信开放平台](https://open.weixin.qq.com/) 创建并审核通过一个 **网站应用**，取得 AppID 和 AppSecret。
2. 在授权回调域中填写 Keycloak 对外开放的域名。完整回调路径由 Keycloak 生成，形如 `/realms/<realm>/broker/wechat/endpoint`。
3. 把 AppID 和 AppSecret 填入插件。网页扫码登录的授权 scope 是 `snsapi_login`，不是公众号的 `snsapi_base` 或 `snsapi_userinfo`。

插件跳转到 `https://open.weixin.qq.com/connect/qrconnect`，查询参数使用 `appid`，地址末尾带 `#wechat_redirect`。回调换取 token 后访问 `/sns/userinfo`，检查返回的 `openid` 与 token 响应一致。微信的资料字段是可选返回的：昵称、头像、性别、地区、语言或 `privilege` 不一定都有；缺失就跳过，不补造，错误响应会中止登录。

微信用户的外部标识同样是 `<AppID>:<openid>`。unionid 仅在同一开放平台账号确实返回时保存。

## 两种登录共用的规则

- 只有未打开“开放平台审核模式”且处于启用状态的提供者才会联系开放平台。审核模式（`REVIEW`）不调用授权、token、OpenID 或 userinfo 接口，也不创建用户或会话。
- 不要求、也不生成邮箱地址或 `emailVerified`。不要把 QQ 或微信昵称当成邮箱，也不要开启邮件信任来“补全”缺失字段。
- 首次登录会创建本地 Keycloak 用户，用户名是带前缀的不可逆摘要，避免昵称冲突和账号枚举：`qq-<24位十六进制>` 或 `wechat-<24位十六进制>`。之后该用户仍按 OpenID 对应的外部标识查找。
- 首次登录、账户绑定、解绑、默认组和默认角色走 Keycloak 原生 broker 流程。插件不会赋予管理员角色；QQ 或微信管理员身份不等于 Keycloak 管理员。
- 退出或解绑后，重新登录是否自动回连取决于 Keycloak 原生的账号关联策略和当前登录状态。
