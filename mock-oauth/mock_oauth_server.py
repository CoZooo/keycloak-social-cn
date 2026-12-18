#!/usr/bin/env python3
"""Local-only mock of QQ Connect and WeChat Open Platform website OAuth endpoints.

FOR TEST USE ONLY. Dummy credentials and identities here are not platform accounts.
The server binds loopback and deliberately has no production configuration input.
"""
import argparse
import json
import secrets
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlencode, urlsplit

DEFAULTS = {
    "qq": {"app": "mock-qq-app", "secret": "mock-qq-secret", "openid": "MOCK_QQ_OPENID_0001",
           "unionid": "MOCK_QQ_UNION_0001", "nickname": "测试 QQ 用户 🌟"},
    "wechat": {"app": "mock-wx-app", "secret": "mock-wx-secret", "openid": "MOCK_WX_OPENID_0001",
               "unionid": "MOCK_WX_UNION_0001", "nickname": "测试 微信用户 🌟"},
}
LOCK = threading.Lock()
CODES, TOKENS, COUNTS = {}, {}, {}


class Handler(BaseHTTPRequestHandler):
    server_version = "SocialCnMock/1.0"

    def log_message(self, fmt, *args):
        # Do not print request query strings; they contain dummy codes/tokens.
        pass

    def send_json(self, obj, status=200):
        data = json.dumps(obj, ensure_ascii=False).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def send_text(self, text, status=200, content_type="text/plain; charset=utf-8"):
        data = text.encode()
        self.send_response(status)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def redirect(self, url):
        self.send_response(302)
        self.send_header("Location", url)
        self.send_header("Content-Length", "0")
        self.end_headers()

    def do_GET(self):
        url = urlsplit(self.path)
        params = {k: v[0] for k, v in parse_qs(url.query, keep_blank_values=True).items()}
        with LOCK:
            COUNTS[url.path] = COUNTS.get(url.path, 0) + 1
        if url.path == "/__mock__/stats":
            with LOCK:
                return self.send_json({"counts": dict(COUNTS), "codes": len(CODES), "tokens": len(TOKENS)})
        if url.path == "/__mock__/reset":
            with LOCK:
                COUNTS.clear()
            return self.send_json({"reset": True})
        try:
            if url.path == "/qq/oauth2.0/authorize":
                return self.qq_authorize(params)
            if url.path == "/qq/oauth2.0/token":
                return self.qq_token(params)
            if url.path == "/qq/oauth2.0/me":
                return self.qq_me(params)
            if url.path == "/qq/user/get_user_info":
                return self.qq_profile(params)
            if url.path == "/wx/connect/qrconnect":
                return self.wx_authorize(params)
            if url.path == "/wx/sns/oauth2/access_token":
                return self.wx_token(params)
            if url.path == "/wx/sns/userinfo":
                return self.wx_profile(params)
            return self.send_text("not found", 404)
        except Exception:
            # Never echo request parameters or token values.
            return self.send_json({"error": "mock_internal_error"}, 500)

    def issue_code(self, provider, app_id, redirect_uri):
        code = secrets.token_urlsafe(18)
        with LOCK:
            CODES[code] = {"provider": provider, "app": app_id, "redirect": redirect_uri,
                           "expires": time.monotonic() + 120, "used": False}
        return code

    def qq_authorize(self, p):
        conf = DEFAULTS["qq"]
        if p.get("response_type") != "code" or p.get("client_id") != conf["app"] or not p.get("redirect_uri") or not p.get("state"):
            return self.send_text("invalid_request", 400)
        code = self.issue_code("qq", conf["app"], p["redirect_uri"])
        sep = "&" if "?" in p["redirect_uri"] else "?"
        return self.redirect(p["redirect_uri"] + sep + urlencode({"code": code, "state": p["state"]}))

    def qq_token(self, p):
        conf = DEFAULTS["qq"]
        if p.get("grant_type") != "authorization_code" or p.get("client_id") != conf["app"] or p.get("client_secret") != conf["secret"]:
            return self.send_json({"error": "invalid_client", "error_description": "mock rejected client"}, 400)
        with LOCK:
            rec = CODES.get(p.get("code", ""))
            valid = bool(rec and not rec["used"] and rec["provider"] == "qq" and rec["app"] == conf["app"]
                         and time.monotonic() <= rec["expires"])
            if valid:
                rec["used"] = True
                token = secrets.token_urlsafe(24)
                TOKENS[token] = {"provider": "qq", "app": conf["app"], "openid": conf["openid"]}
        if not valid:
            return self.send_json({"error": "invalid_grant", "error_description": "mock rejected or reused code"}, 400)
        body = {"access_token": token, "expires_in": "7200", "refresh_token": "mock-qq-refresh"}
        if p.get("fmt") == "json":
            return self.send_json(body)
        return self.send_text(urlencode(body), content_type="application/x-www-form-urlencoded")

    def qq_me(self, p):
        conf = DEFAULTS["qq"]
        with LOCK:
            tok = TOKENS.get(p.get("access_token", ""))
        if not tok or tok["provider"] != "qq" or tok["app"] != conf["app"]:
            return self.send_text("callback( {\"error\":100016,\"error_description\":\"mock invalid token\"} );", 200)
        wrapped = "callback( " + json.dumps({"client_id": conf["app"], "openid": conf["openid"]}, ensure_ascii=False) + " );"
        if p.get("fmt") == "json":
            # Some QQ deployments return JSON while others return the wrapped payload.
            return self.send_text(wrapped)
        return self.send_text(wrapped)

    def qq_profile(self, p):
        conf = DEFAULTS["qq"]
        with LOCK:
            tok = TOKENS.get(p.get("access_token", ""))
        if not tok or tok["provider"] != "qq" or p.get("oauth_consumer_key") != conf["app"] or p.get("openid") != conf["openid"]:
            return self.send_json({"ret": 100016, "msg": "mock invalid token or app"})
        return self.send_json({"ret": 0, "msg": "", "nickname": conf["nickname"], "figureurl": "http://q.qlogo.cn/mock/40",
                               "figureurl_1": "http://q.qlogo.cn/mock/50", "figureurl_2": "http://q.qlogo.cn/mock/100",
                               "figureurl_qq": "http://q.qlogo.cn/mock/qq", "figureurl_qq_1": "https://thirdqq.qlogo.cn/mock/40",
                               "figureurl_qq_2": "https://thirdqq.qlogo.cn/mock/100", "unionid": conf["unionid"]})

    def wx_authorize(self, p):
        conf = DEFAULTS["wechat"]
        if p.get("response_type") != "code" or p.get("appid") != conf["app"] or not p.get("redirect_uri") or not p.get("state"):
            return self.send_text("invalid appid or request", 400)
        code = self.issue_code("wechat", conf["app"], p["redirect_uri"])
        sep = "&" if "?" in p["redirect_uri"] else "?"
        return self.redirect(p["redirect_uri"] + sep + urlencode({"code": code, "state": p["state"]}))

    def wx_token(self, p):
        conf = DEFAULTS["wechat"]
        if p.get("grant_type") != "authorization_code" or p.get("appid") != conf["app"] or p.get("secret") != conf["secret"]:
            return self.send_json({"errcode": 40125, "errmsg": "mock invalid appsecret"})
        with LOCK:
            rec = CODES.get(p.get("code", ""))
            valid = bool(rec and not rec["used"] and rec["provider"] == "wechat" and rec["app"] == conf["app"]
                         and time.monotonic() <= rec["expires"])
            if valid:
                rec["used"] = True
                token = secrets.token_urlsafe(24)
                TOKENS[token] = {"provider": "wechat", "app": conf["app"], "openid": conf["openid"]}
        if not valid:
            return self.send_json({"errcode": 40029, "errmsg": "mock invalid or reused code"})
        return self.send_json({"access_token": token, "expires_in": 7200, "refresh_token": "mock-wx-refresh",
                               "openid": conf["openid"], "scope": "snsapi_login"})

    def wx_profile(self, p):
        conf = DEFAULTS["wechat"]
        with LOCK:
            tok = TOKENS.get(p.get("access_token", ""))
        if not tok or tok["provider"] != "wechat" or tok["app"] != conf["app"] or p.get("openid") != conf["openid"]:
            return self.send_json({"errcode": 40001, "errmsg": "mock invalid token or openid"})
        return self.send_json({"openid": conf["openid"], "unionid": conf["unionid"], "nickname": conf["nickname"],
                               "sex": 1, "province": "MockProvince", "city": "MockCity", "country": "CN",
                               "headimgurl": "https://thirdwx.qlogo.cn/mock/avatar/132", "privilege": ["MOCK_PRIVILEGE"]})


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--host", default="127.0.0.1")
    parser.add_argument("--port", type=int, default=18090)
    args = parser.parse_args()
    if args.host not in ("127.0.0.1", "localhost", "::1"):
        parser.error("mock server is loopback-only; never expose it on a network interface")
    server = ThreadingHTTPServer((args.host, args.port), Handler)
    print(f"Mock OAuth listening on http://{args.host}:{args.port} (dummy credentials only)", flush=True)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass


if __name__ == "__main__":
    main()
