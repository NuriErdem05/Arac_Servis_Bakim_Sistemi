# Araç Servis ve Bakım Yönetim Sistemi

Bu klasör React arayüzünü içerir. Projedeki `frontend` klasörüne kopyalayıp o dizinde çalıştırın.

```bash
npm ci
npm run dev
```

Tarayıcıda `http://localhost:5173/#/login` adresini açın. Vite, `/api` isteklerini mevcut yapılandırmayla `http://localhost:8080` adresine yönlendirir. Girişin tamamlanabilmesi için aşağıdaki Spring Boot uçlarının çalışması gerekir. `VITE_DEV_OWNER_ID` ve `VITE_DEV_STAFF_ID` ayarlarına artık gerek yok.

## Giriş ve oturum

`POST /api/auth/login` e-posta ve şifre alır.

```json
{
  "email": "kullanici@ornek.com",
  "password": "hesabin-parolasi"
}
```

Başarılı yanıt `200 OK` döner.

```json
{
  "accessToken": "<imzali JWT>",
  "user": {
    "id": 42,
    "fullName": "Örnek Kullanıcı",
    "email": "kullanici@ornek.com",
    "role": "USER"
  }
}
```

`GET /api/auth/me` geçerli Bearer token ile çağrıldığında yukarıdaki `user` nesnesini doğrudan döner. Uygulama tokenı sekmenin `sessionStorage` alanında tutar ve sayfa yenilenince hesabı bu uçtan doğrular. Giriş hariç sonraki isteklerde `Authorization: Bearer <token>` başlığını gönderir. Yanlış giriş bilgisi ve geçersiz ya da süresi dolmuş token için sunucu `401`, rol veya veri kapsamı yetkisi yetersizse `403` döner. Çıkış, tarayıcıdaki oturumu temizler.

## Roller ve veri kapsamı

| Rol | Açılış sayfası | Arayüzdeki işlemler |
| --- | --- | --- |
| `ADMIN` | Genel bakış | Servis araçları, tüm randevular, personel atama, randevu onayı ve iptali, servis kayıtları ve özetler |
| `STAFF` | Atanan randevular | Atanan randevular, görev kapsamındaki araçların bakım geçmişi ve onaylı görevler için servis kaydı |
| `USER` | Araçlarım | Kendi araçlarını ekleme ve düzenleme, bakım geçmişini görme, kendi randevularını oluşturma ve takip etme |

Mevcut veri uçları ve DTO alanları kullanılır. Spring Boot, doğrulanmış oturumdaki kimlik ve rol üzerinden şu kontrolleri yapmalıdır.

| Uç veya işlem | Sunucuda gerekli kontrol |
| --- | --- |
| `/api/vehicles` ve araç sahibine ait detay, düzenleme, bakım planı ve geçmiş uçları | `USER`. `ownerId` oturumdaki kullanıcı kimliğinden gelmeli veya onunla eşleşmeli. |
| `GET /api/appointments` ve `GET /api/appointments/{id}` | `USER`. Randevu aracı oturumdaki kullanıcıya ait olmalı. |
| `POST /api/appointments` | `USER` kendi aracı için oluşturabilir. `ADMIN` seçili aracın sahibi adına oluşturabilir. Sunucu araç-sahip eşleşmesini doğrular. |
| `/api/appointments/assigned` ve `/api/vehicles/{id}/service-records/assigned` | `STAFF`. `staffId` oturumdaki personel kimliğinden gelmeli veya onunla eşleşmeli. Mevcut görev kapsamı kontrolü uygulanır. |
| `POST /api/service-records` | `STAFF`. `performedById` oturumdaki personel kimliğinden gelmeli veya onunla eşleşmeli. Randevu atanmış ve onaylı olmalı. |
| Servis genelindeki `/service` uçları ve randevuda personel/durum değişikliği | `ADMIN`. Atanan veya işlemi yapan hesabın `STAFF` rolünde olduğu doğrulanır. |

Tarayıcıdaki menü ve sayfa kontrolleri arayüz içindir. Her istek için yetki denetimi Spring Boot’ta uygulanır.

## Hesap oluşturma

Giriş ekranının altındaki **Hesap oluştur** bağlantısı müşteri kaydını açar. Form `POST /api/auth/register` ile kayıt yapar ve başarılı kayıttan sonra giriş ekranına döner.

Admin menüsündeki **Hesaplar** bölümünden müşteri ve personel eklenebilir. **Yeni hesap** formu yalnızca ad soyad, e-posta ve rolü gönderir. Geçici şifreyi sunucu üretir ve hesap sahibi ilk girişinde şifresini değiştirir.

**Hesaplar → İşlem → Sil**, müşteri veya personelin oturumunu kapatır ve hesabı listeden kaldırır. Araç, randevu ve bakım kayıtları servis geçmişinde saklanır.

Giriş ve `/api/auth/me` yanıtlarındaki `mustChangePassword` doğruysa kullanıcı yeni şifre ekranına yönlendirilir. `POST /api/auth/change-password` başarılı olduğunda dönen JWT ile oturum devam eder. Hesap ekranlarının çalışması için bu güncellemeyle birlikte dağıtılan backend paketini ve backend paketindeki `sql/hesaplar.sql` betiğini uygulayın.
