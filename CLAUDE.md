# Proje bağlamı

YTÜ EEF Çok Disiplinli Tasarım Projesi (2026–2027 Güz): **İki Tekerlekli Ev İçi Hasta Destek Robotu**.
İki tekerlek üzerinde kendini dengeleyen, ilaç kutusu taşıyan bir robot; kullanıcı eldivenle (5 komut: ileri, geri, sağ, sol, dur) yönlendirir, robot görev sonunda şarj istasyonuna kendisi yerleşir.
Bu Android uygulaması robotun görevlerini **izler, ölçer, otomatik değerlendirir ve değiştirilemez bir rapor üretir**.

**Esas kaynak: `app/prompt.txt`** (Geliştirme Talimatı, 13 bölüm). Bu dosya onun özetidir; ikisi çelişirse `prompt.txt` geçerlidir. Bir adıma başlamadan önce `prompt.txt`'nin ilgili bölümünü oku. Orada yazmayan özelliği ekleme.

Sorumluluk ayrımı:
- **Mobil uygulama ve telefon–robot haberleşmesi (bu oturumun işi):** telemetri, bağlantı izleme, ekranlar, görev akışı, otomatik değerlendirme, kayıt ve rapor, bilgisayar test betiği.
- **Görüntü işleme (başka ekip üyesi):** kamera, OpenCV, ArUco, video kaydı. Bu depoda yalnızca ortak `VisionSource` arayüzü ve sahte uygulaması yazılır; gerçek görüntü işleme koduna yer açılır ama yazılmaz, `vision` paketindeki gerçek koda dokunulmaz.

## Puanlanan maddeler ve sayısal kurallar
- **Ö4-1** Kablosuz bağlantı; şarj durumu ve eğim açısı canlı gösterilir; iletişim 1 Hz.
- **Ö4-2** Hareket ve yön bilgisi kameradan tespit edilip anlık gösterilir (görüntü işleme ekibi).
- **Ö4-3** Seçilen göreve göre başarı **otomatik** değerlendirilir.
- **Ö4-4** Her test video veya **zaman damgalı kayıtla** otomatik sonuç raporu üretir; sonuç sonradan elle "geçti" yapılamaz.
- **Ö5** Bütünleşik görevde her tekrarın sonunda sonuç kaydı üretilir.
- Bağlantı 2 s'den uzun kopmamalı. Süre toleransı ±2 s (referans: jüri kronometresi). Yaklaşık 1 m hareketin kabul aralığı 0,8–1,2 m. Şarj, doğru yerleşmeden sonra en geç 5 s içinde başlamalı.
- Uygulama robota komut **göndermez**; bağlantı tek yönlüdür (robot → telefon).

## Kapsam
Yapılacak: klasik Bluetooth SPP telemetri istemcisi ve sahte kaynak; bağlantı izleme; ekranlar (Bağlantı, Görev seçimi, Canlı izleme, Sonuç, Geçmiş, Geliştirici); görev akışı ve otomatik değerlendirme; zaman damgalı değiştirilemez kayıt ve PDF rapor; `tools/fake_robot.py`.

Yapılmayacak: görüntü işleme ve video kaydı; robota komut gönderme, eldiven; iOS, tablet düzeni, çoklu dil; internet izni, analitik, reklam, oturum açma, bulut senkronizasyonu.

## Kısıt: ESP32 yok
- Uygulamanın tamamı önce sahte telemetri kaynağıyla çalışır hale gelir.
- Gerçek Bluetooth kodu Windows bilgisayarla test edilir: telefon bilgisayarla eşleştirilir, "Gelen" Bluetooth COM portu açılır, Python betiği bu porta protokol satırları yazar.
- ESP32'ye özgü davranışlar (zamanlama sapması, menzil, eşleşme ayrıntıları, yeniden bağlanma süresi) şimdi doğrulanamaz; kod bunlara dayanıklı yazılır ama **"test edildi" diye raporlanmaz**.
- Emülatör kullanılmaz; tüm testler gerçek Android telefonda.

