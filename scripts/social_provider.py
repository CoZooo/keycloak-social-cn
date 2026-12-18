#!/usr/bin/env python3
"""Optionally configure the CoZooo QQ/WeChat providers through Keycloak's native Admin REST API.

The stock Admin Console can also create and edit these providers: enter the APP ID/AppID
and APP Key/AppSecret, and select REVIEW explicitly while an application is under review.
Every mode requires non-empty credential fields. Secrets are sent only to Keycloak's
admin endpoint and this program never prints or logs them.
"""
from __future__ import annotations

import argparse
import json
import os
import sys
import urllib.error
import urllib.parse
import urllib.request

DEFAULTS = {
    "qq": {
        "displayName": "QQ", "scope": "get_user_info",
        "authorizationUrl": "https://graph.qq.com/oauth2.0/authorize",
        "tokenUrl": "https://graph.qq.com/oauth2.0/token",
        "userInfoUrl": "https://graph.qq.com/user/get_user_info",
        "openidUrl": "https://graph.qq.com/oauth2.0/me",
    },
    "wechat": {
        "displayName": "WeChat", "scope": "snsapi_login",
        "authorizationUrl": "https://open.weixin.qq.com/connect/qrconnect",
        "tokenUrl": "https://api.weixin.qq.com/sns/oauth2/access_token",
        "userInfoUrl": "https://api.weixin.qq.com/sns/userinfo",
    },
}
MODES = {"disabled": "DISABLED", "review": "REVIEW", "active": "ACTIVE"}
MASK = "**********"


class CliError(Exception):
    pass


def bool_value(value: str) -> bool:
    lowered = value.strip().lower()
    if lowered in {"true", "yes", "1", "on"}:
        return True
    if lowered in {"false", "no", "0", "off"}:
        return False
    raise argparse.ArgumentTypeError("expected true or false")


def normalize_mode(value):
    """Return the internal mode name, or None for an unknown persisted value."""
    if value is None or not value.strip():
        return "active"
    return value.strip().lower() if value.strip().lower() in MODES else None


def request(method: str, url: str, body=None, token: str | None = None, form=False, timeout=30):
    headers = {"Accept": "application/json"}
    data = None
    if body is not None:
        if form:
            data = urllib.parse.urlencode(body).encode()
            headers["Content-Type"] = "application/x-www-form-urlencoded"
        else:
            data = json.dumps(body, ensure_ascii=False).encode("utf-8")
            headers["Content-Type"] = "application/json"
    if token:
        headers["Authorization"] = "Bearer " + token
    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as response:
            raw = response.read()
            if not raw:
                return None
            try:
                return json.loads(raw)
            except json.JSONDecodeError:
                return raw.decode("utf-8", "replace")
    except urllib.error.HTTPError as exc:
        detail = ""
        raw = exc.read(65536)
        try:
            parsed = json.loads(raw)
            detail = str(parsed.get("errorMessage") or parsed.get("error_description") or parsed.get("error") or "")
        except (ValueError, AttributeError):
            pass
        detail = detail.replace("\r", " ").replace("\n", " ")[:500]
        raise CliError(f"Keycloak HTTP {exc.code}: {detail or exc.reason}") from None
    except urllib.error.URLError as exc:
        raise CliError(f"Keycloak connection failed: {exc.reason}") from None


def get_token(base: str, admin_realm: str) -> str:
    supplied = os.environ.get("KEYCLOAK_ADMIN_TOKEN")
    if supplied:
        return supplied.strip()
    username = os.environ.get("KEYCLOAK_ADMIN")
    password = os.environ.get("KEYCLOAK_ADMIN_PASSWORD")
    if not username or not password:
        raise CliError("Set KEYCLOAK_ADMIN_TOKEN, or both KEYCLOAK_ADMIN and KEYCLOAK_ADMIN_PASSWORD")
    url = f"{base}/realms/{urllib.parse.quote(admin_realm, safe='')}/protocol/openid-connect/token"
    data = request("POST", url, {"grant_type": "password", "client_id": "admin-cli", "username": username, "password": password}, form=True)
    if not isinstance(data, dict) or not isinstance(data.get("access_token"), str):
        raise CliError("Keycloak admin authentication returned no access token")
    return data["access_token"]


def url_join(base: str, path: str) -> str:
    return base.rstrip("/") + "/" + path.lstrip("/")


