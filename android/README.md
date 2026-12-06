# DeCast One — Android 🤖

**LiquidGlass** (varsayılan) · Material 3 · MiuiX temaları; iki katmanlı
(UrbanVPN → WARP) ülke seçimli VPN.
Paket: `com.plus.mualiy.larp.one` · minSdk 24 · targetSdk 37 · **v2.2.1 (22001)**

---

## 2.2 mimarisi — “UrbanVPN bağlan, WARP’a doğrudan geç”

Seçilen ülke için sırayla denenir; **ilk doğrulanan** kazanır:

```
1) cihaz ─▶ UrbanVPN LinkX (WireGuard, UDP) ─▶ WARP WireGuard (iç içe) ─▶ internet
2) cihaz ─▶ UrbanVPN HTTP CONNECT / TLS 443 ─▶ WARP MASQUE (TCP 443) ─▶ internet
3) cihaz ─▶ WARP WireGuard ─▶ engage.cloudflareclient.com:2408/udp
4) cihaz ─▶ WARP MASQUE  ─▶ engage.cloudflareclient.com:443/tcp
```

| Adım | Ne yapar | Ne zaman |
|---|---|---|
| **1 — LinkX** | Anonim **ücretsiz UrbanVPN kaydı** → `/api/wg/peers/register` → gerçek Noise_IKpsk2 el sıkışması. WARP’ın WireGuard datagramları Urban tünelinin *içinde* IPv4/UDP olarak taşınır; Cloudflare çıkışı UrbanVPN IP’sidir. | ülke seçili + `auto`/`urban` |
| **2 — HTTPS** | UrbanVPN HTTP CONNECT proxy (gerekirse proxy’ye **TLS 443**), içinden Cloudflare **MASQUE CONNECT-IP** (HTTP/2 + TLS 443). DPI için uçtan uca HTTPS görünümü. | LinkX 503/timeout/UDP engelli |
| **3 — WG** | Doğrudan WARP WireGuard, Public anycast adı. | zincir kurulamadı |
| **4 — MASQUE** | Doğrudan MASQUE TCP 443. | son çare |

Her başarı **`/cdn-cgi/trace`** ile kanıtlanır: `loc=<ülke>` + `warp=on`. Kanıt
yoksa “bağlandı” denmez.

> **2.2’nin farkı — uç nokta aramak yok.** Eski sürümler `162.159.192/193/195.*`
> öneklerini tarayıp “en iyi” IP’yi seçiyordu; bu hem saniyeler kaybettiriyor
> hem de el sıkışmayı yanıtlamayan hostlara bağlanmaya çalışıyordu. Artık tek
> hedef var: **`engage.cloudflareclient.com`** (Cloudflare’in public anycast
> adı). UrbanVPN çıkışı Almanya ise oturum en yakın Alman kenarında sonlanır.
> Kod: `core/net/WarpTarget.kt` — DNS çözümü TUN kurulmadan önce yapılır,
> en fazla iki adres denenir; DNS çalışmazsa belgelenmiş anycast IPv4’e düşer.

> **Gizlilik:** UrbanVPN altyapısı trafik/istatistik verisi toplayabilir (vendor
> politikası). WARP katmanı içeriği şifreler. Uygulama içinde ve mağaza
> metninde bu not korunur.

## Neden iç içe WireGuard?

İki katman da UDP olduğu için TCP/IP yığını gerekmez: WARP’ın WireGuard paketi
20B IPv4 + 8B UDP başlığıyla sarılır, Urban oturumuyla şifrelenir ve Urban
edge’ine gönderilir. Dönüşte iç IPv4/UDP ayrıştırılıp WARP motoruna verilir.
Böylece **yeni IP üzerinden WARP** gerçekten mümkün olur (`core/urban/UrbanWgTunnel.kt`,
`core/urban/Ipv4Udp.kt`, `core/net/PacketTransport.kt`).

## Sürüm geçmişindeki düzeltmeler

- **Bağlantıyı kes çökmesi**: `startService(DISCONNECT)` / 5 s kuralı yerine
  `stopService`; foreground bildirimi `specialUse` tipiyle.
- **Yanlış IP doğrulaması**: trace probu artık tünel içinden gider
  (`http.keepAlive=false`, `Connection: close`).
- **MASQUE kopmaları**: HTTP/2 gönderim penceresi (SETTINGS/WINDOW_UPDATE)
  uygulandı; `capsule-protocol: ?1` eklendi.
- **Büyük yazı / küçük ekran taşmaları**: canlı trafik bölümü tam genişlik hız
  çizgilerine ve `FlowRow` rota zincirine geçti; hiçbir etiket sabit genişlikte
  kırpılmıyor.
