"""Country selection: pick a WARP endpoint that lands in the requested country.

Why this works (full derivation in docs/RE-ANALYSIS.md): WARP's WireGuard
service is anycast over ~6 v4 /2 v6 prefixes (+ experimental ones).  The colo
that terminates the tunnel depends on the BGP path from *your* network to the
specific endpoint prefix — different prefixes demonstrably land in different
countries (field-mapped: e.g. 162.159.192.0/24 vs 162.159.195.0/24).  The
client cannot pick a colo directly, but it fully controls the ``Endpoint``
line, so "country selection" = *search + verify*:

1. rank candidate endpoints (learned cache first: we remember which endpoint
   landed where before; then fresh sweep);
2. bring the tunnel up on a candidate;
3. ask Cloudflare itself — ``/cdn-cgi/trace`` reports ``loc=`` (egress
   country) and ``warp=on``;
4. if it matches → done; otherwise record what we learned and try the next.

The verify loop converges fast because every failure is cached knowledge.
"""

from __future__ import annotations

from dataclasses import dataclass, field
from typing import Callable, Protocol

from decastone.net.colo import TRACE_URL, TraceInfo, parse_trace
from decastone.net.endpoints import Endpoint
from decastone.net.scanner import ProbeResult
from decastone.engine.store import CacheEntry, StateStore


@dataclass
class RankedCandidate:
    endpoint: str
    score: float
    reason: str
    known_loc: str | None = None
    known_colo: str | None = None
    rtt_ms: float | None = None


@dataclass
class VerifyAttempt:
    endpoint: str
    ok: bool
    trace: TraceInfo | None = None
    note: str = ""


@dataclass
class VerifyResult:
    success: bool
    country: str
    endpoint: str | None = None
    trace: TraceInfo | None = None
    attempts: list[VerifyAttempt] = field(default_factory=list)


class TunnelBackend(Protocol):
    """Pluggable tunnel control (wg-quick on a real host, mock in tests)."""

    def connect(self, endpoint: str, conf_text: str) -> bool: ...
    def fetch_trace(self) -> str | None: ...
    def disconnect(self) -> None: ...


class Selector:
    """Ranks endpoint candidates for a target country."""

    def __init__(self, store: StateStore):
        self.store = store

    def rank(
        self,
        country: str,
        scan_results: list[ProbeResult] | None = None,
        candidates: list[Endpoint] | None = None,
    ) -> list[RankedCandidate]:
        country = country.upper()
        cache = self.store.load_cache()
        ranked: dict[str, RankedCandidate] = {}

        # 1) Learned knowledge: endpoints previously observed in the target country.
        for entry in cache.values():
            if entry.loc and entry.loc.upper() == country:
                ranked[entry.endpoint] = RankedCandidate(
                    endpoint=entry.endpoint,
                    score=1000.0 - (entry.rtt_ms or 0.0),
                    reason="learned: previously verified in target country",
                    known_loc=entry.loc,
                    known_colo=entry.colo,
                    rtt_ms=entry.rtt_ms,
                )

        # 2) Known-alive endpoints (any country): mid priority — cheap to verify.
        for entry in cache.values():
            if entry.endpoint in ranked or not entry.alive:
                continue
            ranked[entry.endpoint] = RankedCandidate(
                endpoint=entry.endpoint,
                score=400.0 - (entry.rtt_ms or 0.0),
                reason="learned: alive, country unverified",
                known_loc=entry.loc,
                known_colo=entry.colo,
                rtt_ms=entry.rtt_ms,
            )

        # 3) Fresh scan results, if provided.
        if scan_results:
            for r in scan_results:
                if not r.alive or str(r.endpoint) in ranked:
                    continue
                ranked[str(r.endpoint)] = RankedCandidate(
                    endpoint=str(r.endpoint),
                    score=200.0 - (r.rtt_ms or 0.0),
                    reason="fresh scan: alive",
                    rtt_ms=r.rtt_ms,
                )

        # 4) Untested candidates last (novel prefixes may reach new countries!).
        if candidates:
            for ep in candidates:
                key = str(ep)
                if key in ranked:
                    continue
                ranked[key] = RankedCandidate(
                    endpoint=key,
                    score=10.0,
                    reason="untested candidate",
                )

        return sorted(ranked.values(), key=lambda c: -c.score)

    def available_countries(self) -> list[str]:
        cache = self.store.load_cache()
        return sorted({e.loc.upper() for e in cache.values() if e.loc})


