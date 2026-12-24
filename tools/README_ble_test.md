# Robot olmadan BLE testi (nRF Connect)

İkinci bir Android telefon robotu taklit eder: **R** = robot rolündeki telefon,
**U** = uygulamanın kurulu olduğu telefon. Emülatör kullanılmaz.
Menü adları nRF Connect sürümüne göre biraz değişebilir.

| Öğe | Değer |
|---|---|
| Cihaz adı | `ROBOT-01` |
| Service UUID | `ddb1149a-02e1-4c01-a58a-c5d5906cc693` |
| Telemetri characteristic (notify) | `508baf49-0b22-4984-9520-18ec60f99b86` |

UUID'ler **yer tutucudur**. Gerçekleri gelince yalnız
`app/src/main/java/com/cdtp_project/first/telemetry/RobotBleConfig.kt` ve bu tablo değişir.

## 1. R telefonunu hazırla

1. Android Bluetooth ayarlarında telefonun adını `ROBOT-01` yap.
2. **nRF Connect for Mobile**'ı kur, aç ve Bluetooth izinlerini ver.
3. Menü → **Configure GATT server** → yeni yapılandırma ekle.
4. **Add service** → "Custom service" → yukarıdaki Service UUID.
5. Servise **characteristic** ekle: yukarıdaki characteristic UUID, özellik **Notify**.
6. Characteristic'e **descriptor** ekle: *Client Characteristic Configuration* (`0x2902`),
   okuma ve yazma izni açık. Bu yoksa uygulama abone olamaz.
7. Yapılandırmanın seçili olduğundan emin ol.
8. **Advertiser** sekmesi → yeni yayın: **Connectable** açık;
   *Advertising data*'ya **Service UUID**, *Scan response data*'ya **Complete Local Name** ekle.
9. Yayını başlat; süre sınırını kapat.

## 2. U telefonundan bağlan

1. Bağlantı ekranı → **ROBOT** bölümü → **Robot ara** → `ROBOT-01` → **Bağlan**.
2. Beklenen: "Bağlı · ROBOT-01 · veri bekleniyor".
3. **Canlı telemetriyi aç**.

## 3. Bildirim gönder

R telefonunda bağlanan cihazın sekmesinde **Server** görünümünü aç. Characteristic'in yanındaki
gönder (ok) düğmesine bas, tür olarak **TEXT** seç ve gönder:

```
152,152034,78,-1.25
```

Beklenen: Şarj **78 %**, Eğim **-1,3 °**. Sonraki satırlarda `seq`'i 1, `t_ms`'i 1000 artır.
Elle 1 Hz tutturmak zordur; 2 s'yi aşan her aralık haklı olarak kopma sayılır. 1 Hz ve 10 dakikalık
testte gerçek ESP32'yi kullan.

## 4. Denenecek durumlar

| Durum | Yapılacak | Beklenen |
|---|---|---|
| Bozuk veri | `152,abc` veya `1,1000,140,0` gönder | Çökme yok, değerler değişmez; Bağlantı ekranında okunamayan bildirim sayısı artar |
| Veri kesilmesi | 2 s'den uzun bekle | Yalnız ROBOT başlığı kırmızı: "Veri gelmiyor · 2,4 s"; kopma sayısı artar |
| Bağlantı kopması | R'de bağlantıyı kes veya Bluetooth'u kapatıp aç, yayını yeniden başlat | ROBOT başlığı amber: "Yeniden bağlanıyor"; ELDİVEN etkilenmez |
| Robot yeniden başladı | `seq`'i 0'dan başlat | Hata sayılmaz |

Bluetooth kapatılıp açılınca R'nin adresi değişebilir. Yeniden bağlanma o zaman başarısız olur:
**Bağlantıyı kes** → **Robot ara** ile yeniden bul. Gerçek ESP32'nin adresi sabittir.

## 5. İkinci telefon olmadan

Ayarlar → **Sürüm** satırına 7 kez dokun. Bağlantı ekranında ROBOT → Veri kaynağı →
**Sahte veri · normal** veya **Sahte veri · ara sıra 3 s kopma** → **Bağlan**.
Bu sırada eldivene gerçek BLE ile bağlanılabilir.

## 6. Kabul kontrolleri

- [ ] Eldiven tek başına bugünkü gibi çalışıyor.
- [ ] Robot tek başına: sahte kaynak ve nRF Connect ile şarj ve eğim güncelleniyor.
- [ ] İkisi birlikte 10 dakika kopmadan çalışıyor.
- [ ] Birini kesince diğeri etkilenmiyor; kopan kendiliğinden bağlanıyor.
- [ ] Bozuk bildirim uygulamayı çökertmiyor.
- [ ] Ekran 1,5 m'den okunuyor; hangi değerin hangi cihaza ait olduğu anlaşılıyor.
