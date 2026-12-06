# Cloudflare WARP / Cloudflare One — Tersine Mühendislik Analizi

> **Mualiy Labs V3 · DeCast One** — Bu belge, Cloudflare WARP (Cloudflare One)
> anycast veri düzleminin nasıl çözüldüğünü ve ülke seçimli VPN'in bu çözümün
> üzerine nasıl kurulduğunu anlatır.

---

## 1. Hedef ve Sonuç (TL;DR)

**Hedef:** Cloudflare One (eski adıyla WARP) anycast sistemini tersine mühendislik
ile çözüp, ülke seçilebilir bir VPN yapmak.

**Sonuç:** Kontrol düzlemi (hesap/kayıt API'si) ve veri düzlemi (WireGuard over
anycast) tam olarak çözülmüştür. Ülkeyi seçmenin mümkün olup olmadığı ise
sistemin doğasında gizli: *Cloudflare'e "şu ülkeden çık" denemez* — ama
istemcinin **tek kontrol ettiği değişken olan `Endpoint = ip:port` satırı**,
hangi colo'nun tüneli sonlandıracağını belirler. DeCast One bu kolu kullanır ve
sonucu her seferinde Cloudflare'e `cdn-cgi/trace` ile **doğrular**.

---

## 2. Cloudflare WARP Mimarisi

### 2.1 Katmanlar

```
┌─────────────────────────────────────────────────────────┐
│  İstemci (1.1.1.1 app / wgcf / DeCast One)              │
│    • X25519 cihaz anahtarı                              │
│    • Kayıt: POST api.cloudflareclient.com/v0aXXXX/reg   │
├─────────────────────────────────────────────────────────┤
│  Kontrol Düzlemi (HTTPS)                                │
│    • Cihaz kaydı, hesap, WARP+ lisansı, cihaz yönetimi  │
├─────────────────────────────────────────────────────────┤
│  Veri Düzlemi (UDP anycast — WireGuard)                 │
│    • Prefixler: 162.159.192.0/24 … 188.114.99.0/24      │
│               + 2606:4700:d0::/64, 2606:4700:d1::/64    │
│    • Portlar: 2408, 500, 1701, 4500 … (54 port)         │
│    • Tünel her colo'da SONLANIR → çıkış IP'si o colo'dur │
├─────────────────────────────────────────────────────────┤
│  Gelecek: MASQUE (CONNECT-IP, RFC 9484) — H2/H3+TLS     │
│    • 162.159.198.0/24, P-256 (secp256r1) cihaz anahtarı │
│    • Resmi "Cloudflare One" istemcisi bunu kullanıyor    │
└─────────────────────────────────────────────────────────┘
```

### 2.2 Anycast ve Colo

WARP uç noktaları klasik anycast: aynı IP blokları tüm Cloudflare colo'larından
duyurulur (BGP). Bir tünelin hangi colo'da sonlanacağını **istemcinin ağından
o prefix'e giden BGP yolu** belirler. Kritik bulgu:

> **Farklı prefixler, aynı ağdan bakıldığında farklı colo'lara gidebilir.**
> Saha raporu (Moskova ISP'si, Kasım 2026):
> - `162.159.192.*`, `188.114.96.*`, `188.114.97.*` → **ARN** (Stockholm)
> - `162.159.195.*`, `188.114.98.*`, `188.114.99.*` → **DME** (Moskova)
> - `162.159.193.*`, `162.159.204.*` → çoğu ağda tünel sonlandırmıyor
>
> Ayrıca Lumen/Level3 transit prefixleri (`8.6.112`, `8.34.70`, `8.34.146`,
> `8.35.211`, `8.39.125`, `8.39.204`, `8.39.214`, `8.47.69`) bazı vantage'larda
> alternatif giriş uçları olarak gözlemlenmiştir.

IPv4 vs IPv6 uç seçimi de farklı colo'ya götürebilir (aynı `engage.cloudflareclient.com`
ismi aile başına farklı anycast IP'ye çözülür; Reddit saha raporu: IPv4 → HNL,
IPv6 → LAX).

