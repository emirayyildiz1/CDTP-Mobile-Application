# Test sonuçları: görüntü işleme ve görev akışı

Tarih: 5 Aralık 2026. Dal: `goruntu-isleme`. Cihaz: Samsung (Android 17).
Bu belge, `goruntu-isleme` dalında eklenen kısımların (kamera ölçümü, görev akışı, değerlendirme,
kayıt, rapor) neyle, nasıl denendiğini ve ne sonuç verdiğini özetler. Kodun anlatımı
[goruntu-isleme.md](goruntu-isleme.md) belgesindedir.

## Özet

| Ne | Nasıl | Sonuç |
|---|---|---|
| Birim testleri | `./gradlew testDebugUnitTest` | 104/104 geçti |
| Telefon ile bilgisayar aynı ölçümü veriyor mu | Aynı video iki tarafta işlendi, kareler karşılaştırıldı | Ortanca fark 0,12 cm, en büyük 1,7 cm (hedef ≤ 2 cm) |
| Görev akışı uçtan uca | Telefonda 12 sahte senaryo + 1 yanlış görev denemesi | 13/13 beklenen karar |
| Kayıt bütünlüğü | 20 kaydın hash zinciri bilgisayarda bağımsız olarak yeniden hesaplandı | 20/20 sağlam |
| Bulunan hata | Robot verisi olan kayıtlar "BOZUK" görünüyordu | Düzeltildi, testi eklendi |

## 1. Birim testleri

| Test | Sayı | Ne deniyor |
|---|---|---|
| `VisionLogicTest` | 16 | Kurulum kontrolü, Kalman iz takibi, hareket sınıfı, kutu ve yerleşme kuralları |
| `EvaluatorTest` | 12 | Görev kuralları ve sınır değerleri (0,79 / 0,80 / 1,20 / 1,21 m; 29,9 / 30,0 s; 5,0 / 5,1 s), durum geçişleri, hash zinciri |
| `FakePipelineTest` | 6 | Sahte görüntü + sahte robot satırları (gerçek ayrıştırıcıdan) → oturum → otomatik bitiş → karar, bütün senaryolar |
| `RecordStoreTest` | 4 | Kaydı dosyaya yazıp geri okuma; değiştirilen ya da silinen satırın bulunması |
| Arkadaşın testleri | 66 | Ayrıştırıcı, sahte telemetri, biçimler, ekran modelleri, gezinme |

## 2. Telefon ile bilgisayar karşılaştırması

`hareket_yan_ust.mp4` videosunda kutu 0'dan 120 cm'ye sürüldü, yan ve üst marker birlikte
kullanıldı. Video bilgisayarda (Python) ve telefonda (Kamera testi → Geliştirici araçları →
"test_videos klasöründeki videoları işle") işlendi. Aynı karelerin robot konumları karşılaştırıldı.

| Arama | Konum farkı (ortanca / en büyük) | Kare başına süre |
|---|---|---|
| Tam (bilgisayarla aynı) | 0,004 cm / 0,37 cm | ~290 ms |
| Hızlı (ArUco3, varsayılan) | 0,12 cm / 1,7 cm | ~47 ms |

Tam arama telefonda saniyede ~4 kare kalıyor. Hedef en az 10 kare olduğu için hızlı arama
varsayılan yapıldı.

## 3. Sahte senaryolarla uçtan uca deneme

**Nasıl:** Kamera testi → Geliştirici araçları → Sahte senaryo seçildi. Seçiliyken test hem kamera
görüntüsünü hem robot satırlarını sahte üretir. Robot satırları gerçek satır biçimindedir
(`seq,t_ms,battery_pct,tilt_deg,battery_mv`) ve gerçek ayrıştırıcıdan geçer. Bluetooth dışında
akışın tamamı çalışır: Görev seçimi → Testi Başlat → Canlı izleme → otomatik bitiş → karar →
kayıt → PDF rapor → Geçmiş. Her deneme adb ile otomatik yürütüldü, sonuç ekrandan okundu.

