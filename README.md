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

## Sürüm 2 (0.2.0)

| Özellik | Dosya |
|---|---|
| EPG: XMLTV (gzip), 12 saat önbellek; liste başlığındaki `url-tvg` veya elle girilen adres; Xtream `xmltv.php` | `data/Epg.kt`, `Repository.loadEpg` |
| Kanal kartında şimdi yayında + ilerleme çubuğu; oynatıcıda şimdi/sırada | `ui/Screens.kt`, `PlayerActivity.showOsd` |
| Zaman çizelgeli TV rehberi | `ui/GuideScreen.kt` |
| Geçmiş yayın: Xtream timeshift, M3U `catchup` (default/append/shift/flussonic) | `data/Catchup.kt` |
| Çoklu ekran (2–4 kanal, ses seçili pencereden) | `player/MultiViewActivity.kt` |
| Kumandadan numara ile kanal, INFO tuşu, odak vurgusu | `PlayerActivity`, `Screens.kt` |
| Chromecast (varsayılan medya alıcısı; Xtream canlıda .ts → .m3u8) | `PlayerActivity.setupCast` |
| Birim testleri (CI'da çalışır) | `app/src/test/…/ParsersTest.kt` |

## Sıradaki adımlar (Premium)

1. Kayıt ve zamanlı kayıt
2. Temalar, birden fazla profil
3. Supabase ile favori/ayar senkronu
4. Reklamsız sürüm / tek seferlik satın alma (Play Billing)
5. Büyük listeler için Room önbelleği, şifrelerin Keystore ile saklanması

## Derleme

- **Android Studio:** klasörü açın, Gradle senkronu bitince ▶ Run.
- **Komut satırı:** `./gradlew assembleDebug` → `app/build/outputs/apk/debug/`
- **GitHub:** depoya push edince `Actions` sekmesi debug APK'yı derler ve indirilebilir dosya olarak ekler.

## Play Store notları

- Mağaza açıklamasında ve ilk açılışta "içerik sağlamaz, kendi listenizi ekleyin" ifadesi bulunmalı.
- Ekran görüntülerinde gerçek, telifli kanal logoları/yayınları kullanmayın; kendi test listenizi kullanın.
- `usesCleartextTraffic=true` IPTV için gereklidir (yayınların çoğu http).