## Telemetri protokolü (taslak – robot tarafıyla onaylanacak; kendi kendine değiştirme)
- Taşıma: klasik Bluetooth SPP (RFCOMM), UUID `00001101-0000-1000-8000-00805F9B34FB`. BLE değil.
- Robot saniyede bir **tek satır** gönderir; satır `\n` ile biter, `\r` yok sayılır. ASCII, alanlar virgülle ayrılır, ondalık ayırıcı nokta.
- Biçim: `seq,t_ms,battery_pct,tilt_deg[,battery_mv]`
  - `seq`: tam sayı ≥ 0, her satırda 1 artar
  - `t_ms`: robotun açılışından beri geçen süre, ms, tam sayı ≥ 0
  - `battery_pct`: tam sayı 0–100
  - `tilt_deg`: derece, ondalıklı, işaretli
  - `battery_mv`: **isteğe bağlı** 5. alan, pil gerilimi mV
- Örnekler: `152,152034,78,-1.25` · `153,153035,78,-0.98,11870`
- Çözümleme kuralları (`TelemetryParser` saf fonksiyon):
  - 4 veya 5 alan kabul edilir; diğer her durum bozuk satır.
  - Sayıya çevrilemeyen alan, `battery_pct` ∉ [0,100], `|tilt_deg|` > 90, negatif `seq`/`t_ms` → bozuk satır.
  - 128 karakteri aşan satır → bozuk satır, tampon temizlenir.
  - Bozuk satır uygulamayı asla çökertmez; atlanır, sayaç artar, olay kaydına satırla birlikte `MALFORMED_LINE` yazılır.
  - `seq` geriye giderse `ROBOT_RESTART` olayıdır; sayaçlar yeni `seq`'ten devam eder, hata sayılmaz.
  - Her başarılı satır, telefonun geliş anı (`SystemClock.elapsedRealtime`) ile `TelemetrySample` olur.

