# DeCast One — AI Collaboration Brief (Google AI Studio)

> Bu belge **Google AI Studio** incelemecisi için hazırlanmış ortak brifingdir.
> Kural: her PR, **3 taraflı onay** (Arena Agent + Google AI Studio + Proje
> sahibi) olmadan açılmaz/merge edilmez — bkz. `GOVERNANCE.md`.

## Proje ne?

Ülke seçilebilir Cloudflare WARP/One VPN ("Making a functional multi country
Warp VPN together!!"). Android uygulaması (`com.plus.mualiy.larp.one`,
minSdk 24 / targetSdk 37) + Python referans/araç takımı.

**2.0 mimarisi — çift-hop zincir:**

```
cihaz ──▶ [ UrbanVPN <ülke> ] ──▶ [ WARP (MASQUE TCP 443) ] ──▶ internet
```

- Hop 1: UrbanVPN HTTP CONNECT proxy (vendor uzantısından tersine mühendislikle
  çıkarılmış protokol: anonim kayıt → `accs` → sunucu listesi → `accs-proxy`
  token → CONNECT + Basic auth). `core/urban/`
- Hop 2: WARP MASQUE CONNECT-IP (RFC 9484) — minimal HTTP/2 + HPACK +
  capsule protokolü. `core/masque/`
- Yedek yollar: doğrudan WARP MASQUE, WireGuard (Noise_IKpsk2, kullanıcı
  uzayı motoru) + anycast endpoint tarama. `core/wireguard/`, `core/net/`
- Doğrulama: `/cdn-cgi/trace` (`loc=`, `warp=on`) zincir üzerinden.

## Depo haritası

| Alan | İçerik |
|---|---|
| `decastone/`, `tests/` | Python referans: WG handshake, WARP API, endpoint/colo seçici (66 test) |
| `android/app/src/main/java/.../core/crypto` | X25519, BLAKE2s, ChaCha20-Poly1305 (BouncyCastle) |
| `.../core/wireguard` | Noise_IKpsk2 handshake + transport motoru (RFC 7539 AEAD) |
| `.../core/warp` | WARP registration API istemcisi |
| `.../core/net` | Anycast envanteri, tarayıcı, seçici, ColoDb, **UrbanCountries (80 sabit)** |
| `.../core/urban` | UrbanVPN API + hop-1 CONNECT |
| `.../core/masque` | HTTP/2 + HPACK + capsule + CONNECT-IP istemcisi |
| `.../vpn` | LarpVpnService (dinamik başarı modu), VpnController |
| `.../ui` | Material 3 Expressive arayüz (Theme, Expressive bileşenleri, 4 ekran) |
| `.github/workflows` | android-ci (test+imzalı APK+release), pr-guard (3 onay) |

## Bilinen sorunlar (cihaz testleri — 2026-12-06)

1. **Bağlantı kararsız**: cihazda "Could not reach DE in 8 attempts" hatası
   görüldü (1.0). Kök nedenler: (a) WG handshake yanıtları ağ/DPI koşullarında
   gelmeyebiliyor, (b) trace doğrulama yarışları, (c) UDP engelleme.
   → 1.1'de dinamik başarı modu + MASQUE fallback eklendi; sorun devam ediyorsa
   öncelikli inceleme konusudur.
2. **MASQUE canlı auth**: WARP MASQUE uç noktası, registration token'ının
   CONNECT-IP için yeterli olup olmadığı cihazda doğrulanmalı (401/403 görülürse
   alternatif auth akışı araştırılmalı).
3. **UrbanVPN API kararlılığı**: uçlar/alan adları vendor tarafından
   değiştirilebilir; hata mesajları zincir fallback'ini tetikler.
4. **MTU 1280 sabit** — performans/fragmentasyon dengesi gözlemlenmeli.

## İnceleme protokolü (Google AI Studio)

**Kanal (karar 2026-12-06): ortak GitHub hesabından PR yorumu.**

1. İnceleme paketi: bu dosya + PR değişiklik listesi (`git diff main...PR`).
2. Odak: (a) protokol doğruluğu (WG/MASQUE/HPACK), (b) zincir orkestrasyonu,
   (c) hata yolları/fallback mantığı, (d) gizlilik (UrbanVPN veri toplama riski).
3. Sonuç formatı — PR'a yorum olarak:
   - Onay: `LGTM — approval:ai-studio`
   - Değişiklik isteği: `CHANGES REQUESTED — <maddeler>`
4. Arena yorumu `gh pr view` ile doğrular ve `approval:ai-studio` etiketini ekler.
   (Yedek: Google Drive doküman yorumu — bu belge Drive'da da paylaşımlıdır.)

## Sürüm geçmişi

`1.0.0` (prerelease) → `1.1.0` (hotfix: MIUI→dinamik mod, MASQUE) →
`2.0.0` (UrbanVPN zinciri, Material 3 Expressive, 80 ülke).
