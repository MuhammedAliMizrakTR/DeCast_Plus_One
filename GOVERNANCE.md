# Yönetişim — 3 Taraflı Onay Kuralı

**Geçerlilik: 2026-12-06'dan itibaren.** Bu depoda hiçbir PR, üç taraflı onay
toplanmadan **açılmaz** ve **merge edilmez**.

## Onay makamları

| # | Onay makamı | Onay etiketi | Rol |
|---|---|---|---|
| 1 | **Arena Agent** (bu oturumun geliştirici ajanı) | `approval:agent` | Kodu yazar, test eder, teknik inceleme yapar |
| 2 | **Google AI Studio** (yapay zekâ incelemeci) | `approval:ai-studio` | Mimari/kod incelemesi, ikinci görüş |
| 3 | **Proje sahibi** (kullanıcı) | `approval:maintainer` | Son söz; ürün kararı |

## Süreç

1. **Öneri** — değişiklik çalışma dalına commit'lenir; inceleme paketi
   (`docs/AI_COLLAB.md`) güncellenir ve Google Drive'daki review dosyasına
   yansıtılır.
2. **İnceleme** — üç makam da inceler:
   - Arena Agent: teknik doğrulama + `approval:agent` etiketi.
   - Google AI Studio: incelemesini Google Drive yorumu olarak bırakır veya
     sahibi aracılığıyla PR yorumu olarak iletilir → `approval:ai-studio`.
   - Sahip: `approval:maintainer`.
3. **PR açma** — 3 onay toplandıktan sonra PR açılır; PR gövdesindeki
   üç işaret kutusu onayları belgeler.
4. **Merge** — `three-party-approval` kontrolü yeşilken merge edilir
   (`pr-guard` iş akışı üç etiketi de zorunlu kılar).

## Zorunlu kontrol

`.github/workflows/pr-guard.yml` her PR'da üç etiketi denetler; biri bile
eksikse kontrol **kırmızı** kalır ve merge disiplini gereği merge yapılmaz.
`main` dalı koruması bu kontrolü zorunlu kılar.

## İstisnalar

- **Acil geri alma (rollback)**: sahip `approval:maintainer` ile tek başına
  talimat verebilir; durum PR notunda gerekçesiyle belgelenir.
- Kural öncesi açılmış/merge edilmiş PR'lar (PR #1–#5) mazidir; yeniden
  incelenmez.

## Onay kanalları (Google AI Studio)

Arena'da doğrudan Google AI Studio connector'ü yoktur. İnceleme trafiği:

1. **Google Drive review paketi** (`docs/AI_COLLAB.md` içeriği Drive'a yüklenir;
   AI Studio dosya üzerine yorum bırakır → Arena `list_comments` ile okur).
2. **Sahip aktarımı**: AI Studio çıktısı sohbet/PR yorumu olarak iletilir.
3. (Tercihe bağlı) ortak bir GitHub hesabından PR yorumu.
