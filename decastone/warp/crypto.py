"""WireGuard-compatible key material and time formats.

Keys are X25519 (Curve25519) as used by WireGuard.  Public and private keys
are exchanged with the Cloudflare WARP API as standard base64 (44 chars,
32-byte payload) — exactly the format ``wg`` prints.
"""

from __future__ import annotations

import base64
import datetime
import os
import time
from dataclasses import dataclass

from cryptography.hazmat.primitives.asymmetric.x25519 import (
    X25519PrivateKey,
    X25519PublicKey,
)
from cryptography.hazmat.primitives.serialization import (
    Encoding,
    NoEncryption,
    PrivateFormat,
    PublicFormat,
)

# The well-known WARP/WireGuard server static public key.  It is identical for
# every WARP account and endpoint; registration returns it as ``peer.public_key``
# but we keep it here so the offline probe can build handshake messages without
# a registered account.
WARP_SERVER_PUBLIC_KEY = "bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo="

CONSTRUCTION = b"Noise_IKpsk2_25519_ChaChaPoly_BLAKE2s"
IDENTIFIER = b"WireGuard v1 zx2c4 Jason@zx2c4.com"
LABEL_MAC1 = b"mac1----"
LABEL_MAC2 = b"mac2----"


@dataclass(frozen=True)
class KeyPair:
    """An X25519 key pair in WireGuard base64 form."""

    private_key: str
    public_key: str


def b64key(raw: bytes) -> str:
    return base64.b64encode(raw).decode("ascii")


def decode_key(key_b64: str) -> bytes:
    raw = base64.b64decode(key_b64)
    if len(raw) != 32:
        raise ValueError("WireGuard keys must decode to exactly 32 bytes")
    return raw


def generate_keypair() -> KeyPair:
    """Generate a fresh X25519 key pair for a WARP device identity."""
    priv = X25519PrivateKey.generate()
    raw_priv = priv.private_bytes(Encoding.Raw, PrivateFormat.Raw, NoEncryption())
    raw_pub = priv.public_key().public_bytes(Encoding.Raw, PublicFormat.Raw)
    return KeyPair(private_key=b64key(raw_priv), public_key=b64key(raw_pub))


def public_from_private(private_key_b64: str) -> str:
    raw_priv = decode_key(private_key_b64)
    pub = X25519PrivateKey.from_private_bytes(raw_priv).public_key()
    raw_pub = pub.public_bytes(Encoding.Raw, PublicFormat.Raw)
    return b64key(raw_pub)


def dh(private_key_b64: str, peer_public_key_b64: str) -> bytes:
    """Raw X25519 Diffie-Hellman shared secret."""
    priv = X25519PrivateKey.from_private_bytes(decode_key(private_key_b64))
    peer = X25519PublicKey.from_public_bytes(decode_key(peer_public_key_b64))
    return priv.exchange(peer)


def tai64n(now: float | None = None) -> bytes:
    """TAI64N timestamp (12 bytes) used in the WireGuard handshake initiation."""
    if now is None:
        now = time.time()
    secs = int(now)
    nanos = int((now - secs) * 1_000_000_000)
    tai = secs + (1 << 62)  # TAI64 label: 2^62 + Unix seconds (no leap table)
    return tai.to_bytes(8, "big") + nanos.to_bytes(4, "big")


def iso_timestamp(now: datetime.datetime | None = None) -> str:
    """RFC3339 timestamp with nanoseconds, as the WARP app sends in ``tos``."""
    if now is None:
        now = datetime.datetime.now(datetime.timezone.utc)
    return now.isoformat(timespec="microseconds").replace("+00:00", "Z")


def random_install_id() -> str:
    """32-hex-char install id, matching the Android app's Firebase format."""
    return os.urandom(16).hex()
