import hashlib
import hmac
import struct

from cryptography.hazmat.primitives.ciphers.aead import ChaCha20Poly1305

from decastone.net.handshake import (
    INITIATION_LEN,
    LABEL_MAC1,
    WG_MSG_HANDSHAKE_INITIATION,
    build_initiation,
    hkdf,
    kdf1,
    kdf2,
    parse_reply,
)
from decastone.warp.crypto import WARP_SERVER_PUBLIC_KEY, decode_key, generate_keypair


def test_initiation_packet_layout():
    kp = generate_keypair()
    hs = build_initiation(kp.private_key, sender_index=0x11223344, now=1_700_000_000.0)
    pkt = hs.packet
    assert len(pkt) == INITIATION_LEN
    msg_type, reserved = struct.unpack_from("<B3x", pkt, 0)[0], pkt[1:4]
    assert msg_type == WG_MSG_HANDSHAKE_INITIATION
    assert reserved == b"\x00\x00\x00"
    sender = struct.unpack_from("<I", pkt, 4)[0]
    assert sender == 0x11223344
    assert pkt[8:40] != b"\x00" * 32  # ephemeral public key present
    assert pkt[-32:] != b"\x00" * 32  # mac1 non-trivial


def test_mac1_is_valid_per_spec():
    """Independent re-derivation of mac1 over the packet body."""
    kp = generate_keypair()
    hs = build_initiation(kp.private_key, sender_index=7, now=1_700_000_000.0)
    pkt = hs.packet
    body, mac1, mac2 = pkt[:-32], pkt[-32:-16], pkt[-16:]
    s_r = decode_key(WARP_SERVER_PUBLIC_KEY)
    mac1_key = hashlib.blake2s(hashlib.blake2s(LABEL_MAC1, digest_size=32).digest() + s_r, digest_size=32).digest()
    expected = hmac.new(mac1_key, body, hashlib.blake2s).digest()[:16]
    assert mac1 == expected
    assert mac2 == b"\x00" * 16


def test_encrypted_fields_decrypt_with_derived_keys():
    """Full Noise-IK chain replay: proves our AEAD/DH/KDF ordering matches."""
    kp = generate_keypair()
    now = 1_700_000_000.0
    hs = build_initiation(kp.private_key, sender_index=9, now=now)
    pkt = hs.packet
    enc_static, enc_ts = pkt[40:88], pkt[88:116]

    from decastone.warp.crypto import CONSTRUCTION, IDENTIFIER, dh, public_from_private

    s_r = decode_key(WARP_SERVER_PUBLIC_KEY)
    e_pub = pkt[8:40]
    ck = hashlib.blake2s(CONSTRUCTION, digest_size=32).digest()
    h = hashlib.blake2s(ck + IDENTIFIER, digest_size=32).digest()
    h = hashlib.blake2s(h + s_r, digest_size=32).digest()
    ck = kdf1(ck, e_pub)
    h = hashlib.blake2s(h + e_pub, digest_size=32).digest()

    eph_priv_b64 = hs.ephemeral_private
    ck, k = kdf2(ck, dh(eph_priv_b64, WARP_SERVER_PUBLIC_KEY))
    static_plain = ChaCha20Poly1305(k).decrypt(b"\x00" * 12, enc_static, h)
    assert static_plain == decode_key(public_from_private(kp.private_key))
    h = hashlib.blake2s(h + enc_static, digest_size=32).digest()

    ck, k = kdf2(ck, dh(kp.private_key, WARP_SERVER_PUBLIC_KEY))
    ts_plain = ChaCha20Poly1305(k).decrypt(b"\x00" * 12, enc_ts, h)
    assert ts_plain == hs.timestamp


def test_parse_reply():
    resp = bytes([2, 0, 0, 0]) + struct.pack("<II", 1, 2) + b"\x00" * 80
    parsed = parse_reply(resp)
    assert parsed["kind"] == "handshake_response" and parsed["sender"] == 1

    cookie = bytes([3, 0, 0, 0]) + struct.pack("<II", 5, 6) + b"\x00" * 56
    assert parse_reply(cookie)["kind"] == "cookie_reply"

    assert parse_reply(b"\x04junk") is None
    assert parse_reply(b"") is None


def test_hkdf_vectors():
    out1 = hkdf(b"\x0b" * 32, b"input", 3)
    assert len(out1) == 3 and all(len(x) == 32 for x in out1)
    assert len(set(out1)) == 3
