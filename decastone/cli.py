"""DeCast One command line interface.

Mualiy Labs V3 — country-selectable Cloudflare WARP/One VPN.
"""

from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

from decastone import __codename__, __version__
from decastone.engine.selector import ManualBackend, Selector, VerifyLoop, WgQuickBackend
from decastone.engine.store import StateStore
from decastone.net.colo import COUNTRY_NAMES
from decastone.net.endpoints import (
    DEFAULT_ENDPOINT,
    WARP_DEFAULT_PORTS,
    Endpoint,
    EndpointPool,
)
from decastone.net.scanner import EndpointScanner, best_per_prefix
from decastone.warp.api import WarpAPI
from decastone.wg.config import build_profile, conf_for_endpoint


def _store(args: argparse.Namespace) -> StateStore:
    return StateStore(args.state_dir).ensure()


def _load_reg_or_fail(store: StateStore):
    reg = store.load_account()
    if reg is None:
        sys.exit("No WARP account found. Run `decastone register` first.")
    return reg


# -- commands ---------------------------------------------------------------


def cmd_register(args: argparse.Namespace) -> int:
    store = _store(args)
    api = WarpAPI()
    print("• Registering a new WARP device with api.cloudflareclient.com ...")
    reg = api.register_new(model=args.model)
    if args.license:
        print("• Attaching WARP+ license ...")
        reg.account = api.set_license(reg.device_id, args.license)
    store.save_account(reg)
    profile = build_profile(reg)
    conf_path = store.write_conf(profile.to_conf())
    print(f"✔ Device id     : {reg.device_id}")
    print(f"  Account type  : {reg.account.account_type}"
          + ("  (WARP+)" if reg.account.warp_plus else ""))
    print(f"  Address       : {reg.config.addresses.v4} / {reg.config.addresses.v6}")
    print(f"  State         : {store.account_path()}")
    print(f"  Profile       : {conf_path}")
    print("  Next          : decastone scan && decastone connect --country <CC>")
    return 0


def cmd_account(args: argparse.Namespace) -> int:
    store = _store(args)
    reg = _load_reg_or_fail(store)
    api = WarpAPI(token=reg.token)
    account = api.get_account(reg.device_id)
    print(json.dumps({
        "device_id": reg.device_id,
        "account_id": account.id,
        "account_type": account.account_type,
        "warp_plus": account.warp_plus,
        "license": account.license,
        "quota": account.quota,
        "usage": account.usage,
    }, indent=2))
    return 0


def cmd_license(args: argparse.Namespace) -> int:
    store = _store(args)
    reg = _load_reg_or_fail(store)
    api = WarpAPI(token=reg.token)
    reg.account = api.set_license(reg.device_id, args.license_key)
    store.save_account(reg)
    print(f"✔ License attached. warp_plus={reg.account.warp_plus} type={reg.account.account_type}")
    return 0


def cmd_scan(args: argparse.Namespace) -> int:
    store = _store(args)
    reg = store.load_account()
    pool = EndpointPool(
        include_v6=args.v6,
        include_experimental=args.experimental,
        ports=tuple(args.ports) if args.ports else WARP_DEFAULT_PORTS if args.smart else EndpointPool().ports,
    )
    if args.smart or args.count:
        endpoints = pool.smart_candidates(per_prefix=args.per_prefix) if args.smart else pool.sample(args.count, seed=args.seed)
    else:
        endpoints = pool.smart_candidates(per_prefix=args.per_prefix)

    print(f"• Scanning {len(endpoints)} WARP endpoint candidates "
          f"({len(pool.prefixes())} prefixes, ports {args.ports or 'default'}) ...")
    scanner = EndpointScanner(timeout=args.timeout, retries=args.retries, concurrency=args.concurrency)
    results = scanner.scan_sync(endpoints, progress=lambda d, t: print(f"\r  {d}/{t}", end="", flush=True) if d % 25 == 0 or d == t else None)
    print()
    alive = [r for r in results if r.alive]
    alive.sort(key=lambda r: r.rtt_ms or 1e9)
    store.merge_scan_results([r.to_dict() for r in results])

    print(f"✔ {len(alive)}/{len(results)} endpoints alive\n")
    print(f"  {'ENDPOINT':<24} {'PREFIX':<20} {'RTT':>8}  REPLY")
    for r in alive[: args.top]:
        print(f"  {str(r.endpoint):<24} {r.endpoint.prefix24:<20} {r.rtt_ms:>7.1f}ms  {r.reply_kind}")
    if reg is None:
        print("\n  (no account yet — run `decastone register` before `connect`)")
    return 0


