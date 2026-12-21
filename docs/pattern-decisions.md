# Tasarım Kalıpları Rapor Rehberi — Ortak Galeri

Bu doküman, **Ortak Galeri** uygulamasında kullanılan her tasarım kalıbının ve mimari yapının **tam olarak hangi dosya ve sınıfta** uygulandığını, **hangi problemi çözdüğünü** ve **raporda nasıl anlatılacağını** özetler.

---

## 1. Mimari Katmanlar (Clean Architecture + MVVM)

- **`domain/` (`app/src/main/java/com/example/ortakgaleri/domain/`):** Saf Kotlin katmanıdır; hiçbir `android.*` import'u içermez. İş kuralları, modeller, durum makinesi ve kalıp arayüzleri burada yer alır.
- **`data/` (`app/src/main/java/com/example/ortakgaleri/data/`):** Veri erişimi, yükleme hattı (Decorator), yetki/önbellek koruması (Proxy), cephe (Facade) ve soyut backend fabrikası (Abstract Factory) burada uygulanır.
- **`platform/` (`app/src/main/java/com/example/ortakgaleri/platform/`):** Android'e özgü `ExifInterface` okuyucusu (`AndroidExifReader`) ve `MediaStore` galeri kaydedicisi (`MediaStoreSaver`) buradadır.
- **`presentation/` (`app/src/main/java/com/example/ortakgaleri/presentation/`):** Jetpack Compose ekranları (`LoginScreen`, `SpacesTab`, `GalleryTab`) ve `MainViewModel`.
- **`di/` (`app/src/main/java/com/example/ortakgaleri/di/AppModule.kt`):** Hilt bağımlılık enjeksiyonu ile nesne ömürlerini ve kalıp zincirlerini bağlar.

---

## 2. Kullanılan Tasarım Kalıpları (Koddan Birebir Referanslar)

### 2.1 Composite (`GalleryNode`, `Album`, `MediaItem`)
- **Dosya:** `domain/model/GalleryNode.kt`
- **Çözdüğü Sorun:** Klasör, alt albüm ve tekil fotoğraflardan oluşan ağaç yapısına tek arayüz (`GalleryNode`) üzerinden davranmak.
- **Nasıl Çalışır:**
  - `MediaItem` (**Leaf**): `mediaCount() = 1`, `totalSizeBytes() = sizeBytes`, `flattenMedia() = listOf(this)`.
  - `Album` (**Composite**): Altındaki `GalleryNode` listesi üzerinde özyinelemeli olarak `mediaCount()`, `totalSizeBytes()` ve `flattenMedia()` hesaplar. Misafir **"Tümünü İndir"** dediğinde `flattenMedia()` tüm alt albümlerdeki fotoğrafları tek listede toplar.

### 2.2 State (`EventState`, `ScheduledState`, `ActiveState`, `EndedState`, `ExpiredState`)
- **Dosya:** `domain/state/EventState.kt`
- **Çözdüğü Sorun:** Etkinliklerin zaman içindeki yaşam döngüsüne göre (`Scheduled` → `Active` → `Ended` → `Expired`) yükleme, indirme ve görüntüleme kurallarının dağınık `if/else` blokları olmadan yönetilmesi.
- **Nasıl Çalışır:** Her durum sınıfı `canUpload()`, `canDownload()`, `canView()` ve `next(now, startsAt, endsAt)` metotlarını kendi kuralına göre uygular. Zaman bağımlılığı `Clock` (`domain/time/Clock.kt`) arayüzüyle soyutlandığı için durum geçişleri birim testlerinde deterministik olarak test edilir.

### 2.3 Strategy (`StoragePolicy`, `QualityCheck`, `EngagementScorer`)
- **Dosyalar:** `domain/strategy/StoragePolicy.kt`, `QualityCheck.kt`, `EngagementScorer.kt`
- **Çözdüğü Sorun:** Çalışma zamanında değiştirilebilir iş algoritmalarını açık/kapalı prensibine (OCP) uygun biçimde ayırmak.
- **Nasıl Çalışır:**
  - `StoragePolicy`: `Temporary72hPolicy` (72 saat sonra sona erer) ve `PermanentArchivePolicy` (kalıcı).
  - `QualityCheck`: `DuplicateNameOrSizeCheck`, `MinResolutionCheck` ve bunları birleştiren `CompositeQualityCheck`.
  - `EngagementScorer`: `WeightedEngagementScorer` ve `ReactionFirstScorer`.

