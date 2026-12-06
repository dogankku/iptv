# Ekran IPTV (çalışma adı)

Android telefon, tablet ve Android TV için IPTV **oynatıcısı**.
Uygulama hiçbir kanal, liste veya içerik barındırmaz; kullanıcı kendi sağlayıcısından aldığı M3U adresini veya Xtream Codes bilgilerini ekler.

## Teknoloji

- Kotlin 2.1, Jetpack Compose (Material 3)
- Media3 / ExoPlayer: HLS (`.m3u8`), MPEG-TS (`.ts`), MP4/MKV
- OkHttp, Coil (logolar), SharedPreferences (yerel kayıt)
- minSdk 24, targetSdk 36

## Sürüm 1'de olanlar (iskelet)

| Özellik | Dosya |
|---|---|
| M3U adresi veya dosyadan liste ekleme | `data/M3uParser.kt`, `ui/Screens.kt` |
| Xtream Codes girişi + doğrulama | `data/XtreamClient.kt` |
| Birden fazla liste | `data/AppStore.kt` |
| Canlı TV / Filmler / Diziler sekmeleri | `ui/Screens.kt` → `BrowseScreen` |
| Kategoriler, arama, favoriler (uzun bas), son izlenenler | `ui/AppViewModel.kt` |
| Dizi → bölüm listesi (Xtream) | `XtreamClient.episodes` |
| Oynatıcı: ses/altyazı seçimi, kaldığın yerden devam | `player/PlayerActivity.kt` |
| Canlı TV'de kanal yukarı/aşağı (CH+/CH−, ok tuşları) | `PlayerActivity.zap` |
| Resim içinde resim (PiP) | `PlayerActivity.onUserLeaveHint` |
| Yetişkin kategorileri varsayılan gizli + PIN | `Models.kt` → `ADULT_REGEX` |
| Android TV başlatıcısı + banner | `AndroidManifest.xml` |

## Sıradaki adımlar

1. **EPG (yayın akışı):** XMLTV indir/ayrıştır, `tvgId` ile eşle; kanal kartında "şimdi / sırada".
2. **Android TV odak cilası:** odaklanan kartı büyütme/çerçeve, sol menü düzeni.
3. **Büyük listeler:** yüklenen içeriği Room veritabanına önbellekleme (açılışta anında gösterim).
4. **Şifre güvenliği:** Xtream şifresini Android Keystore ile şifreleme.
5. Sürüm 2: TV rehberi ızgarası, catch-up, çoklu ekran, Chromecast, kayıt, Supabase senkronu.

## Derleme

- **Android Studio:** klasörü açın, Gradle senkronu bitince ▶ Run.
- **Komut satırı:** `./gradlew assembleDebug` → `app/build/outputs/apk/debug/`
- **GitHub:** depoya push edince `Actions` sekmesi debug APK'yı derler ve indirilebilir dosya olarak ekler.

## Play Store notları

- Mağaza açıklamasında ve ilk açılışta "içerik sağlamaz, kendi listenizi ekleyin" ifadesi bulunmalı.
- Ekran görüntülerinde gerçek, telifli kanal logoları/yayınları kullanmayın; kendi test listenizi kullanın.
- `usesCleartextTraffic=true` IPTV için gereklidir (yayınların çoğu http).