def cmd_countries(args: argparse.Namespace) -> int:
    store = _store(args)
    selector = Selector(store)
    countries = selector.available_countries()
    if not countries:
        print("No verified countries in cache yet. Run `decastone connect --country <CC>` first.")
        return 0
    print(f"  {'CC':<4} {'COUNTRY':<24} ENDPOINTS")
    cache = store.load_cache()
    for cc in countries:
        eps = [e for e in cache.values() if e.loc and e.loc.upper() == cc]
        name = COUNTRY_NAMES.get(cc, lookup_colo("").city if False else "")
        print(f"  {cc:<4} {COUNTRY_NAMES.get(cc, cc):<24} {len(eps)}")
    return 0


def cmd_connect(args: argparse.Namespace) -> int:
    store = _store(args)
    reg = _load_reg_or_fail(store)
    country = args.country.upper()

    # Build candidate ranking: learned cache + optional fresh sweep.
    scan_results = None
    if args.rescan:
        pool = EndpointPool()
        endpoints = pool.smart_candidates(per_prefix=args.per_prefix)
        print(f"• Fresh sweep: probing {len(endpoints)} candidates ...")
        scanner = EndpointScanner(timeout=args.timeout, retries=args.retries)
        scan_results = scanner.scan_sync(endpoints)
        store.merge_scan_results([r.to_dict() for r in scan_results])
        print(f"  ✔ {sum(1 for r in scan_results if r.alive)} alive")

    selector = Selector(store)
    candidates = selector.rank(country, scan_results=scan_results)
    if not candidates:
        sys.exit("No candidates available. Run `decastone scan` or `decastone connect --rescan`.")
    print(f"• Target country: {country} ({COUNTRY_NAMES.get(country, '?')})")
    print(f"  {len(candidates)} ranked candidates, trying up to {args.max_attempts}")

    conf_builder = lambda ep: conf_for_endpoint(reg, ep)  # noqa: E731
    if args.dry_run:
        for i, cand in enumerate(candidates[: args.max_attempts], 1):
            print(f"  {i}. {cand.endpoint:<24} score={cand.score:7.1f}  {cand.reason}")
        print("\n(dry-run: no tunnel brought up)")
        return 0

    backend = WgQuickBackend() if args.backend == "wg-quick" else ManualBackend()
    loop = VerifyLoop(store, backend, conf_builder, max_attempts=args.max_attempts)
    result = loop.run(country, candidates)

    for att in result.attempts:
        detail = att.note
        if att.trace:
            detail = f"colo={att.trace.colo} loc={att.trace.loc} warp={'on' if att.trace.warp else 'off'}"
        mark = "✔" if att.ok else "✗"
        print(f"  {mark} {att.endpoint:<24} {detail}")

    if result.success:
        conf = conf_builder(result.endpoint)
        path = store.write_conf(conf)
        print(f"\n✔ CONNECTED through {result.endpoint}")
        print(f"  Egress: {result.trace.colo_info.label if result.trace and result.trace.colo_info else result.trace.colo}"
              f"  |  country={result.trace.loc}  |  warp=on")
        print(f"  Profile updated: {path}")
        print("  Activate with:   sudo wg-quick up " + str(path))
        return 0

    print(f"\n✗ Could not reach {country} in {len(result.attempts)} attempts.")
    print("  Tips: try `--rescan`, more `--max-attempts`, or another network vantage.")
    return 1


def cmd_export(args: argparse.Namespace) -> int:
    store = _store(args)
    reg = _load_reg_or_fail(store)
    endpoint = args.endpoint
    if not endpoint and args.country:
        selector = Selector(store)
        ranked = selector.rank(args.country.upper())
        endpoint = ranked[0].endpoint if ranked else DEFAULT_ENDPOINT
    profile = build_profile(reg, endpoint=endpoint)
    if args.format == "xray":
        text = profile.to_xray_json()
    elif args.format == "json":
        text = json.dumps(reg.to_dict(), indent=2)
    else:
        text = profile.to_conf(split_tunnel=args.split_tunnel)
    if args.output:
        Path(args.output).write_text(text)
        print(f"✔ Written to {args.output}")
    else:
        print(text)
    return 0


def cmd_status(args: argparse.Namespace) -> int:
    store = _store(args)
    reg = store.load_account()
    cache = store.load_cache()
    alive = sum(1 for e in cache.values() if e.alive)
    verified = sum(1 for e in cache.values() if e.loc)
    countries = sorted({e.loc.upper() for e in cache.values() if e.loc})
    print(f"DeCast One v{__version__} — {__codename__}")
    print(f"  Account   : {'registered ' + reg.device_id if reg else 'none'}")
    if reg:
        print(f"  Type      : {reg.account.account_type}" + ("  (WARP+)" if reg.account.warp_plus else ""))
    print(f"  Cache     : {len(cache)} endpoints, {alive} alive, {verified} verified")
    print(f"  Countries : {', '.join(countries) if countries else '-'}")
    return 0


