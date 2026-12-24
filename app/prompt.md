# Görev: Robotla BLE bağlantısı ve ortak telemetri arayüzü

İki Tekerlekli Ev İçi Hasta Destek Robotu · YTÜ EEF ÇDTP 2026–2027 Güz
Mobil uygulama · Sorumlu: Emir Ayyıldız

## Özet

Uygulama şu an **eldivenle BLE üzerinden sorunsuz haberleşiyor.** Bu görevde:

1. Uygulama **robotla da BLE ile** bağlanacak ve robottan **eğim açısı** ile **şarj (pil) yüzdesini** alacak.
2. Uygulama **eldivene ve robota aynı anda** bağlı kalabilecek.
3. İki cihazdan gelen telemetri **tek bir ortak ekranda** gösterilecek. Hangi değerin robota, hangisinin eldivene ait olduğu ilk bakışta anlaşılacak.

Bunların dışında hiçbir şey yapılmayacak.

---

## 1. Kesin kurallar

- **Eldiven tarafına dokunma.** Eldivenin bağlantı kodu, tarama mantığı, UUID'leri, veri çözümlemesi ve davranışı olduğu gibi kalır. Eldivenin bugün gösterdiği bilgiler yeni ekranda da aynı şekilde görünmeli.
    - Ortak bir yapı kurmak için eldiven koduna dokunman gerekiyorsa, önce neyi neden değiştireceğini yaz ve onay bekle. Tercih edilen yol: eldiven kodunu değiştirmeden, robot için onun yanına ayrı bir bağlantı sınıfı eklemek.
- Görev mantığına, değerlendirme kurallarına, kayıt, rapor ve görüntü işleme koduna dokunma. Bunlarda hata görürsen düzeltme, sadece bildir.
- Yeni özellik ekleme. Robota komut gönderme yok; robot bağlantısı tek yönlüdür (robot → telefon).
- Yeni bir kütüphane eklemeden önce gerekçesini yaz.
- Belirsiz bir durumda tahmin yürütme, sor.

## 2. İlk iş: mevcut durumu çıkar (kod yazmadan önce)

Projeyi oku ve bana kısaca şunları raporla:

- **Eldiven bağlantısı:** Hangi sınıflarda? Tarama mı yapıyor, eşleşmiş cihaz mı kullanıyor? Hangi service/characteristic UUID'lerini kullanıyor? Gelen veri ne, nasıl çözümleniyor, ekranda nerede gösteriliyor?
- **Robot bağlantısı:** Daha önce klasik Bluetooth (SPP) ile yazılmış bir robot bağlantısı var mı? Varsa hangi dosyalarda, uygulamanın hangi kısımları ona bağlı (`TelemetrySource`, `LinkMonitor`, ekranlar)?
- **İzinler:** Manifest'te ve çalışma anında istenen Bluetooth izinleri neler?
- **Ekranlar:** Bağlantı ve canlı izleme ekranları şu an neyi, nasıl gösteriyor?

Sonra bölüm 8'deki sırayla ilerle. **Her adımdan sonra proje derlenmeli, kısa bir özet yaz ve onay bekle.**

## 3. Önemli kısıt: robot donanımı hazır değil

Robot tarafındaki ESP32'nin BLE yayını henüz hazır olmayabilir. Bu yüzden:

- Robot bağlantısı, robotun gerçek UUID'leri bilinmese de çalışacak şekilde yazılır: UUID'ler ve cihaz adı **tek bir yapılandırma nesnesinde** durur (bölüm 4).
- Arayüzü robot olmadan denemek için robot tarafı bir **sahte veri kaynağıyla** da çalışabilmeli (bölüm 6.3).
- Gerçek BLE testi için telefonda **nRF Connect** uygulaması kullanılabilir: başka bir telefonda "Advertiser / GATT Server" ile robotu taklit eden bir servis açılıp bildirim (notify) gönderilir. Bunun nasıl yapılacağını `tools/README_ble_test.md` dosyasında adım adım yaz.
- Emülatör kullanılmaz; testler gerçek Android telefonda yapılır.

## 4. Robot BLE protokolü (taslak, robot tarafıyla onaylanacak)

| Öğe | Değer |
|---|---|
| Cihaz adı | `ROBOT` ile başlar (örn. `ROBOT-01`) |
| Service UUID | `ROBOT_SERVICE_UUID` — yapılandırmada yer tutucu, robot tarafından verilecek |
| Telemetri characteristic | `ROBOT_TELEMETRY_CHAR_UUID` — **notify** |
| Gönderim sıklığı | 1 Hz (saniyede bir bildirim) |

