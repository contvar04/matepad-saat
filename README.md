# MatePad Saat · v0.8

[English](README.en.md)

![MatePad Saat v0.8: Dünya Saati ve Kronometre ekranları](docs/assets/matepad-saat-v08-kapak.png)

Huawei MatePad için Kotlin ve Jetpack Compose ile geliştirilmiş çevrimdışı saat uygulaması. Dünya Saati, Alarm, Kronometre ve Zamanlayıcı aynı uygulamada yer alır. Bu bağımsız proje Huawei veya Apple tarafından yayımlanmamıştır.

- Dünya Saati: şehir listesi ve stilize dünya haritası.
- Alarm: tekrarlanan alarmlar, erteleme ve durdurma.
- Kronometre: tur süreleri, bildirim panelinden durdurma ve sıfırlama.
- Zamanlayıcı: birden çok sayaç ve süre bitiş bildirimi.

## Derleme ve kurulum

Gerekenler: JDK 17 veya uyumlu Android Studio JBR, Android SDK Platform 36 ve Gradle 8.14. Android SDK yolunu `ANDROID_HOME` ile tanımlayın veya Android Studio’nun yerel SDK yapılandırmasını kullanın. Bu depoda Gradle Wrapper yoktur; `gradle` komutu PATH’te olmalıdır. İlk derlemede Gradle bağımlılıkları için internet gerekebilir.

```sh
gradle :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`. Paket: `dev.matepad.saat`. Android API alt sınırı 26’dır; bu, tüm tabletlerde test edildiği anlamına gelmez. Android Studio’dan veya USB hata ayıklaması açık bir cihazda `adb install -r app/build/outputs/apk/debug/app-debug.apk` ile kurulabilir. Güncelleme için cihazda kurulu APK ile aynı imza gerekir; uygulamayı kaldırmak yerel kayıtları siler.

## Cihazda doğrulananlar ve sınırlar

v0.8, Huawei MatePad 11.5 (TXZ-W09, HarmonyOS 4.3.0) üzerinde kuruldu. Önceki v0.5 cihaz testinde kronometre bildirimindeki **Durdur** ve **Sıfırla** çalıştı; kilit ekranında kronometre kartı ve canlı süre göründü, ancak Huawei’nin kilit ekranında bu iki düğme görünmedi. Pil tasarrufu, yeniden başlatma ve zorla durdurma ayrı senaryolardır. Kendi cihazınızda test etmeden uygulamayı kritik alarmlar için kullanmayın.

## Lisans

Bu deponun özgün yazılımı ve belgeleri [MIT Lisansı](LICENSE) ile yayımlanır. Üçüncü taraf bağımlılıkları kendi lisanslarına tabidir. Tanıtım görselleri (bu sayfadaki kapak dahil) ve üçüncü taraf markaları bu lisansın kapsamına girmez.
