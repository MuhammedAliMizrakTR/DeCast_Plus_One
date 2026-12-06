# DeCast One — Mimari

> Mualiy Labs V3 · Ülke seçimli Cloudflare WARP/One VPN

## Modül Haritası

```
decastone/
├── warp/                  # Kontrol düzlemi (HTTPS API)
│   ├── crypto.py          #   X25519 anahtar çifti, TAI64N, RFC3339 zaman
│   ├── api.py             #   Kayıt / hesap / lisans istemcisi (v0a5641)
│   └── models.py          #   Registration, WarpAccount, Peer, Config
├── net/                   # Veri düzlemi keşfi (UDP)
│   ├── endpoints.py       #   Anycast envanteri: prefix × port aday üretimi
│   ├── handshake.py       #   WireGuard Handshake Initiation üretici (148B probe)
│   ├── scanner.py         #   Asenkron UDP tarayıcı (RTT, canlılık, retry)
│   └── colo.py            #   Colo→ülke tablosu + /cdn-cgi/trace çözümleyici
├── wg/
│   └── config.py          #   wg-quick conf + Xray outbound (reserved dahil)
├── engine/
│   ├── store.py           #   ~/.decastone: account.json + endpoint_cache.json
│   └── selector.py        #   Ülke sıralaması + doğrulama döngüsü + backend'ler
├── web/
│   ├── server.py          #   FastAPI laboratuvar paneli (/api/*)
│   ├── demo.py            #   Demo veri seti (sandbox/çevrimdışı mod)
│   └── static/index.html  #   Konsol arayüzü
└── cli.py                 # decastone register|scan|connect|export|…
```

## Veri Akışı

```
register ──► account.json ──► build_profile() ──► decastone.conf
                                     ▲
scan ──► ProbeResult[] ──► endpoint_cache.json
                                     │
connect --country CC ──► Selector.rank(CC) ──► VerifyLoop
                                                │  (backend: wg-quick | manual | mock)
                                                ▼
                                    /cdn-cgi/trace → loc==CC ?
                                       │evet        │hayır
                                       ▼            ▼
                                  conf yaz      cache'e öğren, sonraki aday
```

## Tasarım Kararları

| Karar | Gerekçe |
|---|---|
| Stateles handshake probe | 148B tek paketle uç tespiti; oturum kurmaya gerek yok, tarama ucuz |
| `DatagramProbe` protokolü | UDP taşıması değiştirilebilir (testler sahte taşıma kullanır) |
| `TunnelBackend` protokolü | Tünel kontrolü sisteme özel (wg-quick); çekirdek mantıktan ayrık |
| Öğrenen önbellek | Her doğrulama gözlemi (endpoint→loc/colo) kalıcı; seçim zamanla hızlanır |
| Doğrulama şart | `warp=on` + `loc=CC` kanıtı olmadan "bağlandım" denmez |
| Demo modu | Ağ erişimi olmayan ortamlarda bile tüm pipeline UI ile gösterilebilir |

## Uzantı Noktaları

1. **Yeni taşıma (MASQUE):** `warp/api.py` `tunnel_type="masque"` +
   P-256 anahtar üretimi; `net/` yerine `masque/` modülü.
2. **Yeni backend:** `TunnelBackend` implemente et (ör. Windows
   `wireguard.exe`, Android VpnService JNI köprüsü).
3. **Çok-vantage harita:** `endpoint_cache.json` şeması paylaşılabilir;
   farklı ağlardan derlenen haritalar birleştirilebilir.

## Durum Dizini

```
~/.decastone/
├── account.json          # cihaz kimliği (private key! — 0600)
├── endpoint_cache.json   # endpoint → {alive, rtt, colo, loc, warp_on, ts}
└── decastone.conf        # aktif wg-quick profili
```
