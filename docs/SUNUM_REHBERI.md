# Sunum Rehberi — Synchron Ortak Galeri (Sözel Anlatım)

Bu dosya, sunumda teknik dosya yollarına boğulmadan her tasarım kalıbını **"uygulamanın neresinde, hangi problemi çözdü, nasıl işe yaradı"** şeklinde doğal bir dille anlatabilmen için hazırlanmıştır.

---

## 1. Kısa Açılış (Nasıl Başlarsın?)

> *"Geliştirdiğimiz **Synchron Ortak Galeri** uygulaması, arkadaş gruplarının ve etkinlik katılımcılarının fotoğraflarını kalite kaybı olmadan ortak bir alanda toplayıp tek tıkla indirebilmesini sağlıyor. Uygulamayı geliştirirken tasarım kalıplarını 'olsun diye' değil, doğrudan karşılaştığımız gerçek yazılım problemlerini çözmek için kullandık."*

---

## 2. Hangi Kalıbı Nerede, Nasıl ve Ne Amaçla Kullandık?

### 1. Composite (Ağaç Yapısı)
- **Nerede ve Nasıl İşe Yaradı?**
  Uygulamada bir klasörün içinde hem doğrudan fotoğraflar hem de başka alt albümler olabiliyor; alt albümlerin içinde de yine fotoğraflar ve başka albümler bulunabiliyor.
- **Ne Amaçla Kullandık?**
  Misafir **"Tümünü İndir"** butonuna bastığında ya da ana ekranda bir klasörün toplam kaç fotoğraf ve kaç MB tuttuğu hesaplanırken *"bu öğe fotoğraf mı yoksa alt albüm mü"* diye ayrı ayrı kontrol yazmak yerine, **Composite** kalıbı sayesinde hem tekil fotoğrafa hem de alt albüme aynı şekilde davranabildik. Böylece tüm klasör ağacını tek bir çağrıyla dolaşıp sayabiliyor ve tek tıkla indirebiliyoruz.

---

### 2. State (Durum Makinesi)
- **Nerede ve Nasıl İşe Yaradı?**
  Etkinlik odalarının zamanla değişen bir ömrü var: etkinlik henüz başlamamış olabilir, aktif olabilir, süresi bitmiş olabilir ya da 72 saatlik bekleme süresi dolup tamamen kapanmış olabilir.
- **Ne Amaçla Kullandık?**
  *"Şu an fotoğraf yüklenebilir mi?"* veya *"İndirme açık mı?"* gibi kuralları uygulamanın her yerinde dağınık `if/else` bloklarıyla kontrol etmek yerine **State** kalıbını kullandık. Her durum kendi kurallarını biliyor; zaman ilerledikçe etkinlik bir sonraki duruma otomatik geçiyor ve izinler kendiliğinden güncelleniyor.

---

### 3. Strategy (Değiştirilebilir Kurallar)
- **Nerede ve Nasıl İşe Yaradı?**
  Kullanıcı fotoğraf yüklerken kalite ve kopya kontrolünden geçiyor; ayrıca bir klasör açılırken verilerin 72 saat mi yoksa kalıcı mı tutulacağı seçiliyor.
- **Ne Amaçla Kullandık?**
  Bu kuralları doğrudan yükleme kodunun içine gömmek yerine **Strategy** kalıbıyla dışarıdan değiştirilebilir hale getirdik. Örneğin kopya fotoğraf kontrolü ile düşük çözünürlük kontrolü birbirinden bağımsız stratejiler olarak çalışıyor; yarın yeni bir filtre (örneğin bulanıklık kontrolü) eklemek istediğimizde mevcut yükleme koduna hiç dokunmadan yeni stratejiyi takabiliyoruz.

---

### 4. Decorator (Katmanlı Yükleme Hattı)
- **Nerede ve Nasıl İşe Yaradı?**
  Kullanıcı galeriden fotoğraf seçip **Yükle** dediğinde fotoğraf doğrudan sunucuya atılmıyor; önce EXIF bilgileri okunuyor, ardından liste ekranında hızlı açılması için küçük JPEG önizlemesi üretiliyor, en son orijinal dosya yükleniyor ve ağ hatası olursa işlem tekrar deneniyor.
- **Ne Amaçla Kullandık?**
  Tüm bu adımları tek bir devasa yükleme fonksiyonunun içine sıkıştırmak yerine **Decorator** kalıbıyla her adımı bağımsız bir katman olarak sardık. Böylece yeniden deneme, önizleme üretme ve EXIF okuma işlemleri birbirinden habersiz, temiz ve sırası kolayca değiştirilebilir şekilde çalışıyor.

---

### 5. Proxy (Yetki Koruması ve Önbellekli Önizleme)
- **Nerede ve Nasıl İşe Yaradı?**
  Uygulamada iki farklı yerde karşımıza çıktı:
  1. **Yetki Kontrolü (Protection Proxy):** Yönetici klasör ve fotoğraf silebilirken, Misafir sadece fotoğraf yükleyip indirebiliyor.
  2. **Orijinal Fotoğraf İndirme (Virtual & Caching Proxy):** Galeri listesi açılırken yüksek boyutlu orijinal fotoğraflar hemen indirilmiyor; sadece hafif önizlemeler gösteriliyor.
