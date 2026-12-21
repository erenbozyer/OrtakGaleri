# Kullanıcı Hikâyeleri (Özet Kapsam)

## Yönetici (`Role.ADMIN`)
1. Yeni kalıcı ortak klasör veya zaman ayarlı etkinlik odası oluşturabilirim (`SpaceFactory`, `EventBuilder`).
2. Klasör içine alt albümler ekleyip toplam medya sayısını ve boyutunu görebilirim (`Composite`).
3. Gereksiz veya hatalı fotoğrafları silebilirim (`AccessControlProxy`).

## Yükleyici (`Role.UPLOADER`)
1. Etkinlik `Active` durumundayken fotoğraf ve alt albüm ekleyebilirim (`State` + `Proxy`).
2. Yüklemeden önce düşük çözünürlük veya kopya uyarısı alırım (`QualityCheck` Strategy).
3. Yüklemem EXIF bilgisini koruyarak önizleme üretir ve hata olursa yeniden dener (`Decorator`).

## İzleyici (`Role.VIEWER`)
1. Galeride hızlı önizlemeleri gezerim; yalnızca istediğim fotoğrafın orijinalini indiririm (`OriginalMediaProxy`).
2. Ayıklama ekranında fotoğrafları kuyruğa alıp iptal veya tekrar edebilirim (`CommandQueue`).
3. Emoji reaksiyonu bırakıp "En İyi 10" sıralamasını farklı puanlama stratejileriyle görebilirim (`Flyweight`, `EngagementScorer`).

## Misafir (`Role.GUEST`)
1. 6 haneli davet koduyla anonim giriş yapıp etkinliğe katılabilirim (`FakeAuthService`).
