# Görüntü işleme modülü

Görüntü İşleme iş paketlerinin (Utku Başçakır) uygulamadaki karşılığı. Bilgisayardaki Python
prototipi (`cdtp_comp_vision_test`) Kotlin'e aktarıldı. İki taraf aynı OpenCV sürümünü
(4.14.0) ve aynı algoritmayı kullanıyor.

## Uygulamaya ne verir? (veri yapısı, rapor 1.2)

`vision/VisionSample.kt`: her işlenen karede bir örnek, saniyede yaklaşık 15–30 kez
(telefonun hızına bağlı). Akış `AppContainer.vision.samples` (`VisionSource`) üzerinden gelir.
Bilinmeyen değer `null`'dır, uydurulmaz.

| Alan | Birim | Anlamı |
|---|---|---|
| `atElapsedMs` | ms | Karenin çekildiği an (`SystemClock.elapsedRealtime` tabanında) |
| `motion` | – | `STATIC` / `MOVING` / `TURNING` |
| `direction` | – | Hareket ederken `FORWARD`/`BACKWARD`, dönerken `LEFT`/`RIGHT`, dururken `null` |
| `positionM` | m | Robot merkezinin istasyon marker'ına göre zemindeki konumu |
| `headingDeg` | ° | Robotun ön yönü, saha x ekseninden saat yönünün tersine |
| `distanceTravelledM` | m | Test başındaki konumdan **net (düz) uzaklık** |
| `docked` | – | Yerleşme noktasında ve en az 1 s duruyor |
| `boxOnRobot` | – | İlaç kutusu marker'ı robota 15 cm'den yakın |
| `markerVisible` | – | Bu karede robot marker'ı ölçüldü |

Bölüm 5.4'teki taslağa eklenen alanlar (varsayılan değerli, taslağa uyan kod etkilenmez):

