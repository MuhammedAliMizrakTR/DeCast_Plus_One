from decastone.net.endpoints import (
    WARP_PORTS,
    WARP_V4_PREFIXES,
    Endpoint,
    EndpointPool,
)


def test_endpoint_str_v4_v6():
    assert str(Endpoint("162.159.192.1", 2408)) == "162.159.192.1:2408"
    assert str(Endpoint("2606:4700:d0::1", 2408)) == "[2606:4700:d0::1]:2408"


def test_endpoint_prefix_grouping():
    assert Endpoint("162.159.192.77", 2408).prefix24 == "162.159.192.0/24"
    assert Endpoint("2606:4700:d0::1", 2408).prefix24 == "2606:4700:d0::/64"


def test_pool_counts():
    pool = EndpointPool()
    assert pool.prefixes() == list(WARP_V4_PREFIXES)
    assert len(pool.all_endpoints()) == 6 * 254 * len(WARP_PORTS)


def test_pool_v6_and_experimental_flags():
    pool = EndpointPool(include_v6=True, include_experimental=True)
    prefixes = pool.prefixes()
    assert "2606:4700:d0::/64" in prefixes
    assert "8.34.70.0/24" in prefixes


def test_smart_candidates_shape():
    pool = EndpointPool()
    cands = pool.smart_candidates(per_prefix=4, ports=(2408, 500))
    assert len(cands) == 6 * 4 * 2
    prefixes = {c.prefix24 for c in cands}
    assert prefixes == set(WARP_V4_PREFIXES)


def test_sample_deterministic_with_seed():
    pool = EndpointPool()
    a = pool.sample(20, seed=42)
    b = pool.sample(20, seed=42)
    assert [str(x) for x in a] == [str(x) for x in b]
    assert len(a) == 20


def test_candidates_for_prefix():
    pool = EndpointPool()
    cands = pool.candidates_for_prefix("162.159.195.0/24", ports=(2408,))
    assert len(cands) == 254
    assert all(c.ip.startswith("162.159.195.") for c in cands)
