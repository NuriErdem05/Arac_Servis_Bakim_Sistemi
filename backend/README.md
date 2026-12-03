# Araç Servis ve Bakım Yönetim Sistemi

JWT, müşteri kaydı ve admin hesap yönetimi güncellemesi. Spring Boot 4.1.1, Java 21 ve PostgreSQL kullanır.

## Mevcut projeye uygulama

1. ZIP içindeki `backend/` içeriğini kendi projenizdeki `backend/` üzerine kopyalayın. Mevcut yerel PostgreSQL ayarlarınızı ve IntelliJ çalıştırma ayarınızı koruyun.
2. pgAdmin ya da IntelliJ veritabanı konsolunda **uygulamanın bağlı olduğu veritabanını** seçip `sql/hesaplar.sql` dosyasını çalıştırın. Betik mevcut kullanıcıları ve parolaları korur. Aynı e-postanın büyük/küçük harf farkıyla birden çok kaydı varsa PostgreSQL işlemi geri alır. Bu durumda kaydını incelemek için şu sorguyu kullanın.

   ```sql
   SELECT lower(email) AS email, array_agg(id ORDER BY id) AS account_ids
   FROM users
   GROUP BY lower(email)
   HAVING count(*) > 1;
   ```

3. Backend için önceden kullandığınız `APP_JWT_SECRET` değişkenini koruyun. Herhangi bir yerel profil kullanılmıyorsa `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` ve `SPRING_DATASOURCE_PASSWORD` değişkenlerinden bağlantıyı verebilirsiniz.
4. IntelliJ’de Maven projesini yenileyip backend’i mevcut ayarınızla başlatın. Terminal karşılığı `.\mvnw.cmd spring-boot:run` komutudur. Admin panelini önceden oluşturduğunuz `ADMIN` hesabıyla açın.

İlk kez boş veritabanı kuruyorsanız PostgreSQL veritabanını oluşturup kısa süreli `SPRING_JPA_HIBERNATE_DDL_AUTO=update` ile tabloları oluşturabilirsiniz. Ardından 2. adımdaki betiği çalıştırın ve ilk admin kaydını BCrypt ile hashlenmiş şifresiyle oluşturun.

## Hesap akışları

| İstek | Kim kullanabilir? | Sonuç |
| --- | --- | --- |
| `POST /api/auth/register` | Herkes | `fullName`, `email`, `password` ile `USER` hesabı |
| `POST /api/auth/login` | Herkes | `accessToken` ve `user` |
| `GET /api/auth/me` | Geçerli JWT ile | Güncel kullanıcı ve şifre durumu |
| `GET /api/users` | Admin | Hesap listesi |
| `POST /api/users` | Admin | `USER` veya `STAFF` hesabı ve geçici şifre |
| `DELETE /api/users/{id}` | Admin | Müşteri veya personel hesabını arşivler ve oturumunu geçersiz kılar |
| `POST /api/users/{id}/temporary-password` | Admin | Kurulumu tamamlanmamış hesap için yeni geçici şifre |
| `POST /api/auth/change-password` | Geçici şifreyle oturum açan hesap | Yeni şifreyi kaydeder, önceki tokenı iptal eder ve yeni oturum verir |

Geçici şifreyle giriş yapıldığında iş uygulaması uçları kapalıdır. Admin, geçici şifreyi hesap sahibine iletir. Hesap sahibi ilk girişten sonra kendi şifresini belirler. Geçici şifre yenilendiğinde eski geçici oturum geçersiz olur.

Önceden eklenmiş ve şifresi tanımlanmamış müşteri veya personel için panelde **Geçici şifre oluştur** işlemi kullanılabilir. Eski kayıtlarda rol henüz tanımlanmadıysa gerçekten personel olan mevcut hesabın rolünü veritabanında ID ile `STAFF` olarak atayın. Randevu atamasında kullanıcı numarası Hesaplar tablosundadır.

Hesap silme işlemi hesabı arşivler. Araç, randevu ve bakım kayıtları saklanır. Arşivlenen hesabın e-posta adresi eski hesaba bağlı kalır. Daha önceki paketi kurduysanız `sql/hesaplar.sql` betiğini yeniden çalıştırarak `archived` sütununu ekleyin.

Yerel prototip akışında kayıt sonrası e-posta doğrulaması kullanılmaz. Yeni bir kullanıcı kaydolsa da mevcut araç veya randevu kayıtlarına ancak kendi kullanıcı ID’si üzerinden erişebilir.

## Testler

`test.db.url` sadece test için kullanılan bir PostgreSQL veritabanını göstermeli. Testler tabloları oluşturup siler. Test ayarı `backend_test` veritabanı hesabını kullanır.

```powershell
.\mvnw.cmd "-Dtest.db.url=jdbc:postgresql://127.0.0.1:5432/vehicle_service_test" test
```
