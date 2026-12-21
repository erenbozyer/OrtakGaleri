# Ortak Galeri — Proje Yol Haritası (Taslak v1)

> **Bu dosya nasıl kullanılır:** Repo'ya `docs/ROADMAP.md` olarak koy. Masaüstü uygulamasında sohbete `@docs/ROADMAP.md` ile ekleyip hangi görevi istediğini yaz.
> Örnek: `@docs/ROADMAP.md Faz 2'yi (T2.1–T2.4) uygula.`
> Görevler `T<faz>.<no>` ile numaralıdır, her fazın sonunda "Bitti sayılır" kriteri vardır.

---

## 1. Proje özeti

- **Ne:** Arkadaş grupları için ortak fotoğraf galerisi ve etkinlik paylaşım uygulaması. Kalıcı ortak klasörler, zaman ayarlı etkinlik odaları, orijinal kalite + EXIF koruma, hızlı ayıklama.
- **Neden:** Yazılım Tasarımı ve Mimarisi dersi projesi. Değerlendirilen şey **tasarım kalıplarının doğru yerde kullanımı** ve **UML diyagramlarının koda uyumu**. Özellik sayısı ikinci planda.
- **Platform:** Native Android (Kotlin + Jetpack Compose). APK, GitHub Actions ile üretilir.
- **İlke:** Kalıp yalnızca gerçek bir sorunu çözüyorsa kullanılır. "Illa şu kalıp olsun" diye karmaşıklık eklenmez.

## 2. Kapsam

| Karar | Özellik |
|---|---|
| **Yapılacak (MVP)** | F1 Ortak klasörler (roller, alt albüm) · F2 Etkinlik modu · F3 İki depolama modu (72 saat / kalıcı) · F4 Kayıpsız kalite + EXIF · F5 Önizleme + isteğe bağlı orijinal · F7 Swipe ile ayıklama · F9 Kopya/bulanık filtresi · F10 Emoji reaksiyon + "En İyi 10" listesi |
| **Sadeleştirilmiş** | **F6:** otomatik kamera dinleyicisi yok; yüklemeye 2 dk "iptal penceresi" var. **F10:** MP4 kolaj yok, liste ekranı var. **F2:** web misafir arayüzü yok; 6 haneli kod ile anonim katılım (QR sonra eklenir). |
| **Kapsam dışı** ("Gelecek çalışma" olarak rapora yaz) | F8 cihaz içi yüz kümeleme · Faz 2 Yan Yana Modu (P2P) · MP4 özet · release imzalama / Play Store |

## 3. Teknik kararlar

