# Tasarım Kalıpları Karar Matrisi — Ortak Galeri

Bu doküman, projede kullanılan tasarım kalıplarının **neden seçildiğini**, **hangi gerçek problemi çözdüğünü** ve **kullanılmasaydı ne olacağını** özetler.

## 1. Çekirdek Kalıplar

| Kalıp | Sınıflar | Çözülen Sorun | Kullanılmasaydı Ne Olurdu? |
|---|---|---|---|
| **Composite** | `GalleryNode`, `Album`, `MediaItem` | Klasör → alt albüm → fotoğraf ağacında tek arayüzle özyinelemeli `mediaCount()`, `totalSizeBytes()`, `flattenMedia()` hesaplamak | UI ve repository her yerde "alt albüm mü dosya mı" diye iç içe döngüler ve `if/is` kontrolleri yazardı |
| **State** | `EventState`, `ScheduledState`, `ActiveState`, `EndedState`, `ExpiredState` | Etkinlik ömrüne göre `canUpload()`, `canDownload()`, `canView()` ve zamanla durum geçişlerini yönetmek | Tüm servislerde dağınık `when(status)` blokları ve tutarsız kural hataları oluşurdu |
| **Strategy** | `StoragePolicy`, `QualityCheck`, `EngagementScorer` | Depolama süresi (72s vs kalıcı), kalite kontrolü ve En İyi 10 puanlama algoritmasını çalışma zamanında değiştirmek | Yeni politika veya skor formülü eklemek için mevcut sınıflar değiştirilirdi (OCP ihlali) |
| **Decorator** | `MediaUploader`, `RawUploader`, `ExifExtractingUploader`, `ThumbnailUploader`, `RetryUploader` | Yükleme aşamalarını (EXIF okuma, önizleme üretimi, yeniden deneme) birbirinden bağımsız eklemek/sıralamak | Tek dev bir `upload()` fonksiyonunda spagetti kod ve alt sınıf patlaması yaşanırdı |
| **Proxy** | `AccessControlProxy` (Protection), `OriginalMediaProxyManager` (Virtual + Caching) | Rol + etkinlik durumuna göre yetki koruması sağlamak; orijinal dosyayı yalnızca istenince indirip önbelleğe almak | Yetki kontrolleri iş mantığına sızar, liste açılırken gereksiz yere tüm orijinal fotoğraflar indirilirdi |
| **Observer** | `FolderChannel`, `FolderObserver`, `MainViewModel` | Yeni fotoğraf, albüm, reaksiyon veya durum değişiminde ekranların gevşek bağlı olarak güncellenmesi | UI ile veri katmanı birbirine sıkı sıkıya bağlanırdı |
| **Command** | `Command`, `UploadCommand`, `DownloadCommand`, `CommandQueue` | Ayıklama ve gecikmeli yükleme işlemlerini nesneleştirip kuyruğa almak, iptal ve tekrar denemeyi desteklemek | İptal edilebilir ve sıraya alınabilir transfer geçmişi kurulamazdı |
| **Abstract Factory** | `BackendFactory`, `FakeBackendFactory` (+ `AuthService`, `MediaStorage`, `RealtimeChannel`, `RemoteDataSource`) | Birbirine uyumlu backend servis ailesini tek noktadan sağlamak ve test/demo ile gerçek backend'i ayırmak | `domain` ve `presentation` doğrudan somut ağ kütüphanelerine bağımlı olurdu |

## 2. Destekleyici Kalıplar

- **Builder + Factory Method (`EventBuilder`, `SpaceFactory`):** Çok parametreli `Event` kurulumunda tarih sırası (`endsAt > startsAt`) ve 6 haneli kod doğrulamasını tek noktada yapar.
- **Flyweight (`ReactionFlyweightFactory`, `ReactionType`):** Emoji reaksiyon tanımlarını (`❤️`, `🔥`, `😂`, `👏`) bellekte paylaşır.
- **Facade (`TransferFacade`):** UI katmanının `QualityCheck`, `AccessControlProxy`, `CommandQueue` ve `EngagementScorer` karmaşıklığını bilmeden tek arayüzle çalışmasını sağlar.

## 3. Bilerek Kullanılmayan Kalıplar

- **Prototype:** Karmaşık derin kopya gerektiren prototip nesne hiyerarşisi yok; Kotlin `data class.copy()` yeterli.
- **Bridge:** İki bağımsız değişen soyutlama/implementasyon ekseni yok; `BackendFactory` soyutlaması ihtiyacı karşılıyor.