class VerifyLoop:
    """Try ranked endpoints until Cloudflare confirms the requested country."""

    def __init__(
        self,
        store: StateStore,
        backend: TunnelBackend,
        conf_builder: Callable[[str], str],
        max_attempts: int = 8,
        require_warp: bool = True,
    ):
        self.store = store
        self.backend = backend
        self.conf_builder = conf_builder
        self.max_attempts = max_attempts
        self.require_warp = require_warp

    def run(self, country: str, candidates: list[RankedCandidate]) -> VerifyResult:
        country = country.upper()
        attempts: list[VerifyAttempt] = []
        try:
            for cand in candidates[: self.max_attempts]:
                ok = self.backend.connect(cand.endpoint, self.conf_builder(cand.endpoint))
                if not ok:
                    attempts.append(VerifyAttempt(cand.endpoint, False, note="tunnel setup failed"))
                    continue
                trace_text = self.backend.fetch_trace()
                trace = parse_trace(trace_text) if trace_text else None
                self.backend.disconnect()
                if trace is None:
                    attempts.append(VerifyAttempt(cand.endpoint, False, note="no trace response"))
                    continue
                self.store.merge_trace(cand.endpoint, trace.colo, trace.loc, trace.warp)
                matched = (trace.loc or "").upper() == country and (
                    trace.warp or not self.require_warp
                )
                attempts.append(VerifyAttempt(cand.endpoint, matched, trace=trace, note="verified" if matched else f"loc={trace.loc}"))
                if matched:
                    return VerifyResult(
                        success=True,
                        country=country,
                        endpoint=cand.endpoint,
                        trace=trace,
                        attempts=attempts,
                    )
        finally:
            self.backend.disconnect()
        return VerifyResult(success=False, country=country, attempts=attempts)


# -- built-in backends ------------------------------------------------------


class ManualBackend:
    """No tunnel control — used for ``--dry-run`` and docs."""

    def __init__(self) -> None:
        self.last_conf: str | None = None
        self.last_endpoint: str | None = None

    def connect(self, endpoint: str, conf_text: str) -> bool:
        self.last_endpoint = endpoint
        self.last_conf = conf_text
        return True

    def fetch_trace(self) -> str | None:
        return None

    def disconnect(self) -> None:
        return None


class WgQuickBackend:
    """Control a real tunnel via ``wg-quick`` (Linux, requires root)."""

    def __init__(self, conf_path: str = "/tmp/decastone-verify.conf", trace_url: str = ""):
        self.conf_path = conf_path
        self.trace_url = trace_url or TRACE_URL
        self._up = False

    def connect(self, endpoint: str, conf_text: str) -> bool:
        import subprocess

        with open(self.conf_path, "w") as fh:
            fh.write(conf_text)
        try:
            subprocess.run(["wg-quick", "up", self.conf_path], check=True, capture_output=True, timeout=20)
        except Exception:
            return False
        self._up = True
        return True

    def fetch_trace(self) -> str | None:
        import requests

        try:
            resp = requests.get(self.trace_url, timeout=15)
            return resp.text
        except Exception:
            return None

    def disconnect(self) -> None:
        import subprocess

        if not self._up:
            return
        try:
            subprocess.run(["wg-quick", "down", self.conf_path], capture_output=True, timeout=20)
        finally:
            self._up = False
