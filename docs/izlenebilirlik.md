# Gereksinim – Test İzlenebilirliği (V-model)

Kaynak: `app/prompt.txt` (Geliştirme Talimatı). Parantez içindeki sayı ilgili bölümdür.
`Ş` = şartnameden gelen madde, `T` = talimattan türetilmiş teknik gereksinim.

## Gereksinimler

| Kimlik | Tür | Gereksinim |
|---|---|---|
| G-01 | Ş | Ö4-1: Robotla kablosuz bağlantı kurulur; şarj ve eğim 1 Hz ile alınıp canlı gösterilir. (1) |
| G-02 | Ş | Veri akışında 2 s'yi aşan her boşluk kopma olarak tespit edilir; kopma sayısı, en uzun kopma ve ortalama satır aralığı tutulur. (1, 5.3) |
| G-03 | T | Satır `seq,t_ms[,battery_pct],command` (robotun gönderdiği) veya `seq,t_ms,battery_pct,tilt_deg[,battery_mv]` biçiminde ayrıştırılır. (4) |
| G-04 | T | Bozuk, aralık dışı veya 128 karakteri aşan satır uygulamayı çökertmez; atlanır, sayılır ve `MALFORMED_LINE` olarak kaydedilir. (4) |
| G-05 | T | `seq` boşlukları kayıp satır sayılır; `seq` geriye giderse `ROBOT_RESTART` olur ve hata sayılmaz. (4) |
| G-06 | T | Bağlantı koparsa 0,5 s → 1 s → 2 s aralıkla otomatik yeniden bağlanılır; her deneme kaydedilir. (6) |
| G-05 | – | `FakeTelemetrySourceTest` (skipSeq_…, robotRestart_…) | – | Adım 3: senaryolar üretiliyor; sayım LinkMonitor'da (adım 4) |
| G-07 | Ş | Görev akışı: görev seçilir, Testi Başlat ile süre başlar, Testi Bitir veya otomatik bitiş koşuluyla biter; geçersiz geçişler reddedilir. (7) |
| G-08 | Ş | Canlı izleme: sayaç, pil, eğim, hareket durumu, yön, bağlantı durumu ve son veri yaşı gösterilir (Ö4-2'nin gösterimi dahil). (9) |
| G-09 | Ş | Statik Denge kuralı. (7-A) |
| G-10 | Ş | Yönlendirme kuralları B1–B4; mesafe 0,8–1,2 m. (7-B) |
| G-11 | Ş | Şarj Etme kuralı: yerleşmeden sonra en geç 5 s içinde şarj başlangıcı. (7-C) |
| G-12 | Ş | Bütünleşik Görev (Ö5) kuralı. (7-D) |
| G-13 | Ş | Süreler yalnız monotonik saatle ölçülür; tolerans ±2 s. (1, 7) |
| G-14 | Ş | Ö4-4: Kayıt yalnız eklemeye açıktır, hash zinciriyle korunur; karar kullanıcı tarafından değiştirilemez. (8) |
| G-15 | Ş | Bağlantı tek yönlüdür; uygulama robota komut göndermez. (1) |
| G-16 | Ş | Her test sonunda PDF rapor otomatik üretilir ve paylaşılır; olay kaydı JSON olarak dışa aktarılır. (8) |
| G-17 | T | Görüntü verisi eksikse ölçüt "ÖLÇÜLEMEDİ", karar KALDI olur. (7) |
| G-18 | T | Ekranlar: Bağlantı, Görev seçimi, Canlı izleme, Sonuç, Geçmiş, Geliştirici. Geliştirici gizlidir; Ayarlar'da sürüm satırına 7 kez dokununca açılır. (9) |
| G-19 | T | Tasarım dili: açık ve koyu tema, dinamik renk kapalı, tek vurgu rengi, durum renkleri her zaman yazıyla birlikte. (9) |
| G-20 | T | BLE: izin akışı, robot arama ve listeleme, son cihazın hatırlanması, test sürerken foreground service ve açık ekran. (6) |
| G-21 | T | `VisionSource` arayüzü ve `FakeVisionSource`. (5.4) |
| G-22 | T | Toparlanma durumu telemetriden (eğim) çıkarılır. (7) |
| G-23 | T | `tools/fake_robot.py` ve Windows kurulum yönergesi. (10) |
| G-24 | T | Eşik, süre, UUID gibi değerler tek yapılandırma nesnesinde toplanır. (0) |
| G-25 | T | Robot ve eldiven aynı anda, birbirinden bağımsız bağlı kalır; ayrı izlenir. (`app/prompt.md` 5) |
| G-26 | T | Ortak canlı telemetri ekranı: ROBOT ve ELDİVEN ayrı panellerde; ayrım yalnız renge dayanmaz. (`app/prompt.md` 7) |

## Doğrulama eşlemesi

| Kimlik | Birim testi | Entegrasyon testi | Kabul testi | Durum |
|---|---|---|---|---|
| G-01 | `TelemetryReadoutTest` | `FakeTelemetrySourceTest` (normal_birHz_…), `BleTelemetrySourceTest`, `ConnectionControllerTest` | – | Adım 3: sahte kaynak ve telemetri paneli; adım 10: BLE kaynağı ESP32 koduna uyarlandı, gerçek cihazda doğrulanmadı; robot pil ve eğim göndermiyor |
| G-02 | `UiModelsTest` (veriYasi_sinirda_kopmaDegil_asincaKopma) | `FakeTelemetrySourceTest` (gap3s_…) | – | Adım 3: kopma senaryosu üretiliyor; ölçüm `LinkMonitor`'da (`LinkMonitorTest`) |
| G-03 | `TelemetryParserTest`, `LineAssemblerTest` | – | – | Adım 2: yazıldı, testler geçiyor |
| G-04 | `TelemetryParserTest`, `LineAssemblerTest` | `FakeTelemetrySourceTest` (malformed_…) | – | Adım 2: yazıldı, testler geçiyor; olay kaydına yazma adım 8 |
| G-05 | – | `FakeTelemetrySourceTest` (skipSeq_…, robotRestart_…) | – | Adım 3: senaryolar üretiliyor; sayım LinkMonitor'da (adım 4) |
| G-06 | `BleTelemetrySourceTest` (baglanamazsa_…, kopunca_…) | – | – | Adım 10: yeniden bağlanma yazıldı; denemelerin kaydı adım 8 |
| G-07 | `UiModelsTest` (gorevler_dortGrup_yonlendirmeDortAltGorev) | – | – | Adım 2: görev listesi ekranı; durum makinesi adım 6 |
| G-08 | `FormatsTest`, `UiModelsTest` | – | – | Adım 2: Canlı izleme düzeni yazıldı; veri adım 3–4'te bağlanacak |
| G-18 | `DeveloperModeTest`, `RouteTest` | – | KT-01 | Adım 1: KT-01 geçti (2026-11-11) |
| G-19 | `FormatsTest` | – | KT-01 | Adım 1: KT-01 geçti; adım 2 ekranları önizlemelerde açık/koyu |
| G-20 | `ConnectionControllerTest` | – | – | Adım 10: izin, arama, son cihaz yazıldı; foreground service ve açık ekran bekliyor |
| G-24 | `DeveloperModeTest`, `UiModelsTest` (gelistiriciYapilandirmaSatirlari) | – | – | `ProtocolConfig`, `EvaluationConfig` `AppConfig`'te; Geliştirici ekranı salt okunur listeler |
| G-25 | `LinkMonitorTest`, `RobotTelemetryParserTest`, `RobotTelemetrySourceTest` | `LiveTelemetryViewModelTest` | `tools/README_ble_test.md` | Yazıldı, birim testleri geçiyor; gerçek telefonda doğrulanmadı, robot UUID'leri yer tutucu |
| G-26 | – | `LiveTelemetryViewModelTest` | `tools/README_ble_test.md` | Yazıldı; gerçek telefonda doğrulanmadı |
| Diğerleri | – | – | – | Sonraki adımlar |

## Kabul testleri (gerçek telefonda, elle)

**KT-01 – İskelet, navigasyon ve tema (adım 1)**
1. Uygulamayı aç → "Bağlantı" ekranı görünür.
2. "Görev seçimine geç" → "Testi Başlat" → "Testi Bitir" → "Sonuç" ekranı.
3. "Yeni test" → Görev seçimine döner. Sonuç ekranında sistem geri tuşu da Görev seçimine döner (Canlı izlemeye değil).
4. Bağlantı ekranında "Geçmiş" ve "Ayarlar" açılır, geri ile dönülür.
5. Ayarlar'da "Geliştirici" satırı yoktur. "Sürüm" satırına 7 kez dokun → Geliştirici ekranı açılır; geri dönünce Ayarlar'da "Geliştirici" satırı görünür.
6. Telefonu yatay çevir → ekranlar bozulmaz, bulunulan ekran korunur.
7. Sistem temasını koyu yap → zemin koyu lacivert-gri, yazılar okunur; açık temada zemin sıcak gri-beyaz. Telefonun duvar kâğıdı rengi uygulamanın renklerini değiştirmez.

| Tarih | Sürüm (commit) | Telefon / Android | KT-01 | Not |
|---|---|---|---|---|
| 2026-11-11 | 9a34cca | | Geçti | Kullanıcı onayı |
