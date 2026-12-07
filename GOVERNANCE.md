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

**Etkinleştirme durumu (2026-12-06):** PR #10 merge edildi; `pr-guard` iş
akışının kendisi aktiftir. Sunucu tarafı **dal koruması** (Settings →
Branches → require status check `three-party-approval`) Arena token'ının
yetkisi olmadığından **repo sahibi tarafından açılmalıdır**. Açılana kadar
kural, yazılan disiplin + pr-guard kontrolü ile uygulanır (Arena, kontrol
kırmızıyken asla merge etmez).

## İstisnalar

- **Acil geri alma (rollback)**: sahip `approval:maintainer` ile tek başına
  talimat verebilir; durum PR notunda gerekçesiyle belgelenir.
- Kural öncesi açılmış/merge edilmiş PR'lar (PR #1–#5) mazidir; yeniden
  incelenmez.

## Onay kanalı (Google AI Studio) — KARAR (2026-12-06)

**Birincil kanal: ortak GitHub hesabından PR yorumu.** AI Studio incelemesini
PR'a yorum olarak bırakır:

- Onay: `LGTM — approval:ai-studio`
- Değişiklik isteği: `CHANGES REQUESTED — <maddeler>`

Arena bu yorumları `gh pr view` ile okur ve doğrulayınca `approval:ai-studio`
etiketini ekler. Yedek kanallar: Google Drive doküman yorumu (review paketi
`docs/AI_COLLAB.md` Drive'da da bulunur) veya sahip aktarımı.

## Bootstrap istisnası (yalnızca bu kural PR'ı)

Kuralı kuran ilk PR, sahip kararıyla (`approve_now`, 2026-12-06) AI Studio
onayı muaftır — AI Studio kanalı bu PR ile kurulmaktadır. Bundan sonraki
**tüm** PR'lar tam 3 onaya tabidir. (Dal koruması aktivasyonu için bkz.
"Zorunlu kontrol" bölümü — repo sahibi Settings'ten açmalıdır.)
