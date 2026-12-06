"""Async UDP scanner: find live WARP WireGuard endpoints and fingerprint them.

For every candidate ``ip:port`` we send the reverse-engineered handshake
initiation packet (see ``decastone.net.handshake``) and wait for a WireGuard
reply.  Results feed the endpoint cache, which the country selector ranks:

* alive + low rtt          → usable endpoint
* reply kind               → "handshake_response" (healthy) or "cookie_reply"
* learned colo/loc (later) → country label from the verify loop
"""

from __future__ import annotations

import asyncio
import time
from dataclasses import dataclass, field
from typing import Callable, Protocol

from decastone.net.endpoints import Endpoint
from decastone.net.handshake import build_initiation, parse_reply
from decastone.warp.crypto import WARP_SERVER_PUBLIC_KEY, generate_keypair

Reply = bytes | None


class DatagramProbe(Protocol):
    """Transport abstraction (fakeable in tests)."""

    async def exchange(self, endpoint: Endpoint, packet: bytes, timeout: float) -> Reply:
        """Send a datagram and return the first reply, or None on timeout."""


class UDPProbe:
    """Real asyncio UDP transport."""

    async def exchange(self, endpoint: Endpoint, packet: bytes, timeout: float) -> Reply:
        loop = asyncio.get_running_loop()
        fut: asyncio.Future[Reply] = loop.create_future()

        class _Proto(asyncio.DatagramProtocol):
            def datagram_received(self, data: bytes, addr) -> None:  # noqa: ANN001
                if not fut.done():
                    fut.set_result(data)

            def error_received(self, exc: Exception) -> None:
                if not fut.done():
                    fut.set_result(None)

        try:
            transport, _ = await loop.create_datagram_endpoint(
                _Proto,
                remote_addr=(endpoint.ip, endpoint.port),
            )
        except OSError:
            return None
        try:
            transport.sendto(packet)
            return await asyncio.wait_for(fut, timeout=timeout)
        except (asyncio.TimeoutError, OSError):
            return None
        finally:
            transport.close()


@dataclass
class ProbeResult:
    endpoint: Endpoint
    alive: bool
    rtt_ms: float | None = None
    reply_kind: str | None = None
    attempts: int = 0
    error: str | None = None

    def to_dict(self) -> dict:
        return {
            "endpoint": str(self.endpoint),
            "ip": self.endpoint.ip,
            "port": self.endpoint.port,
            "prefix": self.endpoint.prefix24,
            "family": self.endpoint.family,
            "alive": self.alive,
            "rtt_ms": self.rtt_ms,
            "reply_kind": self.reply_kind,
            "attempts": self.attempts,
            "error": self.error,
        }


@dataclass
class EndpointScanner:
    """Scans WARP endpoint candidates concurrently."""

    local_private_key: str = field(default_factory=lambda: generate_keypair().private_key)
    server_public_key: str = WARP_SERVER_PUBLIC_KEY
    transport: DatagramProbe | None = None
    timeout: float = 2.0
    retries: int = 1
    concurrency: int = 64

    def __post_init__(self) -> None:
        if self.transport is None:
            self.transport = UDPProbe()
        self._sem = asyncio.Semaphore(self.concurrency)

    async def probe(self, endpoint: Endpoint) -> ProbeResult:
        assert self.transport is not None
        packet = build_initiation(
            self.local_private_key,
            server_static_public=self.server_public_key,
        ).packet
        attempts = 0
        last_error: str | None = None
        for _ in range(max(1, self.retries + 1)):
            attempts += 1
            start = time.perf_counter()
            try:
                reply = await self.transport.exchange(endpoint, packet, self.timeout)
            except Exception as exc:  # transport-level failure shouldn't kill the sweep
                last_error = str(exc)
                continue
            rtt = (time.perf_counter() - start) * 1000.0
            if reply:
                parsed = parse_reply(reply)
                if parsed:
                    return ProbeResult(
                        endpoint=endpoint,
                        alive=True,
                        rtt_ms=round(rtt, 2),
                        reply_kind=parsed["kind"],
                        attempts=attempts,
                    )
                last_error = "non-wireguard reply"
            else:
                last_error = "timeout"
        return ProbeResult(endpoint=endpoint, alive=False, attempts=attempts, error=last_error)

    async def scan(self, endpoints: list[Endpoint], progress: Callable[[int, int], None] | None = None) -> list[ProbeResult]:
        done = 0
        total = len(endpoints)

        async def _one(ep: Endpoint) -> ProbeResult:
            nonlocal done
            async with self._sem:
                result = await self.probe(ep)
            done += 1
            if progress:
                progress(done, total)
            return result

        return list(await asyncio.gather(*(_one(ep) for ep in endpoints)))

    def scan_sync(self, endpoints: list[Endpoint], progress: Callable[[int, int], None] | None = None) -> list[ProbeResult]:
        return asyncio.run(self.scan(endpoints, progress=progress))


def best_per_prefix(results: list[ProbeResult]) -> list[ProbeResult]:
    """Deduplicate: keep the fastest alive endpoint per /24 (or /64) prefix."""
    best: dict[str, ProbeResult] = {}
    for r in results:
        if not r.alive:
            continue
        key = r.endpoint.prefix24
        cur = best.get(key)
        if cur is None or (r.rtt_ms or 1e9) < (cur.rtt_ms or 1e9):
            best[key] = r
    return sorted(best.values(), key=lambda r: r.rtt_ms or 1e9)