### 2.3 Tek Kontrol Kolu: Endpoint

Resmi istemci dahil hiçbir istemci colo seçemez — BGP karar verir. Ama
istemci `Endpoint` satırını istediği gibi değiştirebilir (resmi istemcinin
gelişmiş ayarlarında "Custom Endpoint" da budur). Dolayısıyla:

```
ülke seçimi = endpoint seçimi + doğrulama
```

---

## 3. Kontrol Düzlemi: Kayıt API'si

Cihaz kaydı (wgcf OpenAPI spesifikasyonu + warp-plus kaynağından doğrulandı):

```
POST https://api.cloudflareclient.com/v0a5641/reg
User-Agent: 1.1.1.1/6.38.9-5641 (Android 16.0.0)
CF-Client-Version: a-6.38.9-5641
Content-Type: application/json; charset=UTF-8

{
  "install_id": "<32 hex>",        "fcm_token": "",
  "tos": "<RFC3339 nanosaniye>",   "key": "<X25519 public, base64>",
  "type": "Android",               "model": "PC",
  "locale": "en_US",               "warp_enabled": true,
  "serial_number": "",             "os_version": "16.0.0",
  "key_type": "curve25519",        "tunnel_type": "wireguard"
}
```

**Yanıt** (`Register_200_Response`):

```jsonc
{
  "id": "<cihaz uuid>", "token": "<bearer token>",
  "account": { "id": "…", "account_type": "free|limited|unlimited|team",
               "license": "…", "warp_plus": false, "quota": 0, "usage": 0 },
  "config": {
    "client_id": "<base64 3 bayt → Xray 'reserved' alanı>",
    "interface": { "addresses": { "v4": "172.16.0.2", "v6": "2606:4700:…" } },
    "peers": [{
      "public_key": "bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo=",  // sabit!
      "endpoint": { "v4": "162.159.192.1:2408", "v6": "…",
                    "host": "engage.cloudflareclient.com",
                    "ports": [2408, 500, 1701, 4500] }
    }]
  }
}
```

Diğer uçlar (hepsi `Authorization: Bearer <token>` ister):

| Metot | Uç | Amaç |
|---|---|---|
| GET | `/reg/{id}` | cihaz bilgisi |
| PATCH | `/reg/{id}` | cihaz güncelle (ör. public key değişimi) |
| GET | `/reg/{id}/account` | hesap (kota, lisans, warp_plus) |
| PUT | `/reg/{id}/account` | hesap güncelle |
| POST | `/reg/{id}/account/license` | **WARP+ lisansı ekle** `{"license": "…"}` |
| GET | `/reg/{id}/account/devices` | bağlı cihazlar |
| GET | `/client_config` | istemci feature flag'ları |

**WARP sunucu statik anahtarı tüm hesaplar için aynıdır:**
`bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo=` — bu bilgi, kayıtsız (hesapsız)
probe paketleri üretebilmemizi sağlar.

---

## 4. Veri Düzlemi: WireGuard Handshake Probü

WARP, standart WireGuard'ı (Noise_IKpsk2_25519_ChaChaPoly_BLAKE2s) kullanır.
DeCast One'ın uç tarama probu, **geçerli bir Handshake Initiation paketi**
(148 bayt, type=1) üretir ve UDP ile gönderir:

```
struct handshake_initiation {          // 148 bayt
    u8  type = 1;  u8 reserved[3] = 0;
    u32 sender_index;                   // rastgele
    u8  ephemeral_public[32];           // E_i
    u8  encrypted_static[48];           // AEAD(k1, 0, S_i.pub, h)   — es + ss DH zinciri
    u8  encrypted_timestamp[28];        // AEAD(k2, 0, TAI64N, h)
    u8  mac1[16];                       // truncate16(HMAC-BLAKE2s(HASH(HASH("mac1----")‖S_r.pub), body))
    u8  mac2[16] = 0;                   // çerez yokken sıfır
};
```