| Alan | Anlamı |
|---|---|
| `predicted` | Marker görünmüyor, konum son konum ve hızdan tahmin ediliyor (en çok 1 s) |
| `visionLost` | Robot 1 s'den uzun süredir görünmüyor: "görüş kaybı" uyarısı |
| `headingChangeDeg` | Test başından bu yana yön değişimi, sola pozitif (90° dönüş görevi için) |
| `progressM` | Başlangıç yönüne göre ilerleme: ileri +, geri − (B1/B2'de yön kontrolü için) |
| `boxDistanceM` | Kutu ile robot arası zemindeki uzaklık |

Toparlanma kameradan çıkarılmaz; uygulamanın planındaki gibi telemetrideki eğimden gelir.

## Uygulamaya eklenenler

- **Ayarlar → Kamera testi:** canlı önizleme, kurulum kontrolü, bütün ölçümler, test başlat/bitir,
  video kaydı, test sonu özeti. "Yan / Üst / İkisi" seçimiyle robot konumunun hangi marker'dan
  hesaplanacağı seçilir.
- **Ayarlar → Kamera ayarlaması:** ChArUco tahtasıyla telefonda kamera ayarlaması.
- **Görev seçimi:** kamera bu ekranda açılır (önizleme + kurulum durumu). İstasyon veya robot
  marker'ı görünmüyorsa "Testi Başlat" pasiftir ve nedeni yazar (`startBlockedReason`).
  "Testi Başlat" ölçümü ve **sesli video kaydını** başlatır (şartname 5.2). Önizlemenin sağ üst
  köşesindeki düğme kamerayı tam ekran açar (`FullscreenCamera`; "Testi Başlat" sağ altta).
- **Sonuç:** "Raporu görüntüle" PDF'i telefonun kendi PDF uygulamasında açar (`ACTION_VIEW`).
- **Canlı izleme:** kamera alanında önizleme; Hareket ve Yön kutuları kameradan dolar. Kamera
  ekranlar arası geçişte kapanmaz, kayıt kesilmez; "Testi Bitir" ile durur.
- `AndroidManifest`: kamera ve mikrofon izni (mikrofon yalnız test videosunun sesi için).

Arkadaşın dosyalarında yapılan değişiklikler küçük tutuldu: `AppConfig` (+`vision`),
`AppContainer` (+`vision`, `Context` parametresi), `Route` (+2 ekran), `RouteTest`,
`SettingsScreen` (+2 isteğe bağlı satır), `ResultScreen` (rapor düğmeleri kararın altında;
ortalama satır aralığı `Formats.intervalValue` ile), `LiveScreen` ve `TaskSelectScreen` (+isteğe bağlı
`cameraContent`), `AppNavHost` (Görev seçimi, Canlı izleme ve iki yeni ekran), `build.gradle.kts` ve `libs.versions.toml`
(OpenCV, CameraX).

## Görev akışı, değerlendirme, kayıt ve rapor (prompt.txt adım 5–9)

Emir ile anlaşılarak bu adımlar da bu dalda yazıldı. Mobil uygulama tarafına kalan: adım 3–4
ve 10–11 (telemetrinin ekranlara bağlanması, LinkMonitor, Bluetooth SPP, `fake_robot.py`).

| Adım | Ne yapıldı | Kod |
|---|---|---|
| 5 | `VisionSource` + sahte görüntü senaryoları (Kamera testi → Geliştirici araçları) | `vision/FakeVisionSource.kt` |
| 6 | Durum makinesi (BOŞTA → GÖREV SEÇİLDİ → ÇALIŞIYOR → BİTTİ → DEĞERLENDİRİLDİ), monotonik saat, sayaç, otomatik bitiş | `session/TestSession.kt`, `session/SessionManager.kt` |
| 7 | Görev bazlı kurallar (bölüm 7, eşikler `EvaluationConfig`'te), her ölçütte ölçülen + eşik, eksik veride ÖLÇÜLEMEDİ → KALDI; toparlanma telemetriden | `evaluation/Evaluator.kt` |
| 8 | Yalnız eklemeye açık kayıt + SHA-256 hash zinciri; Geçmiş'te bütünlük; video dosyasının SHA-256'sı da zincirde | `record/` |
| 9 | PDF rapor (Android `PdfDocument`) ve paylaşma (`FileProvider`) | `report/ReportBuilder.kt` |

**Bölüm 5.1'den sapma:** Kayıt Room yerine uygulamanın kendi klasöründe satır satır bir dosyada
(`files/records/<oturum>/events.log`: `hash<TAB>önceki hash<TAB>kanonik JSON`). Nedeni: ek
derleme eklentisi (KSP) gerektirmemesi. Şartlar aynı: güncelleme/silme yok, karar verilince yalnız
not eklenir, `HashChain.verify` tek bir bayt değişikliğini bulur. İstenirse Room'a taşınabilir.

**Telemetri bağlanınca:** `container.sessions.attachTelemetry(kaynak)` çağrılır; eğim, pil, şarj
başlangıcı ve toparlanma değerlendirmeye ve Canlı izlemeye girer. Bağlanana kadar telemetriye bağlı
ölçütler (Statik denge eğimi, Şarj başlangıcı) ÖLÇÜLEMEDİ → KALDI olur ve rapor özetinde bütün test
tek bir kopma olarak görünür.

**Bağlantı yokken "Testi Başlat" (yapılacak):** Şu an robot bağlı olmasa da test başlatılabiliyor,
çünkü uygulama henüz bağlantı durumunu bilmiyor. Bağlantı katmanı (adım 10) bitince
`AppNavHost.kt`'de Görev seçimindeki `startBlockedReason`'a bağlantı kontrolü eklenmeli:
robot bağlı değilse düğme pasif olur ve "Robot bağlı değil. Önce Bağlantı ekranından bağlanın."
yazar. Bağlantı nedeni kamera nedeninden önce gelir. Sahte görüntü senaryosu seçiliyse kamera
şartı zaten aranmıyor. Sahte robot (`fake_robot.py`) bağlıyken de test başlayabilmeli.

```kotlin
val startBlockedReason = connectionBlockedReason            // bağlantı katmanından; bağlıysa null
    ?: if (fake != null) null else cameraStartBlockedReason(visionState)
```

Aynı neden tam ekran kameradaki "Testi Başlat"ı da pasif yapar, çünkü ikisi aynı değeri kullanıyor.

**Telemetri girişi:** `attachTelemetry` kaynağın `lines` akışını dinler. Geçerli satır telemetri
olur, bozuk satır kayda `MALFORMED_LINE` olarak yazılır. Kopma hesabı bozuklar dahil bütün
satırların geliş anına bakar. Kayıp satır sayısı seq boşluklarından çıkar.

## Sahte senaryolarla uçtan uca deneme

Kamera testi → Geliştirici araçları → Sahte senaryo. Seçiliyken test hem görüntüyü hem robot
satırlarını sahte üretir. Robot satırları (`session/FakeTelemetryScript.kt`) gerçek satır
biçimindedir ve gerçek `TelemetryParser`'dan geçer. Satırlar görüntüyle aynı zaman çizgisindedir:
örneğin yerleşmeden 1 s sonra şarj başlar. Yalnız Bluetooth taşıması yoktur. Seçiliyken gerçek
robot satırları teste karışmaz, Görev seçiminde uyarı görünür, raporda "Sahte senaryo" yazar.

Bağlantı ekranındaki "Sahte veri" kaynağı ve `telemetry.FakeTelemetrySource` Emir'in bağlantı
katmanına aittir (kopma, bozuk satır, yeniden başlama gibi bağlantı denemeleri). Buna dokunulmadı.

12 senaryo, telefonda nasıl denendiği ve sonuçları: [test-sonuclari.md](test-sonuclari.md).
Aynı senaryolar birim testinde de var (`FakePipelineTest`).

Birim testleri: 104/104.

## Kod

| Paket | İçerik |
|---|---|
| `vision/` | `VisionConfig` (bütün ayarlar), `VisionSample`, `VisionSource` |
| `vision/geom/` | Poz matematiği (OpenCV'siz) |
| `vision/logic/` | Kurulum kontrolü, Kalman iz takibi, hareket sınıfı, kutu, yerleşme, görev ölçümleri. OpenCV'siz, birim testli (`VisionLogicTest`) |
| `vision/cv/` | OpenCV: ArUco tespiti, poz çözümü, ChArUco ayarlaması |
| `vision/camera/` | CameraX (önizleme + analiz + video), test kaydı, ayarlama dosyası |
| `ui/vision/` | Kamera testi ve kamera ayarlaması ekranları, önizleme |

## Test kayıtları

Her test telefonda `Android/data/com.cdtp_project.first/files/vision_sessions/<tarih_saat>/`
klasörüne yazılır:

- `frames.csv`: kare kare ölçümler ve ham marker köşeleri (bilgisayarda yeniden işlenebilir)
- `summary.json`: özet (süre, tespit oranı, mesafe, yön değişimi, olaylar, kamera yerleşimi)
- `video.mp4`: "Video kaydet" seçiliyse, sesli

Bilgisayara almak için: `adb pull /sdcard/Android/data/com.cdtp_project.first/files/vision_sessions`

## Doğrulama (2026-12-05)

Bilgisayarda işlenen `hareket_yan_ust.mp4` (kutu 0→120 cm, yan + üst marker) telefonda
"Kamera testi → Geliştirici araçları → test_videos klasöründeki videoları işle" ile işlendi ve
aynı kareler karşılaştırıldı (rapor İP4: telefon ile bilgisayar en fazla 2 cm farklı):

| Arama | Telefon–bilgisayar konum farkı (ortanca / en büyük) | Kare başına işlem |
|---|---|---|
| Tam (bilgisayarla aynı) | 0,004 cm / 0,37 cm | ~290 ms |
| Hızlı (ArUco3, varsayılan) | 0,12 cm / 1,7 cm | ~47 ms |

Tam arama telefonda saniyede ~4 kare kaldığı için (ölçüt ≥10) hızlı arama varsayılan yapıldı.

## Henüz ölçülmesi gerekenler

Robot ve istasyon gelince `VisionConfig`'te güncellenecek: robot marker'larının yeri,
yerleşme noktası (`dock*`), hareket eşikleri (Kontrol ve Otomasyon ekibinin tasarım hızları).