- **Yeni anahtar**: WARP X25519 kimliğini döndürme (Ayarlar → Yeni anahtar) ve
  sabit sürüm imza anahtarı (aşağıya bakın).

## Arayüz

Üç sayfa: **Bağlantı · Ülkeler · Ayarlar** (eski “Ağ/teşhis” sayfası kaldırıldı).

- **LiquidGlass**: hareketli aurora zemini, buzlu cam kartlar, ince specular
  kenarlar. Backdrop-blur API’si (yalnız API 31+) kullanılmaz; yarı saydam
  beyaz katmanlar + gradyan parlama ile aynı etki API 24’te de görünür.
- **Material 3**: 2.x’in mint “ink” paleti.
- **MiuiX**: HyperOS hissi — beyaz kartlar, büyük köşeler, kobalt vurgu.
- Tema modu **ikonlarla**: telefon (sistem), güneş (açık), ay (koyu).
- Strateji, KeepAlive ve DNS **dropdown**; KeepAlive/DNS’te “Özel…” ile
  kullanıcı girişi, stratejide yalnız sabit seçenekler.
- Başlıktaki logo doğrudan `@mipmap/ic_launcher`’dır; simge ile birebir aynıdır.

Tasarım sistemi: `ui/expressive/Expressive.kt`, palet/tema: `ui/theme/Theme.kt`.

## Mimari

```
app/src/main/java/com/plus/mualiy/larp/one/
├── core/
│   ├── crypto/Crypto.kt          # X25519, ChaCha20-Poly1305, BLAKE2s, HKDF, TAI64N
│   ├── wireguard/Handshake.kt    # Noise_IKpsk2 (initiation/response/psk/transport)
│   ├── wireguard/Engine.kt       # WARP motoru; taşıma takılabilir (PacketTransport)
│   ├── net/PacketTransport.kt    # doğrudan UDP  ·  Urban iç tünel adaptörü
│   ├── net/WarpTarget.kt         # tek anycast hedef: engage.cloudflareclient.com
│   ├── urban/UrbanApi.kt         # anonim kayıt, token’lar, LinkX peer exchange
│   ├── urban/UrbanWgTunnel.kt    # Urban WireGuard + iç IPv4/UDP taşıma
│   ├── urban/UrbanHop.kt         # HTTP CONNECT (düz / TLS) — DPI yolu
│   ├── urban/Ipv4Udp.kt          # IPv4+UDP çerçeveleme (checksum dahil)
│   ├── masque/                   # CONNECT-IP, H2 (akış kontrolü), HPACK, capsules
│   ├── warp/WarpApi.kt           # WARP kayıt API’si (v0a5641)
│   ├── net/{ColoDb,UrbanCountries}# ülke adı/bayrak, 80 ülke listesi
│   └── store/AccountStore.kt     # kimlik, ayarlar, favoriler, son çıkışlar
├── vpn/LarpVpnService.kt         # 4 adımlı strateji, izleme, bildirim, teardown
├── vpn/VpnController.kt          # StateFlow: durum + canlı metrik + log
└── ui/                           # LiquidGlass / M3 / MiuiX · 3 sekme
```

## Derleme

```bash
cd android
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

Gereksinimler: JDK 21, Android SDK (compileSdk 37.1; AGP 9.5.2 + Gradle 9.6.0).
NDK gerekmez. Simge üretimi: `python tools/gen_icon.py` (Pillow; 4× supersample).

## 2.2 Release runbook

CI (`.github/workflows/android-ci.yml`) main’e push veya manuel dispatch’te:

1. birim testleri (protokol vektörleri, loopback, Urban ayrıştırıcıları,
   IPv4/UDP çerçeveleme),
2. sürümü Gradle’dan okur (`versionName` → APK adı ve release etiketi),
3. imzalı release APK (`DeCastOne-2.2.1-release.apk`),
4. `apksigner verify` + `aapt2 dump badging` sürüm kontrolü,
5. GitHub Release **`android-v2.2.1`** (APK asset).

### İmza anahtarı

- `android/keystore/decastone-release.p12` — topluluk/sideload anahtarı
  (alias `decastone`, parola `decastone2026`). Depoda açık olduğu için
  **Play Store’a uygun değildir**; yalnızca GitHub Releases dağıtımı içindir.
- `secrets.KEYSTORE_BASE64` tanımlıysa CI onu tercih eder (gerçek üretim anahtarı).

## Yasal not

Resmi olmayan bir istemcidir; UrbanVPN ve Cloudflare hizmet şartları geçerlidir.
İnternet özgürlüğü araştırması içindir.