## Mimari
- Kotlin, Jetpack Compose, Material 3, Navigation Compose; minSdk 26, targetSdk en güncel kararlı sürüm.
- Coroutines + Flow/StateFlow; Bluetooth G/Ç ana thread'de yapılmaz.
- Room (kayıt), kotlinx.serialization (olay JSON'u), Android `PdfDocument` (rapor), `FileProvider` (paylaşma).
- Bağımlılık enjeksiyonu: manuel `AppContainer`. Test: JUnit, kotlinx-coroutines-test, isteğe bağlı Turbine. Ek kütüphane eklemeden önce gerekçesi yazılır.
- Paketler: `telemetry`, `vision` (yalnız arayüz + sahte kaynak), `session`, `evaluation`, `record`, `ui`, `devtools`.
- **Tüm değerler (eşik, süre, UUID, alan sırası) tek bir yapılandırma nesnesinde toplanır**; koda dağılmış sabit olmaz.

Telemetri katmanı:
- `TelemetrySource`: `samples: Flow<TelemetrySample>`, `connection: StateFlow<ConnectionState>` (Disconnected, Connecting, Connected, Reconnecting(attempt)), `start()`, `stop()`. Uygulamanın geri kalanı hangi kaynağın bağlı olduğunu bilmez.
- `FakeTelemetrySource`: 1 Hz satır **metni** üretir ve gerçek parser'dan geçirir. Senaryolar: `NORMAL`, `GAP_3S`, `SKIP_SEQ`, `MALFORMED`, `RECOVERY`, `CHARGING`, `ROBOT_RESTART`.
- `LinkMonitor` (kaynaktan bağımsız, saf mantık, saat enjekte edilir): 2000 ms'yi aşan her boşluk kopma olayıdır (başlangıç, bitiş, süre); soket açık olsa bile veri gelmiyorsa kopmadır. İstatistik: kopma sayısı, en uzun kopma, kayıp satır (`seq` boşlukları), bozuk satır, ortalama satır aralığı. "Son veri: 0,4 s önce" için akış verir.
- `BluetoothTelemetrySource`: ayrıntılar aşağıda.

Görüntü işleme arayüzü (alan adları görüntü işleme sorumlusuyla netleşecek; değişirse yalnız bu dosya değişmeli):
- `VisionSample`: `atElapsedMs`, `motion` (STATIC/MOVING/TURNING), `direction` (FORWARD/BACKWARD/LEFT/RIGHT), `positionM`, `headingDeg`, `distanceTravelledM`, `docked`, `boxOnRobot`, `markerVisible`. `markerVisible` dışındaki alanlar null olabilir (null = bilinmiyor).
- `VisionSource { val samples: Flow<VisionSample> }`; `FakeVisionSource` Geliştirici ekranından seçilen senaryoya göre veri üretir.
- "Toparlanma" durumu kameradan değil **telemetriden (eğim)** çıkarılır.

## Bluetooth (klasik, SPP)
- İzinler: Android 12+ `BLUETOOTH_CONNECT` (çalışma anında); Android 11 ve altı `BLUETOOTH` (maxSdkVersion 30). Tarama yok: `BLUETOOTH_SCAN` ve konum izni istenmez.
- Eşleştirme Android ayarlarından yapılır; uygulama yalnız eşleşmiş cihazları listeler. Liste boşsa ayarlara yönlendiren mesaj. Bluetooth kapalıysa açma isteği.
- Bağlantı: `cancelDiscovery()` sonra `createRfcommSocketToServiceRecord(SPP UUID)`, `connect()` IO dispatcher'da.
- Okuma: satır biriktirme tamponu elle yönetilir (yarım satırlar birleştirilir, 128 karakter sınırı).
- Yeniden bağlanma: soket hata verirse veya okuma biterse otomatik; bekleme 0,5 s → 1 s → 2 s, sonra 2 s sabit; kullanıcı "Bağlantıyı kes" diyene kadar sürer; her deneme olay kaydına girer.
- Son kullanılan cihaz hatırlanır ve açılışta önerilir.
- Test sürerken ekran açık kalır (`FLAG_KEEP_SCREEN_ON`) ve bağlantı foreground service içinde tutulur (Android 14+ `foregroundServiceType="connectedDevice"` + `FOREGROUND_SERVICE_CONNECTED_DEVICE`; Android 13+ bildirim izni).
- Soket her durumda kapatılır.

## Görevler ve otomatik değerlendirme (eşikleri kendi kendine değiştirme)
Akış (`TestSession` durum makinesi): BOŞTA → GÖREV SEÇİLDİ → ÇALIŞIYOR → BİTTİ → DEĞERLENDİRİLDİ → kayıt kapandı.
- "Testi Başlat": monotonik saat başlar, kayıt açılır. Bitiş: "Testi Bitir" ya da görevin otomatik bitiş koşulu.
- Karar otomatik verilir, kullanıcı **değiştiremez**; yalnız isteğe bağlı not ekler (ayrı olay olarak zincire girer, kararı etkilemez).
- Süreler yalnız `SystemClock.elapsedRealtime` ile ölçülür; duvar saati yalnız raporda tarih/saat içindir.
- Tüm eşikler `EvaluationConfig`'te durur. Her kural saf fonksiyondur, birim testlidir ve kararın gerekçesini (ölçüt, ölçülen değer) verir.

Görevler (başlangıç değerleri; tam kurallar `prompt.txt` bölüm 7):
- **A) Statik Denge:** süre ≥ 30 s, boyunca STATIC, `|eğim|` hiç 30°'yi aşmadı, kutu robot üzerinde. Otomatik bitiş: 30 s.
- **B) Yönlendirme** (alt görevler B1 1 m ileri + 3 s dur, B2 1 m geri + 3 s dur, B3 sağa dönüş, B4 sola dönüş):
  - B1/B2: yön doğru, mesafe 0,8–1,2 m, ardından ≥ 3 s STATIC, kutu robot üzerinde.
  - B3/B4: dönüş yönü doğru, açı değişimi 90° ± 30°, kutu robot üzerinde.
- **C) Şarj Etme:** `docked=true` sonrası en geç 5 s içinde şarj başlangıcı. Şarj başlangıcı = docked + eğim sabit (son 2 s'de değişim < 2°) + pil yükseliyor (`battery_mv` varsa son 3 s'de ≥ 50 mV; yoksa `battery_pct` artışı).
- **D) Bütünleşik Görev (Ö5):** sırayla 1) başta ≥ 5 s STATIC, 2) hareket (yaklaşık 1 m ve yön değişimi), 3) hedefte ≥ 5 s STATIC ve kutu üzerinde, 4) yerleşme ve C'deki şarj kuralı. Dört adım da sağlanmalı ve kutu hiç düşmemeli.
- **Toparlanma** (canlı durum, telemetriden): `|eğim|` ≥ 8° olduktan sonra 10 s içinde ≤ 2°'ye dönüp en az 1 s kalırsa "toparlandı".
- Görüntü verisi yoksa (`markerVisible=false` veya alan null) ölçüt "ÖLÇÜLEMEDİ" olur ve karar **KALDI**'dır. Uygulama asla eksik veriyle "geçti" vermez.