def configure(args) -> dict:
    provider = args.provider
    alias = args.alias or provider
    defaults = DEFAULTS[provider]
    base = (args.base_url or os.environ.get("KEYCLOAK_URL") or "").rstrip("/")
    if not base.startswith(("http://", "https://")):
        raise CliError("Pass --base-url or set KEYCLOAK_URL to the public Keycloak base URL")
    realm_path = urllib.parse.quote(args.realm, safe="")
    instance_url = f"{base}/admin/realms/{realm_path}/identity-provider/instances/{urllib.parse.quote(alias, safe='')}"
    admin_url = f"{base}/admin/realms/{realm_path}/identity-provider/instances"
    token = get_token(base, args.admin_realm)

    existing = None
    try:
        existing = request("GET", instance_url, token=token)
    except CliError as exc:
        if not str(exc).startswith("Keycloak HTTP 404"):
            raise
    if existing is not None:
        if existing.get("providerId") != provider:
            raise CliError(f"Alias {alias!r} already belongs to provider {existing.get('providerId')!r}; refusing to overwrite")
        if existing.get("alias") != alias:
            raise CliError("Existing provider returned an unexpected alias; refusing to update")
        payload = existing
        config = dict(existing.get("config") or {})
    else:
        payload = {"alias": alias, "providerId": provider, "enabled": True, "storeToken": False, "trustEmail": False,
                   "displayName": defaults["displayName"]}
        config = {"providerMode": MODES["active"], "providerReviewMode": "false",
                  "defaultScope": defaults["scope"], "syncMode": "IMPORT",
                  "showInAccountConsole": "ALWAYS", "authorizationUrl": defaults["authorizationUrl"],
                  "tokenUrl": defaults["tokenUrl"], "userInfoUrl": defaults["userInfoUrl"],
                  "clientId": "", "clientSecret": ""}
        if provider == "qq":
            config["openidUrl"] = defaults["openidUrl"]
    old_mode_value = config.get("providerMode")
    old_mode = normalize_mode(old_mode_value)
    old_app_id = config.get("clientId", "") or ""
    old_secret = config.get("clientSecret", "") or ""
    old_enabled = bool(payload.get("enabled", True))
    mode = args.mode or old_mode
    if mode not in MODES:
        raise CliError("Unknown existing providerMode; choose --mode review|active|disabled explicitly")

    # Credentials: omitted values preserve existing values. Empty values are rejected.
    # The Admin API returns the ********** sentinel even for a blank secret. It proves
    # neither that a secret is configured nor that it can safely be sent to a new destination.
    if args.app_id is None:
        app_id = old_app_id
    else:
        app_id = args.app_id.strip()
    secret_preserved_by_mask = False
    if args.app_secret is not None:
        if args.app_secret == MASK:
            raise CliError("The masked sentinel cannot be supplied as a real secret; omit --app-secret to preserve it")
        app_secret = args.app_secret.strip()
    elif existing is not None:
        if old_secret == MASK:
            if app_id != old_app_id:
                raise CliError("Changing --app-id requires re-entering --app-secret; no change was sent")
            if not app_id:
                raise CliError("Re-enter --app-id and --app-secret; a masked existing secret is not proof that credentials are configured")
            if mode == "active" and old_mode != "active":
                raise CliError("Re-enter --app-secret when enabling ACTIVE; a masked existing secret is not proof that credentials are configured")
            app_secret = MASK
            secret_preserved_by_mask = True
        else:
            app_secret = old_secret
    else:
        app_secret = ""
    config["clientId"] = app_id
    config["clientSecret"] = app_secret
    config["providerMode"] = MODES[mode]
    config["providerReviewMode"] = "true" if mode == "review" else "false"
    if not app_id or not app_secret:
        raise CliError("APP ID/AppID and APP Key/AppSecret are required in every mode; use real credentials for ACTIVE or explicit non-empty placeholder values for REVIEW; no change was sent")

    if args.scope is not None:
        config["defaultScope"] = args.scope.strip()
    if args.display_name is not None:
        payload["displayName"] = args.display_name
    if args.display_order is not None:
        config["guiOrder"] = str(args.display_order)
    if args.store_tokens is not None:
        payload["storeToken"] = args.store_tokens
    if args.trust_email is not None:
        payload["trustEmail"] = args.trust_email
    if args.link_only is not None:
        payload["linkOnly"] = args.link_only
    if args.hide_on_login is not None:
        payload["hideOnLogin"] = args.hide_on_login
    if args.account_console is not None:
        config["showInAccountConsole"] = args.account_console
    config.setdefault("showInAccountConsole", "ALWAYS")
    if args.sync_mode is not None:
        config["syncMode"] = args.sync_mode.upper()
    if args.first_login_flow is not None:
        payload["firstBrokerLoginFlowAlias"] = args.first_login_flow or None
    if args.post_login_flow is not None:
        payload["postBrokerLoginFlowAlias"] = args.post_login_flow or None
    for arg_name, key in (("authorization_url", "authorizationUrl"), ("token_url", "tokenUrl"),
                          ("user_info_url", "userInfoUrl"), ("openid_url", "openidUrl")):
        value = getattr(args, arg_name, None)
        if value is not None:
            if not value.startswith(("http://", "https://")):
                raise CliError(f"--{arg_name.replace('_', '-')} must be an absolute HTTP(S) URL")
            config[key] = value
    # Native enabled remains authoritative. A DISABLED mode is also locked to false server-side.
    if args.enabled is not None:
        payload["enabled"] = args.enabled
    elif old_enabled is False and old_mode == "disabled" and mode != "disabled" and existing is not None:
        payload["enabled"] = True
    if mode == "disabled":
        payload["enabled"] = False
    if secret_preserved_by_mask:
        old_config = existing.get("config") or {}
        for key in ("clientId", "tokenUrl", "tokenIntrospectionUrl", "baseUrl", "clientAuthMethod"):
            if (old_config.get(key) or None) != (config.get(key) or None):
                raise CliError("Changing " + key + " requires re-entering --app-secret; no change was sent")
    payload["config"] = config
    # The server returns internalId in the GET representation; it is required to match on PUT.
    request("PUT" if existing is not None else "POST", instance_url if existing is not None else admin_url, payload, token=token)

    verified = request("GET", instance_url, token=token)
    if not isinstance(verified, dict) or verified.get("alias") != alias or verified.get("providerId") != provider:
        raise CliError("Keycloak did not return the saved provider; inspect server logs")
    vc = verified.get("config") or {}
    masked_secret = vc.get("clientSecret")
    return {"alias": alias, "providerId": provider, "mode": vc.get("providerMode"), "enabled": verified.get("enabled"),
            "hideOnLogin": verified.get("hideOnLogin"), "displayName": verified.get("displayName"),
            "displayOrder": (verified.get("config") or {}).get("guiOrder"),
            "appIdConfigured": bool((vc.get("clientId") or "").strip()),
            "clientSecretReturnedMasked": masked_secret == MASK,
            "clientSecretPreservedByMask": secret_preserved_by_mask,
            "storeToken": verified.get("storeToken"), "trustEmail": verified.get("trustEmail"),
            "syncMode": vc.get("syncMode"), "showInAccountConsole": vc.get("showInAccountConsole", "ALWAYS"),
            "providerReviewMode": vc.get("providerReviewMode"),
            "callbackUrl": f"{base}/realms/{args.realm}/broker/{alias}/endpoint"}


