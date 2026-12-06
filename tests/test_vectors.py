"""Golden vectors: the committed fixture must match a fresh deterministic run.

These same bytes are asserted by the Android app's HandshakeVectorTest.kt —
if this test fails, the Kotlin suite must be re-checked too.
"""

import json
from pathlib import Path

from decastone.net.handshake import build_initiation
from decastone.warp.crypto import WARP_SERVER_PUBLIC_KEY, public_from_private, tai64n

VECTORS = Path(__file__).parent / "fixtures" / "wg_vectors.json"


def test_fixture_regenerates_exactly():
    v = json.loads(VECTORS.read_text())
    inp = v["inputs"]
    exp = v["expected"]

    assert public_from_private(inp["local_private_key"]) == inp["local_public_key"]
    assert public_from_private(inp["ephemeral_private_key"]) == inp["ephemeral_public_key"]
    assert inp["server_public_key"] == WARP_SERVER_PUBLIC_KEY
    assert tai64n(inp["unix_time"]).hex() == exp["tai64n"]

    hs = build_initiation(
        inp["local_private_key"],
        sender_index=inp["sender_index"],
        server_static_public=inp["server_public_key"],
        now=inp["unix_time"],
        ephemeral_private=inp["ephemeral_private_key"],
    )
    pkt = hs.packet
    assert len(pkt) == exp["handshake_initiation_len"] == 148
    assert pkt.hex() == exp["handshake_initiation_hex"]
    assert pkt[8:40].hex() == exp["ephemeral_public_hex"]
    assert pkt[40:88].hex() == exp["encrypted_static_hex"]
    assert pkt[88:116].hex() == exp["encrypted_timestamp_hex"]
    assert pkt[116:132].hex() == exp["mac1_hex"]
    assert pkt[132:148].hex() == exp["mac2_hex"]


def test_android_copy_matches():
    """The Android test resource must be byte-identical to the source fixture."""
    android_copy = Path(__file__).resolve().parents[1] / "android" / "app" / "src" / "test" / "resources" / "wg_vectors.json"
    if android_copy.exists():
        assert android_copy.read_text() == VECTORS.read_text()
