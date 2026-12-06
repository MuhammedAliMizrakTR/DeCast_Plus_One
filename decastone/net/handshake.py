"""WireGuard handshake initiation builder (scanner probe).

This is the reverse-engineered core of DeCast One's endpoint discovery: we
construct a *valid* Noise-IKpsk2 ``Handshake Initiation`` packet (type 1,
148 bytes) exactly as an official WireGuard client would, and send it to a
candidate WARP endpoint over UDP.

A live WARP edge replies with either:

* type 2 — ``Handshake Response`` (the endpoint is healthy), or
* type 3 — ``Cookie Reply`` (endpoint is rate-limiting; still proves the
  WireGuard service is present).

Anything else (timeout, ICMP, garbage) means the IP:port is not a working
WARP WireGuard endpoint from this vantage point.  We never need to complete
the session — the probe is stateless, which makes full-prefix scans cheap.

Spec reference: WireGuard protocol whitepaper §5.4.2 (Handshake Initiation).
"""

from __future__ import annotations

import hashlib
import hmac
import os
import struct
from dataclasses import dataclass

from cryptography.hazmat.primitives.ciphers.aead import ChaCha20Poly1305

from decastone.warp.crypto import (
    CONSTRUCTION,
    IDENTIFIER,
    LABEL_MAC1,
    LABEL_MAC2,
    WARP_SERVER_PUBLIC_KEY,
    decode_key,
    dh,
    generate_keypair,
    public_from_private,
    tai64n,
)

WG_MSG_HANDSHAKE_INITIATION = 1
WG_MSG_HANDSHAKE_RESPONSE = 2
WG_MSG_COOKIE_REPLY = 3
WG_MSG_TRANSPORT_DATA = 4

INITIATION_LEN = 148
RESPONSE_LEN = 92
COOKIE_LEN = 64

ZERO_NONCE = b"\x00" * 12  # ChaCha20-Poly1305 IETF nonce, WireGuard counter 0


def _blake2s(data: bytes) -> bytes:
    return hashlib.blake2s(data, digest_size=32).digest()


def _hmac(key: bytes, data: bytes) -> bytes:
    return hmac.new(key, data, hashlib.blake2s).digest()


def hkdf(ck: bytes, input_key: bytes, count: int) -> tuple[bytes, ...]:
    """WireGuard's HKDF construction (BLAKE2s-based), §5.2."""
    tau = _hmac(ck, input_key)
    out = [_hmac(tau, b"\x01")]
    for i in range(2, count + 1):
        out.append(_hmac(tau, out[-1] + bytes([i])))
    return tuple(out)


def kdf1(ck: bytes, input_key: bytes) -> bytes:
    return hkdf(ck, input_key, 1)[0]


def kdf2(ck: bytes, input_key: bytes) -> tuple[bytes, bytes]:
    a, b = hkdf(ck, input_key, 2)
    return a, b


def _mac1_key(server_static_public: bytes) -> bytes:
    return _blake2s(_blake2s(LABEL_MAC1) + server_static_public)


def _mac2_key(server_static_public: bytes) -> bytes:
    return _blake2s(_blake2s(LABEL_MAC2) + server_static_public)


def _keypair_from_private(private_key_b64: str):
    from decastone.warp.crypto import KeyPair, public_from_private

    return KeyPair(private_key=private_key_b64, public_key=public_from_private(private_key_b64))


@dataclass(frozen=True)
class HandshakeInitiation:
    """A ready-to-send handshake initiation packet plus its session fields."""

    packet: bytes
    sender_index: int
    ephemeral_private: str  # base64 — needed only if we ever complete the handshake
    timestamp: bytes

    @property
    def message_type(self) -> int:
        return self.packet[0]


def build_initiation(
    local_private_key: str,
    sender_index: int | None = None,
    server_static_public: str = WARP_SERVER_PUBLIC_KEY,
    now: float | None = None,
    ephemeral_private: str | None = None,
) -> HandshakeInitiation:
    """Build a valid 148-byte WireGuard handshake initiation packet.

    ``ephemeral_private`` is injectable for deterministic test vectors.
    """
    s_r = decode_key(server_static_public)
    s_l = decode_key(public_from_private(local_private_key))

    eph = generate_keypair() if ephemeral_private is None else _keypair_from_private(ephemeral_private)
    e_pub = decode_key(eph.public_key)

    if sender_index is None:
        sender_index = int.from_bytes(os.urandom(4), "little") or 1

    ck = _blake2s(CONSTRUCTION)
    h = _blake2s(ck + IDENTIFIER)
    h = _blake2s(h + s_r)

    # -> e
    ck = kdf1(ck, e_pub)
    h = _blake2s(h + e_pub)

    # -> es : DH(E_i, S_r)
    ck, k = kdf2(ck, dh(eph.private_key, server_static_public))
    aead = ChaCha20Poly1305(k)
    enc_static = aead.encrypt(ZERO_NONCE, s_l, h)
    h = _blake2s(h + enc_static)

    # -> ss : DH(S_i, S_r)
    ck, k = kdf2(ck, dh(local_private_key, server_static_public))
    ts = tai64n(now)
    enc_timestamp = ChaCha20Poly1305(k).encrypt(ZERO_NONCE, ts, h)
    h = _blake2s(h + enc_timestamp)

    body = (
        struct.pack("<B3xI", WG_MSG_HANDSHAKE_INITIATION, sender_index)
        + e_pub
        + enc_static
        + enc_timestamp
    )
    # MAC is truncate_16(HMAC-BLAKE2s(...)) per the whitepaper.
    mac1 = _hmac(_mac1_key(s_r), body)[:16]
    mac2 = b"\x00" * 16  # no cookie known yet — the server may answer with type 3

    packet = body + mac1 + mac2
    assert len(packet) == INITIATION_LEN, f"bad initiation length {len(packet)}"
    return HandshakeInitiation(
        packet=packet,
        sender_index=sender_index,
        ephemeral_private=eph.private_key,
        timestamp=ts,
    )


def parse_reply(data: bytes) -> dict | None:
    """Classify a datagram received in response to a probe.

    Returns a small dict describing the reply, or None if the datagram is not
    a WireGuard handshake message.
    """
    if not data:
        return None
    msg_type = data[0]
    if msg_type == WG_MSG_HANDSHAKE_RESPONSE and len(data) >= RESPONSE_LEN:
        sender, receiver = struct.unpack_from("<II", data, 4)
        return {"type": msg_type, "kind": "handshake_response", "sender": sender, "receiver": receiver}
    if msg_type == WG_MSG_COOKIE_REPLY and len(data) >= COOKIE_LEN:
        sender, receiver = struct.unpack_from("<II", data, 4)
        return {"type": msg_type, "kind": "cookie_reply", "sender": sender, "receiver": receiver}
    return None
