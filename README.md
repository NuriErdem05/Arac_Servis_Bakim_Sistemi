# Araç Servis ve Bakım Yönetim Sistemi

Araç sahipleri servis randevusu alabilir, geçmiş işlemleri ve maliyetleri inceleyebilir, bir sonraki bakıma kaç gün ve kaç kilometre kaldığını görebilir. Servis ekibi aynı uygulamada takvimi yönetir, randevuları onaylar ve yapılan işlemleri kaydeder.

[Roller](#roller) · [Servis süreci](#servis-süreci) · [Kayıt silme](#kayıt-silme) · [Bakım takibi](#bakım-takibi) · [Teknik yapı](#teknik-yapı) · [Kurulum](#kurulum)

## Roller

| Rol | Yetkiler |
| --- | --- |
| **Müşteri** (`USER`) | Kendi araçlarını ekler, düzenler ve bağlı kaydı yoksa siler. Randevu talep eder, saatini değiştirir veya randevuyu iptal eder. Servis geçmişini ve bakım planını görüntüler. |
| **Personel** (`STAFF`) | Kendi takvimini yönetir. Kendisi veya müşteri adına araç ve randevu ekler. Müşteri taleplerini onaylar, yaptığı işlemleri kaydeder, düzenler ve silebilir. |
| **Yönetici** (`ADMIN`) | Müşteri ve personel hesaplarını yönetir. Tüm aktif araçlara, takvimlere, randevulara ve servis kayıtlarına erişir. Seçtiği tarih aralığında işlem sayılarını, toplam ve ortalama maliyeti inceler. |

### Personelin araçlara erişimi

Personel, **Araçlar** ekranında üç sekme arasında geçiş yapabilir.

| Sekme | Listelenen araçlar |
| --- | --- |
| **Tümü** | Sistemdeki tüm aktif araçlar |
| **Bana atananlar** | Personelin görev aldığı onaylı veya tamamlanmış randevulara ait araçlar |
| **Kendi araçlarım** | Personelin adına kayıtlı araçlar |

Personel listeden bir araç seçtiğinde önizlemede araç sahibini, yakıt türünü ve güncel kilometreyi görür. **Araç detayı** sayfasında motor bilgisi de yer alır.

Personel kendi araçlarının servis geçmişini görebilir. Başka bir aracın geçmişine erişebilmesi için o araca ait bir randevunun kendisine atanmış olması gerekir. Bekleyen, onaylı, servise kabul edilmiş veya tamamlanmış randevular bu erişimi sağlar. Müşteri adına araç eklemek tek başına geçmişe erişim sağlamaz.

## Servis süreci

```mermaid
flowchart LR
    A["Randevu talebi"] --> B["Onay ve personel ataması"]
    B --> C["Servis kaydı"]
    D["Randevusuz işlem"] --> C
    C --> E["Araç geçmişi"]
```

1. Personel veya yönetici, **Randevu takvimi** üzerinden 09.00–18.00 arasında 30 dakikalık araç kabul aralıkları açar.
2. Müşteri aracını seçer, talebini yazar ve uygun saatlerden birini seçer. Saat seçiminde personel adı gösterilmez.
3. Personel veya yönetici talebi onayladığında sistem uygun bir personel atar. Müşteri atanan kişiyi onaydan sonra görür. Müşteri saati değiştirirse talep yeniden onaya gider.
4. Servis ekibi işlem tarihini, kilometreyi, yapılan işi, değişen parçaları ve maliyeti kaydeder. Sistem kayıtla ilişkili randevuyu tamamlar.

Personel, müşteriyle teyit ettiği randevuyu doğrudan onaylı oluşturabilir. Kendi aracına açtığı talebi başka bir yetkili onaylar. Randevusuz gelen bir araç için doğrudan servis kaydı oluşturulabilir. Bu durumda `service_records.appointment_id` alanı boş kalır.

## Kayıt silme

**İptal edilen randevu geçmişte kalır. Silinen kayıt kalıcı olarak kaldırılır.** Silme işlemi için ekrandaki onay penceresinde ilgili kaydı doğrulamak gerekir.

| Kayıt | Kim silebilir? | Hangi koşullarda silinebilir? |
| --- | --- | --- |
| Araç | Müşteri kendi aracını, personel ve yönetici tüm aktif araçları silebilir. | Araca bağlı randevu veya servis kaydı bulunmamalıdır. İptal edilmiş bir randevu da silmeyi engeller. |
| Randevu | Müşteri kendi aracının randevularını, personel ve yönetici tüm araçların randevularını silebilir. | Bekleyen, süresi geçmiş veya iptal edilmiş randevular silinebilir. Gelmeme kaydını yalnızca personel veya yönetici silebilir. |
| Servis kaydı | İşlemi yapan personel kendi kayıtlarını, yönetici tüm kayıtları silebilir. | Bağlı randevu varsa araçla eşleşmeli ve tamamlanmış olmalıdır. Silme işlemi aynı araç için ikinci bir açık servis kabulü oluşturmamalıdır. |

**Araç silmek için** listeden aracı seçin ve **Araç detayı → Aracı sil** yolunu izleyin. Silme düğmesi yalnızca detay sayfasında bulunur.

**Randevu silmek için** onaylı veya servise kabul edilmiş randevuyu önce iptal edin. Servise kabul edilmiş bir randevuyu yalnızca servis ekibi iptal edebilir. Tamamlanmış ya da servis kaydı bulunan randevular doğrudan silinemez.

**Servis kaydı silindiğinde** sistem kilometreyi kalan servis kayıtlarına ve bildirilen kilometreye göre yeniden hesaplar. Bakım planı kalan periyodik bakım kayıtlarına göre güncellenir. Varsa bağlı randevu yeniden açılır. Araç daha önce servise kabul edilmişse sistem kabul bilgisini korur. Aksi hâlde randevu onaylı duruma döner.

## Bakım takibi

Sistem, son **Periyodik bakım** kaydının tarihine 12 ay, kilometresine 15.000 km ekler. **İlk dolan sınır bakım zamanını belirler.** Bu değerler uygulamanın tüm araçlara uyguladığı varsayılan aralıklardır. Araca özgü bakım aralığı için üreticinin bakım planı esas alınır.

Periyodik bakım kaydı bulunmayan araçlarda sonraki bakım tarihi hesaplanmaz. Onarım, diğer bakım işlemleri ve kilometre güncellemeleri periyodik bakım sayacını sıfırlamaz.

### Kilometre güncelleme

Araç detayında **Güncel kilometre → Güncelle** üzerinden gösterge değeri girilir. Araç sahibi kendi aracını, yönetici tüm aktif araçları güncelleyebilir. Personel bu düğmeyi kendi aracı için kullanır. Müşteri aracının kilometresini servis kaydı sırasında bildirir.

- Girilen değer kayıtlı kilometreden düşük olamaz. Aynı değer tekrar kaydedilirse o gün için doğrulanmış olur.
- **Son güncelleme** alanı, mevcut kilometreyle eşleşen kullanıcı bildirimi ve servis kayıtları arasındaki en son tarihi gösterir. Tarihi bilinmeyen eski kayıtlarda bu durum açıkça belirtilir.
- Yeni değer kaydedilince kalan mesafe ve bakım uyarısı ekranda yenilenir. Sistem kilometreyi araçtan otomatik okumadığı için uyarının doğruluğu son bildirime bağlıdır.

### Bakım uyarıları

Bir araç **23 Aralık 2026** tarihinde **118.000 km**’de periyodik bakıma girdiyse bir sonraki bakım sınırları **23 Aralık 2027** ve **133.000 km** olur. Tablodaki örneklerde bakım tarihine 30 günden fazla süre kaldığı varsayılmıştır.

| Araç detayında görünen durum | Kural | Örnek kilometre |
| --- | --- | --- |
| Etiket gösterilmez | Bakıma 30 günden fazla süre ve 1.000 km'den fazla mesafe kaldı. | 125.000 km · 8.000 km kaldı |
| **Yaklaşıyor** | Sınırlar dolmadan kalan süre 30 güne veya kalan mesafe 1.000 km’ye indiğinde uyarı başlar. | 132.500 km · 500 km kaldı |
| **Zamanı geldi** | Sınırlardan en az birine ulaşıldı, hiçbiri aşılmadı. | 133.000 km · Sınıra ulaşıldı |
| **Gecikti** | Tarih veya kilometre sınırlarından en az biri aşıldı. | 133.001 km · 1 km aşıldı |

Araç 23 Aralık 2027’de hâlâ 125.000 km’deyse yıllık süre dolmuştur. Ekranda **Zamanı geldi** uyarısı çıkar ve “8.000 km kaldı” ifadesi gizlenir.

## Teknik yapı

| Katman | Teknolojiler |
| --- | --- |
| [Arayüz](frontend/src/) | React 19, Vite 8, JavaScript, CSS |
| [REST API](backend/src/main/java/com/nurierdem/vehicle_service/) | Java 21, Spring Boot 4.1.1, Spring Security, Spring Data JPA |
| [Veri katmanı](backend/src/main/resources/db/) | PostgreSQL, Hibernate |

Spring Security, JWT ile gelen isteklerde hesabın güncel rolünü ve oturum sürümünü kontrol eder. Parolalar BCrypt ile özetlenir. Yönetici tarafından oluşturulan hesaplarda kullanıcı ilk girişte geçici şifresini değiştirir.

### Araçlar ve bakım

| İstek | İşlev |
| --- | --- |
| `GET /api/vehicles` | Oturum açan kullanıcının erişebildiği araçları listeler. |
| `GET /api/vehicles/{id}` | Araç bilgilerini, güncel kilometreyi ve biliniyorsa `mileageUpdatedOn` tarihini döndürür. |
| `GET /api/vehicles/service/catalog` | Personel için tüm aktif araçları sahip adı, yakıt türü ve kilometre bilgisiyle listeler. |
| `GET /api/vehicles/service/catalog/{id}` | Personelin yetkisine göre araç detaylarını ve servis geçmişine erişim bilgisini döndürür. |
| `PUT /api/vehicles/{id}/mileage` | Kilometreyi günceller ve aracın güncel bilgilerini döndürür. |
| `GET /api/vehicles/{id}/maintenance-plan?ownerId={ownerId}` | Müşterinin kendi aracına ait bakım planını döndürür. |
| `GET /api/vehicles/service/{id}/maintenance-plan` | Yöneticinin seçtiği aracın bakım planını döndürür. |

Kilometreyi güncellemek için isteğe `Authorization: Bearer <token>` ve `Content-Type: application/json` başlıklarını ekleyin. Örneğin 132.500 km için şu gövdeyi gönderin.

```json
{
  "currentMileage": 132500
}
```

[Global hata yönetimi](backend/src/main/java/com/nurierdem/vehicle_service/exception/GlobalExceptionHandler.java) doğrulama, oturum, yetki ve işlem hatalarını aynı JSON yapısıyla döndürür. Örneğin kayıtlı kilometreden düşük bir değer gönderildiğinde yanıt `400 Bad Request` olur.

```json
{
  "status": 400,
  "message": "Kilometre mevcut değerden küçük olamaz.",
  "fieldErrors": {}
}
```

### Silme istekleri

| İstek | İşlev |
| --- | --- |
| `DELETE /api/vehicles/{id}` | Bağlı kaydı bulunmayan aracı siler. |
| `DELETE /api/appointments/{id}` | Durumu silmeye uygun randevuyu siler. |
| `DELETE /api/service-records/service/{id}` | Servis kaydını siler ve varsa bağlı randevuyu yeniden açar. |

Başarılı silme işlemlerinde API, yanıt gövdesi olmadan `204 No Content` döndürür. Örneğin araca bağlı bir servis kaydı varsa araç silme isteği `409 Conflict` ile sonuçlanır ve kayıtlar korunur.

## Kurulum

Yerel geliştirme için Git, JDK 21, Node.js 24, npm ve PostgreSQL 17 kullanılabilir. Maven Wrapper projeye dahildir. Aşağıdaki terminal komutları Windows PowerShell içindir.

### 1. Projeyi indirin

```powershell
git clone https://github.com/NuriErdem05/Arac_Servis_Bakim_Sistemi.git
cd Arac_Servis_Bakim_Sistemi
```

### 2. Veritabanını hazırlayın

Yeni bir kurulumda PostgreSQL üzerinden uygulama veritabanını oluşturun. Bağlantı için kullanacağınız hesabın bu veritabanında tablo, sıra, fonksiyon ve tetikleyici oluşturma yetkisi olmalıdır.

```sql
CREATE DATABASE vehicle_service;
```

**Mevcut kurulumu güncelliyorsanız** veritabanını yeniden oluşturmayın. [Varsayılan yapılandırmada](backend/src/main/resources/application.properties) `spring.jpa.hibernate.ddl-auto=update` olduğu için Hibernate ilk başlatmada `vehicles.reported_mileage_date` sütununu ekler. Şemayı elle yönetiyorsanız uygulamayı başlatmadan önce [vehicle-mileage.sql](backend/src/main/resources/db/vehicle-mileage.sql) dosyasını mevcut veritabanında çalıştırın.

### 3. Backend'i başlatın

Proje ana dizininde aşağıdaki komutları çalıştırın. Açılan pencerede PostgreSQL kullanıcı adını ve parolasını girin. Mevcut bir `APP_JWT_SECRET` değeri yoksa komut bu PowerShell oturumu için bir imzalama anahtarı üretir.

```powershell
cd backend
$db = Get-Credential -Message "PostgreSQL bağlantı bilgileri"
$env:SPRING_DATASOURCE_URL = "jdbc:postgresql://localhost:5432/vehicle_service"
$env:SPRING_DATASOURCE_USERNAME = $db.UserName
$env:SPRING_DATASOURCE_PASSWORD = $db.GetNetworkCredential().Password
if (-not $env:APP_JWT_SECRET) {
    $key = [byte[]]::new(32)
    [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($key)
    $env:APP_JWT_SECRET = [Convert]::ToBase64String($key)
}
.\mvnw.cmd spring-boot:run
```

[API durumunu kontrol edin](http://localhost:8080/api/health). Yanıtta `status` alanının değeri `UP` olmalıdır.

İmzalama anahtarı değiştiğinde eski oturumlar geçersiz olur. Kalıcı kurulumda Base64 olarak kodlanmış en az 32 baytlık bir anahtar kullanın. Parolaları ve imzalama anahtarını Git'e eklemeyin.

### 4. Arayüzü başlatın

Backend çalışırken proje ana dizininde ikinci bir PowerShell penceresi açın.

```powershell
cd frontend
npm.cmd ci
npm.cmd run dev
```

[Giriş ekranını açın](http://localhost:5173/#/login). Vite, `/api` isteklerini `http://localhost:8080` adresine yönlendirir.

### 5. İlk hesapları oluşturun

**Hesap oluştur** ile kaydolan kullanıcılar müşteri rolüyle başlar. Yalnızca ilk yerel kurulumda, yönetici için ayrı bir hesap oluşturun. Örnekteki adresi bu hesabın küçük harfli e-posta adresiyle değiştirip sorguyu `vehicle_service` veritabanında bir kez çalıştırın.

```sql
UPDATE users
SET role = 'ADMIN', credential_version = credential_version + 1
WHERE email = 'yonetici@example.com' AND role = 'USER' AND archived = false
RETURNING full_name, role, account_number;
```

Tek bir satır döndüğünü kontrol edin. Yönetici hesabıyla yeniden giriş yaparak **Hesaplar → Yeni hesap** üzerinden personel oluşturun. Personel ilk girişte şifresini belirledikten sonra **Randevu takvimi** üzerinden saat açabilir. Müşteri, aracını plaka ve ruhsat belge seri numarasıyla kaydettikten sonra uygun bir saat seçebilir.

---

Geliştiren [Nuri Erdem](https://github.com/NuriErdem05)
