# Ortak Galeri — Tasarım Kalıpları Odaklı Android Projesi

Arkadaş grupları ve etkinlikler için tasarlanmış, **Clean Architecture + MVVM** yapısında ve **Yazılım Tasarımı ve Mimarisi** dersindeki tasarım kalıplarını canlı olarak gösterebilen native Android (Kotlin + Jetpack Compose) uygulamasıdır.

## Uygulamadaki Tasarım Kalıpları

| Kalıp | Konum | Canlı Demo Yöntemi |
|---|---|---|
| **Composite** | `domain/model/GalleryNode.kt` (`Album`, `MediaItem`) | Alt albüm ekle ve üst klasörün özyinelemeli sayı/MB toplamını izle |
| **State** | `domain/state/EventState.kt` (`Scheduled`, `Active`, `Ended`, `Expired`) | Üst bardaki **+12s / +72s** butonlarıyla etkinlik durumunu ilerlet |
| **Strategy** | `domain/strategy/` (`StoragePolicy`, `QualityCheck`, `EngagementScorer`) | "Bulanık Test" / "Kopya Test" yükle veya Ayıklama sekmesinde "Strateji Değiştir" |
| **Decorator** | `data/upload/UploadDecorators.kt` (`Retry → Thumbnail → Exif → Raw`) | Galeri sekmesinde fotoğraf yükle ve Decorator izini ekranda gör |
| **Proxy** | `data/proxy/AccessControlProxy.kt` & `OriginalMediaProxy.kt` | Üst bardan **İzleyici** rolüne geçip yükleme/silme dene; önizlemeden **Orijinali İndir** |
| **Observer** | `domain/observer/FolderChannel.kt` | Her ekleme/reaksiyon/durum geçişinde **Kalıplar** sekmesindeki canlı bildirimi gör |
| **Command** | `domain/command/Command.kt` (`CommandQueue`, `UploadCommand`, `DownloadCommand`) | Ayıklama veya 10s gecikmeli yükleme ile kuyruktan **İptal / Tekrar** yap |
| **Abstract Factory** | `data/backend/BackendFactory.kt` & `FakeBackendFactory.kt` | Sağlayıcı ailesi (`Auth`, `Storage`, `Realtime`, `Remote`) tek fabrikadan üretilir |
| **Builder & Factory** | `domain/factory/EventBuilder.kt` (`SpaceFactory`, `EventBuilder`) | Alanlar sekmesinden **+ Etkinlik** / **+ Klasör** oluştur |
| **Flyweight** | `domain/model/Reaction.kt` (`ReactionFlyweightFactory`) | Fotoğraf detayında emoji reaksiyon ekle |
| **Facade** | `data/facade/TransferFacade.kt` | ViewModel yükleme/indirme/sıralamayı tek cephe üzerinden çağırır |

## APK Nasıl İndirilir? (GitHub Actions)

1. GitHub deposunda **Actions** sekmesine girin.
2. En son yeşil **Android CI** çalışmasını açın.
3. **Artifacts** bölümünden `app-debug` dosyasını indirip `.apk` dosyasını Android telefona kurun.

## Dokümantasyon ve UML Diyagramları

- Karar matrisi: `docs/pattern-decisions.md`
- Kullanıcı hikâyeleri: `docs/user-stories.md`
- PlantUML diyagramları: `docs/diagrams/*.puml`
