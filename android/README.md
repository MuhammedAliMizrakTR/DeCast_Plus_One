# DeCast One — Android 🤖

**Material 3 Expressive** tasarımlı, ülke seçimli, tam VPN servisli Cloudflare
WARP/One istemcisi. Paket: `com.plus.mualiy.larp.one` · minSdk 24 · targetSdk 37 · v2.0.0

## 2.0 mimarisi — UrbanVPN → WARP zinciri

2.0'da çıkış ülkesi **çift-hop zincir** ile garantilenir:

```
cihaz ──▶ [ UrbanVPN <ülke> ] ──▶ [ WARP (MASQUE TCP 443) ] ──▶ internet
```

1. **Hop 1 — UrbanVPN**: seçilen ülkenin UrbanVPN HTTP CONNECT proxy'si
   (`core/urban/UrbanApi.kt` + `UrbanHop.kt`; protokol vendor'ın tarayıcı
   uzantısından tersine mühendislikle çıkarılmıştır — anonim kayıt → accs
   token → sunucu listesi → accs-proxy token → CONNECT + Basic auth).
2. **Hop 2 — WARP**: Cloudflare CONNECT-IP (MASQUE) oturumu hop-1 tüneli
   üzerinden TLS ile konuşur; WARP, UrbanVPN çıkışını gördüğü için aynı
   ülkede sonlanır.
3. **Doğrulama**: `/cdn-cgi/trace` ile `loc=` + `warp=on` zincir üzerinden
   kontrol edilir.

Ülke listesi **80 ile sabittir** (`core/net/UrbanCountries.kt` — UrbanVPN'in
yayınlanmış konum listesinden). Dinamik başarı modu: zincir başarısızsa
doğrudan MASQUE, sonra WireGuard denenir; turlar arası backoff vardır.

> **Gizlilik notu**: UrbanVPN altyapısı trafik/istatistik verisi toplayabilir
> (vendor gizlilik politikası geçerlidir). WARP katmanı içeriği şifreler.

## Özellikler

| | |
|---|---|
| 🧊 **Liquid Glass UI** | Jetpack Compose — gerçek arka plan blur'u (API 31+), cam paneller, süzülen gradyan küreler, nabız halkası |
| 🎯 **Ülke seçimi** | Rank → Verify → Learn döngüsü: `cdn-cgi/trace` ile `loc=XX` doğrulanana kadar dener |
| 🔐 **Tam VPN servisi** | `VpnService` + kullanıcı uzayı WireGuard motoru (Noise_IKpsk2), tam tünel, korumalı UDP soketi |
| 📡 **Uç tarama** | 148B handshake probu ile asenkron UDP taraması (6×/24 + 54 port) |
| 🔑 **WARP hesabı** | Otomatik kayıt, WARP+ lisans desteği |
| 🗺️ **Colo veritabanı** | ~150 colo → şehir/ülke, emoji bayraklar |

## Mimari

```
app/src/main/java/com/plus/mualiy/larp/one/
├── core/
│   ├── crypto/Crypto.kt        # X25519, ChaCha20-Poly1305, BLAKE2s, HKDF, TAI64N (BouncyCastle)
│   ├── wireguard/Handshake.kt  # Noise_IKpsk2: initiation/response/psk/transport/replay
│   ├── wireguard/Engine.kt     # TUN+UDP pompaları, keepalive, rekey, timer'lar
│   ├── warp/WarpApi.kt         # Kayıt API'si (v0a5641) — sıfır bağımlılık (HttpURLConnection)
│   ├── net/Endpoints.kt        # Anycast envanteri (prefix × port)
│   ├── net/EndpointScanner.kt  # Stateless UDP probe taraması
│   ├── net/ColoDb.kt           # Colo→ülke + trace çözümleyici
│   ├── net/Selector.kt         # Rank → Verify → Learn
│   └── store/AccountStore.kt   # account.json + endpoint_cache.json + ayarlar
├── vpn/LarpVpnService.kt       # VpnService: TUN kur, motor çalıştır, egress doğrula
├── vpn/VpnController.kt        # StateFlow UI ↔ servis köprüsü
└── ui/                         # Liquid Glass Compose arayüzü
    ├── glass/Glass.kt          # GlassPanel, GlassRing, LiquidBackground
    └── screens/                # Home / Countries / Endpoints / Settings
```

## Protokol sadakati — çapraz doğrulama

Kotlin `Handshake.kt`, Python referansı (`decastone/net/handshake.py`) ile
**bayt-bayt aynı** paketleri üretir. Kanıt zinciri:

1. `tools/gen_wg_vectors.py` → `tests/fixtures/wg_vectors.json` (deterministik altın vektörler)
2. Python: `tests/test_vectors.py` vektörleri yeniden üretip doğrular
3. Kotlin: `HandshakeVectorTest` aynı hex'leri yeniden üretip doğrular
4. Kotlin: `LoopbackSessionTest` tam el sıkışma + çift yönlü transport + replay koruması

WireGuard whitepaper'ı §5.4 ve wireguard-go `noise-protocol.go` birebir
takip edildi (psk adımı: `KDF3(ck, psk) → (ck, τ, k)`, `h ← HASH(h‖τ)`,
`Empty ← AEAD(k, 0, ε, h)`).

## Derleme

```bash
cd android
./gradlew :app:assembleDebug     # veya Android Studio ile aç
./gradlew :app:testDebugUnitTest # birim testleri (vektörler + loopback)
```

Gereksinimler: JDK 21, Android SDK (compileSdk 37.1; AGP 9.5.2 + Gradle 9.6.0), NDK gerekmez.

## 1.0 Release Runbook

Release süreci **CI tarafından otomatik** yürütülür (`.github/workflows/android-ci.yml`):

```bash
# 1. Sürüm sabit: versionName 1.0.0, versionCode 10000
# 2. CI (main'e push veya manuel dispatch):
#    - birim testleri (protokol vektörleri + loopback oturumu)
#    - ephemeral keystore ile imzalı release APK (DeCastOne-1.0.0-release.apk)
#    - apksigner verify (imza doğrulama)
#    - GitHub Release "android-v1.0.0" → APK asset olarak yüklenir
# 3. Manuel (yalnızca yerel derleme/Play için):
./gradlew :app:bundleRelease :app:assembleRelease   # KEYSTORE_FILE ortam değişkeni ile imzalı
# 4. Fastlane metadata hazır: fastlane/metadata/android/en-US/
```

Release APK: <https://github.com/MuhammedAliMizrakTR/DeCast_Plus_One/releases/tag/android-v1.0.0>

## Yasal not

Resmi olmayan bir WARP istemcisidir; kullanım Cloudflare Hizmet Şartları'na
tabi olabilir. Proje internet özgürlüğü araştırması içindir.