- **Ne Amaçla Kullandık?**
  Yetki kontrollerini doğrudan klasör/fotoğraf işlemlerinin içine yazmak yerine araya bir **Protection Proxy** koyduk; böylece misafirin silme yapmaya çalışmasını iş mantığına ulaşmadan engelliyoruz. **Virtual Proxy** ise orijinal fotoğrafı yalnızca kullanıcı indir dediğinde sunucudan çekip önbelleğe alıyor; aynı fotoğraf tekrar istendiğinde ağa çıkmadan doğrudan önbellekten vererek hem hız hem veri tasarrufu sağlıyor.

---

### 6. Observer (Anlık Bildirim)
- **Nerede ve Nasıl İşe Yaradı?**
  Bir kullanıcı yeni fotoğraf yüklediğinde, alt albüm eklediğinde veya bir fotoğrafa emoji bıraktığında ekranın bundan haberdar olması gerekiyor.
- **Ne Amaçla Kullandık?**
  Veri katmanının arayüz katmanını doğrudan tanımasına gerek kalmadan, gerçekleşen olayları yayınlayabilmesi için **Observer** kalıbını kullandık. Arayüz bu kanala abone oluyor ve bir değişiklik yayınlandığında gevşek bağlı (loosely coupled) şekilde güncelleniyor.

---

### 7. Command (Kuyruğa Alma ve İptal)
- **Nerede ve Nasıl İşe Yaradı?**
  Kullanıcı **"Tümünü İndir"** butonuna bastığında klasördeki tüm fotoğrafların sırayla indirilip telefon galerisine kaydedilmesi gerekiyor.
- **Ne Amaçla Kullandık?**
  Her indirme veya yükleme işini doğrudan çalıştırmak yerine **Command** kalıbıyla birer görev nesnesine dönüştürüp kuyruğa aldık. Bu sayede toplu indirme işlemlerini sıraya sokabiliyor, takip edebiliyor, gerektiğinde iptal edebiliyor veya hata alan bir indirmeyi yeniden deneyebiliyoruz.

---

### 8. Abstract Factory (Bulut Altyapısına Kolay Geçiş)
- **Nerede ve Nasıl İşe Yaradı?**
  Uygulamanın kimlik doğrulama, fotoğraf depolama ve veritabanı okuma/yazma işlemleri tek bir soyut fabrika arayüzü arkasına alındı.
- **Ne Amaçla Kullandık (Projedeki En Büyük Faydası):**
  Projeye başlarken iş kurallarını ve arayüzü hızlıca test edebilmek için geçici bir bellek içi yapı kullanmıştık. Ardından uygulamayı gerçek çoklu cihazda çalıştırmak için **Supabase** (Postgres + Storage) entegrasyonunu ekledik. Tüm veri servisleri **Abstract Factory** üzerinden üretildiği için, iş kurallarımızda ve ekranlarımızda **tek bir mantık değişikliği yapmadan** yalnızca fabrika sağlayıcısını değiştirerek tüm sistemi canlı Supabase bulutuna taşıyabildik.

---

## 3. Küçük Ama Etkili Yardımcı Kalıplar

- **Builder & Factory Method:** Yeni bir etkinlik kurulurken bitiş saatinin başlangıçtan önce olmamasını ve davet kodunun 6 haneli sayı olmasını tek noktada doğrulamak için kullandık.
- **Flyweight:** Fotoğraflara bırakılan `❤️`, `🔥`, `😂`, `👏` emoji reaksiyonlarının her seferinde bellekte yeniden üretilmemesi, tek bir havuzdan paylaşılması için kullandık.
- **Facade:** Arayüzün kalite kontrolü, yetki koruması ve indirme kuyruğu gibi birden fazla yapıyı tek tek çağırmak zorunda kalmaması için araya tek bir sade giriş kapısı koyduk.

---

## 4. Hoca "Neden Prototype veya Bridge Kullanmadınız?" Der İse

- **Prototype:** Karmaşık bir nesneyi sıfırdan kopyalamamızı gerektiren bir durum yoktu; Kotlin'in kendi kopyalama özelliği işimizi gördü.
- **Bridge:** Birbirinden bağımsız değişen iki ayrı soyutlama eksenimiz yoktu; veri sağlayıcısını değiştirmek için Abstract Factory yeterli oldu.

---

## 5. Sunumda 2 Dakikalık Canlı Demo Sırası

1. **Yönetici** olarak giriş yap → yeni bir klasör ve alt albüm oluştur, davet kodunu göster *(Factory Method + Composite)*.
2. Galeriden **çoklu fotoğraf** seçip yükle → EXIF okuma, küçük önizleme ve orijinal yükleme adımlarının Supabase'e gitmesini anlat *(Decorator + Strategy)*.
3. Çıkış yapıp **Misafir** olarak önce yanlış kod gir (hiçbir galeri görünmediğini göster), sonra doğru kodla katıl *(Protection Proxy)*.
4. **Tümünü İndir** butonuna bas → fotoğrafların tek tıkla telefon galerisine kaydedildiğini göster *(Composite + Command + Virtual Proxy)*.