KDF zinciri (whitepaper §5.4.2 birebir):

```
ck = BLAKE2s("Noise_IKpsk2_25519_ChaChaPoly_BLAKE2s")
h  = BLAKE2s(BLAKE2s(ck) ‖ "WireGuard v1 zx2c4 Jason@zx2c4.com")
h  = BLAKE2s(h ‖ S_r.pub)                    // ön-mesaj: sunucu statik anahtarı
ck = KDF1(ck, E_i.pub);  h = BLAKE2s(h ‖ E_i.pub)          // -> e
ck, k = KDF2(ck, DH(E_i, S_r))                              // -> es
enc_static = AEAD(k, 0, S_i.pub, h);  h = BLAKE2s(h ‖ enc_static)
ck, k = KDF2(ck, DH(S_i, S_r))                              // -> ss
enc_ts = AEAD(k, 0, TAI64N(), h)
```

**Canlılık tespiti (stateless — oturum tamamlamaya gerek yok):**

| Gelen paket | Anlamı |
|---|---|
| type=2 `Handshake Response` (92B) | uç sağlıklı, RTT ölçülür |
| type=3 `Cookie Reply` (64B) | uç canlı ama rate-limit'te (mac2 sıfır) |
| sessizlik / ICMP / çöp | bu ip:port bu vantage'tan çalışmıyor |

Bu prob, `decastone.net.handshake.build_initiation()` ile üretilir; hem
yapısal doğruluk hem kriptografik doğruluk (MAC1 + AEAD çözümü) testlerle
sabitlenmiştir.

---

## 5. Ülke Seçimi: Arama + Doğrulama Döngüsü

```
                    ┌────────────────────────┐
   --country NL ──► │  Aday sıralama          │
                    │  1. öğrenilmiş önbellek │
                    │     (endpoint→loc)      │
                    │  2. canlı bilinenler    │
                    │  3. yeni tarama         │
                    │  4. denenmemiş prefix   │
                    └──────────┬─────────────┘
                               ▼
                    ┌────────────────────────┐
                    │  Tüneli kur (endpoint)  │
                    │  GET cdn-cgi/trace      │
                    │  loc == NL? warp=on?    │
                    └──────────┬─────────────┘
                     evet ◄────┴────► hayır
                      │                 │
                      ▼                 ▼
               ✔ Kullanıma hazır    Öğren: endpoint→(loc,colo)
               conf yaz, çık        sonraki adaya geç
```

`https://www.cloudflare.com/cdn-cgi/trace` tünel içinden alındığında:

```
colo=AMS        ← tünelin sonlandığı fiziksel colo
loc=NL          ← Cloudflare'in gördüğü ÇIKIŞ ülkesi  ← doğrulama kriteri
warp=on         ← gerçekten WARP üzerinden mi?
```

Her başarısız deneme önbelleğe yazılır; bir sonraki seçim akıllı başlar.
BGP yeniden yönlendirmesi bir gün her şeyi bozarsa, doğrulama döngüsü bunu
otomatik yakalar ve yeni endpoint'e geçer — **statik tablolar değil, kanıt**.

---

## 6. Bilinen Sınırlamalar

1. **BGP değişkendir:** Aynı prefix farklı ağlardan farklı colo'ya gidebilir.
   Çözüm: doğrulama döngüsü + yerel önbellek (her vantage kendi haritasını öğrenir).
2. **UDP engeli:** Bazı ISP'ler tüm UDP'yi keser. Alternatif: MASQUE
   (TCP 443/H2-H3) — yol haritasında. Port rotasyonu (54 port) kısmi çözümdür.
3. **Colo garanti değil:** "Amsterdam'a %100 çık" sözü verilemez; ama
   "Amsterdam doğrulanana kadar dene ve kanıtla" her zaman yapılabilir.
