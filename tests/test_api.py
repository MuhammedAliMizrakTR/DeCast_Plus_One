import json

import pytest

from decastone.warp.api import DEFAULT_HEADERS, WarpAPI, WarpAPIError


class FakeResponse:
    def __init__(self, status=200, payload=None, text=""):
        self.status_code = status
        self._payload = payload or {}
        self.text = text or json.dumps(self._payload)
        self.content = self.text.encode()

    def json(self):
        return self._payload


class FakeSession:
    def __init__(self, response: FakeResponse):
        self.response = response
        self.calls = []

    def request(self, method, url, headers=None, json=None, timeout=None):
        self.calls.append({"method": method, "url": url, "headers": headers, "json": json, "timeout": timeout})
        return self.response


REGISTER_OK = {
    "id": "dev-123",
    "token": "tok-abc",
    "type": "a",
    "model": "PC",
    "warp_enabled": True,
    "account": {"id": "acc-9", "account_type": "free", "license": "lic-1", "warp_plus": False, "quota": 0},
    "config": {
        "client_id": "bG9s",
        "interface": {"addresses": {"v4": "172.16.0.2", "v6": "2606:4700:120:aa::2"}},
        "peers": [{
            "public_key": "bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo=",
            "endpoint": {"v4": "162.159.192.1:2408", "v6": "[2606:4700:d0::1]:2408", "host": "engage.cloudflareclient.com", "ports": [2408, 500, 1701, 4500]},
        }],
        "services": {"http_proxy": ""},
    },
}


def test_register_request_contract():
    session = FakeSession(FakeResponse(200, REGISTER_OK))
    api = WarpAPI(session=session)
    reg = api.register_new()

    call = session.calls[0]
    assert call["method"] == "POST"
    assert call["url"] == "https://api.cloudflareclient.com/v0a5641/reg"
    assert call["headers"]["User-Agent"] == DEFAULT_HEADERS["User-Agent"]
    assert call["headers"]["CF-Client-Version"] == DEFAULT_HEADERS["CF-Client-Version"]
    assert "Authorization" not in call["headers"]

    body = call["json"]
    assert body["key_type"] == "curve25519"
    assert body["tunnel_type"] == "wireguard"
    assert body["warp_enabled"] is True
    assert body["locale"] == "en_US"
    assert body["install_id"] and len(body["install_id"]) == 32
    assert body["tos"].endswith("Z")
    assert body["key"] == reg.public_key
    assert len(reg.private_key) == 44  # base64 of 32 bytes


def test_register_parses_identity():
    session = FakeSession(FakeResponse(200, REGISTER_OK))
    api = WarpAPI(session=session)
    reg = api.register_new()
    assert reg.device_id == "dev-123"
    assert reg.token == "tok-abc"
    assert reg.account.account_type == "free"
    assert reg.config.client_id == "bG9s"
    assert reg.config.addresses.v4 == "172.16.0.2"
    assert reg.config.peers[0].endpoint.default_hostport() == "engage.cloudflareclient.com:2408"


def test_bearer_token_added_after_registration():
    session = FakeSession(FakeResponse(200, {"id": "acc-9", "account_type": "unlimited", "warp_plus": True}))
    api = WarpAPI(token="tok-abc", session=session)
    api.get_account("dev-123")
    call = session.calls[0]
    assert call["url"].endswith("/v0a5641/reg/dev-123/account")
    assert call["headers"]["Authorization"] == "Bearer tok-abc"


def test_set_license_payload():
    session = FakeSession(FakeResponse(200, {"id": "acc-9", "account_type": "unlimited", "warp_plus": True, "license": "new"}))
    api = WarpAPI(token="t", session=session)
    account = api.set_license("dev-123", "AAAA-BBBB")
    call = session.calls[0]
    assert call["method"] == "POST"
    assert call["url"].endswith("/reg/dev-123/account/license")
    assert call["json"] == {"license": "AAAA-BBBB"}
    assert account.warp_plus is True


def test_api_error_raises():
    session = FakeSession(FakeResponse(403, text="forbidden"))
    api = WarpAPI(session=session)
    with pytest.raises(WarpAPIError) as exc:
        api.register_new()
    assert exc.value.status == 403


def test_account_to_dict_roundtrip():
    from decastone.warp.models import Registration

    session = FakeSession(FakeResponse(200, REGISTER_OK))
    reg = WarpAPI(session=session).register_new()
    d = reg.to_dict()
    again = Registration.from_dict(d)
    assert again.device_id == reg.device_id
    assert again.private_key == reg.private_key
    assert again.config.client_id == reg.config.client_id
    assert again.config.peers[0].endpoint.default_hostport() == "engage.cloudflareclient.com:2408"
