import json

from decastone.warp.models import Registration
from decastone.wg.config import build_profile, conf_for_endpoint, _client_reserved

REGISTERED = {
    "id": "dev-1",
    "token": "tok",
    "private_key": "cHJpdgAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",  # 32 bytes
    "public_key": "cHVicAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
    "client_id": "bG9s",  # base64("lol") -> [108, 111, 108]
    "license": "",
    "account_type": "free",
    "warp_plus": False,
    "account_id": "acc",
    "addresses": {"v4": "172.16.0.2", "v6": "2606:4700:120:aa::2"},
    "peer_public_key": "bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo=",
    "endpoint": "engage.cloudflareclient.com:2408",
}


def _reg() -> Registration:
    return Registration.from_dict(dict(REGISTERED))


def test_conf_golden():
    text = conf_for_endpoint(_reg(), "162.159.192.42:2408")
    assert "[Interface]" in text and "[Peer]" in text
    assert "PrivateKey = cHJpdgAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=" in text
    assert "Address = 172.16.0.2/32, 2606:4700:120:aa::2/128" in text
    assert "DNS = 1.1.1.1" in text
    assert "MTU = 1280" in text
    assert "PublicKey = bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo=" in text
    assert "AllowedIPs = 0.0.0.0/0, ::/0" in text
    assert "Endpoint = 162.159.192.42:2408" in text
    assert "PersistentKeepalive = 25" in text


def test_conf_default_endpoint():
    text = build_profile(_reg()).to_conf()
    assert "Endpoint = engage.cloudflareclient.com:2408" in text


def test_split_tunnel_override():
    text = conf_for_endpoint(_reg(), "162.159.192.42:2408", split_tunnel="1.1.1.1/32, 8.8.8.8/32")
    assert "AllowedIPs = 1.1.1.1/32, 8.8.8.8/32" in text


def test_xray_reserved():
    payload = json.loads(build_profile(_reg()).to_xray_json())
    peer = payload["outbounds"][0]["settings"]["peers"][0]
    assert peer["reserved"] == [108, 111, 108]
    assert peer["endpoint"] == "engage.cloudflareclient.com:2408"
    assert payload["outbounds"][0]["protocol"] == "wireguard"


def test_reserved_fallback():
    assert _client_reserved("") == [0, 0, 0]
    assert _client_reserved("!!!not-base64!!!") == [0, 0, 0]
