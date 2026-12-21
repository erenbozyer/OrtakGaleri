# Kullanıcı Hikâyeleri

## Yönetici (`Role.ADMIN`)
1. Yönetici girişiyle uygulamaya girerim.
2. Yeni ortak klasör veya zaman ayarlı etkinlik oluşturabilirim (`SpaceFactory`, `EventBuilder`).
3. Klasörleri ve içindeki fotoğrafları silebilirim (`AccessControlProxy`).
4. Klasör içine alt albüm ekleyebilirim (`Composite`).

## Misafir (`Role.GUEST`)
1. Adım ve 6 haneli davet koduyla (veya doğrudan misafir olarak) giriş yaparım.
2. Klasörlerdeki fotoğrafları görebilir ve kendi galerimden yeni fotoğraf yükleyebilirim (`Decorator`, `QualityCheck`).
3. Tek dokunuşla **"Tümünü İndir"** diyerek klasördeki tüm fotoğrafları cihaz galerime kaydedebilirim (`Composite` + `CommandQueue` + `MediaStoreSaver`).
4. Fotoğraflara emoji reaksiyon bırakabilirim (`Flyweight`).
