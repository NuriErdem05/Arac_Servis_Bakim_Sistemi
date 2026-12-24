# Araç Servis ve Bakım Yönetim Sistemi

Araç sahiplerinin randevu alabildiği, servis ekibinin bakım ve onarım işlemlerini kaydettiği bir web uygulamasıdır. Müşteri, aracının servis geçmişinde işlem tarihini, kilometreyi, değişen parçaları ve maliyeti görür. Araç detayından bir sonraki periyodik bakımın ne zaman yapılacağını takip eder.

[Roller](#roller) · [Servis süreci](#servis-süreci) · [Bakım planı](#bakım-planı) · [Kurulum](#kurulum) · [Testler](#testler)

## Roller

| Rol | Yetkiler |
| --- | --- |
| **Müşteri** (`USER`) | Kendi araçlarını ekler ve günceller. Randevu talep eder, saatini değiştirir veya iptal eder. Araçlarının servis geçmişini ve bakım planını görür. |
| **Personel** (`STAFF`) | Kendi takvimini yönetir. Kendisi veya müşteri adına araç ve randevu ekler. Müşteri taleplerini onaylar. Görevi kapsamındaki araçların geçmişini inceler ve yaptığı işlemleri kaydeder. |
| **Yönetici** (`ADMIN`) | Müşteri ve personel hesaplarını, servis araçlarını, takvimleri ve personel atamalarını yönetir. Randevulara ve servis kayıtlarına müdahale eder. Seçtiği tarih aralığında işlem sayılarını ve maliyetleri inceler. |

## Servis süreci

```mermaid
flowchart LR
    A["Randevu talebi"] --> B["Onay ve personel ataması"]
    B --> C["Servis kaydı"]
    D["Randevusuz işlem"] --> C
    C --> E["Araç geçmişi"]
```

1. **Takvim açılır.** Personel veya yönetici, 09.00–18.00 arasında 30 dakikalık geliş saatleri tanımlar. Bu süre aracın servise kabul aralığıdır.
2. **Müşteri saat seçer.** Sistem seçilen saatin kapasitesini ve aracın başka bir randevusu olup olmadığını kontrol eder. Müşteri bu aşamada yalnızca uygun saatleri görür.
3. **Personel veya yönetici talebi onaylar.** Sistem uygun bir personeli otomatik olarak atar. Personelin adı onaydan sonra görünür. Müşteri saati değiştirirse talep yeniden onaya gider.
4. **İşlem kaydedilir.** Servis ekibi tarih, kilometre, yapılan işlem, değişen parçalar ve maliyet bilgisini girer. Kayıt bir randevuya bağlıysa sistem o randevuyu tamamlar.

Personel, müşteriyle teyit ettiği randevuyu doğrudan onaylı oluşturabilir. Kendi aracına ait talebi ise başka bir yetkili onaylar. Randevusuz gelen araçlar için doğrudan servis kaydı açılabilir.

## Bakım planı

Sistem son periyodik bakım kaydını esas alır. Varsayılan aralık **12 ay veya 15.000 km** olup ilk dolan sınır geçerlidir. Bakıma 30 gün veya 1.000 km kaldığında araç detayında uyarı görünür. Onarım kayıtları bu takvimi değiştirmez.

> Son periyodik bakımı 3 Aralık 2026 tarihinde 118.000 km'de yapılan bir araç için sonraki sınırlar **3 Aralık 2027** ve **133.000 km** olur. Araç bu tarihten önce 133.000 km'ye ulaşırsa bakım zamanı gelmiş sayılır.

## Teknik yapı

| Katman | Kullanılan teknolojiler |
| --- | --- |
| [Arayüz](frontend/src/) | React 19, Vite 8, JavaScript ve CSS |
| [REST API](backend/src/main/java/com/nurierdem/vehicle_service/) | Java 21, Spring Boot 4.1.1, Spring Security ve Spring Data JPA |
| [Veri katmanı](backend/src/main/resources/db/) | PostgreSQL ve Hibernate |

Spring Security, JWT ile gelen isteklerde hesabın güncel rolünü ve oturum sürümünü kontrol eder. Parolalar BCrypt ile özetlenir. Yönetici tarafından oluşturulan hesaplarda kullanıcı ilk girişte geçici şifresini değiştirir.

## Kurulum

Aşağıdaki adımlar Windows PowerShell içindir. Yerel geliştirme için Git, JDK 21, Node.js 24, npm ve PostgreSQL 16 önerilir. Maven Wrapper projeye dahildir.

### 1. Projeyi indirin

```powershell
git clone https://github.com/NuriErdem05/Arac_Servis_Bakim_Sistemi.git
cd Arac_Servis_Bakim_Sistemi
```

### 2. Veritabanını oluşturun

PostgreSQL'de veritabanı oluşturma yetkisi olan bir hesapla aşağıdaki komutu çalıştırın. Uygulamanın kullanacağı hesaba bu veritabanında tablo, fonksiyon ve tetikleyici oluşturma yetkisi verin.

```sql
CREATE DATABASE vehicle_service;
```

### 3. Backend'i başlatın

Proje ana dizininde aşağıdaki komutları çalıştırın. Açılan pencerede PostgreSQL kullanıcı adını ve parolasını girin. JWT imzalama anahtarı tanımlı değilse bu PowerShell oturumu için yeni bir anahtar üretilir.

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

İlk açılışta Hibernate tabloları oluşturur. Uygulama hesap numaraları ve randevu akışı için gerekli veritabanı düzenlemelerini çalıştırır. [API durumunu kontrol edin](http://localhost:8080/api/health). Yanıtta `status` alanının değeri `UP` olmalıdır.

Mevcut bir kurulumda aynı oturumları korumak için tanımlı `APP_JWT_SECRET` değerini kullanın. Anahtar, Base64 biçiminde kodlanmış en az 32 bayt olmalıdır. Veritabanı parolasını ve imzalama anahtarını Git'e eklemeyin.

### 4. Arayüzü başlatın

Backend çalışırken proje ana dizininde ikinci bir PowerShell penceresi açın.

```powershell
cd frontend
npm.cmd ci
npm.cmd run dev
```

[Giriş ekranını açın](http://localhost:5173/#/login). Vite, `/api` isteklerini `http://localhost:8080` adresine yönlendirir.

### 5. İlk hesapları oluşturun

**Hesap oluştur** bağlantısıyla kaydolan kullanıcılar müşteri rolüyle başlar. Boş bir yerel veritabanında ilk yönetici için ayrı bir hesap oluşturun. Örnekteki e-posta adresinin yerine bu hesabın adresini küçük harflerle yazın ve sorguyu `vehicle_service` veritabanında bir kez çalıştırın.

```sql
UPDATE users
SET role = 'ADMIN', credential_version = credential_version + 1
WHERE email = 'yonetici@example.com' AND role = 'USER' AND archived = false
RETURNING full_name, role, account_number;
```

Tek bir satır döndüğünü kontrol edin. Yönetici hesabıyla yeniden giriş yapıp **Hesaplar → Yeni hesap** üzerinden personel oluşturun. Personel ilk girişte şifresini belirledikten sonra **Randevu takvimi** üzerinden saat açabilir. Müşteri, aracını plaka ve ruhsat belge seri numarasıyla kaydettikten sonra bu saatlerden birini seçebilir.

## Testler

**Backend** entegrasyon testleri tabloları oluşturup siler. Yalnızca testlere ayrılmış bir PostgreSQL veritabanı kullanın. Örnekteki `vehicle_service_test` veritabanını önceden oluşturun. Testler `backend_test` kullanıcısıyla boş parola göndererek bağlanmayı dener. Bu ayarı yalnızca izole bir test ortamında kullanın. `test.db.url` verilmediğinde veritabanı testleri atlanır.

`backend` dizininde çalıştırın.

```powershell
.\mvnw.cmd "-Dtest.db.url=jdbc:postgresql://127.0.0.1:5432/vehicle_service_test" test
```

**Frontend** için `frontend` dizininde kod denetimini ve üretim derlemesini çalıştırın.

```powershell
npm.cmd run lint
npm.cmd run build
```

---

Geliştiren [Nuri Erdem](https://github.com/NuriErdem05)
