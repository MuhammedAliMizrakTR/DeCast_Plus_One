# DeCast One — Agent Handoff & Root-Cause Notes (Gemini ↔ ArenaAI Agent)

> **Kural / Rule:** Kodda veya PR'da yapılan her değişikliğin **sebebi** buraya ve kod içi yorumlara açıkça yazılır.
> Bu proje bir web sitesi değildir; hedef **UrbanVPN (82 ülke) → `engage.cloudflareclient.com` (WARP)** çift katmanlı (double-hop) WireGuard tabanlı Android VPN uygulamasıdır.

---

## 1. İlk Aşama (v1.0 – v1.1) Neden Başarısız Oluyordu? (Hata Analizi)

1. **Mimari Yanılgı — Tek Hop ile Anycast Ülke Seçimi:**
   - İlk aşamada istemci, doğrudan kullanıcının kendi internetinden `162.159.192.0/24`, `162.159.195.0/24`, `188.114.96-99.0/24` gibi Cloudflare anycast IP bloklarını ve 54 UDP portunu tarayıp (`/cdn-cgi/trace` ile `loc=` kontrol ederek) ülke seçmeye çalışıyordu.
   - **Neden çalışmadı?** Cloudflare WARP global **BGP anycast** kullanır. Tek bir ISP bağlantısından baktığınızda BGP sizi yalnızca en yakın 1–3 Cloudflare PoP'una (ör. Türkiye'de `IST`, Moskova'da `ARN`/`DME`) yönlendirir. Kendi IP'niz değişmedikçe `Endpoint` satırındaki IP'yi değiştirmek Almanya, ABD veya 82 ülke seçtirmez; yalnızca el sıkışmaya yanıt vermeyen bloklarda (`162.159.193.*`, `162.159.204.*`) saniyelerce ölü tarama ve `2×7 sn` trace timeout'u üretir.
2. **İkinci Aşama Çözümü (Çift Hop: UrbanVPN → WARP Anycast):**
   - Aleyhimize çalışan anycast özelliğini lehimize çeviriyoruz: Önce **UrbanVPN** üzerinden hedef ülkeye (ör. Almanya `DE`) bağlanıp çıkış IP'sini o ülkeye taşıyoruz; ardından **tek** anycast hedefe (`engage.cloudflareclient.com:2408`) bağlanınca Cloudflare bizi o ülkenin en yakın kenarına (ör. `FRA`) yönlendiriyor.
3. **1.x / Erken 2.x Sürümlerindeki Kritik Uygulama Hataları:**
   - **Trace IP Sızıntısı (`http.keepAlive`):** `URLConnection` havuzu TUN açılmadan önceki soketi yeniden kullandığı için `/cdn-cgi/trace` tünel dışından gidip gerçek yerel IP/ülkeyi okuyordu (`http.keepAlive = false` + `Connection: close` ile giderildi).
   - **Anycast Kaynak Port Filtresi (`UrbanInnerTransport`):** Cloudflare kenarları WireGuard yanıtını bazen farklı IP/porttan döner; katı `(srcIp, srcPort)` filtresi geçerli el sıkışma yanıtlarını sessizce düşürüyordu (mesaj tipi `1..4` kontrolüne geçilerek giderildi).
   - **Android 8–12 Disconnect Çökmesi:** `startService(DISCONNECT)` 5 saniye kuralından `ForegroundServiceDidNotStartInTimeException` atıyordu (`stopService` ile giderildi).
   - **MASQUE HTTP/2 Pencere Sıfırlaması (`H2.kt`):** `SETTINGS_INITIAL_WINDOW_SIZE` / `WINDOW_UPDATE` takibi olmadan >64 KiB veri gönderimi `RST_STREAM` alıyordu.
   - **UrbanVPN Saat Kayması (`UrbanApi.kt`):** Sunucu UTC saati ile cihaz saati farkı JWT `expirationTime` doğrulamasını bozuyordu (`Date` başlığından `skewMs` düzeltmesi eklendi).
   - **Adaptive-Icon Çökmesi (2.2.1):** Compose `painterResource(R.mipmap.ic_launcher)` XML adaptive-icon'da çöküyordu (`R.drawable.ic_mark` ile giderildi).