MAPPINGS = {
    "qq": [("nickname", "name"), ("figureurl_qq_2", "picture"), ("unionid", "qq_unionid")],
    "wechat": [("nickname", "name"), ("headimgurl", "picture"), ("unionid", "wechat_unionid")],
}


def install_mappers(args) -> dict:
    """Upsert the recommended profile mappings with native config.syncMode=INHERIT.

    A missing mapper syncMode in Keycloak's Admin REST defaults to LEGACY, which
    deliberately skips updates on later logins even when the IdP uses FORCE.
    """
    provider = args.provider
    alias = args.alias or provider
    base = (args.base_url or os.environ.get("KEYCLOAK_URL") or "").rstrip("/")
    if not base.startswith(("http://", "https://")):
        raise CliError("Pass --base-url or set KEYCLOAK_URL to the public Keycloak base URL")
    token = get_token(base, args.admin_realm)
    realm_path = urllib.parse.quote(args.realm, safe="")
    base_path = f"{base}/admin/realms/{realm_path}/identity-provider/instances/{urllib.parse.quote(alias, safe='')}/mappers"
    sync_mode = args.sync_mode.upper()
    existing = request("GET", base_path, token=token)
    if not isinstance(existing, list):
        raise CliError("Keycloak returned no mapper list for this provider")
    saved = []
    for json_field, user_attribute in MAPPINGS[provider]:
        name = f"{alias}-{json_field}"
        config = {"jsonField": json_field, "userAttribute": user_attribute, "syncMode": sync_mode}
        match = next((m for m in existing if m.get("name") == name and m.get("identityProviderMapper") == "cn-social-profile-attribute-mapper"), None)
        payload = {"name": name, "identityProviderAlias": alias, "identityProviderMapper": "cn-social-profile-attribute-mapper", "config": config}
        if match is None:
            request("POST", base_path, payload, token=token)
            saved.append(name)
        else:
            payload["id"] = match["id"]
            request("PUT", url_join(base_path, match["id"]), payload, token=token)
            saved.append(name)
        # One object per row is enough to understand what was installed, without secrets.
        print(f"installed {provider}: {json_field} -> {user_attribute} (mapper syncMode={sync_mode})")
    return {"provider": provider, "alias": alias, "mappers": saved, "syncMode": sync_mode}


