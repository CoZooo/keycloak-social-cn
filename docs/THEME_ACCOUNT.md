# 主题与账户控制台

## 图标

JAR 内的 `META-INF/social-cn/icons/qq.svg` 和 `wechat.svg` 直接取自同级 `keycloak-custom-theme` 仓库的 `src/assets/social-cn/`，与该主题当前修复后的资源逐字节一致。QQ 是彩色企鹅，根节点使用 `width="24" height="24" viewBox="0.5 0.5 91 91"`；微信是彩色双气泡，使用 `width="24" height="24" viewBox="0 2.29 24 19.71"`。

预览见 [images/social-icons-preview.png](images/social-icons-preview.png)。它是本地浏览器对这两个 SVG 的静态渲染，不是 QQ 或微信平台页面截图。图标识别及商标说明见 [THIRD_PARTY_NOTICES.md](../THIRD_PARTY_NOTICES.md)。

## 登录页主题

同级 `keycloak-custom-theme` 已在自己的 `src/assets/social-cn/` 和 `provider-icons.tsx` 中修复并接入 QQ、微信图标，登录页根据 `social.providers` 动态显示提供者名称、顺序和图标。插件不覆盖该主题，也不需要再打图标补丁。

其它自定义主题只要渲染 Keycloak 的 `social.providers`，并按 alias（`qq`、`wechat`）显示 `getProviderIcon` 或自己的本地图标即可。插件 JAR 中的同名 SVG 可作为资源来源。

## 管理表单

QQ 和微信提供者沿用 Keycloak 的启用、凭据、Scopes、Account Console 显示、登录页隐藏、仅绑定、显示顺序、首次登录流、登录后流、Store Tokens、Trust Email 和 Sync Mode 等原生字段，只新增一个开关：

- **开放平台审核模式**：默认关闭。打开后，提供者保持启用和可见，但点击登录只显示审核提示。

账号控制在原生 **Show in Account console** 下拉框中设置：`Always`（中文“总是显示”）显示入口，`When linked`（“当有连接时”）只对已绑定用户显示，`Never`（“从不显示”）不显示。插件不提供重复的账号控制台开关或作用域字段。

原生字段及选项使用 Keycloak 自带翻译；插件的提供商名称、说明、映射器文案和审核开关标签随管理员当前后台语言只显示中文或英文，不会中英文混排，其他后台语言的回退文案为英文。模式、作用域和账户控制台显示等值仍保存在服务端配置中，修改浏览器显示语言不能改变这些值。暂停提供者请关闭 Keycloak 原生的启用开关；表单只保留一个原生 **Display order** 字段。

账号控制台仍使用 Keycloak 原生的 Linked Accounts 流程完成绑定和解绑。提供者处于审核模式时，账号控制台可能按上述设置显示入口；点击绑定或登录会被服务端拦截并回到审核提示，不会到达开放平台，也不会产生绑定。

审核提示使用 Keycloak 原生错误页和返回登录入口。中文为“该登录方式正在进行开放平台审核，暂未正式开放。请选择其他登录方式。”，英文为 “This sign-in method is pending platform approval and is not yet available. Please use another sign-in method.”。

插件不修改邮件主题、账户恢复流程或 Keycloak 自带的管理主题。
