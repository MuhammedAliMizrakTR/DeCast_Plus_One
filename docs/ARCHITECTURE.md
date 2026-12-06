# DeCast One — Mimari

> Mualiy Labs V3 · Ülke seçimli Cloudflare WARP/One VPN · Android 2.2

## Android 2.2 — dört adımlı çıkış merdiveni

```
              ┌─ (1) UrbanVPN LinkX ── WireGuard/UDP ──► WARP (iç içe UDP) ─┐
seçilen ülke ─┼─ (2) UrbanVPN HTTPS  ── CONNECT/TLS443 ──► WARP MASQUE ────┤──► internet
              ├─ (3) doğrudan WARP WireGuard (engage anycast) ─────────────────┤
              └─ (4) doğrudan WARP MASQUE (TCP 443) ────────────────────────┘
                         her başarı /cdn-cgi/trace: loc + warp=on ile kanıtlanır
```

- **(1)** `UrbanApi` anonim kayıt + `accs` token + `/api/wg/peers/register` ile
  ücretsiz peer alır. `UrbanWgTunnel` Noise_IKpsk2 el sıkışmasını yapar;
  WARP datagramları `Ipv4Udp` ile sarılıp Urban oturumuyla şifrelenir. Dönüşte
  iç IPv4/UDP ayrıştırılır ve `Engine`'e verilir (`UrbanInnerTransport`).
- **(2)** DPI/linkX arızasında `UrbanHop` HTTP CONNECT (gerekiyorsa proxy'ye TLS)
  açar; `MasqueClient` TLS 443 üzerinden CONNECT-IP konuşur. H2 katmanı
  SETTINGS/WINDOW_UPDATE akış kontrolünü uygular.
- **(3–4)** Zincir kurulamazsa doğrudan WARP. Hedef **tek** anycast adıdır:
  `WarpTarget` → `engage.cloudflareclient.com` (UDP 2408, TCP 443). 2.2'de
  önek taraması, `Selector` sıralaması ve uç öğrenme kaldırıldı; DNS TUN
  kurulmadan çözülür, en fazla iki adres denenir.
- `LarpVpnService` her turda TUN/tunnel'ları sıfırlar, tek `connectJob` tutar,
  canlı metrik/log yayınlar ve `stopService` ile çökmeden kapanır.
- `VpnController` UI sözleşmesidir: durum, taşıma, hop'lar, bayt/hız, log.
- UI tek bir bileşen sözlüğü kullanır (`ui/expressive`); tema katmanı
  LiquidGlass (varsayılan, cam paneller + aurora), Material 3 ve MiuiX
  paletlerini `LocalPalette`/`LocalGlass` üzerinden değiştirir.
- Üç sekme: Bağlantı, Ülkeler, Ayarlar. Ağ/teşhis ekranı 2.2'de kaldırıldı.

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
