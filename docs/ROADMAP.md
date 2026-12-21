# Ortak Galeri — Proje Yol Haritası (Express Tasarım Kalıpları Sürümü)

> **Durum:** Uygulama, birim testleri, PlantUML diyagramları, karar dokümanları ve GitHub Actions CI pipeline'ı tamamlandı.

## 1. Kapsam (1–2 Günlük Teslim İçin Optimize Edildi)

- **Tamamlanan Çekirdek Kalıplar (8/8 + 4 Destekleyici):**
  - **Composite:** `GalleryNode`, `Album`, `MediaItem`
  - **State:** `EventState` (`ScheduledState`, `ActiveState`, `EndedState`, `ExpiredState`) + `MutableClock`
  - **Strategy:** `StoragePolicy`, `QualityCheck`, `EngagementScorer`
  - **Decorator:** `RetryUploader(ThumbnailUploader(ExifExtractingUploader(RawUploader)))`
  - **Proxy:** `AccessControlProxy` (Protection), `OriginalMediaProxyManager` (Virtual + Caching)
  - **Observer:** `FolderChannel`, `FolderObserver`, `MainViewModel`
  - **Command:** `CommandQueue`, `UploadCommand`, `DownloadCommand`
  - **Abstract Factory:** `BackendFactory` → `FakeBackendFactory`
  - **Destekleyici:** `EventBuilder` (Builder), `SpaceFactory` (Factory Method), `ReactionFlyweightFactory` (Flyweight), `TransferFacade` (Facade)
- **Kapsam Dışı ("Gelecek Çalışma"):**
  - `SupabaseBackendFactory` (aynı `BackendFactory` arayüzüne adaptör olarak eklenecek)
  - Room + WorkManager arka plan kalıcılığı
  - Cihaz içi yüz kümeleme (F8), P2P Yan Yana Modu, MP4 özet

## 2. Kontrol Listesi

- [x] `domain/` saf Kotlin (sıfır `android.*` import)
- [x] Tüm tasarım kalıpları için birim testleri (`DomainPatternsTest`, `DataPatternsTest`)
- [x] Canlı "Kalıplar" monitörü + Rol değiştirici + Zaman simülatörü içeren Compose UI
- [x] PlantUML diyagramları (`docs/diagrams/*.puml`) ve karar matrisi (`docs/pattern-decisions.md`)
- [x] GitHub Actions CI (`.github/workflows/android.yml`)
