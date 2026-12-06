import base64

import pytest

from decastone.warp.crypto import (
    WARP_SERVER_PUBLIC_KEY,
    b64key,
    decode_key,
    dh,
    generate_keypair,
    iso_timestamp,
    public_from_private,
    random_install_id,
    tai64n,
)


def test_keypair_shape():
    kp = generate_keypair()
    assert len(decode_key(kp.private_key)) == 32
    assert len(decode_key(kp.public_key)) == 32
    assert kp.private_key != kp.public_key


def test_public_from_private_roundtrip():
    kp = generate_keypair()
    assert public_from_private(kp.private_key) == kp.public_key


def test_dh_is_symmetric():
    a, b = generate_keypair(), generate_keypair()
    assert dh(a.private_key, b.public_key) == dh(b.private_key, a.public_key)
    assert len(dh(a.private_key, b.public_key)) == 32


def test_decode_key_rejects_bad_length():
    with pytest.raises(ValueError):
        decode_key(b64key(b"short"))


def test_warp_server_key_valid():
    assert len(decode_key(WARP_SERVER_PUBLIC_KEY)) == 32


def test_tai64n_layout():
    ts = tai64n(now=1_700_000_000.5)
    assert len(ts) == 12
    secs = int.from_bytes(ts[:8], "big") - (1 << 62)
    nanos = int.from_bytes(ts[8:], "big")
    assert secs == 1_700_000_000
    assert nanos == 500_000_000


def test_iso_timestamp_format():
    s = iso_timestamp()
    assert s.endswith("Z") and "T" in s


def test_install_id_shape():
    iid = random_install_id()
    assert len(iid) == 32
    int(iid, 16)  # hex