| # | Senaryo | Görev | Beklenen | Sonuç |
|---|---|---|---|---|
| 1 | Hareketsiz dur (30 s) | Statik denge | GEÇTİ | GEÇTİ |
| 2 | Hareketsiz, 10° itilip toparlanır | Statik denge | GEÇTİ, toparlanma 1 | GEÇTİ, toparlanma 1 |
| 3 | Hareketsiz, sonra devrilir (45°) | Statik denge | KALDI (eğim) | KALDI |
| 4 | 1 m ileri git ve dur | İleri git ve dur | GEÇTİ | GEÇTİ |
| 5 | 1 m geri git ve dur | Geri git ve dur | GEÇTİ | GEÇTİ |
| 6 | Sağa 90° dön | Sağa dönüş | GEÇTİ | GEÇTİ |
| 7 | Sola 90° dön | Sola dönüş | GEÇTİ | GEÇTİ |
| 8 | 1 m ileri, kutu 4. saniyede düşüyor | İleri git ve dur | KALDI (kutu) | KALDI |
| 9 | 1 m ileri, robot verisi 4 s kesiliyor + 1 bozuk satır | İleri git ve dur | GEÇTİ; 1 kopma, 4 kayıp, 1 bozuk | GEÇTİ; 1 kopma (4,0 s), 4 kayıp, 1 bozuk |
| 10 | İstasyona yerleş, şarj başlar | Şarj etme | GEÇTİ | GEÇTİ (şarj 3,0 s sonra) |
| 11 | İstasyona yerleş, şarj başlamaz | Şarj etme | KALDI (şarj) | KALDI |
| 12 | Bütünleşik görev (dur → 1 m → sola 90° → dur → yerleş → şarj) | Bütünleşik görev | GEÇTİ | GEÇTİ (25,1 s) |
| 13 | 1 m ileri git ve dur | Geri git ve dur | KALDI (yanlış yön) | KALDI |

Senaryo 9'da bağlantı kopması kararı değiştirmez, yalnız raporun telemetri özetinde görünür.
Kayıp satır 4'tür: 3 sessiz saniye ve bozuk satırın kendisi.

**Rapor ve kayıt kontrolü:**
- Telefondaki 20 kaydın `events.log` dosyası bilgisayara alındı. Hash zinciri uygulamadan bağımsız
  bir betikle yeniden hesaplandı, 20/20 sağlam çıktı. Geçmiş ekranında da hepsi "doğrulandı".
- PDF raporların metni okundu: ölçütler, ölçümler, telemetri özeti, zaman çizelgesi, "Sahte
  senaryo" uyarısı ve "Kayıt zinciri: doğrulandı" satırı doğru.
- Kayıt dosyası elle değiştirilince Geçmiş'te "Kayıt bütünlüğü bozuk" göründüğü daha önce
  denendi. Aynı durum artık `RecordStoreTest`'te otomatik olarak deneniyor.
- Denemelerin kayıtları ve raporları bilgisayarda saklandı, telefondaki Geçmiş boşaltıldı.

## 4. Bulunan hatalar

| Hata | Etkisi | Düzeltme |
|---|---|---|
| Kayıt okunurken olayın sıra numarası, yükteki ilk `"seq"` alanından alınıyordu. Telemetri olayının gövdesinde de robotun `seq`'i var. | Robot verisi olan her kayıt Geçmiş'te ve raporda "BOZUK" görünürdü. Bluetooth bağlanınca bütün testler etkilenirdi. | Olayın kendi `seq` ve `type`'ı satırın sonundan okunuyor. `RecordStoreTest` eklendi. |
| Düzeltmedeki arama kalıbında `}` kaçışsızdı. Bilgisayardaki Java kabul ediyor, Android etmiyor. | Telefonda test bitince uygulama kapandı. Birim testleri bilgisayarda çalıştığı için yakalanmadı. | Kaçış eklendi. Telefonda yeniden denendi. |
| Ortalama satır aralığı aşağı yuvarlanıyordu. | 1 Hz veri "0,9 s" görünüyordu. | İki ondalık doğru yuvarlama ("1,00 s"). Raporda da var. |

## 5. Henüz denenmeyenler

- **Gerçek robot ve Bluetooth:** telemetri bağlantısı arkadaşın kısmı. Bağlanınca bu belgedeki
  sahte denemeler gerçek veriyle tekrarlanmalı.
- **Kamerayla canlı görev testi:** istasyon ve robot marker'larıyla "İleri git ve dur". Şu ana
  kadar kamera ölçümü kayıtlı videolarla doğrulandı.
- **Uygulama içinde kamera ayarlaması (ChArUco):** ekran hazır, telefonla tahta üzerinde
  denenmedi. Şimdilik bilgisayardaki ayarlama değerleri kullanılıyor.
- Uzun süreli çalışma (30 dk), ekran kilitlenip açılınca testin sürmesi, kronometreyle süre
  karşılaştırması (prompt.txt bölüm 11, elle kabul kontrolleri 1, 4, 6).
