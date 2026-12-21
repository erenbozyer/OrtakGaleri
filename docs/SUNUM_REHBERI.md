# Sunum Rehberi — Synchron Ortak Galeri (Tasarım Kalıpları)

Bu dosya, sunumda **"Hangi tasarım kalıbını nerede, nasıl ve ne amaçla kullandık?"** sorusuna akıcı, net ve teknik açıdan eksiksiz cevap verebilmen için hazırlanmıştır.

---

## 1. Açılış Konuşması (30 Saniye)

> *"Synchron Ortak Galeri, arkadaş grupları ve etkinlikler için geliştirilmiş Kotlin + Jetpack Compose tabanlı bir Android fotoğraf paylaşım uygulamasıdır. Projeyi Clean Architecture + MVVM mimarisiyle kurduk; `domain/` katmanını tamamen saf Kotlin olarak Android'den izole ettik ve veritabanı/depolama olarak Supabase (Postgres + Storage) kullandık. Tasarım kalıplarını 'olsun diye' değil, yalnızca gerçek bir mimari sorunu çözmek için kullandık."*

---

## 2. Çekirdek Tasarım Kalıpları (8 Adet)

### 1. Composite
- **Nerede?** `domain/model/GalleryNode.kt` (`GalleryNode` arayüzü, `Album` [Composite], `MediaItem` [Leaf])
- **Ne Amaçla?** Klasör, alt albüm ve fotoğraf ağacına tek bir arayüz üzerinden davranabilmek.
- **Nasıl Çalışıyor?**
  - `MediaItem` (yaprak): `mediaCount() = 1`, `totalSizeBytes() = sizeBytes`, `flattenMedia() = listOf(this)`.
  - `Album` (bileşik): Altındaki çocukların `mediaCount()`, `totalSizeBytes()` ve `flattenMedia()` değerlerini özyinelemeli (recursive) toplar.
  - Misafir **"Tümünü İndir"** dediğinde `rootAlbum.flattenMedia()` tüm alt albümlerdeki fotoğrafları tek listede toplar.
- **Sunum Cümlesi:** *"Klasör içinde sınırsız alt albüm ve fotoğraf olabildiği için, UI'da 'bu klasör mü fotoğraf mı' diye kontrol yazmak yerine Composite kalıbıyla ağacın tamamını tek arayüzden sayıyor, boyutlandırıyor ve toplu indiriyoruz."*

---

### 2. State
- **Nerede?** `domain/state/EventState.kt` (`EventState`, `ScheduledState`, `ActiveState`, `EndedState`, `ExpiredState`)
- **Ne Amaçla?** Zaman ayarlı etkinliklerin yaşam döngüsü boyunca (Başlamadı → Aktif → Bitti → Süresi Doldu) değişen yükleme/indirme izinlerini dağınık `if/when` blokları olmadan yönetmek.
- **Nasıl Çalışıyor?**
  - Her durum kendi `canUpload()`, `canDownload()`, `canView()` ve `next(now, startsAt, endsAt)` metodunu uygular.
  - Zaman bağımlılığı `Clock` (`domain/time/Clock.kt`) arayüzüyle enjekte edildiği için durum geçişleri birim testlerinde deterministik test edilir.
- **Sunum Cümlesi:** *"Etkinlik Aktifken yükleme açık, Bittiğinde sadece indirme açık, Süresi Dolduğunda her şey kapalı. Bu kuralları her serviste `if` ile kontrol etmek yerine State kalıbıyla her durumun kendi sınıfına verdik."*

---

### 3. Strategy
- **Nerede?**
  - `domain/strategy/StoragePolicy.kt` (`Temporary72hPolicy`, `PermanentArchivePolicy`)
  - `domain/strategy/QualityCheck.kt` (`DuplicateNameOrSizeCheck`, `MinResolutionCheck`, `CompositeQualityCheck`)
  - `domain/strategy/EngagementScorer.kt` (`WeightedEngagementScorer`, `ReactionFirstScorer`)
