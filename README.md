# Synchron Ortak Galeri

Arkadaş grupları ve etkinlikler için geliştirilmiş, **Clean Architecture + MVVM** mimarisine ve **Supabase (Postgres + Storage)** bulut altyapısına sahip native Android (Kotlin + Jetpack Compose) fotoğraf paylaşım uygulamasıdır.

## Özellikler

- **Giriş Ekranı:** **Yönetici** (şifre: `1234`) ve **Misafir** (isim + opsiyonel 6 haneli klasör kodu) rolleri.
- **Yönetici Yetkileri:** Klasör/etkinlik oluşturma ve silme, alt albüm ekleme, fotoğraf yükleme/silme.
- **Misafir Yetkileri:** Fotoğraf yükleme, tam ekran görüntüleme, emoji reaksiyon ve **tek tıkla klasörün tümünü indirme** (`Pictures/OrtakGaleri/<Klasör>`).

## Rapor ve UML Dokümanları

- **Tasarım Kalıpları Rapor Rehberi (Hangi dosya/sınıfta ne kullanıldı):** [docs/pattern-decisions.md](docs/pattern-decisions.md)
- **Kullanıcı Hikâyeleri:** [docs/user-stories.md](docs/user-stories.md)
- **PlantUML Diyagramları:** `docs/diagrams/*.puml`

## APK İndirme (GitHub Actions)

1. GitHub deposunda **Actions** sekmesini açın.
2. En son yeşil **Android CI** çalışmasına girin.
3. **Artifacts** altından `app-debug` dosyasını indirip `.apk` olarak kurun.
