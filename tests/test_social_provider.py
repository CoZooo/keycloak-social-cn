"""Offline management-CLI protocol tests. No network or real credentials are used."""
import copy
import json
import pathlib
import sys
import unittest
from unittest import mock

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1] / "scripts"))
import social_provider as cli

BASE = "http://kc.test"
PATH = "/admin/realms/master/identity-provider/instances"
MASK = "**********"


class FakeAdmin:
    def __init__(self, instance=None):
        self.instance = copy.deepcopy(instance)
        self.mappers = {}
        self.calls = []

    def request(self, method, url, body=None, token=None, **kwargs):
        self.calls.append((method, url, copy.deepcopy(body)))
        if method == "GET" and url == BASE + PATH + "/wechat":
            if self.instance is None:
                raise cli.CliError("Keycloak HTTP 404: not found")
            rep = copy.deepcopy(self.instance)
            rep["config"]["clientSecret"] = MASK
            return rep
        if method in ("POST", "PUT") and url in (BASE + PATH, BASE + PATH + "/wechat"):
            self.instance = copy.deepcopy(body)
            self.instance["internalId"] = "fixed"
            # Our provider validates both credential fields in every mode.
            body_config = self.instance.get("config", {})
            if not body_config.get("clientId") or not body_config.get("clientSecret"):
                raise cli.CliError("Keycloak HTTP 400: clientId and clientSecret are required in every provider mode")
            return None
        if url == BASE + PATH + "/wechat/mappers" and method == "GET":
            return list(self.mappers.values())
        if url == BASE + PATH + "/wechat/mappers" and method == "POST":
            self.mappers[body["name"]] = {**copy.deepcopy(body), "id": "id-" + body["name"]}
            return None
        if url.startswith(BASE + PATH + "/wechat/mappers/") and method == "PUT":
            body = copy.deepcopy(body)
            self.mappers[body["name"]] = body
            return None
        raise AssertionError("unexpected request " + method + " " + url)


