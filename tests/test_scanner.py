import asyncio
import struct

import pytest

from decastone.net.endpoints import Endpoint, EndpointPool
from decastone.net.scanner import EndpointScanner, best_per_prefix


class FakeTransport:
    """Returns a canned reply (or None) per endpoint IP."""

    def __init__(self, replies: dict[str, bytes | None], delay: float = 0.0):
        self.replies = replies
        self.delay = delay
        self.seen: list[str] = []

    async def exchange(self, endpoint: Endpoint, packet: bytes, timeout: float):
        self.seen.append(str(endpoint))
        if self.delay:
            await asyncio.sleep(self.delay)
        assert packet[0] == 1 and len(packet) == 148  # real probe packet
        return self.replies.get(endpoint.ip)


def _resp(sender=1):
    return bytes([2, 0, 0, 0]) + struct.pack("<II", sender, 0) + b"\x00" * 80


def _cookie():
    return bytes([3, 0, 0, 0]) + struct.pack("<II", 1, 0) + b"\x00" * 56


def test_probe_alive_handshake_response():
    transport = FakeTransport({"162.159.192.5": _resp()})
    scanner = EndpointScanner(transport=transport)
    result = asyncio.run(scanner.probe(Endpoint("162.159.192.5", 2408)))
    assert result.alive and result.reply_kind == "handshake_response"
    assert result.rtt_ms is not None and result.rtt_ms >= 0
    assert result.attempts == 1


def test_probe_alive_cookie_reply():
    transport = FakeTransport({"162.159.192.5": _cookie()})
    scanner = EndpointScanner(transport=transport)
    result = asyncio.run(scanner.probe(Endpoint("162.159.192.5", 2408)))
    assert result.alive and result.reply_kind == "cookie_reply"


def test_probe_timeout_is_dead():
    transport = FakeTransport({"162.159.192.5": None})
    scanner = EndpointScanner(transport=transport, retries=1)
    result = asyncio.run(scanner.probe(Endpoint("162.159.192.5", 2408)))
    assert not result.alive and result.error == "timeout"
    assert result.attempts == 2  # initial + 1 retry
    assert len(transport.seen) == 2


def test_probe_garbage_reply_is_dead():
    transport = FakeTransport({"162.159.192.5": b"\x07garbage"})
    scanner = EndpointScanner(transport=transport, retries=0)
    result = asyncio.run(scanner.probe(Endpoint("162.159.192.5", 2408)))
    assert not result.alive and result.error == "non-wireguard reply"


def test_scan_many_and_progress():
    endpoints = [Endpoint(f"162.159.192.{i}", 2408) for i in range(2, 12)]
    replies = {f"162.159.192.{i}": _resp() for i in range(2, 7)}
    transport = FakeTransport(replies)
    scanner = EndpointScanner(transport=transport, retries=0)
    progress = []

    results = asyncio.run(scanner.scan(endpoints, progress=lambda d, t: progress.append((d, t))))
    assert len(results) == 10
    assert sum(1 for r in results if r.alive) == 5
    assert progress[-1] == (10, 10)


def test_scan_sync_wrapper():
    transport = FakeTransport({"162.159.192.2": _resp()})
    scanner = EndpointScanner(transport=transport, retries=0)
    results = scanner.scan_sync([Endpoint("162.159.192.2", 2408)])
    assert results[0].alive


def test_best_per_prefix():
    from decastone.net.scanner import ProbeResult

    rows = [
        ProbeResult(Endpoint("162.159.192.2", 2408), True, rtt_ms=50.0),
        ProbeResult(Endpoint("162.159.192.9", 2408), True, rtt_ms=10.0),
        ProbeResult(Endpoint("162.159.195.2", 2408), True, rtt_ms=30.0),
        ProbeResult(Endpoint("162.159.195.3", 2408), False),
    ]
    best = best_per_prefix(rows)
    assert [str(b.endpoint) for b in best] == ["162.159.192.9:2408", "162.159.195.2:2408"]