### 2.4 Decorator (`MediaUploader` Zinciri)
- **Dosyalar:** `domain/repository/GalleryContracts.kt`, `data/upload/UploadDecorators.kt`
- **Çözdüğü Sorun:** Fotoğraf yükleme sürecindeki birbirinden bağımsız adımları (EXIF okuma, önizleme üretimi, hata durumunda yeniden deneme) alt sınıf patlaması olmadan birleştirmek.
- **Nasıl Çalışır:** `AppModule.provideMediaUploader()` içinde zincir `RetryUploader(ThumbnailUploader(ExifExtractingUploader(RawUploader)))` şeklinde kurulur. Her dekoratör kendi görevini yapıp `inner.upload(...)` çağrısına devreder.

### 2.5 Proxy (`AccessControlProxy` ve `OriginalMediaProxyManager`)
- **Dosyalar:** `data/proxy/AccessControlProxy.kt`, `data/proxy/OriginalMediaProxy.kt`
- **Çözdüğü Sorun:**
  1. **Protection Proxy (`AccessControlProxy`):** `GalleryActions` arayüzünü sararak kullanıcı rolüne (`Role.ADMIN` / `Role.GUEST`) ve `EventState` kurallarına göre yetki kontrolü yapar. Örneğin Misafir klasör veya fotoğraf silemez (`AccessDeniedException`), yalnızca Yönetici silebilir.
  2. **Virtual + Caching Proxy (`OriginalMediaProxyManager`):** Liste ekranında hafif önizleme gösterir; orijinal baytları yalnızca indirme istendiğinde `MediaStorage`'dan çeker ve `ConcurrentHashMap` önbelleğinde saklayarak tekrar indirmeyi önler.

### 2.6 Observer (`FolderChannel`, `FolderObserver`, `MainViewModel`)
- **Dosya:** `domain/observer/FolderChannel.kt`
- **Çözdüğü Sorun:** Albüme yeni fotoğraf eklendiğinde, reaksiyon bırakıldığında veya etkinlik durumu değiştiğinde UI katmanının veri katmanına sıkı bağlanmadan güncellenmesi.
- **Nasıl Çalışır:** `FolderChannel` (**Subject**) olayları `subscribe()` ile kayıtlı `FolderObserver` nesnelerine ve `SharedFlow` akışına yayınlar.

### 2.7 Command (`Command`, `UploadCommand`, `DownloadCommand`, `CommandQueue`)
- **Dosya:** `domain/command/Command.kt`
- **Çözdüğü Sorun:** Yükleme ve toplu indirme işlemlerini nesneleştirerek kuyruğa almak, iptal etmek ve yeniden denemek.
- **Nasıl Çalışır:** Misafir **"Tümünü İndir"** dediğinde klasördeki her fotoğraf için `DownloadCommand` oluşturulup `CommandQueue`'ya eklenir.

### 2.8 Abstract Factory (`BackendFactory`, `SupabaseBackendFactory`)
- **Dosyalar:** `data/backend/BackendFactory.kt`, `data/backend/supabase/SupabaseBackendFactory.kt`
- **Çözdüğü Sorun:** Kimlik doğrulama (`AuthService`), dosya depolama (`MediaStorage`), gerçek zamanlı kanal (`RealtimeChannel`) ve veri kaynağını (`RemoteDataSource`) uyumlu bir aile olarak tek fabrikadan üretmek.
- **Nasıl Sağladığı Fayda:** Uygulama geliştirme başında geçici bir bellek içi prototip fabrika üzerinde test edilmiş, ardından yalnızca `SupabaseBackendFactory` (`SupabaseAuthService`, `SupabaseMediaStorage`, `SupabaseRealtimeChannel`, `SupabaseRemoteDataSource`) yazılıp `AppModule.kt` içinde bağlanarak **domain ve presentation katmanlarında tek satır iş mantığı değiştirmeden** gerçek Supabase Postgres + Storage altyapısına geçilmiştir.

### 2.9 Destekleyici Kalıplar
- **Builder + Factory Method (`domain/factory/EventBuilder.kt`):** `EventBuilder` başlangıç/bitiş zamanı ve 6 haneli kod doğrulaması yapar; `SpaceFactory` `Folder` ve `Event` üretimini soyutlar.
- **Flyweight (`domain/model/Reaction.kt`):** `ReactionFlyweightFactory` emoji reaksiyon nesnelerini (`❤️`, `🔥`, `😂`, `👏`) bellekte paylaşır.
- **Facade (`data/facade/TransferFacade.kt`):** ViewModel'in kalite kontrolü, yetki korumalı aktarım ve toplu indirme kuyruğunu tek arayüz üzerinden çağırmasını sağlar.

---

## 3. Bilerek Kullanılmayan Kalıplar (Rapor İçin Gerekçe)

- **Prototype:** Derin kopyalama gerektiren karmaşık nesne ağacı yoktur; Kotlin `data class.copy()` yeterlidir.
- **Bridge:** Birbirinden bağımsız değişen iki ayrı soyutlama/implementasyon ekseni yoktur; `BackendFactory` soyutlaması yeterlidir.
