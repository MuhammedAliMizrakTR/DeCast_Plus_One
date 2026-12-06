from decastone.net.colo import (
    COUNTRY_NAMES,
    TraceInfo,
    colos_by_country,
    lookup_colo,
    parse_trace,
)

TRACE_TEXT = """fl=123abc
h=www.cloudflare.com
ip=172.16.0.2
ts=1765000000.123
visit_scheme=https
uag=curl/8.0
colo=ARN
sliver=none
http=http/2
loc=SE
tls=TLSv1.3
sni=plaintext
warp=on
gateway=off
rbi=off
kex=X25519
"""


def test_parse_trace_full():
    t = parse_trace(TRACE_TEXT)
    assert t.colo == "ARN"
    assert t.loc == "SE"
    assert t.warp is True
    assert t.ip == "172.16.0.2"
    assert t.colo_info.city == "Stockholm"


def test_parse_trace_minimal():
    t = parse_trace("colo=LAX\nwarp=off\nloc=US")
    assert t.colo == "LAX" and t.loc == "US" and not t.warp
    assert parse_trace("").colo is None


def test_lookup_colo_known_and_unknown():
    info = lookup_colo("fra")
    assert info.country == "DE" and info.city == "Frankfurt" and info.code == "FRA"
    unknown = lookup_colo("ZZZ")
    assert unknown.country == "??" and unknown.code == "ZZZ" and unknown.city == "Unknown"


def test_colos_by_country():
    by_cc = colos_by_country()
    assert "TR" in by_cc and any(c.code == "IST" for c in by_cc["TR"])
    assert "US" in by_cc
    for cc in ("DE", "NL", "GB", "JP"):
        assert cc in by_cc


def test_country_names_coverage():
    # every colo country should have a display name
    for code, (_, cc) in __import__("decastone.net.colo", fromlist=["COLOS"]).COLOS.items():
        assert cc in COUNTRY_NAMES or cc == "??", f"{code} missing name for {cc}"


def test_trace_info_label():
    t = TraceInfo(colo="IST", loc="TR", warp=True, ip=None, raw="")
    assert t.colo_info.label == "Istanbul (TR)"
