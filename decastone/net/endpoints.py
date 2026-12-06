"""WARP WireGuard anycast inventory and endpoint candidate generation.

The WARP data plane is a classic anycast service: the same IP prefixes are
announced from every Cloudflare colo (plus a handful of Lumen/L3 prefixes used
as ingress).  Which physical colo terminates your tunnel is decided by the BGP
path *your network* builds toward each prefix — and different prefixes can take
very different paths.  That is the lever DeCast One exploits for country
selection: the only controllable variable on the client side is the
``Endpoint = ip:port`` line, and each ip:port can land in a different colo.

Inventory sources (see docs/RE-ANALYSIS.md for the full write-up):

* bepass-org/warp-plus ``warp/endpoint.go`` — canonical prefix + port lists.
* XTLS Project X WARP documentation — extended port set and MASQUE ranges.
* Field reports mapping individual prefixes to colos from specific vantage
  points (e.g. 162.159.192/188.114.96-97 → ARN vs 162.159.195/188.114.98-99
  → DME from a Moscow ISP).
"""

from __future__ import annotations

import ipaddress
import random
from dataclasses import dataclass, field

# --- Canonical WARP WireGuard endpoint pools -------------------------------

WARP_V4_PREFIXES: tuple[str, ...] = (
    "162.159.192.0/24",
    "162.159.195.0/24",
    "188.114.96.0/24",
    "188.114.97.0/24",
    "188.114.98.0/24",
    "188.114.99.0/24",
)

WARP_V6_PREFIXES: tuple[str, ...] = (
    "2606:4700:d0::/64",
    "2606:4700:d1::/64",
)

# Experimental prefixes observed in the wild.  They occasionally terminate
# WARP tunnels (Lumen/Level3 transit ranges), and the .193/.204 Cloudflare
# ranges are unreliable (often no tunnel) — scanned last, never trusted first.
WARP_EXPERIMENTAL_V4_PREFIXES: tuple[str, ...] = (
    "162.159.193.0/24",
    "162.159.204.0/24",
    "8.6.112.0/24",
    "8.34.70.0/24",
    "8.34.146.0/24",
    "8.35.211.0/24",
    "8.39.125.0/24",
    "8.39.204.0/24",
    "8.39.214.0/24",
    "8.47.69.0/24",
)

# Ports the WARP edge accepts WireGuard on.  The app itself rotates through
# these; keepalives/MTU behaviour is identical on all of them.  2408 is the
# default, 500/1701/4500 come from the registration API's endpoint.ports.
WARP_PORTS: tuple[int, ...] = (
    500, 854, 859, 864, 878, 880, 890, 891, 894, 903, 908, 928, 934, 939,
    942, 943, 945, 946, 955, 968, 987, 988, 1002, 1010, 1014, 1018, 1070,
    1074, 1180, 1387, 1701, 1843, 2371, 2408, 2506, 3138, 3476, 3581, 3854,
    4177, 4198, 4233, 4500, 5279, 5956, 7103, 7152, 7156, 7281, 7559, 8319,
    8742, 8854, 8886,
)

# Ports returned by the registration API (endpoint.ports default in the
# OpenAPI spec).  Used as the "fast lane" when scanning is expensive.
WARP_DEFAULT_PORTS: tuple[int, ...] = (2408, 500, 1701, 4500)

DEFAULT_ENDPOINT_HOST = "engage.cloudflareclient.com"
DEFAULT_ENDPOINT_PORT = 2408
DEFAULT_ENDPOINT = f"{DEFAULT_ENDPOINT_HOST}:{DEFAULT_ENDPOINT_PORT}"


@dataclass(frozen=True)
class Endpoint:
    """One candidate WARP WireGuard endpoint."""

    ip: str
    port: int

    @property
    def family(self) -> int:
        return ipaddress.ip_address(self.ip).version

    @property
    def prefix24(self) -> str:
        """Coarse grouping key — /24 for v4, /64 for v6."""
        addr = ipaddress.ip_address(self.ip)
        if addr.version == 4:
            return str(ipaddress.ip_network(f"{self.ip}/24", strict=False))
        return str(ipaddress.ip_network(f"{self.ip}/64", strict=False))

    def __str__(self) -> str:
        if self.family == 6:
            return f"[{self.ip}]:{self.port}"
        return f"{self.ip}:{self.port}"


@dataclass
class EndpointPool:
    """Candidate generator over the WARP anycast inventory."""

    v4_prefixes: tuple[str, ...] = WARP_V4_PREFIXES
    v6_prefixes: tuple[str, ...] = WARP_V6_PREFIXES
    experimental_prefixes: tuple[str, ...] = WARP_EXPERIMENTAL_V4_PREFIXES
    ports: tuple[int, ...] = WARP_PORTS
    include_v6: bool = False
    include_experimental: bool = False
    _cache: list[Endpoint] = field(default_factory=list, repr=False)

    def prefixes(self) -> list[str]:
        out = list(self.v4_prefixes)
        if self.include_v6:
            out += list(self.v6_prefixes)
        if self.include_experimental:
            out += list(self.experimental_prefixes)
        return out

    def all_endpoints(self) -> list[Endpoint]:
        """Every ip:port combination in the selected pools (big!)."""
        if self._cache:
            return list(self._cache)
        result: list[Endpoint] = []
        for prefix in self.prefixes():
            net = ipaddress.ip_network(prefix, strict=False)
            for ip in net.hosts() if net.num_addresses > 4 else net:
                for port in self.ports:
                    result.append(Endpoint(str(ip), port))
        self._cache = result
        return list(result)

    def sample(self, count: int, seed: int | None = None) -> list[Endpoint]:
        """Deterministic-ish random sample for wide sweeps."""
        rng = random.Random(seed)
        all_eps = self.all_endpoints()
        if count >= len(all_eps):
            return all_eps
        return rng.sample(all_eps, count)

    def smart_candidates(self, per_prefix: int = 8, ports: tuple[int, ...] = WARP_DEFAULT_PORTS) -> list[Endpoint]:
        """Cheap scan set: a few IPs per /24, on the common ports.

        BGP routes whole prefixes, so the first N addresses of every /24 are
        enough to fingerprint where that prefix lands from this vantage point.
        """
        out: list[Endpoint] = []
        for prefix in self.prefixes():
            net = ipaddress.ip_network(prefix, strict=False)
            hosts = list(net.hosts()) if net.num_addresses > 4 else list(net)
            step = max(1, len(hosts) // max(1, per_prefix))
            chosen = hosts[::step][:per_prefix]
            for ip in chosen:
                for port in ports:
                    out.append(Endpoint(str(ip), port))
        return out

    def candidates_for_prefix(self, prefix: str, ports: tuple[int, ...] = WARP_DEFAULT_PORTS) -> list[Endpoint]:
        net = ipaddress.ip_network(prefix, strict=False)
        hosts = list(net.hosts()) if net.num_addresses > 4 else list(net)
        return [Endpoint(str(ip), port) for ip in hosts for port in ports]
