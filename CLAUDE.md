# Proje bağlamı

YTÜ EEF Çok Disiplinli Tasarım Projesi (2026–2027 Güz): **Ev İçi İlaç Taşıma Denge Robotu**.
İki tekerlekli, kendini dengeleyen bir robot; eldivenle yönlendiriliyor, ilaç kutusu taşıyor, otomatik şarj istasyonuna yerleşiyor.
Bu Android uygulaması robotun görevlerini **izleyen ve otomatik değerlendiren** mobil uygulamadır.

Bu depodaki sorumluluk ikiye ayrılıyor:
- **Telemetri ve uygulama (bu oturumun işi):** Robottan Bluetooth ile veri almak, ekranlar, görev akışı, otomatik değerlendirme, kayıt ve rapor.
- **Görüntü işleme (başka ekip üyesi):** Kamera ile robotun hareketi, yönü, konumu, mesafesi, şarja yerleşmesi ve kutu durumu. `vision` paketine dokunma; sadece aşağıdaki ortak arayüz üzerinden kullan.

## Şartnamenin uygulamadan istedikleri (kapsam bunlarla sınırlı, fazladan özellik ekleme)
- Robottan **şarj (pil düzeyi) ve eğim açısı** bilgisi **1 Hz** ile alınır, canlı gösterilir.
- Bağlantı uygulama çalışırken **2 s'den fazla kopmamalı**.
- Kullanıcı görev seçer, **Testi Başlat** ile süre başlar ve kamera kaydı başlar; **Testi Bitir** ile ya da önceden tanımlı bitiş koşuluyla test biter.
- Canlı ekranda: şarj, eğim, sayaç, hareket durumu (hareket ediyor / dönüyor / statik denge / toparlanma), yön (ileri / geri / sağ / sol).
- Görevler ve başarı metrikleri:
  - Statik Denge: 30 s dengede kalmak
  - Robot Yönlendirmesi: doğru yön ve kat edilen mesafe 0,8–1,2 m
  - Şarj Etme: şarj başlangıcının 5 s içinde tespiti (kamera + eğim + pil düzeyi birlikte)
  - Bütünleşik Görev: ilaç kutusunun başarılı taşınması
- Süre toleransı ±2 s. Sonuç (video veya zaman damgalı kayıt + ölçülen değerler + geçti/kaldı) **sonradan elle değiştirilemeyecek** biçimde saklanır.
- Telefondan robota komut gönderilmez; bağlantı tek yönlü (robot → telefon).

## Teknik kararlar
- Kotlin, Jetpack Compose, minSdk 26. Kullanıcı arayüzü metinleri Türkçe.
- Robot kartı: **ESP32** (orijinal seri). Bağlantı: **klasik Bluetooth, SPP (seri port profili)**. BLE değil.
- Telefon önce ESP32 ile Android ayarlarından eşleştirilir; uygulama eşleşmiş cihazlar listesinden seçip RFCOMM soketi açar.
  - SPP UUID: `00001101-0000-1000-8000-00805F9B34FB`
  - İzinler: Android 12+ için `BLUETOOTH_CONNECT` (tarama yapılmayacaksa `BLUETOOTH_SCAN` gerekmez); Android 11 ve altı için `BLUETOOTH` (maxSdkVersion 30).
- Emülatör kullanılmıyor; tüm testler gerçek Android telefonda.
- Bluetooth G/Ç ana thread'de yapılmaz (coroutines + Flow/StateFlow).

## Telemetri protokolü (taslak – robot tarafıyla onaylanacak)
- Robot saniyede bir **tek satır** gönderir, satır `\n` ile biter (SPP bir akıştır, paket sınırı yoktur).
- Alanlar virgülle ayrılır, ondalık ayırıcı noktadır:
  `seq,t_ms,battery_pct,tilt_deg`
  - `seq`: her satırda 1 artan sayaç (kayıp satır tespiti için)
  - `t_ms`: robotun açılışından beri geçen süre (ms)
  - `battery_pct`: pil düzeyi, 0–100 tam sayı
  - `tilt_deg`: eğim açısı, derece, ondalıklı (ör. `-1.25`)
- Örnek: `152,152034,78,-1.25`
- Bozuk, eksik veya aralık dışı satır gelirse uygulama çökmez; satır atlanır ve hata sayacı artar.

## Mimari
- `TelemetrySource` arayüzü: `Flow<TelemetrySample>` ve bağlantı durumu (`StateFlow<ConnectionState>`) sunar.
  - `FakeTelemetrySource`: uygulama içinde 1 Hz örnek satır üretir; test için bilerek duraklama (ör. 3 s) ve atlanan `seq` üretebilir.
  - `BluetoothTelemetrySource`: klasik Bluetooth SPP üzerinden satır okur.
  - Uygulamanın geri kalanı hangi kaynağın bağlı olduğunu bilmez.
