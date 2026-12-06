"""Local state: WARP identity (account.json) and the learned endpoint cache.

The endpoint cache is DeCast One's memory: every scan and every verify-loop
observation (endpoint → colo/loc/rtt) is recorded here so future country
selections start from knowledge instead of a blind sweep.
"""

from __future__ import annotations

import json
import os
import time
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any

from decastone.warp.models import Registration

DEFAULT_STATE_DIR = Path(
    os.environ.get("DECASTONE_STATE_DIR", str(Path.home() / ".decastone"))
)

ACCOUNT_FILE = "account.json"
CACHE_FILE = "endpoint_cache.json"
DEFAULT_CONF_FILE = "decastone.conf"


@dataclass
class CacheEntry:
    endpoint: str
    alive: bool = False
    rtt_ms: float | None = None
    reply_kind: str | None = None
    colo: str | None = None
    loc: str | None = None
    warp_on: bool | None = None
    observed_at: float = field(default_factory=time.time)

    def to_dict(self) -> dict[str, Any]:
        return {
            "endpoint": self.endpoint,
            "alive": self.alive,
            "rtt_ms": self.rtt_ms,
            "reply_kind": self.reply_kind,
            "colo": self.colo,
            "loc": self.loc,
            "warp_on": self.warp_on,
            "observed_at": self.observed_at,
        }

    @classmethod
    def from_dict(cls, data: dict[str, Any]) -> "CacheEntry":
        return cls(
            endpoint=data.get("endpoint", ""),
            alive=bool(data.get("alive", False)),
            rtt_ms=data.get("rtt_ms"),
            reply_kind=data.get("reply_kind"),
            colo=data.get("colo"),
            loc=data.get("loc"),
            warp_on=data.get("warp_on"),
            observed_at=float(data.get("observed_at", 0) or 0),
        )


class StateStore:
    def __init__(self, state_dir: Path | str | None = None):
        self.state_dir = Path(state_dir) if state_dir else DEFAULT_STATE_DIR

    # -- filesystem helpers -------------------------------------------------

    def _path(self, name: str) -> Path:
        return self.state_dir / name

    def ensure(self) -> "StateStore":
        self.state_dir.mkdir(parents=True, exist_ok=True)
        return self

    # -- account ------------------------------------------------------------

    def save_account(self, reg: Registration) -> Path:
        self.ensure()
        path = self._path(ACCOUNT_FILE)
        path.write_text(json.dumps(reg.to_dict(), indent=2))
        try:
            os.chmod(path, 0o600)
        except OSError:
            pass
        return path

    def load_account(self) -> Registration | None:
        path = self._path(ACCOUNT_FILE)
        if not path.exists():
            return None
        return Registration.from_dict(json.loads(path.read_text()))

    def account_path(self) -> Path:
        return self._path(ACCOUNT_FILE)

    # -- endpoint cache -----------------------------------------------------

    def load_cache(self) -> dict[str, CacheEntry]:
        path = self._path(CACHE_FILE)
        if not path.exists():
            return {}
        raw = json.loads(path.read_text())
        return {k: CacheEntry.from_dict(v) for k, v in raw.items()}

    def save_cache(self, cache: dict[str, CacheEntry]) -> Path:
        self.ensure()
        path = self._path(CACHE_FILE)
        path.write_text(json.dumps({k: v.to_dict() for k, v in cache.items()}, indent=2))
        return path

    def update_entry(self, entry: CacheEntry) -> None:
        cache = self.load_cache()
        cache[entry.endpoint] = entry
        self.save_cache(cache)

    def merge_scan_results(self, results: list[dict[str, Any]]) -> None:
        cache = self.load_cache()
        for r in results:
            ep = r["endpoint"]
            prev = cache.get(ep) or CacheEntry(endpoint=ep)
            prev.alive = bool(r.get("alive", prev.alive))
            if r.get("rtt_ms") is not None:
                prev.rtt_ms = r["rtt_ms"]
            if r.get("reply_kind"):
                prev.reply_kind = r["reply_kind"]
            prev.observed_at = time.time()
            cache[ep] = prev
        self.save_cache(cache)

    def merge_trace(self, endpoint: str, colo: str | None, loc: str | None, warp_on: bool | None) -> None:
        cache = self.load_cache()
        entry = cache.get(endpoint) or CacheEntry(endpoint=endpoint)
        entry.colo = colo
        entry.loc = loc
        entry.warp_on = warp_on
        entry.observed_at = time.time()
        cache[endpoint] = entry
        self.save_cache(cache)

    # -- config output ------------------------------------------------------

    def default_conf_path(self) -> Path:
        return self._path(DEFAULT_CONF_FILE)

    def write_conf(self, text: str, name: str = DEFAULT_CONF_FILE) -> Path:
        self.ensure()
        path = self._path(name)
        path.write_text(text)
        return path