## Kayıt, değiştirilemezlik ve rapor (rapor içeriğini kendi kendine değiştirme)
- Room: `TestSession` ve `EventRecord` (türler: TEST_STARTED, TELEMETRY, VISION, LINK_GAP, MALFORMED_LINE, ROBOT_RESTART, RECONNECT_ATTEMPT, TEST_ENDED, DECISION, NOTE; JSON gövde, `prevHash`, `hash`).
- DAO'larda **UPDATE ve DELETE yoktur**, yalnız INSERT. Kapanmış oturuma olay eklenemez (NOTE hariç).
- Hash zinciri: `hash = SHA-256(prevHash + kanonik JSON(olay))`; ilk `prevHash` oturum kimliğinden türetilir. `verify(sessionId)` zinciri baştan hesaplar; bozuksa "Kayıt bütünlüğü bozuk".
- PDF rapor test bitince otomatik üretilir ve paylaşılabilir: başlık, karar ve ölçüt tablosu, süre/mesafe/son konum, telemetri özeti, zaman çizelgesi, son hash. Olay kaydı JSON olarak da dışa aktarılabilir. Video yok.

## Arayüz
- Kullanım: telefon masa tutucusunda, ekrana 1–2 m'den bakılır. Dikey ve yatay çalışır; canlı izleme yatay için tasarlanır (solda ileride kamera önizlemesi alanı, sağda ölçümler).
- Tasarım dili: sade, teknik, ölçüm cihazı gibi. Material 3, **dinamik renk kapalı**; nötr zemin, tek vurgu rengi (koyu petrol mavisi) yalnız birincil eylemlerde; yeşil/amber/kırmızı yalnız durum için ve her zaman yazı + ikonla birlikte. Tabular rakamlar, telemetri değerleri 48–64 sp, birimler her zaman yazılır. 8 dp ızgara. Açık ve koyu tema. Dokunma alanı ≥ 48 dp, WCAG AA kontrast, TalkBack etiketleri.
- Kaçınılacaklar: emoji, gradyan, blur, neon, her karta gölge, her yerde hap buton, gereksiz animasyon, boş karşılama metinleri, anlamsız illüstrasyon, ikon yığını.
- Ekranlar: Bağlantı, Görev seçimi, Canlı izleme, Sonuç, Geçmiş (salt okunur; silme ve düzenleme yok), Geliştirici (gizli; Ayarlar'da sürüm satırına 7 kez dokununca). Ekran içerikleri `prompt.txt` bölüm 9'da.
- Metinler Türkçe, kısa, etken çatı. Hata mesajı neyin olduğunu ve ne yapılacağını söyler; özür dilemez.

## Bilgisayar test düzeneği
- `tools/fake_robot.py` (Python 3, pyserial): `--port COM5 --scenario normal|gap|skip|malformed|recovery|charging|restart --hz 1`; satırı porta ve konsola yazar; senaryolar `FakeTelemetrySource` ile aynı; Ctrl+C ile temiz kapanır.
- `tools/README_test.txt`: Windows'ta "Gelen" COM portu kurulumunun adımları.

## Uygulama sırası (`prompt.txt` bölüm 12)
1. Proje iskeleti, tema (açık/koyu), navigasyon, boş ekranlar.
2. `TelemetrySample` + `TelemetryParser` + testleri.
3. `TelemetrySource` arayüzü + `FakeTelemetrySource` (tüm senaryolar).
4. `LinkMonitor` + testleri; Canlı izleme ekranı sahte veriyle.
5. `VisionSource` arayüzü + `FakeVisionSource`.
6. `TestSession` durum makinesi + Görev seçimi ekranı.
7. `EvaluationConfig` + `Evaluator` + testleri; Sonuç ekranı.
8. Room kayıt + `HashChain` + testleri; Geçmiş ekranı.
9. PDF rapor + paylaşma.
10. `BluetoothTelemetrySource` + izin akışı + Bağlantı ekranı + foreground service.
11. `tools/fake_robot.py` + README; bilgisayarla uçtan uca deneme.
12. Geliştirici ekranı; son görsel düzeltmeler; elle kabul kontrolleri.

**Mevcut durum (2026-11-11):** Uygulama `prompt.txt`'ye göre sıfırdan yeniden yazılıyor; eski taslağa göre yazılmış kod silindi (git geçmişinde, `5d74e87` ve öncesi). Adım 1–3 tamam (KT-01 geçti). Ekranlar durum modelleriyle (`ui/model`) yazıldı ve henüz veri katmanına bağlı değil; bağlama adım 4'ten itibaren. Adımların güncel durumu `docs/izlenebilirlik.md`'de tutulur.

## Testler ve kabul
- Zorunlu birim testleri ve sınır değerleri `prompt.txt` bölüm 11'de: `TelemetryParser`, `LinkMonitor`, `Evaluator` (0,79 / 0,80 / 1,20 / 1,21 m; 29,9 / 30,0 s; 5,0 / 5,1 s), `HashChain`, `TestSession`.
- Elle kabul kontrolleri (gerçek telefonda) aynı bölümde: 30 dk sahte kaynak, 10 dk bilgisayar betiği (ortalama aralık 1,0 s ± 0,1 s, kopma 0), durdur/başlat, ekran kilidi ve arka plan, her görevde doğru karar + PDF + bütünlük, kronometreyle ±0,5 s.

## İş akışı: V-model
Her adım V'nin sol kolundan (tanım) sağ koluna (doğrulama) ilerler:

| Tanım (sol kol) | Doğrulama (sağ kol) | Nerede |
|---|---|---|
| Gereksinim (`G-xx`) | Kabul testi (gerçek telefon, elle senaryo) | `docs/izlenebilirlik.md` |
| Sistem tasarımı (görev akışı, ekranlar) | Sistem testi | `docs/izlenebilirlik.md` |
| Mimari (arayüzler: `TelemetrySource`, `VisionSource`…) | Entegrasyon testi (sahte kaynaklarla, coroutine test) | `app/src/test` |
| Modül tasarımı (sınıf/fonksiyon) | Birim testi | `app/src/test` |

- Kod yazmadan önce adımın gereksinimleri ve kabul ölçütleri belirlenir; testler **önce** yazılır, sonra kod.
- Her test sınıfının başında karşıladığı gereksinim kimlikleri (`G-xx`) yazılır; `docs/izlenebilirlik.md` gereksinim → test eşlemesini tutar.
- Zamana bağlı mantık enjekte edilen saatle yazılır ki testte sanal zamanla doğrulanabilsin.

## Çalışma kuralları
- İşler yukarıdaki sırayla yapılır. Her adımın sonunda proje derlenmeli ve o adımın testleri geçmeli; sonra yapılan iş 3–5 satırda özetlenir ve **bir sonraki adıma geçmeden onay beklenir**.
- Belirsiz noktada tahmin yürütme. Aşağıdaki açık sorulardan biriyse yazılı varsayımla ilerle ve özetinde belirt; değilse sor.
- Protokolü, değerlendirme eşiklerini ve rapor içeriğini kendi kendine değiştirme; bunlar diğer ekiplerle anlaşmaya bağlı.
- `prompt.txt`'de olmayan özellik ekleme.

## Açık sorular (varsayımla ilerle, özetinde belirt)
- `battery_mv` protokole eklenecek mi? Varsayım: isteğe bağlı 5. alan.
- Satırı robot tarafında kim gönderiyor, alan sırası onaylandı mı? Varsayım: yukarıdaki protokol geçerli.
- Dönüş görevinde açı toleransı? Varsayım: 90° ± 30°.
- Devrilme eşiği? Varsayım: `|eğim|` > 30°.
- Bütünleşik görevin bitiş koşulu ve "kutu durumu"nun tam tanımı? Varsayım: görev D'deki tanım.
- `VisionSample` alan adları görüntü işleme tarafıyla netleşecek.
- Robot cihaz adı? Varsayım: "ROBOT-" ile başlar; yalnız sıralamada öne almak için kullanılır, filtre değildir.