def cmd_dashboard(args: argparse.Namespace) -> int:
    try:
        import uvicorn
    except ImportError:
        sys.exit("Dashboard needs the extra deps: pip install 'decastone[dashboard]'")
    from decastone.web.server import create_app

    print(f"• DeCast One lab dashboard → http://{args.host}:{args.port}")
    uvicorn.run(create_app(state_dir=args.state_dir), host=args.host, port=args.port, log_level="info")
    return 0


def cmd_version(_: argparse.Namespace) -> int:
    print(f"decastone {__version__} ({__codename__})")
    return 0


# -- parser -----------------------------------------------------------------


def build_parser() -> argparse.ArgumentParser:
    p = argparse.ArgumentParser(
        prog="decastone",
        description="DeCast One — country-selectable Cloudflare WARP/One VPN (Mualiy Labs V3)",
    )
    p.add_argument("--state-dir", default=None, help="state directory (default: ~/.decastone)")
    sub = p.add_subparsers(dest="command", required=True)

    sp = sub.add_parser("register", help="register a new WARP device and write a WireGuard profile")
    sp.add_argument("--license", default=None, help="optional WARP+ license key")
    sp.add_argument("--model", default="PC")
    sp.set_defaults(func=cmd_register)

    sp = sub.add_parser("account", help="show account info")
    sp.set_defaults(func=cmd_account)

    sp = sub.add_parser("license", help="attach a WARP+ license key")
    sp.add_argument("license_key")
    sp.set_defaults(func=cmd_license)

    sp = sub.add_parser("scan", help="probe WARP anycast endpoints (WireGuard handshake)")
    sp.add_argument("--smart", action="store_true", help="cheap sweep: a few IPs per /24 on common ports")
    sp.add_argument("--count", type=int, default=0, help="random sample size (full pool otherwise)")
    sp.add_argument("--seed", type=int, default=None)
    sp.add_argument("--per-prefix", type=int, default=8, help="IPs per /24 in --smart mode")
    sp.add_argument("--ports", type=int, nargs="*", default=None)
    sp.add_argument("--v6", action="store_true", help="include IPv6 endpoint pools")
    sp.add_argument("--experimental", action="store_true", help="include experimental/Lumen prefixes")
    sp.add_argument("--timeout", type=float, default=2.0)
    sp.add_argument("--retries", type=int, default=1)
    sp.add_argument("--concurrency", type=int, default=64)
    sp.add_argument("--top", type=int, default=25, help="rows to display")
    sp.set_defaults(func=cmd_scan)

    sp = sub.add_parser("countries", help="list verified countries in the endpoint cache")
    sp.set_defaults(func=cmd_countries)

    sp = sub.add_parser("connect", help="select an endpoint for a country and verify the egress")
    sp.add_argument("--country", required=True, help="ISO country code, e.g. DE, NL, TR, US")
    sp.add_argument("--rescan", action="store_true", help="run a fresh endpoint sweep first")
    sp.add_argument("--per-prefix", type=int, default=8)
    sp.add_argument("--timeout", type=float, default=2.0)
    sp.add_argument("--retries", type=int, default=1)
    sp.add_argument("--max-attempts", type=int, default=8)
    sp.add_argument("--dry-run", action="store_true", help="only print the ranked candidates")
    sp.add_argument("--backend", choices=["wg-quick", "manual"], default="wg-quick")
    sp.set_defaults(func=cmd_connect)

    sp = sub.add_parser("export", help="export a WireGuard/Xray profile")
    sp.add_argument("--country", default=None, help="pick endpoint for this country from cache")
    sp.add_argument("--endpoint", default=None, help="explicit ip:port override")
    sp.add_argument("--format", choices=["wg", "xray", "json"], default="wg")
    sp.add_argument("--split-tunnel", default=None, help="custom AllowedIPs")
    sp.add_argument("--output", "-o", default=None)
    sp.set_defaults(func=cmd_export)

    sp = sub.add_parser("status", help="local state summary")
    sp.set_defaults(func=cmd_status)

    sp = sub.add_parser("dashboard", help="run the Mualiy Labs web dashboard")
    sp.add_argument("--host", default="0.0.0.0")
    sp.add_argument("--port", type=int, default=8787)
    sp.set_defaults(func=cmd_dashboard)

    sp = sub.add_parser("version", help="print version")
    sp.set_defaults(func=cmd_version)
    return p


def main(argv: list[str] | None = None) -> int:
    args = build_parser().parse_args(argv)
    return args.func(args)


if __name__ == "__main__":
    raise SystemExit(main())