class ProviderCliTests(unittest.TestCase):
    def configure(self, admin, *extra):
        args = cli.parser().parse_args(["configure", "--provider", "wechat", "--base-url", BASE, *extra])
        with mock.patch.object(cli, "get_token", return_value="fake-admin-token"), \
             mock.patch.object(cli, "request", side_effect=admin.request):
            return cli.configure(args)

    def test_create_defaults_to_active_and_requires_nonempty_credentials(self):
        admin = FakeAdmin()
        with self.assertRaisesRegex(cli.CliError, "required in every mode"):
            self.configure(admin)
        with self.assertRaisesRegex(cli.CliError, "required in every mode"):
            self.configure(admin, "--mode", "review")
        self.assertFalse([c for c in admin.calls if c[0] != "GET"])
        result = self.configure(admin, "--app-id", "APP", "--app-secret", "SECRET")
        posted = [c for c in admin.calls if c[0] == "POST"][0][2]
        self.assertEqual(posted["config"]["clientId"], "APP")
        self.assertEqual(posted["config"]["clientSecret"], "SECRET")
        self.assertEqual(posted["config"]["providerMode"], cli.MODES["active"])
        self.assertEqual(posted["config"]["providerReviewMode"], "false")
        self.assertEqual(posted["config"]["showInAccountConsole"], "ALWAYS")
        self.assertNotIn("accountConsoleVisible", posted["config"])
        self.assertFalse(posted["storeToken"])
        self.assertFalse(posted["trustEmail"])
        self.assertEqual(posted["config"]["syncMode"], "IMPORT")
        self.assertTrue(result["appIdConfigured"])
        self.assertTrue(result["callbackUrl"].endswith("/realms/master/broker/wechat/endpoint"))

    def test_review_must_be_selected_explicitly_and_accepts_placeholder_values(self):
        admin = FakeAdmin()
        result = self.configure(admin, "--mode", "review", "--app-id", "placeholder-app", "--app-secret", "placeholder-secret")
        posted = [c for c in admin.calls if c[0] == "POST"][0][2]
        self.assertEqual(posted["config"]["providerMode"], cli.MODES["review"])
        self.assertEqual(posted["config"]["providerReviewMode"], "true")
        self.assertEqual(posted["config"]["clientId"], "placeholder-app")
        self.assertEqual(posted["config"]["clientSecret"], "placeholder-secret")
        self.assertEqual(result["mode"], cli.MODES["review"])

        blank_secret = FakeAdmin({"alias": "wechat", "providerId": "wechat", "enabled": True,
                                  "config": {"clientId": "", "clientSecret": "", "providerMode": cli.MODES["review"]}})
        with self.assertRaisesRegex(cli.CliError, "Re-enter --app-id and --app-secret"):
            self.configure(blank_secret, "--mode", "active")
        self.assertEqual([c[0] for c in blank_secret.calls], ["GET"])

    def test_real_secret_can_activate_then_mask_reused_when_destination_unchanged(self):
        admin = FakeAdmin()
        self.configure(admin, "--mode", "active", "--app-id", "app", "--app-secret", "real-secret",
                       "--display-order", "25")
        sent = [c for c in admin.calls if c[0] == "POST"][0][2]
        self.assertEqual(sent["config"]["clientSecret"], "real-secret")
        self.assertEqual(sent["config"]["guiOrder"], "25")
        result = self.configure(admin, "--display-name", "Renamed")
        self.assertTrue(result["clientSecretPreservedByMask"])
        put = [c for c in admin.calls if c[0] == "PUT"][0][2]
        self.assertEqual(put["config"]["clientSecret"], MASK)
        self.assertEqual(put["config"]["clientId"], "app")

    def test_changing_app_id_requires_reentered_secret(self):
        admin = FakeAdmin({"alias": "wechat", "providerId": "wechat", "enabled": True,
                           "config": {"clientId": "old", "clientSecret": "stored", "providerMode": cli.MODES["review"]}})
        with self.assertRaisesRegex(cli.CliError, "Changing --app-id requires"):
            self.configure(admin, "--app-id", "new")
        self.assertEqual([c[0] for c in admin.calls], ["GET"])

    def test_account_console_uses_native_value_without_custom_mirror(self):
        admin = FakeAdmin()
        self.configure(admin, "--app-id", "APP", "--app-secret", "SECRET", "--account-console", "WHEN_LINKED")
        posted = [c for c in admin.calls if c[0] == "POST"][0][2]
        self.assertEqual(posted["config"]["showInAccountConsole"], "WHEN_LINKED")
        self.assertNotIn("accountConsoleVisible", posted["config"])
        self.assertNotIn("accountConsoleWhenLinkedOnly", posted["config"])
        self.configure(admin, "--account-console", "NEVER")
        put = [c for c in admin.calls if c[0] == "PUT"][0][2]
        self.assertEqual(put["config"]["showInAccountConsole"], "NEVER")
        self.assertNotIn("accountConsoleVisible", put["config"])

    def test_unknown_existing_mode_is_rejected_without_writing(self):
        unknown = FakeAdmin({"alias": "wechat", "providerId": "wechat", "enabled": True,
                             "config": {"clientId": "old", "clientSecret": "stored", "providerMode": "typo"}})
        with self.assertRaisesRegex(cli.CliError, "Unknown existing providerMode"):
            self.configure(unknown)
        self.assertEqual([c[0] for c in unknown.calls], ["GET"])

    def test_explicit_blank_credentials_are_rejected_in_every_mode(self):
        admin = FakeAdmin({"alias": "wechat", "providerId": "wechat", "enabled": True,
                           "config": {"clientId": "old", "clientSecret": "stored", "providerMode": cli.MODES["active"]}})
        for mode in ("review", "active", "disabled"):
            with self.assertRaisesRegex(cli.CliError, "required in every mode"):
                self.configure(admin, "--mode", mode, "--app-id", "", "--app-secret", "")
        self.assertTrue(admin.calls and all(c[0] == "GET" for c in admin.calls))

    def test_install_mappers_sets_inherit_and_is_idempotent(self):
        admin = FakeAdmin({"alias": "wechat", "providerId": "wechat", "enabled": True,
                           "config": {"providerMode": cli.MODES["review"]}})
        args = cli.parser().parse_args(["install-mappers", "--provider", "wechat", "--base-url", BASE])
        with mock.patch.object(cli, "get_token", return_value="fake"), \
             mock.patch.object(cli, "request", side_effect=admin.request):
            first = cli.install_mappers(args)
            second = cli.install_mappers(args)
            self.assertEqual(first, second)
        self.assertEqual(len(admin.mappers), 3)
        self.assertEqual(admin.mappers["wechat-nickname"]["config"],
                         {"jsonField": "nickname", "userAttribute": "name", "syncMode": "INHERIT"})
        for mapper in admin.mappers.values():
            self.assertEqual(mapper["config"]["syncMode"], "INHERIT")


if __name__ == "__main__":
    unittest.main()
