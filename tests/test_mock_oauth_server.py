"""Exercise the loopback-only mock through its HTTP protocol; these are NOT real platforms."""
import importlib.util
import json
import pathlib
import threading
import unittest
import urllib.error
import urllib.parse
import urllib.request
from http.server import ThreadingHTTPServer

path = pathlib.Path(__file__).resolve().parents[1] / "mock-oauth" / "mock_oauth_server.py"
spec = importlib.util.spec_from_file_location("mock_oauth_server", path)
mock_oauth = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mock_oauth)


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None


class MockProtocolTests(unittest.TestCase):
    def setUp(self):
        mock_oauth.CODES.clear()
        mock_oauth.TOKENS.clear()
        mock_oauth.COUNTS.clear()
        self.server = ThreadingHTTPServer(("127.0.0.1", 0), mock_oauth.Handler)
        self.base = f"http://127.0.0.1:{self.server.server_port}"
        self.thread = threading.Thread(target=self.server.serve_forever, daemon=True)
        self.thread.start()

    def tearDown(self):
        self.server.shutdown()
        self.server.server_close()
        self.thread.join(timeout=2)

    def get(self, path):
        try:
            return urllib.request.urlopen(self.base + path, timeout=3)
        except urllib.error.HTTPError as e:
            return e

    def test_wechat_code_single_use_and_profile(self):
        query = urllib.parse.urlencode({"appid": "mock-wx-app", "redirect_uri": "http://127.0.0.1:18080/cb",
                                        "response_type": "code", "scope": "snsapi_login", "state": "s"})
        opener = urllib.request.build_opener(NoRedirect)
        try:
            opener.open(self.base + "/wx/connect/qrconnect?" + query, timeout=3)
            self.fail("expected redirect")
        except urllib.error.HTTPError as e:
            self.assertEqual(e.code, 302)
            cb = urllib.parse.urlsplit(e.headers["Location"])
            self.assertEqual(urllib.parse.parse_qs(cb.query)["state"], ["s"])
            code = urllib.parse.parse_qs(cb.query)["code"][0]
        token_q = urllib.parse.urlencode({"appid": "mock-wx-app", "secret": "mock-wx-secret", "code": code,
                                           "grant_type": "authorization_code"})
        token = json.load(self.get("/wx/sns/oauth2/access_token?" + token_q))
        self.assertIn("access_token", token)
        self.assertEqual(token["openid"], "MOCK_WX_OPENID_0001")
        reused = json.load(self.get("/wx/sns/oauth2/access_token?" + token_q))
        self.assertEqual(reused["errcode"], 40029)
        profile = json.load(self.get("/wx/sns/userinfo?" + urllib.parse.urlencode(
            {"access_token": token["access_token"], "openid": token["openid"]})))
        self.assertEqual(profile["nickname"], "测试 微信用户 🌟")
        self.assertEqual(profile["unionid"], "MOCK_WX_UNION_0001")

    def test_qq_wrapped_openid_and_profile(self):
        q = urllib.parse.urlencode({"client_id": "mock-qq-app", "redirect_uri": "http://127.0.0.1:18080/cb",
                                     "response_type": "code", "state": "s"})
        opener = urllib.request.build_opener(NoRedirect)
        with self.assertRaises(urllib.error.HTTPError) as ctx:
            opener.open(self.base + "/qq/oauth2.0/authorize?" + q, timeout=3)
        code = urllib.parse.parse_qs(urllib.parse.urlsplit(ctx.exception.headers["Location"]).query)["code"][0]
        token_q = urllib.parse.urlencode({"grant_type": "authorization_code", "client_id": "mock-qq-app",
                                           "client_secret": "mock-qq-secret", "code": code,
                                           "redirect_uri": "http://127.0.0.1:18080/cb", "fmt": "json"})
        token = json.load(self.get("/qq/oauth2.0/token?" + token_q))
        me = self.get("/qq/oauth2.0/me?" + urllib.parse.urlencode({"access_token": token["access_token"], "fmt": "json"})).read().decode()
        self.assertTrue(me.startswith("callback("))
        profile = json.load(self.get("/qq/user/get_user_info?" + urllib.parse.urlencode(
            {"access_token": token["access_token"], "oauth_consumer_key": "mock-qq-app",
             "openid": "MOCK_QQ_OPENID_0001", "fmt": "json"})))
        self.assertEqual(profile["ret"], 0)
        self.assertEqual(profile["nickname"], "测试 QQ 用户 🌟")
        self.assertEqual(profile["figureurl_qq_2"], "https://thirdqq.qlogo.cn/mock/100")

    def test_mock_refuses_network_interface_arguments(self):
        import subprocess, sys
        result = subprocess.run([sys.executable, str(path), "--host", "0.0.0.0"], check=False,
                                stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=5)
        self.assertNotEqual(result.returncode, 0)


if __name__ == "__main__":
    unittest.main()
