# MKM Reader

Offline EPUB reader with tap-a-word Persian dictionary (fa_en.db), "I know / I don't know" word tracking,
review flashcards with statistics, reader settings, and read-aloud via the device's text-to-speech.

## Build the APK
1. Open this folder in Android Studio (Koala or newer). Let Gradle sync (it downloads Gradle 8.7 + dependencies).
2. Build > Build Bundle(s) / APK(s) > Build APK(s)
   or from a terminal with Gradle 8.7 installed:  gradle assembleRelease
3. Output: app/build/outputs/apk/release/app-release-unsigned.apk

## Sign it yourself
zipalign -p -f 4 app-release-unsigned.apk mkm-aligned.apk
apksigner sign --ks your.keystore --out MKM-Reader.apk mkm-aligned.apk
