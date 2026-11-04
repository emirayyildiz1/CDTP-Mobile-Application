# Gereksinim – Test İzlenebilirliği (V-model)

Kaynak: `CLAUDE.md` → "Şartnamenin uygulamadan istedikleri" ve "Telemetri protokolü".
`Ş` = doğrudan şartname maddesi, `T` = şartnameden türetilmiş teknik gereksinim.

## Gereksinimler

| Kimlik | Tür | Gereksinim |
|---|---|---|
| G-01 | Ş | Şarj (pil düzeyi) ve eğim açısı robottan 1 Hz ile alınır ve canlı gösterilir. |
| G-02 | Ş | Bağlantı uygulama çalışırken 2 s'den fazla kopmamalı; kopmalar tespit edilip kaydedilir. |
| G-03 | T | Telemetri satırı `seq,t_ms,battery_pct,tilt_deg` biçiminde ayrıştırılır (pil 0–100 tam sayı, eğim ondalık, nokta ayırıcı). |
| G-04 | T | Bozuk, eksik veya aralık dışı satır uygulamayı çökertmez; satır atlanır, hata sayacı artar. |
| G-05 | T | `seq` boşlukları kayıp satır olarak sayılır. |
| G-06 | T | Kopma olursa otomatik yeniden bağlanılır. |
| G-07 | Ş | Kullanıcı görev seçer; Testi Başlat ile süre ve kamera kaydı başlar; Testi Bitir veya bitiş koşuluyla test biter. |
| G-08 | Ş | Canlı ekranda şarj, eğim, sayaç, hareket durumu ve yön gösterilir. |
| G-09 | Ş | Statik Denge: 30 s dengede kalma. |
| G-10 | Ş | Robot Yönlendirmesi: doğru yön ve 0,8–1,2 m mesafe. |
| G-11 | Ş | Şarj Etme: şarj başlangıcının 5 s içinde tespiti (kamera + eğim + pil). |
| G-12 | Ş | Bütünleşik Görev: ilaç kutusunun başarılı taşınması. |
| G-13 | Ş | Süre toleransı ±2 s. |
| G-14 | Ş | Sonuç (kayıt + ölçülen değerler + geçti/kaldı) sonradan elle değiştirilemez biçimde saklanır. |
| G-15 | Ş | Bağlantı tek yönlüdür (robot → telefon); telefondan komut gönderilmez. |

## Doğrulama eşlemesi

| Kimlik | Birim testi | Entegrasyon testi | Kabul / sistem testi | Durum |
|---|---|---|---|---|
| G-01 | – | `FakeTelemetrySourceTest` (saniyedeBirOrnek_seqBirerArtar, degerlerGecerliAraliktaKalir, baglantiDurumu_toplamaSuresinceBagli); `AppControllerTest` (baglan_ornekGelir_sarjVeEgimGorunur) | KT-01 | Sahte kaynakla ✔, KT bekliyor |
| G-02 | `ConnectionMonitorTest` (tam2000ms_kopmaDegil_2001ms_kopma, kopmaSurerkenTespitEdilir_yeniSatirlaBiter, birdenFazlaKopma_ayriSayilir_enUzunuTutulur) | `TelemetryMonitorTest` (ucSaniyelikDuraklama_suresinceKopmaGorunur, ikiArdisikKayip_kopmaVeKayipBirlikte) | Gerçek BT bekliyor | Tespit ✔ |
| G-03 | `TelemetryParserTest` (ornekSatir, satirSonuCrLfVeBosluk, sinirDegerler) | `FakeTelemetrySourceTest` (turkceYerelAyardaDaNoktaliOndalikUretir) | – | ✔ |
| G-04 | `TelemetryParserTest` (bosSatir, sayiOlmayanAlanlar, eksikVeFazlaAlan, aralikDisi) | `FakeTelemetrySourceTest` (bozukSatirAtlanirVeHataSayaciArtar) | – | ✔ |
| G-05 | `ConnectionMonitorTest` (seqAtlamasi_kayipSatirSayilir, seqGeriGiderse_robotYenidenBasladi_kayipSayilmaz, ayniSeqTekrarlanirsa_kayipSayilmaz) | `TelemetryMonitorTest` (atlananSeq_kayipSayilir_tekSatirKaybiKopmaDegil) | – | ✔ |
| G-06 | – | – | – | Bekliyor |
| G-07 | – | `AppControllerTest` (tamAkis_gorevSec_baslat_bitir_sonuc, testBitinceSayacDurur, testSurerkenGeri_etkisiz, calismayanTestiBitirmek_etkisiz, dortGorevVar) | KT-02 | İskelet ✔ (kamera kaydı ve bitiş koşulu sonraki haftalar) |
| G-08 | `FormatTest` | `AppControllerTest` (tamAkis_…) | KT-02 | Şarj/eğim/sayaç ✔; hareket durumu ve yön görüntü işlemeyi bekliyor |
| G-09 … G-15 | – | – | – | Sonraki haftalar |

## Kabul testleri (gerçek telefonda, elle)

Her sürümde telefonda uygulanır; sonuç tarih ve sürümle birlikte aşağıya yazılır.

**KT-01 – Canlı telemetri ve kopma (sahte kaynak)**
1. Uygulamayı aç → "Bağlantı" ekranı, durum "Bağlı değil".
2. "Sahte kaynağa bağlan (test)" → durum "Bağlı"; şarj ve eğim saniyede bir değişir, "Alınan satır" saniyede 1 artar.
3. Telefonu döndür → bağlantı ve sayılar korunur.
4. "Bağlantıyı kes" → durum "Bağlı değil".

**KT-02 – Görev akışı ve sayaç**
1. Bağlıyken "Görev seçimine geç" → dört görev listelenir (başlık + başarı ölçütü).
2. "Statik Denge" → canlı ekran, sayaç 00:00.0.
3. "Testi Başlat" → sayaç ilerler; telefonun kronometresiyle 30 s karşılaştır, fark ±2 s içinde olmalı (G-13).
4. Test sürerken geri tuşu → ekran değişmez.
5. "Testi Bitir" → "Sonuç" ekranında görev, süre, son şarj/eğim, kopma ve kayıp satır görünür.
6. "Yeni test" → görev seçimine döner.

| Tarih | Sürüm (commit) | Telefon / Android | KT-01 | KT-02 | Not |
|---|---|---|---|---|---|
| | | | | | |