- `TelemetryParser`: satır → `TelemetrySample` (saf fonksiyon, birim testli).
- Bağlantı izleme: son satırın geliş zamanı monotonik saatle (`SystemClock.elapsedRealtime`) tutulur; 2 s'yi aşan boşluk kopma olarak kaydedilir; `seq` boşlukları kayıp satır olarak sayılır; en uzun kopma ve kopma sayısı tutulur.
- Kopma olursa otomatik yeniden bağlanma.
- Görüntü işleme ile ortak arayüz (taslak, görüntü işleme tarafıyla netleşecek): `VisionSource` → `Flow<VisionSample>`; alanlar: hareket durumu, yön, konum (x, y, m), kat edilen mesafe (m), şarja yerleşme (bool), kutu durumu. Şimdilik `FakeVisionSource` ile örnek veri.
- Önerilen paketler: `telemetry`, `vision` (sadece arayüz + sahte kaynak), `ui`, `evaluation`, `record`.

## Bu haftanın işleri (Hafta 5) – sırayla
1. `TelemetrySample`, `TelemetryParser` ve parser birim testleri (geçerli satır, bozuk satır, eksik alan, aralık dışı değer).
2. `TelemetrySource` arayüzü ve `FakeTelemetrySource` (duraklama ve `seq` atlama seçenekleriyle).
3. Bağlantı izleme: 2 s watchdog, kayıp satır sayacı, kopma istatistikleri.
4. Ekran iskeleti (Compose + navigasyon): Bağlantı, Görev seçimi, Canlı izleme, Sonuç. Canlı izleme ekranı şimdilik sahte kaynaktan şarj, eğim ve sayaç göstersin.
5. `BluetoothTelemetrySource`: izin akışı, eşleşmiş cihaz seçimi, SPP soketi, satır okuma, yeniden bağlanma.

ESP32 henüz hazır değil. Gerçek Bluetooth testi, Windows bilgisayarda Bluetooth "Gelen" COM portu açılıp bir Python (pyserial) betiğinin bu porta saniyede bir protokol satırı yazmasıyla yapılacak.

## Sonraki haftalar (bilgi için, şimdi yapma)
- Görev durum makinesi ve dört görevin geçti/kaldı kuralları (kurallar tek yerde, değiştirilebilir değerler olarak).
- Kayıt (Room) ve değiştirilemez rapor (kayıtların doğrulama değeri ile korunması, PDF dışa aktarım, salt okunur geçmiş).
- Son iki hafta: gerçek telemetri ve görüntü işleme modülünün uygulamaya bağlanması.

## İş akışı: V-model
Her adım V'nin sol kolundan (tanım) sağ koluna (doğrulama) ilerler; her tanım seviyesinin karşılığında bir test seviyesi vardır:

| Tanım (sol kol) | Doğrulama (sağ kol) | Nerede |
|---|---|---|
| Gereksinim (şartname maddesi, `G-xx`) | Kabul testi (gerçek telefon, elle senaryo) | `docs/izlenebilirlik.md` |
| Sistem tasarımı (görev akışı, ekranlar) | Sistem testi | `docs/izlenebilirlik.md` |
| Mimari (arayüzler: `TelemetrySource`, `VisionSource`…) | Entegrasyon testi (sahte kaynaklarla, coroutine test) | `app/src/test` |
| Modül tasarımı (sınıf/fonksiyon) | Birim testi | `app/src/test` |

Kurallar:
- Kod yazmadan önce adımın karşılığı olan gereksinim(ler) ve kabul ölçütleri belirlenir; testler bu ölçütlere göre **önce** yazılır, sonra kod.
- Her test sınıfının başında karşıladığı gereksinim kimlikleri (`G-xx`) yazılır; `docs/izlenebilirlik.md` gereksinim → test eşlemesini tutar.
- Bir adım ancak tüm birim/entegrasyon testleri geçince ve derleme başarılı olunca tamam sayılır.
- Zamana bağlı mantık (1 Hz, 2 s watchdog) gerçek saat yerine enjekte edilen saatle yazılır ki testte sanal zamanla doğrulanabilsin.

## Çalışma kuralları
- Şartnamede olmayan özellik ekleme.
- Her adımdan sonra projenin derlendiğinden emin ol; yaptığın değişikliği kısaca özetle.
- `vision` paketindeki gerçek görüntü işleme koduna dokunma.