Her bildirimin içeriği tek satır ASCII metindir (sondaki `\n` varsa yok sayılır). Alanlar virgülle ayrılır, ondalık ayırıcı **noktadır**:

```
seq,t_ms,battery_pct,tilt_deg
```

| Alan | Anlamı | Kural |
|---|---|---|
| `seq` | Her bildirimde 1 artan sayaç | tam sayı ≥ 0 |
| `t_ms` | Robotun açılışından beri geçen süre (ms) | tam sayı ≥ 0 |
| `battery_pct` | Şarj (pil) yüzdesi | tam sayı 0–100 |
| `tilt_deg` | Eğim açısı (°), işaretli | \|değer\| ≤ 90 |

Örnek: `152,152034,78,-1.25`

**Çözümleme kuralları** (`RobotTelemetryParser`, saf fonksiyon, birim testli):
- 4 alan zorunlu. Eksik/fazla alan, sayıya çevrilemeyen değer veya aralık dışı değer → bozuk bildirim.
- Bozuk bildirim uygulamayı **asla çökertmez**: atlanır, sayaç artar.
- `seq` geriye giderse robot yeniden başlamıştır; sayaçlar yeni `seq`'ten devam eder, hata sayılmaz.
- Her geçerli bildirim, telefona geliş anı (`SystemClock.elapsedRealtime`) ile birlikte `RobotTelemetry` olur.
- Birim testleri: geçerli satır, eksik/fazla alan, harf, virgüllü ondalık, aralık dışı değer, boş içerik, sonda `\n`.

Robotun önceki klasik Bluetooth (SPP) bağlantısı projede varsa, **BLE ile değiştirilir**. SPP koduna ait izinleri ve sınıfları, başka bir yerde kullanılmıyorsa kaldır; neyi kaldırdığını özetinde yaz.

## 5. Aynı anda iki BLE bağlantısı

