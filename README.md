# DeCast One 🌍

**Mualiy Labs V3** — Reverse-engineered Cloudflare WARP/One anycast →
**country-selectable VPN**. Cloudflare WARP'ı çöz, ülkeni seç, kanıtla.

> *"Lets f\*ck Cloudflare One Anycast together!! Making a functional multi
> country Warp VPN together!!"*

[![tests](https://img.shields.io/badge/tests-64%20passed-brightgreen)](tests/)
[![python](https://img.shields.io/badge/python-3.10%2B-blue)](https://python.org)
[![license](https://img.shields.io/badge/license-Apache%202.0-orange)](LICENSE)

---

## 🇹🇷 Türkçe — Bu Nedir?

Cloudflare WARP (Cloudflare One), trafiğinizi en yakın Cloudflare colo'sundan
çıkaran ücretsiz bir VPN'dir. Ancak resmi istemcide **ülke seçimi yoktur** —
çıkış noktası BGP ile belirlenir. DeCast One bu engeli şu yolla aşar:

1. **Tersine mühendislik:** WARP kayıt API'si (`api.cloudflareclient.com`) ve
   WireGuard veri düzlemi (Noise-IKpsk2 el sıkışması, anycast prefix/port
   envanteri) çözüldü → [docs/RE-ANALYSIS.md](docs/RE-ANALYSIS.md)
2. **Kontrol kolu:** Colo'yu doğrudan seçemezsiniz — ama `Endpoint = ip:port`
   satırını *siz* kontrol edersiniz ve **farklı prefixler farklı ülkelerdeki
   colo'lara gider** (saha haritalı: `162.159.192.*` → Stockholm,
   `162.159.195.*` → Moskova, aynı ISP!).
3. **Doğrulama döngüsü:** Her aday endpoint için tünel kurulur, Cloudflare'in
   kendi `cdn-cgi/trace` ucu `loc=<ÜLKE>` ve `warp=on` diyene kadar devam
   edilir. **Tahmin yok, kanıt var.** Her başarısız deneme öğrenilir.

```bash
pip install -e ".[dashboard,dev]"
decastone register                  # WARP hesabı + WireGuard profili
decastone scan --smart              # anycast uçlarını tara
decastone connect --country NL      # Hollanda çıkışı → doğrula → profili yaz
sudo wg-quick up ~/.decastone/decastone.conf
decastone dashboard                 # Mualiy Labs web konsolu
```

## 📱 Android Uygulaması — v2.3.0 (`com.plus.mualiy.larp.one`)

Tam donanımlı Android istemcisi: **LiquidGlass** (varsayılan) · Material 3 ·
MiuiX temaları, **tam VPN servisi** (VpnService + kullanıcı uzayı WireGuard
motoru) ve **iki katmanlı, kanıtlı ülke seçimi** — minSdk 24 / targetSdk 37.

```bash
cd android && ./gradlew :app:assembleDebug && ./gradlew :app:testDebugUnitTest
```

**2.2 — “UrbanVPN bağlan, WARP’a doğrudan geç”**

```
1) UrbanVPN LinkX (ücretsiz anonim kayıt → WireGuard) ─▶ WARP (iç içe) ─▶ internet
2) UrbanVPN HTTPS CONNECT (gerekirse TLS 443)         ─▶ WARP MASQUE  ─▶ internet
3) doğrudan WARP WireGuard   ──► engage.cloudflareclient.com:2408/udp
4) doğrudan WARP MASQUE      ──► engage.cloudflareclient.com:443/tcp
```

- 🧬 **LinkX**: UrbanVPN peer exchange tersine mühendisliği (`/api/wg/peers/register`),
  gerçek Noise_IKpsk2 el sıkışması, WARP datagramlarının tünel içinde taşınması
- 🎯 **Tek anycast hedef**: uç nokta taraması/önek listeleri yok. UrbanVPN çıkışı
  hangi ülkedeyse Cloudflare oturumu en yakın kenara yönlendirir (Almanya → DE edge).
- 🛡️ **DPI yedeği**: Urban proxy + Cloudflare MASQUE (CONNECT-IP, HTTP/2, TLS 443)
- ✅ Her rotada `cdn-cgi/trace` kanıtı (`loc=`, `warp=on`)
- 🧊 **LiquidGlass**: hareketli aurora zemini, buzlu cam kartlar, ince ışık kenarları;
  Material 3 ve MiuiX temaları da seçilebilir
- 🧭 **Üç sayfa**: Bağlantı · Ülkeler · Ayarlar. Canlı hız çizgileri ve sarmalanan
  rota zinciri küçük ekranlarda da taşmaz; strateji/KeepAlive/DNS dropdown.
- 🔐 Noise_IKpsk2 motoru — Python referansıyla **bayt-bayt altın vektörlerle** çapraz doğrulandı
- 🩹 2.2.1: açılış çökmesi (adaptive-icon decode) giderildi; başlık simgesi raster `ic_mark.png`
- 🩹 2.2.2: büyük yazı ölçeğinde responsive düzeltmeler, alt bar taşması, LinkX yanıt ayrıştırma, ülke doğrulama toleransı
- 📦 2.2 release runbook, sabit imza anahtarı + fastlane metadata: [android/README.md](android/README.md)

## 🇬🇧 English — What Is This?

Cloudflare WARP routes your traffic through the nearest Cloudflare edge (colo)
— but the official client has **no country selection**; BGP picks the exit. DeCast
One reverse-engineers both the WARP control plane (device registration API) and
the data plane (WireGuard-over-anycast) and turns the **only client-controlled
variable — the `Endpoint` line** — into a country selector, verified against
Cloudflare's own `/cdn-cgi/trace` (`loc=`, `colo=`, `warp=on`).

The full technical write-up (API schemas, handshake probe construction,
anycast prefix→colo field maps): **[docs/RE-ANALYSIS.md](docs/RE-ANALYSIS.md)**.
Architecture: **[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)**.

---

## ✨ Features

| | |
|---|---|
| 🧬 **UrbanVPN LinkX** | Ücretsiz anonim kayıt + WireGuard peer exchange; WARP aynı çıkış IP’sinden çıkar |
| 🛡️ **DPI fallback** | UrbanVPN HTTPS CONNECT (443/TLS) → WARP MASQUE (TCP 443) |
| 🔑 **Kayıt / Registration** | WARP cihaz kaydı (free + WARP+ lisans), `wgcf`-uyumlu kimlik |
| 📡 **Uç tarama / Scanning** | 148B WireGuard handshake probu ile asenkron UDP taraması (RTT, canlılık) |
| 🌐 **Anycast envanteri** | 6×v4 + 2×v6 prefix, 54 UDP port, deneysel Lumen blokları |
| 🎯 **Ülke seçimi** | Rank → Verify → Learn döngüsü; `loc=XX` doğrulanana kadar dener |
| 🗺️ **Colo veritabanı** | ~250 Cloudflare colo → şehir/ülke + trace çözümleyici |
| 📄 **Profil çıktısı** | wg-quick `.conf`, Xray outbound (`reserved` dahil), JSON |
| 🖥️ **Lab konsolu** | FastAPI dashboard: tarama tablosu, ülke çipleri, verify timeline |
| 🧪 **64 test** | Kriptografi, API sözleşmesi, scanner, selector, web — mock'lu, hızlı |

## 🚀 Quickstart

```bash
# 1. Kur
python3 -m venv .venv && source .venv/bin/activate
pip install -e ".[dashboard,dev]"

# 2. WARP hesabı aç (WireGuard profili otomatik yazılır)
decastone register
#    ✔ Device id: …   Profile: ~/.decastone/decastone.conf

# 3. (opsiyonel) WARP+ lisansı
decastone license AAAA-BBBB-CCCC-DDDD

# 4. Uç tara
decastone scan --smart             # hızlı: /24 başına birkaç IP
decastone scan --count 500         # rastgele 500 aday
decastone scan --v6 --experimental # IPv6 + Lumen blokları

# 5. Ülke seç — doğrulama döngüsü
decastone connect --country DE --rescan
#    ✗ 188.114.97.12:2408  lands in NL
#    ✔ 162.159.192.42:2408 colo=FRA loc=DE warp=on
#    ✔ CONNECTED through 162.159.192.42:2408

# 6. Bağlan
sudo wg-quick up ~/.decastone/decastone.conf
# veya profili WireGuard mobil/masaüstü uygulamasına aktar:
decastone export --country DE -o warp-de.conf

# 7. Lab konsolu
decastone dashboard                # http://localhost:8787
```

### CLI Referansı

| Komut | Açıklama |
|---|---|
| `decastone register [--license K]` | Yeni WARP cihazı kaydet, profil yaz |
| `decastone account` | Hesap bilgisi (kota, tip, lisans) |
| `decastone license KEY` | WARP+ lisansı ekle |
| `decastone scan [--smart\|--count N] [--v6] [--experimental]` | Uç nokta taraması |
| `decastone countries` | Önbellekteki doğrulanmış ülkeler |
| `decastone connect --country CC [--rescan] [--dry-run]` | Ülke seç + doğrula |
| `decastone export [--country CC] [--format wg\|xray\|json]` | Profil dışa aktar |
| `decastone status` | Yerel durum özeti |
| `decastone dashboard [--port 8787]` | Web konsolu |

## 🎯 Ülke Seçimi Nasıl Çalışır?

```
        ┌── 162.159.192.0/24 ──► ARN (Stockholm 🇸🇪)   ─┐
BGP ────┼── 162.159.195.0/24 ──► IST (Istanbul 🇹🇷)    ─┼── SİZİN AĞINIZ
        └── 188.114.98.0/24  ──► DXB (Dubai 🇦🇪)       ─┘   (vantage'a göre değişir)

decastone connect --country TR
  → önbellekte TR'de doğrulanmış endpoint var mı? → evet: hemen kullan
  → yoksa: adayları sırayla dene
      tünel kur → GET /cdn-cgi/trace → loc=TR & warp=on ? ✔ : öğren & devam
```

BGP kararını veremezsiniz — ama **her sonucu ölçebilir** ve doğru sonucu
verene kadar **tekrar deneyebilirsiniz**. DeCast One'ın "çözümü" budur:
**arama + kanıt + öğrenme**. Detaylar: [docs/RE-ANALYSIS.md](docs/RE-ANALYSIS.md).

## 🖥️ Lab Konsolu

`decastone dashboard` → Mualiy Labs V3 konsolu: RE içgörüleri, canlı tarama
tablosu, ülke çipleri, verify-loop timeline'ı ve wg-quick profil önizlemesi.
Ağ erişimi olmayan ortamlarda (CI/sandbox) demo veri seti ile aynı pipeline'ı
gösterir — ekranda `DEMO DATASET` rozetiyle işaretlidir.

## 🧪 Geliştirme

```bash
pip install -e ".[dev]"
pytest            # 64 test
```

Proje saf Python (3.10+); çalışma zamanı bağımlılıkları yalnızca
`cryptography` + `requests` (+ dashboard için `fastapi`/`uvicorn`).
Kriptografik probe üretimi birebir WireGuard whitepaper'ı §5.4.2 ile testli.

## ⚖️ Sorumluluk Reddi

Bu proje resmi bir Cloudflare ürünü değildir. Resmi olmayan istemci kullanımı
Cloudflare Hizmet Şartları'na tabi olabilir; kullanımın sorumluluğu
kullanıcıya aittir. Proje, internet özgürlüğü ve sansürle mücadele amaçlı
araştırma için yayınlanmıştır.

## 🙏 Kaynaklar & Krediler

- [ViRb3/wgcf](https://github.com/ViRb3/wgcf) — WARP API OpenAPI spesifikasyonu
- [bepass-org/warp-plus](https://github.com/bepass-org/warp-plus) — prefix/port envanteri, ipscanner
- [WireGuard whitepaper](https://www.wireguard.com/protocol/) — Noise_IKpsk2 el sıkışması
- XTLS Project X — WARP/MASQUE uç nokta haritası

---

**Mualiy Labs V3** · internet özgürlüğü için · Apache-2.0 · Android v2.2.2