---

## 2. Gemini Tarafından Yapılan Son Değişiklikler ve Sebepleri

> **Ortam Notu (Güncel):** Bu ortamda **OpenJDK 21 (`21.0.13.1`)** ve **Android SDK (`platforms;android-37.1`, `build-tools;37.0.0`, `build-tools;36.0.0`)** kuruldu (`android/local.properties` `.gitignore` içindedir, repoya eklenmez). Aşağıdaki tüm değişiklikler yerel Gradle (`:app:testDebugUnitTest`, `:app:assembleDebug`, `:app:assembleRelease`) ile derlenip test edilmiştir.

### Değişiklik 1 — `WarpTarget.kt` + `LarpVpnService.kt` + `WarpTargetTest.kt`
- **Sebep:** `UrbanInnerTransport` / `Ipv4Udp` yalnızca **IPv4/UDP** paketlerini çerçeveler (`Ipv4Udp.parseIp` IPv6'yı reddeder). Ancak `WarpTarget.resolve()` sistem DNS'inden `InetAddress.getAllByName("engage.cloudflareclient.com")` çağrısında IPv4/IPv6 filtresi yapmıyordu. Çift yığınlı (dual-stack / IPv6 öncelikli) mobil operatörlerde ilk adres `Inet6Address` geldiğinde `UrbanWgTunnel.sendInnerUdp` içindeki `Ipv4Udp.build` `IllegalArgumentException` fırlatıp `runCatching` içinde sessizce yutuluyor, LinkX üstünden WARP el sıkışması hiç gitmiyordu.
- **Yapılan:** `WarpTarget.resolve(limit, ipv4Only)` ve `WarpTarget.udpTargets(limit, ipv4Only)` eklendi; `LarpVpnService.tryUrbanWireGuard` içinde `ipv4Only = true` ile çağrıldı. DNS yalnızca IPv6 dönerse otomatik `162.159.192.1` IPv4 anycast yedeğine düşer. `WarpTargetTest` içine IPv4 doğrulama testi eklendi.

### Değişiklik 2 — `LarpVpnService.kt` (Ülke Seçimi Bütünlüğü, `verifyExit`, DNS/Teardown Güvenliği)
- **Sebep 1 (Yanlış Ülke Sızıntısı):** `auto` modunda kullanıcı bir ülke seçmişken (`country != null`, ör. `DE`) UrbanVPN katmanları başarısız olursa `attemptRound` doğrudan `tryDirectWireGuard` / `tryDirectMasque` adımlarına düşüyordu. Doğrudan WARP kullanıcının yerel ISP anycast'ına (ör. `TR`) bağlanıp `warp=on` döndüğü için `verifyExit` bunu kabul ediyor, kullanıcı Almanya seçtiği halde kendi ülkesinden çıkış alıyordu.
  - **Yapılan:** `wantDirectWg` ve `wantDirectMasque` yalnızca `country == null` ("En hızlı WARP") veya kullanıcı açıkça `"wireguard"` / `"masque"` stratejisi seçtiğinde çalışacak şekilde sınırlandı.
- **Sebep 2 (Kör Tüneli Bağlı Sayma):** `verifyExit` içindeki `val ok = trace.warpOn || !reachable` satırı, `/cdn-cgi/trace` (`1.1.1.1` dahil) hiç yanıt vermediğinde bile tüneli `CONNECTED` işaretliyordu.
  - **Yapılan:** `val ok = trace.warpOn` olarak sıkılaştırıldı; trace üzerinden `warp=on` kanıtı gelmeden bağlantı başarılı sayılmaz.
- **Sebep 3 (Kaynak Sızıntısı / Eşzamanlı Teardown):** `tryDirectMasque` başarısız olduğunda `teardownTunnelOnly()` çağrılmıyordu; `tryUrbanHttps` ise `connected(...)` içine `null, null` gönderiyordu; `establishTun` kullanıcı hatalı özel DNS girerse çökebiliyordu.
  - **Yapılan:** `teardownTunnelOnly()` ve `stopWarpOnly()` `@Synchronized` yapıldı, `tryDirectMasque` `teardownTunnelOnly()` ekledi, `tryUrbanHttps` gözlenen `colo`/`exitLoc` bilgisini aktardı ve `establishTun` `addDnsServer(store.dns)` hatasında güvenli biçimde `1.1.1.1` yedeğine düştü.

### Değişiklik 3 — `Ipv4Udp.kt`
- **Sebep:** Çift hop WireGuard (`iç WG + Ipv4Udp + dış WG`) toplam paket boyutunu ~1400 byte'a çıkarır. `Ipv4Udp.build` içinde `DF=1` (`0x40`) sabitlenmesi, 1380–1400 MTU kullanan mobil ağlarda küçük el sıkışma (148B) geçtikten sonra büyük TLS/veri paketlerinin sessizce düşmesine yol açabiliyordu.
- **Yapılan:** `out[6] = 0` yapılarak `DF` biti temizlendi.

### Değişiklik 4 — `Engine.kt` & `UrbanWgTunnel.kt` (Kritik WireGuard Rekey ve Oturum Ömrü Düzeltmesi)
- **Sebep 1 (`Engine.kt` 120 sn Rekey Kesintisi ve `remoteIndex` Yarışı):** `Engine.timerLoop()` 120 saniye dolduğunda eski oturum hâlâ çalışırken `initiateHandshake()` çağırıyordu; fakat `initiateHandshake()` paylaşılan `localIndex` alanını hemen yeni el sıkışmanın indeksiyle eziyordu. Bu yüzden rekey yanıtı gelene kadar (veya paket kaybında) eski oturumdan gelen **tüm WARP paketleri `u32(data, 4) != localIndex` yüzünden düşürülüyordu**. Ayrıca `tunLoop()` `session` ve `remoteIndex` alanlarını ayrı okuduğu için rekey anında eski anahtar + yeni indeks ile bozuk paket gönderme yarışı vardı; `stop()` ise `State.Error` durumunu `State.Stopped` ile eziyordu.
  - **Yapılan:** Değişmez `ActiveSession(session, localIndex, remoteIndex, bornAt)` + `previousSession` yapısına geçildi, `pendingLocalIndex` aktif oturumdan ayrıldı, `stop(preserveError = true)` eklendi.
- **Sebep 2 (`UrbanWgTunnel.kt` 180 sn Sonrası LinkX Ölümü):** `UrbanWgTunnel` içinde WireGuard `REKEY_AFTER_MS` (120 sn) ve `REJECT_AFTER_MS` (180 sn) hiç uygulanmamıştı. 3 dakika sonunda UrbanVPN peer oturumu süresi dolunca içteki tüm WARP trafiği sessizce düşüyor ama `UrbanWgTunnel.isUp == true` kalmaya devam ediyordu.
  - **Yapılan:** `ActiveSession` + proaktif 120 sn rekey + 180 sn sonunda yenileme tamamlanmazsa `State.Failed` geçişi eklendi (böylece `LarpVpnService.monitorUntilDead()` kopmayı anında yakalayıp yeniden bağlanır).

### Değişiklik 5 — `H2.kt`, `Capsule.kt`, `MasqueClient.kt`, `Hpack.kt` (MASQUE HTTP/2 Kararlılığı)
- **Sebep:**
  - `H2Connection.readContinuation()` HTTP/2 `TYPE_CONTINUATION` (`0x9`) yerine `TYPE_HEADERS` (`0x1`) beklediği için bölünmüş yanıt başlıklarında sonsuz döngüye giriyordu.
  - `MasqueClient.alive` yalnızca yerel bir bayraktı ve `H2Connection.onStreamClose` bağlanmamıştı; Cloudflare `GOAWAY`, `RST_STREAM` veya `DATA + END_STREAM` gönderdiğinde `MasqueEngine.isAlive()` sonsuza kadar `true` dönüyordu.
  - `MasqueClient.connect()` içindeki `Capsule.decodeAll(payload)` tek H2 `DATA` çerçevesine bölünmüş kapsülde `capsule truncated` atıyordu; başarısız el sıkışmada TLS/TCP soketleri kapanmıyordu.
  - `Hpack.decode()` kesilmiş dizelerde `IndexOutOfBoundsException` atıyor ve dinamik tablo boyut sınırını boşaltmıyordu.
- **Yapılan:** `TYPE_CONTINUATION = 0x9` düzeltildi, `DATA + FLAG_END_STREAM` stream kapanışına bağlandı, `applyWindowUpdate` RFC 9113 `0x7F` maskesi eklendi, `Capsule.StreamDecoder` eklendi, `MasqueClient.alive` canlı olarak `h2.closed` kontrolüne bağlandı ve hata anında soket temizliği eklendi.

### Değişiklik 6 — `UrbanApi.kt` & `UrbanHop.kt` (Token Yenileme + Çoklu Sunucu Yedekleme)
- **Sebep:** Önbellekteki `accs` token'ı sunucuda erken geçersiz kalırsa (`401`/`403`) istekler yenileme yapmadan hata veriyordu. Ayrıca `UrbanHop.connect()` `pickServer()` ile ülke başına yalnızca 1 proxy sunucusu deniyor, o sunucu reddederse aynı ülkedeki diğer sunucuları denemiyordu.
- **Yapılan:** `withAuthRetry` ile `401`/`403` yanıtında `securityToken(force = true)` yenilemesi eklendi; `UrbanApi.pickServers()` eklendi ve `UrbanHop.connect()` aynı ülke için en fazla 3 sunucu deneyecek şekilde güncellendi.

### Değişiklik 7 — `UrbanCountries.kt`, `ColoDb.kt`, `AccountStore.kt`, UI (`AppRoot`, `MainViewModel`, `HomeScreen`, `CountriesScreen`, `SettingsScreen`) & CI
- **Sebep ve Yapılanlar:**
  - **82 Ülke:** `KG` ve `PR` geri eklendi, `ColoDb.COUNTRY_NAMES` içine `KG` eklendi, `UrbanCountriesTest` 82 ülke için güncellendi.
  - **Durum Senkronizasyonu ve Doğrudan Moda Dönüş:** `AppRoot` VPN durumu değiştikçe `vm.refresh()` çağırarak `recents` ve `lastCountry` güncelliğini korudu; `CountriesScreen` en üstüne **"En hızlı WARP (Doğrudan)"** satırı eklendi (bir kez ülke seçtikten sonra doğrudan moda dönememe sorunu giderildi); `SettingsScreen` içine `AccountStore`'da tanımlı `"proxy"` stratejisi eklendi; `HomeScreen` talep edilen ülke ile gözlenen `exitLoc` farklıysa `DE → NL` biçiminde net gösterdi.
  - **Derleyici Uyarıları & Eşzamanlılık:** `AccountStore` dosya okuma/yazmaları `fileLock` ile senkronize edildi ve Kotlin 2.5 uyumluluk/nullable uyarıları temizlendi.
  - **CI Guard (`.github/workflows/android-ci.yml`):** `tests/` dizini olmayan Android odaklı dallarda `python-tests` işinin kırmızıya düşmemesi için dizin varlığı kontrolü eklendi.

---

## 3. ArenaAI Agent İçin Sıradaki Kontrol Listesi

1. **Doğrulanmış Yerel Derleme & Test Komutu:**
   ```bash
   cd android && ./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease
   ```
   Bu oturumda tüm birim testler (yeni `Capsule.StreamDecoder`, `H2Connection CONTINUATION/END_STREAM`, `UrbanApi.pickServers`, `WarpTarget ipv4Only`, `UrbanCountries` 82 ülke) ve debug/release APK derlemeleri (`minifyReleaseWithR8` + `lintVitalRelease` dahil) **hata olmadan** geçmiştir.
3. **Gerçek Cihaz / Canlı Ağ Testi Gereken Noktalar:**
   - **LinkX Gerçek Peer Testi:** Fiziksel Android cihazda Almanya (`DE`) veya başka bir ülke seçip `adb logcat` + uygulama içi loglardan LinkX (UDP) ve ardından 120 sn rekey geçişinin kesintisiz çalıştığını doğrula.
   - **MASQUE DPI Fallback Testi:** Ayarlar → Strateji → **"Yalnız UrbanVPN HTTPS · MASQUE 443"** ile CONNECT + H2 CONNECT-IP tünelinin `warp=on` döndürdüğünü doğrula.
   - **Ülke Eşleşme Politikası (`verifyExit`):** Şu an `trace.warpOn` yeterli sayılıyor ve ülke farkı uyarı olarak loglanıyor (`İstenen DE, gözlenen NL`). Kesinlikle yalnızca `trace.loc == country` istenirse `verifyExit` sıkılaştırılıp `UrbanApi.registerPeer` / `UrbanHop` döngüsü genişletilebilir.

---

## 4. Release 2.3.0 (23000) — Sürüm & PR / Release Notları

- **Sürüm Artışı Sebebi (`2.2.2` / `22002` → `2.3.0` / `23000`):** Çift hop WireGuard/LinkX rekey mimarisi, ülke seçimi sızıntı engeli, IPv4/MTU kapsülleme onarımı, MASQUE H2/kapsül kararlılığı ve 82 ülke tamamlaması büyük kararlılık sürümü gerektirdiği için minor sürüm `2.3.0` (`versionCode = 23000`) olarak yükseltildi.
- **Güncellenen Sürüm Dosyaları:**
  - `android/app/build.gradle.kts` (`versionCode = 23000`, `versionName = "2.3.0"`)
  - `android/fastlane/metadata/android/en-US/changelogs/23000.txt` (mağaza/sürüm değişiklik günlüğü)
  - `.github/workflows/android-ci.yml` (`VERSION_NAME=2.3.0`, `RELEASE_TAG=android-v2.3.0` ve GitHub Release `NOTES` bölümü)
  - `README.md` & `android/README.md` (sürüm başlıkları `2.3.0`)
- **Yerel İmzalı APK:** `android/keystore/decastone-release.p12` sideload anahtarıyla imzalanıp `android/DeCastOne-2.3.0-release.apk` olarak üretildi ve `apksigner` + `aapt2` ile doğrulandı (`*.apk` `.gitignore` içindedir, repoya commit edilmez).
- **Ortam Kısıtı (PR / GitHub Release):** Bu container içinde `.git` dizini, `gh` CLI ve GitHub kimlik bilgisi (`GH_TOKEN`/SSH) bulunmadığı için doğrudan GitHub'a push, PR açma/merge ve GitHub Release yüklemesi yapılamaz. Değişiklikler ArenaAI Agent veya kullanıcı tarafından `MuhammedAliMizrakTR/DeCast_Plus_One` reposuna branch açılıp PR ile `main`'e merge edildiğinde, güncellenmiş `.github/workflows/android-ci.yml` `android-v2.3.0` etiketli GitHub Release'i ve `DeCastOne-2.3.0-release.apk` dosyasını otomatik yayınlayacaktır (veya `android/DeCastOne-2.3.0-release.apk` doğrudan manuel release'e yüklenebilir).

