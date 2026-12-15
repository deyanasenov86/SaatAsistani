# Saat Asistanı

Huawei Watch 4 Pro'nun yuvarlak ekranı (466×466) için hazırlanmış, Xiaomi Home cihazlarını telefona gerek kalmadan kontrol eden küçük bir Android uygulaması. Telefonda da çalışır.

## Özellikler

- Lamba, priz ve akıllı anahtarları aç/kapat, "Tüm ışıkları kapat" düğmesi
- Robot süpürge: başlat, duraklat, durdur, şarja gönder, "Neredesin?", pil halkası ve Türkçe durum
- Kamera: açık / uyku modu, hareket algılama, son 7 günün hareket fotoğrafları (canlı görüntü yok)
- QR kod ile giriş (Redmi: Ayarlar › Xiaomi Hesabı › QR tara) veya e-posta/şifre; Xiaomi doğrulama kodu isterse saatte kod girilir
- Doğru Xiaomi sunucusunu kendisi bulur; cihaz yeteneklerini miot-spec.org'dan okur
- Saat tacı ile kaydırma

## İndirme

Hazır APK: [`apk/SaatAsistani-1.3.apk`](apk/SaatAsistani-1.3.apk)

## Derleme

Gradle gerekmez; Android SDK (platform 35, build-tools 35) ve JDK yeterli.

```bash
# bir kez: imzalama anahtarı oluştur (depoya eklenmez)
keytool -genkeypair -keystore key.jks -alias evsaat -keyalg RSA -keysize 2048 -validity 10000 -storepass evsaat123 -keypass evsaat123 -dname "CN=Saat Asistani"
./build.sh   # çıktı: build/EvKumandasi.apk
```

`build.sh` içindeki SDK yolunu (`/opt/android`) kendi kurulumunuza göre değiştirin.

## Notlar

- Xiaomi'nin resmî bir arayüzü yok; uygulama Xiaomi Home'un kullandığı bulut uç noktalarını kullanır. Xiaomi değiştirirse bozulabilir.
- Huawei Watch 4 Pro resmî olarak APK desteklemez; saatte çalışması denenmelidir.
- Oturum bilgileri yalnızca cihazda (uygulamanın özel ayarlarında) tutulur.