4. **Hizmet şartları:** Resmi olmayan istemci kullanmak Cloudflare ToS'una
   takılabilir; kişisel kullanım/risk değerlendirmesi kullanıcıya aittir.

---

## 7. Yol Haritası

- [x] X25519 kimlik + kayıt API'si (free + WARP+ lisansı)
- [x] WireGuard handshake probu (148B initiation, type 2/3 ayrımı)
- [x] Anycast envanteri (6 v4 /2 v6 prefix, 54 port, deneysel Lumen blokları)
- [x] Colo→ülke veritabanı (~250 colo) + trace çözümleyici
- [x] Doğrulamalı ülke seçimi (rank → verify → learn döngüsü)
- [x] wg-quick / Xray profili çıktısı (`reserved` alanı dahil)
- [ ] MASQUE (CONNECT-IP) desteği: P-256 kayıt, H2/H3 taşıma
- [ ] Çok-vantage tarama (farklı ağlardan ortak colo haritası)
- [ ] Otomatik port/prefix rotasyonu (DPI dayanıklılığı)

---

## 8. Kaynaklar

- WireGuard protokol whitepaper'ı §5.4 (Noise_IKpsk2 el sıkışması)
- ViRb3/wgcf — OpenAPI spesifikasyonu ve API parmak izi
- bepass-org/warp-plus — prefix/port envanteri, `ipscanner`
- XTLS Project X — WARP/MASQUE uç nokta haritası (port aralıkları, 162.159.198.x)
- Saha raporları: prefix→colo gözlemleri (ARN/DME ayrışması), IPv4/IPv6 colo farkı


---

## 8. Android 2.1 — UrbanVPN LinkX (WireGuard) → WARP

Bu bölüm, 2.0'daki HTTP CONNECT zincirinin yerini alan iki yolu ve DPI
davranışını belgeler. Tüm uç noktalar UrbanVPN'in kendi istemcilerinden
(vendor tarayıcı eklentisi + Android uygulaması) tersine mühendislikle
çıkarılmıştır; resmî API değildir ve haber verilmeden değişebilir.

### 8.1 Ücretsiz kayıt ve token akışı

```
POST https://api-pro.urban-vpn.com/rest/v1/registrations/clientApps/
     URBAN_VPN_BROWSER_EXTENSION/users/anonymous        → anonm token
POST https://api-pro.urban-vpn.com/rest/v1/security/tokens/accs
     Authorization: Bearer <anonm>                      → accs token (HS256)
GET  https://stats.urban-vpn.com/api/rest/v2/entrypoints/countries
     Authorization: Bearer <accs>                       → ülke + sunucu listesi
POST https://api-pro.urban-vpn.com/rest/v1/security/tokens/accs-proxy
     {"type":"accs-proxy","signature":"<server>"}       → CONNECT kullanıcı adı
```

Token süresi **sunucu saatine** göre imzalanır; istemci `Date` başlığından
saat kaymasını ölçüp düzeltir (yoksa geçerli token "süresi dolmuş" görünür).
Proxy parolası vendor istemcisinde sabittir: `1`.

### 8.2 LinkX = gerçek WireGuard peer exchange

Android istemcisi proxy kullanmaz; **WireGuard peer'ı** kiralar:

```
GET  https://config-toolbar.urban-vpn.com/rest/v1/configs/vpn
     ?app=URBAN_VPN_UNBLOCKER_ANDROID_APPLICATION&country=XX
     → features[] içinde auto_vpn_protocol = "wg"

POST https://api-pro.urban-vpn.com/rest/v1/api/wg/peers/register
     Authorization: Bearer <accs>
     {"clientPublicKey":"<X25519 b64>","wg":{"country":"XX"}}
     → peer public key, endpoint (host:port), atanan istemci adresi,
       opsiyonel preshared key, DNS, MTU

POST https://api-pro.urban-vpn.com/rest/v1/api/wg/peers/disconnect
     {"clientPublicKey":"<...>","wg":{}}                 (iyi niyet temizliği)
```

