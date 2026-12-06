from decastone.engine.store import CacheEntry, StateStore
from decastone.warp.models import Registration


def _registration() -> Registration:
    return Registration.from_dict({
        "id": "dev-77",
        "token": "tok-77",
        "private_key": "cHJpdgAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
        "public_key": "cHVicAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
        "client_id": "bG9s",
        "license": "LIC",
        "account_type": "limited",
        "warp_plus": True,
        "account_id": "acc-77",
        "addresses": {"v4": "172.16.0.5", "v6": "fd01:5c8::2"},
        "peer_public_key": "bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo=",
        "endpoint": "engage.cloudflareclient.com:2408",
    })


def test_account_roundtrip(tmp_path):
    store = StateStore(tmp_path)
    store.save_account(_registration())
    reg = store.load_account()
    assert reg is not None
    assert reg.device_id == "dev-77" and reg.account.warp_plus is True
    assert reg.config.addresses.v4 == "172.16.0.5"


def test_cache_merge_and_trace(tmp_path):
    store = StateStore(tmp_path)
    store.merge_scan_results([
        {"endpoint": "1.1.1.1:2408", "alive": True, "rtt_ms": 12.5, "reply_kind": "handshake_response"},
        {"endpoint": "2.2.2.2:2408", "alive": False, "error": "timeout"},
    ])
    cache = store.load_cache()
    assert cache["1.1.1.1:2408"].alive and cache["1.1.1.1:2408"].rtt_ms == 12.5

    store.merge_trace("1.1.1.1:2408", "FRA", "DE", True)
    cache = store.load_cache()
    assert cache["1.1.1.1:2408"].colo == "FRA" and cache["1.1.1.1:2408"].loc == "DE"
    assert cache["1.1.1.1:2408"].rtt_ms == 12.5  # preserved across merges


def test_write_conf(tmp_path):
    store = StateStore(tmp_path)
    path = store.write_conf("[Interface]\n")
    assert path.exists() and path.read_text() == "[Interface]\n"


def test_missing_account_returns_none(tmp_path):
    assert StateStore(tmp_path).load_account() is None
