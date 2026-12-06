"""Dataclasses for the WARP registration API (reverse engineered from the
official 1.1.1.1 app's traffic — see wgcf's OpenAPI spec and warp-plus)."""

from __future__ import annotations

from dataclasses import dataclass, field
from typing import Any


@dataclass
class WarpAccount:
    id: str
    account_type: str = "free"  # free | limited | unlimited | team
    license: str = ""
    warp_plus: bool = False
    premium_data: int = 0
    quota: int = 0
    usage: int = 0
    referral_count: int = 0
    created: str = ""
    updated: str = ""

    @classmethod
    def from_api(cls, data: dict[str, Any]) -> "WarpAccount":
        return cls(
            id=data.get("id", ""),
            account_type=data.get("account_type", "free"),
            license=data.get("license", ""),
            warp_plus=bool(data.get("warp_plus", False)),
            premium_data=int(data.get("premium_data", 0) or 0),
            quota=int(data.get("quota", 0) or 0),
            usage=int(data.get("usage", 0) or 0),
            referral_count=int(data.get("referral_count", 0) or 0),
            created=data.get("created", ""),
            updated=data.get("updated", ""),
        )


@dataclass
class PeerEndpoint:
    v4: str = ""
    v6: str = ""
    host: str = ""
    ports: list[int] = field(default_factory=lambda: [2408, 500, 1701, 4500])

    @classmethod
    def from_api(cls, data: dict[str, Any]) -> "PeerEndpoint":
        return cls(
            v4=data.get("v4", ""),
            v6=data.get("v6", ""),
            host=data.get("host", ""),
            ports=list(data.get("ports") or [2408, 500, 1701, 4500]),
        )

    def default_hostport(self) -> str:
        """Same selection logic as wgcf's WireGuardEndpoint()."""
        if self.host:
            return self.host if ":" in self.host else f"{self.host}:{self.ports[0]}"
        host = self.v4 or self.v6
        if not host:
            raise ValueError("Cloudflare response has no WireGuard endpoint")
        if ":" in host and not host.startswith("["):
            host = host.split(":")[0] if host.count(":") == 1 else f"[{host}]"
        return f"{host}:{self.ports[0] if self.ports else 2408}"


@dataclass
class Peer:
    public_key: str
    endpoint: PeerEndpoint

    @classmethod
    def from_api(cls, data: dict[str, Any]) -> "Peer":
        return cls(
            public_key=data.get("public_key", ""),
            endpoint=PeerEndpoint.from_api(data.get("endpoint", {})),
        )


@dataclass
class InterfaceAddresses:
    v4: str
    v6: str

    @classmethod
    def from_api(cls, data: dict[str, Any]) -> "InterfaceAddresses":
        return cls(v4=data.get("v4", ""), v6=data.get("v6", ""))


@dataclass
class WarpConfig:
    client_id: str
    addresses: InterfaceAddresses
    peers: list[Peer]
    http_proxy: str = ""

    @classmethod
    def from_api(cls, data: dict[str, Any]) -> "WarpConfig":
        peers = [Peer.from_api(p) for p in data.get("peers", [])]
        services = data.get("services", {}) or {}
        return cls(
            client_id=data.get("client_id", ""),
            addresses=InterfaceAddresses.from_api(
                (data.get("interface", {}) or {}).get("addresses", {}) or {}
            ),
            peers=peers,
            http_proxy=services.get("http_proxy", ""),
        )


@dataclass
class Registration:
    """Full result of POST /reg plus the locally generated private key."""

    device_id: str
    token: str
    private_key: str
    public_key: str
    account: WarpAccount
    config: WarpConfig
    warp_enabled: bool = True
    type: str = "a"
    model: str = "PC"

    @classmethod
    def from_api(cls, data: dict[str, Any], private_key: str, public_key: str) -> "Registration":
        return cls(
            device_id=data.get("id", ""),
            token=data.get("token", ""),
            private_key=private_key,
            public_key=public_key,
            account=WarpAccount.from_api(data.get("account", {})),
            config=WarpConfig.from_api(data.get("config", {})),
            warp_enabled=bool(data.get("warp_enabled", True)),
            type=data.get("type", "a"),
            model=data.get("model", "PC"),
        )

    def to_dict(self) -> dict[str, Any]:
        """Persistable account.json (the local identity store)."""
        return {
            "id": self.device_id,
            "token": self.token,
            "private_key": self.private_key,
            "public_key": self.public_key,
            "client_id": self.config.client_id,
            "license": self.account.license,
            "account_type": self.account.account_type,
            "warp_plus": self.account.warp_plus,
            "account_id": self.account.id,
            "addresses": {
                "v4": self.config.addresses.v4,
                "v6": self.config.addresses.v6,
            },
            "peer_public_key": self.config.peers[0].public_key if self.config.peers else "",
            "endpoint": self.config.peers[0].endpoint.default_hostport() if self.config.peers else "",
            "model": self.model,
        }

    @classmethod
    def from_dict(cls, data: dict[str, Any]) -> "Registration":
        endpoint = data.get("endpoint", "engage.cloudflareclient.com:2408")
        if ":" not in endpoint:
            endpoint = f"{endpoint}:2408"
        host, _, port = endpoint.rpartition(":")
        account = WarpAccount(
            id=data.get("account_id", ""),
            account_type=data.get("account_type", "free"),
            license=data.get("license", ""),
            warp_plus=bool(data.get("warp_plus", False)),
        )
        config = WarpConfig(
            client_id=data.get("client_id", ""),
            addresses=InterfaceAddresses.from_api(data.get("addresses", {})),
            peers=[
                Peer(
                    public_key=data.get("peer_public_key", ""),
                    endpoint=PeerEndpoint(host=host, ports=[int(port)]),
                )
            ],
        )
        return cls(
            device_id=data.get("id", ""),
            token=data.get("token", ""),
            private_key=data.get("private_key", ""),
            public_key=data.get("public_key", ""),
            account=account,
            config=config,
            model=data.get("model", "PC"),
        )