| Konu | Karar |
|---|---|
| Dil / UI | Kotlin + Jetpack Compose + Material 3 |
| Mimari stil | MVVM + Clean katmanlar (presentation → domain → data). Bağımlılıklar içe doğru. |
| `minSdk` | 29 (Android 10). Scoped storage tek model olur, eski depolama kodu yazılmaz. |
| DI | Hilt (singleton'ı elle yazma, DI kapsamı kullan) |
| Yerel veri | Room (önbellek + yükleme kuyruğu kalıcılığı) |
| Arka plan işi | WorkManager (yükleme/indirme kuyruğu, zamanlayıcı) |
| Görsel yükleme | Coil |
| EXIF | `androidx.exifinterface` |
| Galeriye yazma | `MediaStore` (`DATE_TAKEN` + EXIF korunarak) |
| Eşzamanlılık | Coroutines + Flow |
| Backend | Soyut arayüzlerin arkasında. **Önce `Fake` (bellek + yerel dosya)**, sonra **Supabase** (anonim auth, Postgres, Storage, Realtime). |
| Test | JUnit + MockK (domain saf Kotlin olmalı, Android'e bağımlı olmamalı) |
| CI | GitHub Actions → her push'ta test + debug APK artifact |
| Dil kuralı | Kod, sınıf ve fonksiyon adları İngilizce. Dokümanlar Türkçe. |

## 4. Mimari ve paket yapısı

```
app/src/main/java/com/example/ortakgaleri/     (paket adını değiştir)
├── presentation/          Compose ekranları, ViewModel'ler, navigation
├── domain/                SAF KOTLIN (Android import'u yok)
│   ├── model/             GalleryNode, Album, MediaItem, Space, Event, Member, Role, Reaction, ReactionType
│   ├── state/             EventState + Scheduled/Active/Ended/Expired
│   ├── strategy/          StoragePolicy, QualityCheck, EngagementScorer
│   ├── command/           Command, CommandQueue, DownloadCommand, UploadCommand
│   ├── observer/          Subject/Observer, domain olayları
│   ├── repository/        Repository arayüzleri
│   └── usecase/
├── data/
│   ├── backend/           BackendFactory (arayüz), fake/, supabase/
│   ├── upload/            MediaUploader + decorator'lar
│   ├── proxy/             OriginalMediaProxy, AccessControlProxy
│   └── local/             Room (DAO, entity)
├── platform/              MediaStore yazıcı, EXIF okuyucu, WorkManager adaptörleri
└── di/                    Hilt modülleri
```

**Kural:** `domain/` altında `android.*` import'u olmaz. Zaman için `Clock` arayüzü enjekte edilir (State geçişleri test edilebilsin).

## 5. Tasarım kalıpları haritası

### Çekirdek kalıplar

| Kalıp | Yer | Çözdüğü sorun | Özellik |
|---|---|---|---|
| **Composite** | `GalleryNode` ← `Album` (composite), `MediaItem` (leaf) | Klasör > alt albüm > medya ağacına tek arayüzle davranmak (`mediaCount()`, `totalSizeBytes()`, toplu indirme) | F1 |
| **State** | `EventState`: Scheduled → Active → Ended → Expired | Aynı işlem duruma göre farklı davranır (yükleme yalnız Active'de, indirme Ended'a kadar, Expired'da hiçbiri) | F2 |
| **Strategy** | `StoragePolicy`, `QualityCheck`, `EngagementScorer` | if/else yerine değiştirilebilir algoritmalar | F3, F9, F10 |
| **Decorator** | Yükleme hattı: `Retry(Thumbnail(Exif(Raw)))` | Yükleme adımlarını bağımsız, kombinlenebilir tutmak | F4, F5 |
| **Proxy** | `OriginalMediaProxy` (virtual+caching), `AccessControlProxy` (protection) | Orijinali isteyince indirmek; rol kontrolünü gerçek nesneden ayırmak | F5, F1 |
| **Observer** | `FolderChannel` (Subject) → ViewModel'ler | Yeni medya/reaksiyon gelince tüm cihazlar güncellenir | F1, F10 |
| **Command** | `DownloadCommand`, `UploadCommand`, `CommandQueue` | Swipe sağ = kuyruğa komut; iptal, retry, gecikmeli çalıştırma | F7, F6 |
| **Abstract Factory + Adapter** | `BackendFactory` → `AuthService`, `MediaStorage`, `RealtimeChannel`, `RemoteDataSource` | Uyumlu servis ailesi (Fake / Supabase), sağlayıcı değişimi | altyapı |

### Opsiyonel (zaman kalırsa, küçük)

- **Factory Method + Builder:** `SpaceFactory` Folder/Event üretir, `EventBuilder` süre, depolama modu ve izin gibi çok parametreli konfigürasyonu kurar ve doğrular.
- **Facade:** `TransferFacade` yükleme hattını UI'dan gizler.
- **Flyweight:** `ReactionType` nesneleri paylaşılır.
- **Singleton:** yalnızca `CommandQueue` ve `SessionManager`, DI kapsamıyla.

### Bilerek kullanılmayanlar

Prototype (kopyalanacak nesne yok), Bridge (bağımsız iki hiyerarşi yok). Raporda gerekçesiyle belirt.

## 6. İskelet kodlar (başlangıç noktası)

```kotlin
// domain/model — Composite
sealed interface GalleryNode {
    val id: String
    val name: String
    fun mediaCount(): Int
    fun totalSizeBytes(): Long
}
class MediaItem(override val id: String, override val name: String, val sizeBytes: Long,
                val thumbnailUrl: String, val originalUrl: String) : GalleryNode {
    override fun mediaCount() = 1
    override fun totalSizeBytes() = sizeBytes
}
class Album(override val id: String, override val name: String) : GalleryNode {
    private val children = mutableListOf<GalleryNode>()
    fun add(node: GalleryNode) { children += node }
    override fun mediaCount() = children.sumOf { it.mediaCount() }
    override fun totalSizeBytes() = children.sumOf { it.totalSizeBytes() }
}

// domain/state — State
interface EventState {
    val name: String
    fun canUpload(): Boolean
    fun canDownload(): Boolean
    fun next(now: Instant, event: Event): EventState   // zamana göre geçiş
}

// domain/strategy — Strategy
interface StoragePolicy {
    val bucket: String
    fun expiresAt(uploadedAt: Instant): Instant?        // null = silinmez
}
interface QualityCheck { fun analyze(batch: List<LocalPhoto>): List<QualityIssue> }

// data/upload — Decorator (sıra: Retry → Thumbnail → Exif → Raw)
interface MediaUploader { suspend fun upload(photo: LocalPhoto, ctx: UploadContext): UploadResult }
class ExifExtractingUploader(private val inner: MediaUploader) : MediaUploader { /* EXIF'i oku, ctx'e ekle, inner'a devret */ }

// domain/command — Command
interface Command { val id: String; suspend fun execute(); fun cancel() }
class CommandQueue { fun enqueue(cmd: Command, delay: Duration = Duration.ZERO); fun cancel(id: String) }

// data/backend — Abstract Factory
interface BackendFactory {
    fun auth(): AuthService
    fun storage(): MediaStorage
    fun realtime(): RealtimeChannel
    fun remote(): RemoteDataSource
}
```

## 7. Diyagram planı (`docs/diagrams/*.puml`, PlantUML)

| Dosya | İçerik |
|---|---|
| `usecase.puml` | Aktörler: Üye, Yönetici, Misafir, Zamanlayıcı (sistem). Yaklaşık 14 use case. "Fotoğraf Yükle" `«include»` "EXIF Oku", "Önizleme Üret"; "Kopya/Bulanık Temizle" `«extend»`. |
| `class-domain.puml` | Composite + State + Observer |
| `class-transfer.puml` | Decorator + Strategy + Proxy + Command |
| `class-infra.puml` | Abstract Factory + Adapter |
| `state-event.puml` | Event yaşam döngüsü (+ yükleme işi durumları) |
| `seq-guest-join.puml` | Kodla misafir katılımı |
| `seq-upload.puml` | Yükleme: kalite filtresi → decorator hattı → storage policy → realtime bildirim |
| `seq-preview-original.puml` | Önizleme gezinti ve orijinal indirme (Proxy) |
| `seq-swipe-save.puml` | Swipe-to-save (Command kuyruğu) |
| `seq-event-end.puml` | Zamanlayıcı → State geçişi → bildirim → TTL silme |
| `component.puml` | Android uygulaması, Supabase servisleri, GitHub Actions → APK |

Class diyagramlarında her sınıfın üstüne kalıp rolünü yaz (`«Subject»`, `«ConcreteState»`, `«Decorator»` …).
Süre kısıtlıysa asgari set: `usecase`, `class-domain`, `state-event`, ve 3 sequence (`upload`, `preview-original`, `event-end`).

---

## 8. Yol haritası

> Süreler tahmindir, teslim tarihi netleşince güncellenecek.

### Faz 0 — Kapsam kilidi (1–2 gün)

- [ ] **T0.1** §2'deki kapsamı onayla, değiştireceklerini bu dosyada güncelle.
- [ ] **T0.2** `docs/user-stories.md`: rol başına 3–5 kullanıcı hikâyesi.
- [ ] **T0.3** `docs/diagrams/usecase.puml`

**Bitti sayılır:** Use Case diyagramı hikâyelerle uyumlu, kapsam yazılı.

### Faz 1 — Tasarım, henüz kod yok (3–4 gün)

- [ ] **T1.1** `class-domain.puml` (Composite + State + Observer)
- [ ] **T1.2** `state-event.puml`
- [ ] **T1.3** 5 sequence diyagramı (§7)
- [ ] **T1.4** `class-transfer.puml` ve `class-infra.puml`
- [ ] **T1.5** `docs/pattern-decisions.md`: her kalıp için *sorun → kalıp → neden → alternatif → kullanılmasaydı ne olurdu*
- [ ] **T1.6** `component.puml`

**Bitti sayılır:** Diyagramlar birbiriyle tutarlı (aynı sınıf adları). Her kalıp için gerekçe yazılı.

### Faz 2 — İskelet + CI (1–2 gün)

- [ ] **T2.1** Android Studio'da Kotlin + Compose projesi aç (`minSdk 29`), §4'teki paket iskeletini boş dosyalarla kur.
- [ ] **T2.2** Hilt, Navigation Compose, tema, boş ana ekran ("Klasörlerim" listesi).
- [ ] **T2.3** `BackendFactory` arayüzleri + `FakeBackendFactory` (bellek + yerel dosya).
- [ ] **T2.4** GitHub Actions workflow (§9). README'ye "APK nasıl indirilir" notu.

**Bitti sayılır:** Actions'ın ürettiği APK telefonda açılıyor, ana ekran görünüyor, CI yeşil.

### Faz 3 — Dikey dilimler (kalıp başına bir dilim)

**3A — Klasörler (F1): Composite, Proxy, Observer**
- [ ] **T3A.1** `GalleryNode` / `Album` / `MediaItem` + birim testler (özyinelemeli sayım ve boyut)
- [ ] **T3A.2** `Role` (Admin/Uploader/Viewer) + `AccessControlProxy` + testler (viewer yükleyemez/silemez)
- [ ] **T3A.3** `FolderChannel` (Observer) + `GalleryViewModel`; Fake realtime ile iki "cihaz" simülasyonu
- [ ] **T3A.4** Ekranlar: klasör listesi, klasör detayı, alt albüm, medya ekleme
- [ ] **T3A.5** Davet: 6 haneli kod ile klasöre katıl

**3B — Etkinlik (F2): State, Builder/Factory**
- [ ] **T3B.1** `EventState` dört durum + `Clock` enjeksiyonlu geçiş testleri
- [ ] **T3B.2** `EventBuilder` (doğrulama: bitiş > başlangıç) + `SpaceFactory`
- [ ] **T3B.3** Süre dolumu: WorkManager/Fake zamanlayıcı → `Ended` → `Expired` + temizlik
- [ ] **T3B.4** Anonim misafir girişi (Fake auth), kodla katılım
- [ ] **T3B.5** Ekranlar: etkinlik başlat, kod gösterimi, geri sayım

**3C — Transfer (F3, F4, F5): Decorator, Strategy, Proxy**
- [ ] **T3C.1** `StoragePolicy`: `Temporary72h` / `PermanentArchive` + testler
- [ ] **T3C.2** Yükleme hattı: `RawUploader`, `ExifExtractingUploader`, `ThumbnailUploader` (~50 KB WebP), `RetryUploader`
- [ ] **T3C.3** `OriginalMediaProxy`: galeride sadece thumbnail, tam ekran/indir deyince orijinal + cache
- [ ] **T3C.4** **Spike (önce bunu yap):** `ACCESS_MEDIA_LOCATION` + `MediaStore.setRequireOriginal()` ile GPS'in okunabildiğini gerçek telefonda doğrula. Android 10+ varsayılan olarak GPS'i gizler.
- [ ] **T3C.5** `GalleryWriter` (MediaStore): indirilen dosya çekildiği tarihte, orijinal EXIF ile galeriye yazılır

**Bitti sayılır (Faz 3):** Fake backend ile uçtan uca akış çalışıyor: klasör aç, etkinlik başlat, fotoğraf yükle, diğer "cihazda" gör, orijinali indir. Her kalıp için en az bir birim test var.

### Faz 4 — Deneyim özellikleri

- [ ] **T4.1** Swipe ekranı (F7): sağ = `DownloadCommand` kuyruğa, sol = pas. Üçerli paralel indirme.
- [ ] **T4.2** `QualityCheck`: `PerceptualHashDuplicateCheck` (pHash + Hamming) ve `LaplacianBlurCheck`. Yükleme öncesi özet diyaloğu.
- [ ] **T4.3** F6-lite: `UploadCommand` 2 dk gecikmeli, bildirimde iptal.
- [ ] **T4.4** Reaksiyonlar (Observer, `ReactionType` Flyweight), `EngagementScorer` (indirme×3 + emoji×1), "En İyi 10" ekranı

**Bitti sayılır:** Üç ekran akışı demoda sorunsuz çalışıyor, her kalıp için birim test var.

### Faz 5 — Cila ve teslim

- [ ] **T5.1** (Zaman kalırsa) `SupabaseBackendFactory`: aynı arayüzler, sadece adaptörler. Domain kodu değişmemeli, bu kalıbın kanıtı olur.
- [ ] **T5.2** Diyagramları koda göre güncelle (sınıf adları birebir uyumlu)
- [ ] **T5.3** Rapor: mimari, kalıp gerekçeleri, kullanılmayan kalıplar, gelecek çalışma (F8, P2P)
- [ ] **T5.4** Sunum ve demo senaryosu (Fake backend ile internetsiz çalışır)

---

## 9. GitHub Actions workflow (`.github/workflows/android.yml`)

```yaml
name: Android CI
on:
  push:
    branches: [main]
  pull_request:

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '17'
      - uses: gradle/actions/setup-gradle@v4
      - run: chmod +x gradlew
      - run: ./gradlew testDebugUnitTest assembleDebug
      - uses: actions/upload-artifact@v4
        with:
          name: app-debug
          path: app/build/outputs/apk/debug/app-debug.apk
```

Action sürüm numaralarını (`@v4`) yazarken güncel sürümle değiştir. Release imzalama gerekmiyor, debug APK yeterli.

## 10. Çalışma kuralları (kod yazan ajan için)

1. Göreve başlamadan önce ilgili bölümü (§4, §5, §6) oku.
2. Kalıbı yalnızca §5'te belirtilen yerde uygula. Yeni kalıp ekleme, gereksiz soyutlama yazma.
3. `domain/` içine Android import'u koyma.
4. Her görev = kod + birim test + (sınıf ekleniyor/değişiyorsa) ilgili `.puml` güncellemesi.
5. Zamana bağlı her şey `Clock` üzerinden.
6. Küçük commit'ler. Mesaj biçimi: `feat(domain): add Album composite`.
7. Bir görev yol haritasıyla çelişiyorsa uygulamadan önce sor ve bu dosyayı güncelle.

## 11. Açık sorular

- Teslim tarihi ve ekip büyüklüğü → fazların gün sayıları buna göre ayarlanacak.
- Uygulama adı ve paket adı (şimdilik `ortakgaleri` geçici).
- Hoca belirli kalıpları zorunlu tutuyor mu? Tutuyorsa §5 buna göre güncellenir.

## 12. İlk prompt önerisi

> `@docs/ROADMAP.md` dosyasını oku. Faz 2'yi (T2.1–T2.4) uygula: Kotlin + Compose projesi, §4'teki paket iskeleti, Hilt, Fake backend arayüzleri ve GitHub Actions workflow'u. Bitince "Bitti sayılır" kriterini tek tek kontrol et.
