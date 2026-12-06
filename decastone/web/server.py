"""DeCast One lab dashboard (FastAPI).

Serves the Mualiy Labs V3 console: RE insights, endpoint scan table, and the
country-selection pipeline (rank → verify loop) with live state when a local
account/cache exists, otherwise the clearly-labelled DEMO dataset.
"""

from __future__ import annotations

import time
from pathlib import Path

from fastapi import FastAPI, HTTPException
from fastapi.responses import FileResponse, JSONResponse
from pydantic import BaseModel

from decastone import __codename__, __version__
from decastone.engine.selector import RankedCandidate, Selector
from decastone.engine.store import StateStore
from decastone.net.colo import COUNTRY_NAMES, COLOS, colos_by_country
from decastone.net.endpoints import (
    WARP_PORTS,
    WARP_V4_PREFIXES,
    WARP_V6_PREFIXES,
    WARP_EXPERIMENTAL_V4_PREFIXES,
    WARP_DEFAULT_PORTS,
)
from decastone.web.demo import build_demo_endpoints, demo_account, demo_conf

STATIC_DIR = Path(__file__).parent / "static"


class ConnectRequest(BaseModel):
    country: str
    max_attempts: int = 8


def create_app(state_dir: str | None = None) -> FastAPI:
    store = StateStore(state_dir).ensure()
    app = FastAPI(title="DeCast One", version=__version__, docs_url="/api/docs")

    # -- data source: live cache if it has content, otherwise demo ----------

    def rows() -> tuple[list[dict], str]:
        cache = store.load_cache()
        if cache:
            live = [{
                "endpoint": e.endpoint,
                "ip": e.endpoint.rsplit(":", 1)[0],
                "port": int(e.endpoint.rsplit(":", 1)[1] or 0),
                "prefix": "",
                "family": 6 if e.endpoint.startswith("[") else 4,
                "alive": e.alive,
                "rtt_ms": e.rtt_ms,
                "reply_kind": e.reply_kind,
                "colo": e.colo,
                "loc": e.loc,
                "warp_on": e.warp_on,
                "observed_at": e.observed_at,
            } for e in cache.values()]
            return live, "live"
        return build_demo_endpoints(), "demo"

    @app.get("/")
    def index() -> FileResponse:
        return FileResponse(STATIC_DIR / "index.html")

    @app.get("/api/meta")
    def meta() -> JSONResponse:
        _, mode = rows()
        return JSONResponse({
            "product": "DeCast One",
            "codename": __codename__,
            "version": __version__,
            "mode": mode,
            "mission": "Reverse-engineered Cloudflare WARP/One anycast — country-selectable VPN",
            "inventory": {
                "v4_prefixes": list(WARP_V4_PREFIXES),
                "v6_prefixes": list(WARP_V6_PREFIXES),
                "experimental_prefixes": list(WARP_EXPERIMENTAL_V4_PREFIXES),
                "ports": list(WARP_PORTS),
                "default_ports": list(WARP_DEFAULT_PORTS),
                "endpoint_combos": len(WARP_PORTS) * (254 * len(WARP_V4_PREFIXES)),
            },
            "colos_known": len(COLOS),
            "generated_at": time.time(),
        })

    @app.get("/api/account")
    def account() -> JSONResponse:
        reg = store.load_account()
        if reg is None:
            return JSONResponse(demo_account())
        d = reg.to_dict()
        d["demo"] = False
        return JSONResponse(d)

    @app.get("/api/endpoints")
    def endpoints() -> JSONResponse:
        data, mode = rows()
        return JSONResponse({"mode": mode, "count": len(data), "endpoints": data})

    @app.get("/api/countries")
    def countries() -> JSONResponse:
        data, mode = rows()
        agg: dict[str, dict] = {}
        for r in data:
            if not r.get("loc"):
                continue
            cc = r["loc"].upper()
            slot = agg.setdefault(cc, {
                "country": cc,
                "name": COUNTRY_NAMES.get(cc, cc),
                "endpoints": 0,
                "alive": 0,
                "best_rtt_ms": None,
                "colos": set(),
            })
            slot["endpoints"] += 1
            if r.get("alive"):
                slot["alive"] += 1
                rtt = r.get("rtt_ms")
                if rtt is not None and (slot["best_rtt_ms"] is None or rtt < slot["best_rtt_ms"]):
                    slot["best_rtt_ms"] = rtt
            if r.get("colo"):
                slot["colos"].add(r["colo"])
        out = []
        for slot in sorted(agg.values(), key=lambda s: s["country"]):
            slot["colos"] = sorted(slot["colos"])
            out.append(slot)
        return JSONResponse({"mode": mode, "countries": out})

    @app.post("/api/connect")
    def connect(req: ConnectRequest) -> JSONResponse:
        """Simulate the verify loop over the current dataset.

        Ranks candidates exactly like the CLI does (learned cache first), then
        'verifies' them in rank order against the dataset's recorded
        endpoint→country observations — the same step that on a live host is a
        real tunnel + /cdn-cgi/trace check.
        """
        cc = req.country.upper()
        data, mode = rows()
        if not any(r.get("loc", "").upper() == cc for r in data if r.get("loc")):
            raise HTTPException(404, f"country {cc} has no known endpoints in the {'cache' if mode == 'live' else 'demo dataset'}")

        selector = Selector(store)
        ranked = selector.rank(cc)
        # Supplement ranking with dataset rows (demo mode has no cache yet):
        # rows already observed in the target country rank like "learned" hits,
        # everything else is a verify-loop miss waiting to happen.
        seen = {c.endpoint for c in ranked}
        target_rows, other_rows = [], []
        for r in data:
            if not r.get("alive") or r["endpoint"] in seen:
                continue
            (target_rows if (r.get("loc") or "").upper() == cc else other_rows).append(r)
        for bucket, base in ((target_rows, 800.0), (other_rows, 100.0)):
            for r in sorted(bucket, key=lambda r: r.get("rtt_ms") or 1e9):
                ranked.append(RankedCandidate(
                    endpoint=r["endpoint"],
                    score=base - (r.get("rtt_ms") or 0.0),
                    reason="dataset: verified in target country" if base > 500 else "dataset candidate",
                    known_loc=r.get("loc"),
                    known_colo=r.get("colo"),
                    rtt_ms=r.get("rtt_ms"),
                ))
        ranked.sort(key=lambda c: -c.score)

        by_ep = {r["endpoint"]: r for r in data}
        steps = []
        chosen = None
        for cand in ranked[: req.max_attempts]:
            row = by_ep.get(cand.endpoint, {})
            ok = bool(row.get("alive")) and (row.get("loc") or "").upper() == cc
            steps.append({
                "endpoint": cand.endpoint,
                "ok": ok,
                "colo": row.get("colo"),
                "loc": row.get("loc"),
                "rtt_ms": row.get("rtt_ms"),
                "reason": cand.reason,
                "note": "verified" if ok else (f"lands in {row.get('loc')}" if row.get("loc") else "no reply"),
            })
            if ok:
                chosen = cand.endpoint
                break
        return JSONResponse({
            "mode": mode,
            "country": cc,
            "country_name": COUNTRY_NAMES.get(cc, cc),
            "success": chosen is not None,
            "endpoint": chosen,
            "attempts": steps,
            "candidates": len(ranked),
        })

    @app.get("/api/config")
    def config(country: str | None = None, endpoint: str | None = None) -> JSONResponse:
        reg = store.load_account()
        if reg is not None:
            from decastone.wg.config import conf_for_endpoint
            text = conf_for_endpoint(reg, endpoint or reg.config.peers[0].endpoint.default_hostport() if reg.config.peers else endpoint or "engage.cloudflareclient.com:2408")
        else:
            text = demo_conf(country or "DE", endpoint or "162.159.192.42:2408")
        return JSONResponse({"demo": reg is None, "conf": text})

    @app.get("/api/re")
    def re_notes() -> JSONResponse:
        return JSONResponse({
            "protocol": "WireGuard (Noise_IKpsk2_25519_ChaChaPoly_BLAKE2s), UDP anycast",
            "server_public_key": "bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo=",
            "registration_api": "https://api.cloudflareclient.com/v0a5641/reg",
            "mechanism": (
                "WARP WireGuard is anycast: endpoint prefix choice steers the BGP path "
                "-> different terminating colo -> different egress country. "
                "Verify via /cdn-cgi/trace (loc=, colo=, warp=on)."
            ),
            "field_map_example": {
                "162.159.192.*, 188.114.96.*, 188.114.97.*": "ARN (Stockholm) from a Moscow ISP",
                "162.159.195.*, 188.114.98.*, 188.114.99.*": "DME (Moscow) from the same ISP",
            },
            "colos_by_country_count": len(colos_by_country()),
        })

    return app
