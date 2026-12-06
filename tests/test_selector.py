import pytest

from decastone.engine.selector import (
    ManualBackend,
    RankedCandidate,
    Selector,
    VerifyLoop,
)
from decastone.engine.store import CacheEntry, StateStore
from decastone.net.endpoints import Endpoint
from decastone.net.scanner import ProbeResult


class MockBackend:
    """Scripted tunnel: per-endpoint trace text or None."""

    def __init__(self, traces: dict[str, str | None], fail_connect: set[str] | None = None):
        self.traces = traces
        self.fail_connect = fail_connect or set()
        self.connected = []
        self.disconnected = 0

    def connect(self, endpoint: str, conf_text: str) -> bool:
        if endpoint in self.fail_connect:
            return False
        self.connected.append((endpoint, conf_text))
        return True

    def fetch_trace(self) -> str | None:
        ep = self.connected[-1][0]
        return self.traces.get(ep)

    def disconnect(self) -> None:
        self.disconnected += 1


@pytest.fixture()
def store(tmp_path):
    return StateStore(tmp_path)


def _cache_entry(ep, loc=None, colo=None, alive=True, rtt=None):
    return CacheEntry(endpoint=ep, alive=alive, loc=loc, colo=colo, rtt_ms=rtt)


def test_rank_learned_target_first(store):
    store.save_cache({
        "1.1.1.1:2408": _cache_entry("1.1.1.1:2408", loc="DE", rtt=50),
        "2.2.2.2:2408": _cache_entry("2.2.2.2:2408", loc="NL", rtt=5),
        "3.3.3.3:2408": _cache_entry("3.3.3.3:2408", alive=True, rtt=10),
        "4.4.4.4:2408": _cache_entry("4.4.4.4:2408", alive=False),
    })
    ranked = Selector(store).rank("DE")
    assert ranked[0].endpoint == "1.1.1.1:2408"
    assert "verified" in ranked[0].reason
    # unverified-but-alive entries are ordered by rtt: 2.2.2.2 (5ms) then 3.3.3.3 (10ms)
    assert [r.endpoint for r in ranked[1:3]] == ["2.2.2.2:2408", "3.3.3.3:2408"]
    assert "4.4.4.4:2408" not in [r.endpoint for r in ranked]  # dead entries are never candidates


def test_rank_fresh_scan_and_candidates(store):
    scan = [
        ProbeResult(Endpoint("5.5.5.5", 2408), True, rtt_ms=20),
        ProbeResult(Endpoint("6.6.6.6", 2408), False),
    ]
    ranked = Selector(store).rank(
        "TR",
        scan_results=scan,
        candidates=[Endpoint("7.7.7.7", 500)],
    )
    assert ranked[0].endpoint == "5.5.5.5:2408"
    assert ranked[-1].endpoint == "7.7.7.7:500"  # untested last
    assert ranked[-1].reason == "untested candidate"


def test_rank_prefers_lowest_rtt_same_knowledge(store):
    store.save_cache({
        "1.1.1.1:2408": _cache_entry("1.1.1.1:2408", loc="US", rtt=90),
        "2.2.2.2:2408": _cache_entry("2.2.2.2:2408", loc="US", rtt=10),
    })
    ranked = Selector(store).rank("US")
    assert ranked[0].endpoint == "2.2.2.2:2408"


def test_available_countries(store):
    store.save_cache({
        "1.1.1.1:2408": _cache_entry("1.1.1.1:2408", loc="de"),
        "2.2.2.2:2408": _cache_entry("2.2.2.2:2408", loc="NL"),
    })
    assert Selector(store).available_countries() == ["DE", "NL"]


def test_verify_loop_success_after_miss(store):
    traces = {
        "1.1.1.1:2408": "colo=ARN\nloc=SE\nwarp=on\n",
        "2.2.2.2:2408": "colo=FRA\nloc=DE\nwarp=on\n",
    }
    backend = MockBackend(traces)
    candidates = [
        RankedCandidate("1.1.1.1:2408", 100, "x"),
        RankedCandidate("2.2.2.2:2408", 90, "x"),
    ]
    loop = VerifyLoop(store, backend, lambda ep: f"conf:{ep}")
    result = loop.run("DE", candidates)

    assert result.success and result.endpoint == "2.2.2.2:2408"
    assert len(result.attempts) == 2
    assert not result.attempts[0].ok and result.attempts[1].ok
    # every attempt learned its true loc into the cache
    cache = store.load_cache()
    assert cache["1.1.1.1:2408"].loc == "SE"
    assert cache["2.2.2.2:2408"].loc == "DE"


def test_verify_loop_respects_max_attempts(store):
    backend = MockBackend({"1.1.1.1:2408": "loc=SE\nwarp=on"})
    candidates = [RankedCandidate(f"1.1.1.1:2408", 100 - i, "x") for i in range(5)]
    loop = VerifyLoop(store, backend, lambda ep: "c", max_attempts=3)
    result = loop.run("DE", candidates)
    assert not result.success and len(result.attempts) == 3


def test_verify_loop_connect_failure_skips(store):
    backend = MockBackend(
        {"2.2.2.2:2408": "loc=DE\nwarp=on"},
        fail_connect={"1.1.1.1:2408"},
    )
    candidates = [RankedCandidate("1.1.1.1:2408", 100, "x"), RankedCandidate("2.2.2.2:2408", 90, "x")]
    result = VerifyLoop(store, backend, lambda ep: "c").run("DE", candidates)
    assert result.success and result.endpoint == "2.2.2.2:2408"
    assert result.attempts[0].note == "tunnel setup failed"


def test_verify_loop_requires_warp_flag(store):
    backend = MockBackend({"1.1.1.1:2408": "loc=DE\nwarp=off"})
    result = VerifyLoop(store, backend, lambda ep: "c").run(
        "DE", [RankedCandidate("1.1.1.1:2408", 1, "x")]
    )
    assert not result.success  # warp=off means we are not actually through WARP


def test_manual_backend_dry_run():
    backend = ManualBackend()
    assert backend.connect("9.9.9.9:2408", "conf")
    assert backend.last_endpoint == "9.9.9.9:2408"
    assert backend.fetch_trace() is None
    backend.disconnect()