def parser():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = p.add_subparsers(dest="command", required=True)
    c = sub.add_parser("configure", help="Create or update qq/wechat through native Admin REST")
    c.add_argument("--provider", choices=["qq", "wechat"], required=True)
    c.add_argument("--base-url", help="Public Keycloak base URL (default: KEYCLOAK_URL)")
    c.add_argument("--admin-realm", default=os.environ.get("KEYCLOAK_ADMIN_REALM", "master"), help="Realm used for admin authentication")
    c.add_argument("--realm", default=os.environ.get("KEYCLOAK_REALM", "master"))
    c.add_argument("--alias", help="Instance alias; defaults to provider ID (qq/wechat)")
    c.add_argument("--mode", choices=["review", "active", "disabled"], help="default for new providers: active; select review explicitly for the platform-review notice")
    c.add_argument("--app-id", help="QQ APP ID / WeChat AppID; required and non-empty in every mode (REVIEW may use an explicit placeholder)")
    c.add_argument("--app-secret", help="QQ APP Key / WeChat AppSecret; required on create and non-empty; omit only to preserve an existing masked value")
    c.add_argument("--display-name"); c.add_argument("--scope")
    c.add_argument("--display-order", type=int, help="Native Admin Console Display order (config.guiOrder; lower values sort first)")
    c.add_argument("--store-tokens", type=bool_value); c.add_argument("--trust-email", type=bool_value)
    c.add_argument("--enabled", type=bool_value); c.add_argument("--link-only", type=bool_value)
    c.add_argument("--hide-on-login", type=bool_value); c.add_argument("--account-console", choices=["ALWAYS", "WHEN_LINKED", "NEVER"], type=str.upper)
    c.add_argument("--sync-mode", choices=["IMPORT", "FORCE", "LEGACY"], type=str.upper)
    c.add_argument("--first-login-flow"); c.add_argument("--post-login-flow")
    c.add_argument("--authorization-url", help="Advanced: override the official authorization endpoint")
    c.add_argument("--token-url", help="Advanced: override the official token endpoint")
    c.add_argument("--user-info-url", help="Advanced: override the official userinfo endpoint")
    c.add_argument("--openid-url", help="Advanced (QQ only): override the official OpenID endpoint")
    m = sub.add_parser("install-mappers", help="Install/update the recommended QQ/WeChat profile attribute mappings")
    m.add_argument("--provider", choices=["qq", "wechat"], required=True)
    m.add_argument("--base-url", help="Public Keycloak base URL (default: KEYCLOAK_URL)")
    m.add_argument("--admin-realm", default=os.environ.get("KEYCLOAK_ADMIN_REALM", "master"), help="Realm used for admin authentication")
    m.add_argument("--realm", default=os.environ.get("KEYCLOAK_REALM", "master"))
    m.add_argument("--alias", help="Provider alias; defaults to provider ID (qq/wechat)")
    m.add_argument("--sync-mode", choices=["INHERIT", "IMPORT", "FORCE", "LEGACY"], type=str.upper, default="INHERIT",
                   help="Native mapper sync mode; default INHERIT (follows the IdP IMPORT/FORCE setting)")
    return p


def main(argv=None):
    raw = list(sys.argv[1:] if argv is None else argv)
    # Accept the four advanced URL options with ordinary argparse names while keeping one parser.
    p = parser()
    try:
        args = p.parse_args(raw)
        if args.command == "configure":
            result = configure(args)
            print(json.dumps(result, ensure_ascii=False, indent=2))
        elif args.command == "install-mappers":
            result = install_mappers(args)
            print(json.dumps(result, ensure_ascii=False, indent=2))
        return 0
    except CliError as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 2


if __name__ == "__main__":
    raise SystemExit(main())