- **Ne Amaçla?** Değişebilen iş algoritmalarını (depolama süresi, yükleme öncesi kalite/kopya kontrolü, puanlama) mevcut kodu bozmadan değiştirilebilir tutmak (Açık-Kapalı Prensibi / OCP).
- **Nasıl Çalışıyor?** Yükleme öncesi `TransferFacade.checkQuality(...)` seçili `QualityCheck` stratejisini çalıştırır; klasör/etkinlik oluşturulurken seçilen `StoragePolicy` dosyanın `expiresAt` tarihini belirler.
- **Sunum Cümlesi:** *"72 saatlik geçici depolama ile kalıcı arşiv politikasını, ayrıca kopya/düşük çözünürlük kontrollerini Strategy kalıbıyla ayırdık; yeni bir kural eklemek için mevcut sınıflara dokunmuyoruz."*

---

### 4. Decorator
- **Nerede?** `domain/repository/GalleryContracts.kt` (`MediaUploader`) ve `data/upload/UploadDecorators.kt` (`RawUploader`, `ExifExtractingUploader`, `ThumbnailUploader`, `RetryUploader`)
- **Ne Amaçla?** Fotoğraf yükleme sürecindeki bağımsız adımları (EXIF okuma, 480px JPEG önizleme üretimi, hata durumunda yeniden deneme) birbirine karıştırmadan ve alt sınıf patlaması yaşamadan zincirlemek.
- **Nasıl Çalışıyor?** `di/AppModule.kt` içinde zincir şu sırayla sarılır:
  `RetryUploader(ThumbnailUploader(ExifExtractingUploader(RawUploader)))`
  Her katman kendi işini yapıp `inner.upload(...)` çağrısına devreder.
- **Sunum Cümlesi:** *"Yükleme işleminde EXIF okuma, küçük önizleme üretme ve ağ hatasında tekrar deneme adımlarını tek bir dev fonksiyona yazmak yerine Decorator ile katman katman sardık."*

---

### 5. Proxy (Protection + Virtual & Caching)
- **Nerede?**
  - **Protection Proxy:** `data/proxy/AccessControlProxy.kt` (`AccessControlProxy` → `RealGalleryActions`)
  - **Virtual + Caching Proxy:** `data/proxy/OriginalMediaProxy.kt` (`OriginalMediaProxyManager`)
- **Ne Amaçla?**
  1. Rol ve etkinlik yetki kontrolünü gerçek iş mantığından ayırmak.
  2. Orijinal yüksek boyutlu fotoğrafları liste ekranında indirmemek; yalnızca kullanıcı istediğinde çekip önbelleğe almak.
- **Nasıl Çalışıyor?**
  - `AccessControlProxy`, Yönetici (`ADMIN`) ve Misafir (`GUEST`) yetkilerini (`deleteSpace`, `deleteMedia`, `createSubAlbum` sadece Yönetici) ve `EventState` kurallarını kontrol eder; izin yoksa `AccessDeniedException` fırlatır.
  - `OriginalMediaProxyManager`, indirilen orijinal baytları `ConcurrentHashMap` içinde önbellekler; aynı fotoğraf tekrar istenirse ağa çıkmadan önbellekten döner (MockK birim testinde `coVerify(exactly = 1)` ile kanıtlandı).
- **Sunum Cümlesi:** *"İki farklı Proxy kullandık: `AccessControlProxy` Yönetici/Misafir yetkilerini gerçek servislerden izole ederken, `OriginalMediaProxyManager` orijinal fotoğrafı yalnızca indirme anında çekip önbellekleyerek veri tasarrufu sağlıyor."*

---

### 6. Observer
- **Nerede?** `domain/observer/FolderChannel.kt` (`FolderChannel` [Subject], `FolderObserver` [Observer]) ve `presentation/MainViewModel.kt`
- **Ne Amaçla?** Yeni fotoğraf yüklendiğinde, alt albüm eklendiğinde, reaksiyon bırakıldığında veya etkinlik durumu değiştiğinde UI katmanının veri katmanına sıkı bağlanmadan güncellenmesi.
- **Nasıl Çalışıyor?** `RealGalleryActions` işlemleri bitirdiğinde `FolderChannel.publish(event)` ile olay yayınlar; abone olan `MainViewModel` ve diğer gözlemciler olayları alır.
- **Sunum Cümlesi:** *"Veri katmanı UI'ı tanımadan `FolderChannel` üzerinden olay yayınlıyor; ViewModel abone olarak değişikliklerden haberdar oluyor."*

---

