"""Generate cross-language WireGuard golden test vectors.

The Android app implements the same Noise-IKpsk2 handshake in Kotlin.  This
tool freezes deterministic vectors (fixed keys, ephemeral, timestamp) into
``tests/fixtures/wg_vectors.json`` so both implementations can be verified
against identical bytes:

* Python:  tests/test_vectors.py re-generates and compares
* Kotlin:  app/src/test/.../HandshakeVectorTest.kt rebuilds and compares

Usage:  .venv/bin/python tools/gen_wg_vectors.py
"""

from __future__ import annotations

import base64
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from decastone.net.handshake import build_initiation  # noqa: E402
from decastone.warp.crypto import WARP_SERVER_PUBLIC_KEY, b64key, public_from_private, tai64n  # noqa: E402

OUT = Path(__file__).resolve().parents[1] / "tests" / "fixtures" / "wg_vectors.json"

LOCAL_PRIVATE = b64key(bytes(range(1, 33)))
EPHEMERAL_PRIVATE = b64key(bytes(range(2, 34)))
SENDER_INDEX = 0x11223344
NOW = 1700000000.0


def main() -> None:
    hs = build_initiation(
        LOCAL_PRIVATE,
        sender_index=SENDER_INDEX,
        server_static_public=WARP_SERVER_PUBLIC_KEY,
        now=NOW,
        ephemeral_private=EPHEMERAL_PRIVATE,
    )
    pkt = hs.packet
    vectors = {
        "description": "Golden WireGuard handshake vectors for DeCast One (cross-language)",
        "inputs": {
            "local_private_key": LOCAL_PRIVATE,
            "local_public_key": public_from_private(LOCAL_PRIVATE),
            "ephemeral_private_key": EPHEMERAL_PRIVATE,
            "ephemeral_public_key": public_from_private(EPHEMERAL_PRIVATE),
            "server_public_key": WARP_SERVER_PUBLIC_KEY,
            "sender_index": SENDER_INDEX,
            "unix_time": NOW,
        },
        "expected": {
            "tai64n": tai64n(NOW).hex(),
            "handshake_initiation_len": len(pkt),
            "handshake_initiation_hex": pkt.hex(),
            "sender_index": int.from_bytes(pkt[4:8], "little"),
            "ephemeral_public_hex": pkt[8:40].hex(),
            "encrypted_static_hex": pkt[40:88].hex(),
            "encrypted_timestamp_hex": pkt[88:116].hex(),
            "mac1_hex": pkt[116:132].hex(),
            "mac2_hex": pkt[132:148].hex(),
        },
    }
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(json.dumps(vectors, indent=2) + "\n")
    print(f"wrote {OUT}")


if __name__ == "__main__":
    main()