- Robot ve eldiven için **iki ayrı `BluetoothGatt` bağlantısı** tutulur. Biri koparsa veya yeniden bağlanırsa diğeri etkilenmez.
- Android'de aynı bağlantı üzerindeki GATT işlemleri (servis keşfi, descriptor yazma vb.) sırayla yapılmalı. Robot bağlantısı kendi işlem kuyruğunu kullanır; eldivenin mevcut akışına karışmaz.
- **Tarama:** Eldiven tarafı hangi yöntemle cihaz buluyorsa (tarama veya eşleşmiş cihaz) robot için de aynı izin yapısı kullanılır. İki cihaz için aynı anda tarama gerekiyorsa tek bir tarama yapılıp sonuçlar cihaz adına/service UUID'sine göre ayrılır. Mevcut eldiven taramasını bozma.
- **Robot bağlantısı adımları:** bağlan → servisleri keşfet → telemetri characteristic'inde notify'ı aç (CCCD descriptor'ına yaz) → bildirimleri çözümle.
- **Yeniden bağlanma (robot):** Bağlantı koparsa otomatik dene: 0,5 s → 1 s → 2 s, sonra 2 s'de sabit. Kullanıcı "Bağlantıyı kes" diyene kadar sürer. Her denemede eski `BluetoothGatt` kapatılır (`close()`).
- **Bağlantı izleme:** Her cihaz için ayrı bir `LinkMonitor` çalışır. Son verinin yaşı ve 2000 ms'yi aşan boşluklar (kopma) her cihaz için ayrı ayrı izlenir. Şartname: robot telemetrisi 1 Hz gelmeli, bağlantı 2 s'den uzun kopmamalı.
- Son kullanılan robot ve eldiven ayrı ayrı hatırlanır; uygulama açılınca ikisine de bağlanmayı önerir.
- Bağlantılar her durumda kapatılır: uygulama kapanırken ve cihaz değiştirilirken.
- Bluetooth işlemleri ana thread'de çalışmaz.

## 6. Mimari

### 6.1 Ortak bağlantı durumu
```kotlin
enum class DeviceRole { ROBOT, GLOVE }

sealed interface LinkState {
    data object Disconnected : LinkState
    data object Connecting : LinkState
    data object Connected : LinkState
    data class Reconnecting(val attempt: Int) : LinkState
}
```
Her cihaz için ayrı bir `StateFlow<LinkState>` vardır. Arayüz iki akışı birlikte izler.

### 6.2 Robot tarafı
```kotlin
data class RobotTelemetry(
    val seq: Long,
    val robotTimeMs: Long,
    val batteryPct: Int,
    val tiltDeg: Float,
    val receivedAtElapsedMs: Long
)

interface RobotTelemetrySource {
    val telemetry: Flow<RobotTelemetry>
    val link: StateFlow<LinkState>
    suspend fun connect(device: BluetoothDevice)
    suspend fun disconnect()
}
```
- `BleRobotTelemetrySource`: gerçek BLE bağlantısı.
- `FakeRobotTelemetrySource`: saniyede bir satır metni üretip gerçek parser'dan geçirir. Senaryolar: `NORMAL` (sabit pil, ±1° gürültülü eğim) ve `GAP` (ara sıra 3 s sessizlik).

### 6.3 Eldiven tarafı
Eldivenin mevcut bağlantı sınıfı **değişmeden** kullanılır. Ortak ekrana bağlamak için gerekiyorsa, eldiven sınıfının mevcut çıktısını okuyan **ince bir uyarlayıcı (adapter)** yaz; eldiven sınıfının içini değiştirme.

### 6.4 Ortak görünüm modeli
Tek bir ViewModel iki kaynağı birleştirir ve ekrana tek bir durum verir:
```kotlin
data class LiveTelemetryUiState(
    val robot: RobotPanelState,   // bağlantı durumu, son veri yaşı, pil %, eğim °, kopma sayısı, en uzun kopma
    val glove: GlovePanelState    // bağlantı durumu, son veri yaşı, eldivenin bugün gösterdiği alanlar
)
```
Değerlendirme ve kayıt tarafı daha önce robot telemetrisini hangi arayüzden alıyorsa, yeni `RobotTelemetrySource` oraya bağlanır; o tarafın koduna dokunulmaz.

## 7. Arayüz

### 7.1 Kullanım bağlamı
Telefon test sırasında masa tipi tutucuda, robottan 1,2–2 m uzakta durur. Ekrana 1–2 m mesafeden bakılır. Değerler bu mesafeden okunabilmeli.

### 7.2 Robotu ve eldiveni ayırt etmek
Ayrım **tek başına renge dayanmaz.** Her panelde birlikte kullanılır:
- Büyük harfli başlık: **ROBOT** / **ELDİVEN**
- Her biri için farklı ve sade bir ikon (robot için robot/tekerlek, eldiven için el)
- Panel başlığının solunda ince bir kimlik şeridi: robot ve eldiven için iki ayrı, sakin ton (örn. petrol mavisi ve kum/okra). Bu tonlar yalnız kimlik için kullanılır, durum (yeşil/amber/kırmızı) için kullanılmaz.
- Her değerin etiketi kendi panelinin içinde durur; iki cihazın değerleri asla aynı satırda karışık gösterilmez.

### 7.3 Bağlantı ekranı
İki ayrı bölüm, alt alta: **Robot** ve **Eldiven**.
- Her bölümün kendi cihaz listesi ve kendi **Bağlan / Bağlantıyı kes** butonu vardır. İkisi birbirinden bağımsız bağlanır ve aynı anda bağlı kalabilir.
- Her bölümde durum satırı, örneğin: "Bağlı · ROBOT-01 · son veri 0,3 s önce"
- Cihaz bulunamazsa ne yapılacağını söyleyen kısa bir mesaj gösterilir (örn. "Robot bulunamadı. Robotun açık ve yakında olduğundan emin olun.").
- Eldiven bölümü bugünkü eldiven bağlantı akışını kullanır; sadece yeni düzene yerleştirilir.

### 7.4 Ortak canlı telemetri ekranı
- **Yatay kullanımda:** iki panel yan yana (solda ROBOT, sağda ELDİVEN).
- **Dikey kullanımda:** iki panel alt alta (üstte ROBOT, altta ELDİVEN).
- **ROBOT paneli:**
    - Başlık satırı: ikon, "ROBOT", bağlantı durumu ve son verinin yaşı
    - Büyük okumalar (48–64 sp, tabular rakamlar): **Şarj %** ve **Eğim °**
    - Küçük satır: kopma sayısı, en uzun kopma
- **ELDİVEN paneli:**
    - Başlık satırı: ikon, "ELDİVEN", bağlantı durumu ve son verinin yaşı
    - Eldivenin bugün gösterdiği bilgiler, aynı anlamla ve aynı birimlerle
- **Bağlı olmayan cihaz:** Paneli kaybolmaz; sakin bir boş durum gösterir ("Bağlı değil" ve Bağlantı ekranına giden bir buton). Diğer panel normal çalışmaya devam eder.
- **Kopma anında:** Ekranın tamamı uyarıya dönmez. Sadece ilgili panelin başlık satırı amber/kırmızı olur ve "Veri gelmiyor · 2,4 s" yazar.
- Ekran açıkken telefon uykuya geçmez (`FLAG_KEEP_SCREEN_ON`).

### 7.5 Tasarım dili
- Material 3, kendi renk şemasıyla; **dinamik renk kapalı**.
- Nötr zemin, tek bir vurgu rengi (yalnız birincil eylemlerde).
- Durum renkleri yalnız durum için: yeşil = bağlı, amber = yeniden bağlanıyor/uyarı, kırmızı = kopma. Durum her zaman yazıyla da belirtilir.
- Sistem fontu, sayılar tabular rakamlarla; birimler her zaman yazılır (%, °, s).
- 8 dp ızgara, cömert boşluk; açık ve koyu tema ikisi de özenle ayarlanır.
- Dokunma alanları ≥ 48 dp, kontrast WCAG AA, TalkBack etiketlerinde cihaz adı da geçer (örn. "Robot şarjı yüzde 78").
- **Kaçınılacaklar:** emoji, gradyan, cam/blur efekti, neon renkler, her karta gölge, gereksiz animasyon, boş karşılama metinleri, illüstrasyonlar.
- Metinler Türkçe, kısa ve net. Hata mesajları ne olduğunu ve ne yapılacağını söyler.

## 8. Uygulama sırası

1. Mevcut durum raporu (bölüm 2). Onay bekle.
2. `RobotTelemetry` + `RobotTelemetryParser` + birim testleri.
3. `RobotTelemetrySource` arayüzü + `FakeRobotTelemetrySource`.
4. `BleRobotTelemetrySource`: bağlantı, servis keşfi, notify, çözümleme, yeniden bağlanma. Varsa eski SPP robot kodunun yerine geçer.
5. Robot için ayrı `LinkMonitor` bağlantısı; eldiven için de ayrı bir izleme (eldiven koduna dokunmadan, adapter üzerinden).
6. Ortak ViewModel (`LiveTelemetryUiState`).
7. Bağlantı ekranı: Robot ve Eldiven bölümleri, bağımsız bağlanma.
8. Ortak canlı telemetri ekranı (yatay ve dikey düzen, boş durumlar, kopma gösterimi).
9. `tools/README_ble_test.md`: nRF Connect ile robotu taklit ederek test.
10. Kabul kontrolleri (bölüm 9).

## 9. Kabul kontrolleri (gerçek telefonda)

1. **Eldiven tek başına:** Uygulama yalnız eldivene bağlandığında bugünkü gibi çalışıyor; gösterilen değerler ve davranış değişmemiş.
2. **Robot tek başına:** Sahte kaynakla ve nRF Connect ile taklit edilen robotla şarj ve eğim saniyede bir güncelleniyor.
3. **İkisi birlikte:** Robot ve eldiven aynı anda bağlı; iki panel de bağımsız güncelleniyor, 10 dakika boyunca kopma yok.
4. **Bağımsızlık:** Robot bağlantısı kesilince eldiven paneli etkilenmiyor (ve tersi). Kesilen cihaz kendiliğinden yeniden bağlanıyor.
5. **Bozuk veri:** Robottan bozuk bildirim gelince uygulama çökmüyor.
6. **Okunabilirlik:** Ekrana 1,5 m'den bakınca hangi değerin robota, hangisinin eldivene ait olduğu ve bağlantı durumları rahatça anlaşılıyor.

## 10. Açık sorular (varsayımla ilerle, özetinde belirt)

| Soru | Varsayım |
|---|---|
| Robotun service ve characteristic UUID'leri? | Yapılandırmada yer tutucu; robot tarafından verilecek |
| Robot bildiriminin biçimi onaylandı mı? | Bölüm 4'teki satır biçimi |
| Robotun BLE adı? | `ROBOT` ile başlar |
| Robot ve eldiven aynı ESP32 mi, ayrı kartlar mı? | Ayrı cihazlar; telefon ikisine ayrı bağlanır |