Yanıt şeması protobuf kökenli ve alan adları garanti değildir; istemci
`publicKey/peerPublicKey/serverPublicKey`, `endpoint/serverEndpoint/host`,
`address/clientAddress/ipv4`, `presharedKey`, `dns`, `mtu` gibi yaygın
yazımları iç içe arayarak kabul eder. Kullanılabilir alan yoksa **sessizce
bozuk tünel kurmak yerine** hata verir. Kayıt servisi zaman zaman
`503 WireGuard Unavailable` döndürür; bu, isteğin değil servisin arızasıdır.

### 8.3 WARP'ı yeni IP üzerinden taşımak

İki katman da UDP olduğu için TCP/IP yığını gerekmez:

```
WARP WG paketi (≤1280 B)
   └─ IPv4(20) + UDP(8)      kaynak = Urban'ın atadığı adres, hedef = WARP ucu
        └─ Urban WG transport (ChaCha20-Poly1305, sayaç nonce)
             └─ UDP → Urban edge
```

Dönüş yolu: Urban edge → UDP → şifre çöz → IPv4/UDP ayrıştır → WARP motoru →
TUN. Böylece Cloudflare WARP oturumu UrbanVPN çıkış IP'sinden sonlanır;
`/cdn-cgi/trace` `warp=on` ve `loc=<ülke>` gösterir.

### 8.4 DPI: UDP engellenirse HTTPS yolu

Sansürlü ağlarda sıra:

1. UrbanWG el sıkışması 5 s aralıkla 4 kez denenir; yanıt yoksa (UDP filtresi)
   veya kayıt 503 ise LinkX bırakılır.
2. `UrbanHop` CONNECT tüneli açılır: önce yayınlanan proxy portu (genelde 8080),
   olmazsa **aynı host üzerinde 443 ve 8443'te TLS** denenir.
3. Bu tünelin içinden `engage.cloudflareclient.com:443`'e TLS + HTTP/2
   CONNECT-IP (MASQUE, `capsule-protocol: ?1`) konuşulur. Paketler dışarıdan
   bakıldığında sıradan bir HTTPS akışıdır.

Böylece "WireGuard başarısız → HTTPS'ten devam" kuralı, aynı ülke çıkışını
koruyarak uygulanır. Son çare olarak doğrudan WARP WireGuard/MASQUE denir.

### 8.5 Doğrulama ve öğrenme

`probeTrace()` tünel kurulduktan sonra `https://www.cloudflare.com/cdn-cgi/trace`
ve `https://1.1.1.1/cdn-cgi/trace` adreslerini **tünel içinden** okur
(keep-alive kapalı). `loc` hedefle eşleşmiyorsa bağlantı başarısız sayılır,
gözlem `endpoint_cache.json` eşdeğerine yazılır ve sonraki turda sıralama
değişir. Kanıtsız "bağlandı" durumu yoktur.


---

## 9. 2.2 notu — tek anycast hedef

Android tarafında uç nokta keşfi tamamen kaldırıldı. WARP için tek hedef
`engage.cloudflareclient.com`:

- WireGuard: UDP **2408** (Edge `162.159.192.1` gibi davranır; ad çözümü
  Cloudflare DNS'i ile en yakın PoP'u döndürür).
- MASQUE: TCP **443**, TLS + HTTP/2, `:protocol connect-ip`.

UrbanVPN tüneli kurulduktan sonra istek bu ad üzerinden gider; çıkış IP'si
UrbanVPN'in seçilen ülkedeki adresi olduğundan Cloudflare, oturumu o ülkeye en
yakın kenarda sonlandırır. Önek taraması/`rank` önbelleği yalnızca Python
referans CLI'ında (`decastone scan`) kalır; Android uygulaması ağ üzerinde
tarama yapmaz.