### 7. Command
- **Nerede?** `domain/command/Command.kt` (`Command`, `UploadCommand`, `DownloadCommand`, `CommandQueue`)
- **Ne Amaçla?** Yükleme ve toplu indirme işlemlerini nesneleştirerek kuyruğa almak, gecikmeli çalıştırmak, iptal etmek ve hata durumunda yeniden denemek.
- **Nasıl Çalışıyor?** Misafir **"Tümünü İndir"** butonuna bastığında `TransferFacade`, klasördeki her fotoğraf için bir `DownloadCommand` üretip `CommandQueue.enqueue(...)` ile sıraya alır; kullanıcı isterse komutu `cancel(id)` veya `retry(id)` ile yönetebilir.
- **Sunum Cümlesi:** *"Toplu indirme ve yükleme işlemlerini Command nesnelerine dönüştürüp `CommandQueue` üzerinden sıraya alıyoruz; böylece her işlem iptal edilebilir ve tekrar denenebilir hale geliyor."*

---

### 8. Abstract Factory
- **Nerede?** `data/backend/BackendFactory.kt` ve `data/backend/supabase/SupabaseBackendFactory.kt` (`SupabaseAuthService`, `SupabaseMediaStorage`, `SupabaseRealtimeChannel`, `SupabaseRemoteDataSource`)
- **Ne Amaçla?** Kimlik doğrulama, dosya depolama, gerçek zamanlı kanal ve veritabanı erişimini uyumlu bir servis ailesi olarak tek bir fabrika arkasında soyutlamak.
- **Projeye Somut Faydası (Çok Önemli!):**
  > *"Projeye başlarken iş mantığını ve testleri bellek içi çalışan bir prototip fabrika üzerinde geliştirdik. Daha sonra gerçek çoklu cihaz paylaşımı için `SupabaseBackendFactory` sınıfını yazıp `AppModule.kt` içinde tek satırda bağladık. `domain/` ve `presentation/` katmanlarında **tek satır iş mantığı değiştirmeden** uygulamayı canlı Supabase Postgres + Storage'a taşıdık — Abstract Factory'nin gücü tam olarak budur."*

---

## 3. Destekleyici Kalıplar (4 Adet)

| Kalıp | Dosya / Sınıf | Ne İşe Yarar? |
|---|---|---|
| **Builder** | `domain/factory/EventBuilder.kt` | Çok parametreli `Event` oluştururken bitiş > başlangıç tarihini ve 6 haneli sayısal kodu doğrular |
| **Factory Method** | `domain/factory/EventBuilder.kt` (`SpaceFactory`) | `Folder` ve `Event` üretimini tek merkezden (`createFolder`, `createEvent`) yönetir |
| **Flyweight** | `domain/model/Reaction.kt` (`ReactionFlyweightFactory`) | Emoji reaksiyon nesnelerini (`❤️`, `🔥`, `😂`, `👏`) bellekte paylaşarak tekrar nesne üretimini önler |
| **Facade** | `data/facade/TransferFacade.kt` | `QualityCheck`, `AccessControlProxy` ve `CommandQueue` karmaşıklığını `MainViewModel`'den gizleyip tek arayüz sunar |

---

## 4. Bilerek Kullanılmayan Kalıplar (Hoca Sorarsa!)

- **Prototype:** Karmaşık derin kopyalama gerektiren bir nesne hiyerarşisi yok; Kotlin `data class.copy()` yeterli.
- **Bridge:** Birbirinden bağımsız değişen iki ayrı soyutlama/implementasyon ekseni yok; arka uç değişimi için `BackendFactory` (Abstract Factory) yeterli.

---

## 5. Sunumda Canlı Demo Sırası (2 Dakika)

1. **Giriş Ekranı:** Önce **Yönetici** (şifre: `1234`) ile gir → yeni bir klasör ve alt albüm oluştur, 6 haneli kodu göster (`Factory Method` + `Composite`).
2. **Çoklu Fotoğraf Yükleme:** Galeriden 2–3 fotoğraf seçip yükle → EXIF + 480px JPEG önizleme + orijinal yükleme (`Decorator` + `Supabase Storage`).
3. **Çıkış & Misafir Girişi:** Çıkış yap, **Misafir** olarak yanlış kod gir (hiç klasör görünmediğini göster), sonra doğru 6 haneli kodla katıl (`AccessControlProxy`).
4. **Tek Tıkla Tümünü İndir:** Misafir ekranında **Tümünü İndir** butonuna bas → `Composite.flattenMedia()` + `CommandQueue` + `MediaStoreSaver` ile fotoğrafların telefon galerisine (`Pictures/OrtakGaleri`) kaydedildiğini göster.
