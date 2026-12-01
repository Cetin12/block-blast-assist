# BlokAsistan

Block Blast oyunu için gerçek zamanlı ekran okuma (`MediaProjection`), en yüksek skor hamle hesaplama ve otomatik sürükleyip bırakma (`AccessibilityService`) özelliklerine sahip Android aracı.

## Özellikler

- **Gerçek Zamanlı Ekran Analizi:** Oyun ekranındaki ızgara doluluğunu ve alt tepsideki 3 parçayı anlık algılar.
- **Bitboard Hamle Çözücü:** 3 parçanın tüm permütasyonlarını tarayarak maksimum skor, çoklu satır/sütun temizliği ve tahta dengesi sağlayan hamle sırasını hesaplar.
- **Ayarlanabilir Tahta Boyutu:** `6×6`–`10×10` ızgara boyutu, genişlik, yükseklik, konum, alt tepsi alanı ve parmak dikey kaydırma telafisi hem uygulama içinden hem de oyun üstü katmandan sürükleyerek ayarlanabilir.
- **Analiz & Simülasyon Laboratuvarı:** Ekran görüntüsü yükleyerek piksel analizini test etme ve etkileşimli tahta üzerinde adım adım hamle önizleme.

## GitHub Actions CI/CD Kurulumu

Depoda iki hazır workflow bulunur:

1. **Android CI (`.github/workflows/android-ci.yml`):** `main`/`master` dallarına her `push` ve `pull_request` işleminde `debug.keystore.base64` dosyasını çözer, birim testleri (`:app:testDebugUnitTest`), Android Lint (`:app:lintDebug`) ve Debug APK derlemesini (`:app:assembleDebug`) çalıştırır.
2. **Android Release (`.github/workflows/android-release.yml`):** `v*` etiketlerinde veya manuel tetiklemede imzalı `APK` ve `AAB` üretir.

### İmzalı Release İçin GitHub Secrets (İsteğe Bağlı)

Repository **Settings → Secrets and variables → Actions** altına aşağıdaki gizli anahtarları ekleyebilirsiniz:

- `RELEASE_KEYSTORE_BASE64`: Upload keystore (`.jks`) dosyasının Base64 çıktısı (`base64 -w 0 my-upload-key.jks`)
- `STORE_PASSWORD`: Keystore şifresi
- `KEY_PASSWORD`: `upload` alias şifresi

Bu secret'lar tanımlı değilse Release workflow'u hata vermeden Debug APK çıktısı üretmeye devam eder.
