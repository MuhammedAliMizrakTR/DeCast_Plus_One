# DeCast One — Android 🤖

**Material 3 Expressive**, iki katmanlı (UrbanVPN → WARP) ülke seçimli VPN.
Paket: `com.plus.mualiy.larp.one` · minSdk 24 · targetSdk 37 · **v2.1.0 (21000)**

---

## 2.1 mimarisi — “WireGuard önce, DPI’da HTTPS”

Seçilen ülke için sırayla denenir; **ilk doğrulanan** kazanır:

```
1) cihaz ─▶ UrbanVPN LinkX (WireGuard, UDP) ─▶ WARP WireGuard (iç içe) ─▶ internet
2) cihaz ─▶ UrbanVPN HTTP CONNECT / TLS 443 ─▶ WARP MASQUE (TCP 443) ─▶ internet
3) cihaz ─▶ WARP WireGuard (sıralı anycast uçları) ─▶ internet
4) cihaz ─▶ WARP MASQUE (TCP 443) ─▶ internet
```

| Adım | Ne yapar | Ne zaman |
|---|---|---|
| **1 — LinkX** | Anonim **ücretsiz UrbanVPN kaydı** → `/api/wg/peers/register` → gerçek Noise_IKpsk2 el sıkışması. WARP’ın WireGuard datagramları Urban tünelinin *içinde* IPv4/UDP olarak taşınır; Cloudflare çıkışı UrbanVPN IP’sidir. | ülke seçili + `auto`/`urban` |
| **2 — HTTPS** | UrbanVPN HTTP CONNECT proxy (gerekirse proxy’ye **TLS 443**), içinden Cloudflare **MASQUE CONNECT-IP** (HTTP/2 + TLS 443). DPI için uçtan uca HTTPS görünümü. | LinkX 503/timeout/UDP engelli |
| **3 — WG** | Doğrudan WARP WireGuard; rank → verify → learn. | zincir kurulamadı |
| **4 — MASQUE** | Doğrudan MASQUE TCP 443. | son çare |

Her başarı **`/cdn-cgi/trace`** ile kanıtlanır: `loc=<ülke>` + `warp=on`.
Kanıt yoksa “bağlandı” denmez; gözlem önbelleğe yazılır (öğrenme).

> **Gizlilik:** UrbanVPN altyapısı trafik/istatistik verisi toplayabilir (vendor
> politikası). WARP katmanı içeriği şifreler. Uygulama içinde ve mağaza
> metninde bu not korunur.

## Neden iç içe WireGuard?

İki katman da UDP olduğu için TCP/IP yığını gerekmez: WARP’ın WireGuard paketi
20B IPv4 + 8B UDP başlığıyla sarılır, Urban oturumuyla şifrelenir ve Urban
edge’ine gönderilir. Dönüşte iç IPv4/UDP ayrıştırılıp WARP motoruna verilir.
Böylece **yeni IP üzerinden WARP** gerçekten mümkün olur (`core/urban/UrbanWgTunnel.kt`,
`core/urban/Ipv4Udp.kt`, `core/net/PacketTransport.kt`).

## 2.1’de düzeltilenler

- **Bağlantıyı kes çökmesi**: `startService(DISCONNECT)` / 5 s kuralı yerine
  `stopService`; foreground bildirimi `specialUse` tipiyle.
- **Yanlış IP doğrulaması**: trace probu artık tünel içinden gider
  (`http.keepAlive=false`, `Connection: close`).
- **MASQUE kopmaları**: HTTP/2 gönderim penceresi (SETTINGS/WINDOW_UPDATE)
  uygulandı; `capsule-protocol: ?1` eklendi.
- **Çift TUN / yarım soket sızıntıları**, yeniden bağlanma yarışları, tekrar
  kullanılan Urban token’ları (oturum önbelleği + saat kayması düzeltmesi).
- **Yeni anahtar**: WARP X25519 kimliğini döndürme (Ayarlar → Yeni anahtar) ve
  sabit sürüm imza anahtarı (aşağıya bakın).

## Arayüz (Material 3 Expressive)

Tek kahraman kontrol (orb), canlı hız grafiği, rota zinciri, ülke arama,
favoriler, son çıkışlar, otomatik yeniden bağlanma, tema seçimi, teşhis
kayıtları (kopyalanabilir), yeni adaptif + monokrom simge.
Tasarım sistemi: `ui/expressive/Expressive.kt`, palet: `ui/theme/Theme.kt`.

## Mimari

```
app/src/main/java/com/plus/mualiy/larp/one/
├── core/
│   ├── crypto/Crypto.kt          # X25519, ChaCha20-Poly1305, BLAKE2s, HKDF, TAI64N
│   ├── wireguard/Handshake.kt    # Noise_IKpsk2 (initiation/response/psk/transport)
│   ├── wireguard/Engine.kt       # WARP motoru; taşıma takılabilir (PacketTransport)
│   ├── net/PacketTransport.kt    # doğrudan UDP  ·  Urban iç tünel adaptörü
│   ├── urban/UrbanApi.kt         # anonim kayıt, token’lar, LinkX peer exchange
│   ├── urban/UrbanWgTunnel.kt    # Urban WireGuard + iç IPv4/UDP taşıma
│   ├── urban/UrbanHop.kt         # HTTP CONNECT (düz / TLS) — DPI yolu
│   ├── urban/Ipv4Udp.kt          # IPv4+UDP çerçeveleme (checksum dahil)
│   ├── masque/                   # CONNECT-IP, H2 (akış kontrolü), HPACK, capsules
│   ├── warp/WarpApi.kt           # WARP kayıt API’si (v0a5641)
│   ├── net/…                     # Endpoints, scanner, Selector, ColoDb, ülke listesi
│   └── store/AccountStore.kt     # kimlik, önbellek, ayarlar, favoriler
├── vpn/LarpVpnService.kt         # 4 adımlı strateji, izleme, bildirim, teardown
├── vpn/VpnController.kt          # StateFlow: durum + canlı metrik + log
└── ui/                           # Expressive arayüz (Bağlantı/Ülkeler/Ağ/Ayarlar)
```

## Derleme

```bash
cd android
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

Gereksinimler: JDK 21, Android SDK (compileSdk 37.1; AGP 9.5.2 + Gradle 9.6.0).
NDK gerekmez. Simge üretimi: `python tools/gen_icon.py` (Pillow).

## 2.1 Release runbook

CI (`.github/workflows/android-ci.yml`) main’e push veya manuel dispatch’te:

1. birim testleri (protokol vektörleri, loopback, Urban ayrıştırıcıları),
2. imzalı release APK (`DeCastOne-2.1.0-release.apk`),
3. `apksigner verify` + `aapt2 dump badging` sürüm kontrolü,
4. GitHub Release **`android-v2.1.0`** (APK asset).

### İmza anahtarı

Önceki sürümler her CI çalışmasında **geçici** anahtar üretiyordu; bu yüzden
yeni APK eskisinin üzerine kurulamıyordu. 2.1’den itibaren:

- `android/keystore/decastone-release.p12` — topluluk/sideload anahtarı
  (alias `decastone`, parola `decastone2026`). Depoda açık olduğu için
  **Play Store’a uygun değildir**; yalnızca GitHub Releases dağıtımı içindir.
- `secrets.KEYSTORE_BASE64` tanımlıysa CI onu tercih eder (gerçek üretim anahtarı).

## Yasal not

Resmi olmayan bir istemcidir; UrbanVPN ve Cloudflare hizmet şartları geçerlidir.
İnternet özgürlüğü araştırması içindir.
