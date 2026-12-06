import pytest

fastapi = pytest.importorskip("fastapi")
from fastapi.testclient import TestClient  # noqa: E402

from decastone.web.server import create_app  # noqa: E402


@pytest.fixture()
def client(tmp_path):
    return TestClient(create_app(state_dir=str(tmp_path)))


def test_meta(client):
    r = client.get("/api/meta")
    assert r.status_code == 200
    data = r.json()
    assert data["product"] == "DeCast One"
    assert data["mode"] == "demo"  # empty state dir -> demo dataset
    assert data["inventory"]["endpoint_combos"] > 1000
    assert data["colos_known"] > 200


def test_endpoints_and_countries(client):
    r = client.get("/api/endpoints")
    data = r.json()
    assert data["count"] > 20
    assert any(e["alive"] for e in data["endpoints"])

    c = client.get("/api/countries").json()
    assert c["mode"] == "demo"
    countries = {x["country"] for x in c["countries"]}
    assert {"SE", "DE", "NL", "TR", "US"} & countries


def test_connect_success_flow(client):
    countries = client.get("/api/countries").json()["countries"]
    target = next(x for x in countries if x["alive"] > 0)
    r = client.post("/api/connect", json={"country": target["country"], "max_attempts": 10})
    assert r.status_code == 200
    data = r.json()
    assert data["success"] is True
    assert data["endpoint"]
    assert data["attempts"][-1]["ok"] is True
    assert all("endpoint" in step for step in data["attempts"])


def test_connect_unknown_country(client):
    r = client.post("/api/connect", json={"country": "ZZ"})
    assert r.status_code == 404


def test_config_demo(client):
    r = client.get("/api/config?country=DE")
    data = r.json()
    assert data["demo"] is True
    assert "[Interface]" in data["conf"] and "[Peer]" in data["conf"]
    assert "bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo=" in data["conf"]


def test_re_notes(client):
    data = client.get("/api/re").json()
    assert "anycast" in data["mechanism"].lower()
    assert "162.159.192" in str(data["field_map_example"])


def test_index_served(client):
    r = client.get("/")
    assert r.status_code == 200
    assert "DeCast One" in r.text
