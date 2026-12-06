"""Demo dataset for the lab dashboard.

The sandbox/machine running the dashboard may not be able to reach the WARP
endpoints live (no UDP, or no root).  This dataset replays a *realistic*
endpoint→colo mapping — the shape of the data DeCast One learns on a live
network (see docs/RE-ANALYSIS.md, field reports section) — so the whole
country-selection pipeline can be demonstrated end to end.

Everything here is clearly labelled DEMO in the UI.
"""

from __future__ import annotations

import random
import time

# prefix -> list of (colo, loc) it is known to reach from some vantage points.
# The *same* prefix can land in different colos from different networks — that
# is exactly why DeCast One verifies instead of trusting static tables.
PREFIX_COLO_MAP: dict[str, list[tuple[str, str]]] = {
    "162.159.192.0/24": [("ARN", "SE"), ("FRA", "DE"), ("AMS", "NL")],
    "162.159.195.0/24": [("DME", "RU"), ("IST", "TR"), ("WAW", "PL")],
    "188.114.96.0/24": [("ARN", "SE"), ("CPH", "DK"), ("HEL", "FI")],
    "188.114.97.0/24": [("LHR", "GB"), ("CDG", "FR"), ("MAD", "ES")],
    "188.114.98.0/24": [("IST", "TR"), ("DXB", "AE"), ("TLV", "IL")],
    "188.114.99.0/24": [("EWR", "US"), ("ORD", "US"), ("LAX", "US")],
    "2606:4700:d0::/64": [("AMS", "NL"), ("FRA", "DE")],
    "2606:4700:d1::/64": [("NRT", "JP"), ("SIN", "SG")],
}

PORTS = (2408, 500, 1701, 4500)


def build_demo_endpoints(seed: int = 20261206, per_prefix: int = 6) -> list[dict]:
    rng = random.Random(seed)
    now = time.time()
    rows: list[dict] = []
    for prefix, colos in PREFIX_COLO_MAP.items():
        base = prefix.split("/")[0]
        for i in range(per_prefix):
            if ":" in base:  # v6
                ip = f"{base[:-1]}{rng.randint(2, 4096):x}"
                family = 6
            else:
                octets = base.split(".")
                ip = ".".join(octets[:3] + [str(rng.randint(2, 254))])
                family = 4
            colo, loc = rng.choice(colos)
            rtt = round(rng.uniform(3.0, 180.0), 1)
            alive = rng.random() > 0.18
            port = rng.choice(PORTS)
            endpoint = f"[{ip}]:{port}" if family == 6 else f"{ip}:{port}"
            rows.append({
                "endpoint": endpoint,
                "ip": ip,
                "port": port,
                "prefix": prefix,
                "family": family,
                "alive": alive,
                "rtt_ms": rtt if alive else None,
                "reply_kind": rng.choice(["handshake_response", "cookie_reply"]) if alive else None,
                "colo": colo if alive else None,
                "loc": loc if alive else None,
                "warp_on": True if alive else None,
                "observed_at": now - rng.uniform(0, 86400 * 6),
            })
    return rows


def demo_account() -> dict:
    return {
        "device_id": "demo-9f4c21ab-2f7e-4c1d",
        "account_type": "free",
        "warp_plus": False,
        "license": "",
        "addresses": {"v4": "172.16.0.2", "v6": "2606:4700:120:83e2::2"},
        "endpoint": "engage.cloudflareclient.com:2408",
        "demo": True,
    }


def demo_conf(country: str = "DE", endpoint: str = "162.159.192.42:2408") -> str:
    return "\n".join([
        "# DeCast One — Cloudflare WARP profile (DEMO registration)",
        "[Interface]",
        "PrivateKey = AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAEE=",
        "Address = 172.16.0.2/32, 2606:4700:120:83e2::2/128",
        "DNS = 1.1.1.1",
        "MTU = 1280",
        "",
        "[Peer]",
        "PublicKey = bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo=",
        "AllowedIPs = 0.0.0.0/0, ::/0",
        f"Endpoint = {endpoint}",
        "PersistentKeepalive = 25",
        "",
    ])
