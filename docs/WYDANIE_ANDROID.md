# Budowanie i wydawanie SubMT

Workflow **SubMT Android** buduje APK debug po zmianach w repozytorium i uruchamia testy JVM, w tym testy Compose oparte na Robolectric. Testy instrumentalne są kompilowane. Do uruchomienia ich na urządzeniu lub emulatorze służy `./gradlew :app:connectedDebugAndroidTest`.

## Podpisany APK w GitHub Actions

W środowisku `release` skonfiguruj sekrety:

| Sekret | Wartość |
|---|---|
| `SUBMT_KEYSTORE_BASE64` | Zawartość pliku keystore zakodowana w Base64 |
| `SUBMT_STORE_PASSWORD` | Hasło keystore |
| `SUBMT_KEY_ALIAS` | Alias klucza wydania |
| `SUBMT_KEY_PASSWORD` | Hasło klucza |

W zakładce **Actions** wybierz **SubMT Android**, uruchom workflow na gałęzi `main` i zaznacz `signed_release`. Po udanych testach i weryfikacji podpisu pobierz artefakt **SubMT-release**.

## Podpisany APK lokalnie

W Android Studio wybierz **Build → Generate Signed Bundle / APK → APK**, wskaż klucz projektu i wybierz wariant `release`. W przypadku kolejnego wydania użyj tego samego klucza co poprzednio.

Z wiersza poleceń ustaw `SUBMT_KEYSTORE` na ścieżkę do pliku klucza, a pozostałe trzy zmienne zgodnie z tabelą. Uruchom `./gradlew :app:assembleRelease` (Windows: `.\gradlew.bat :app:assembleRelease`). Podpisany plik znajdziesz w `app/build/outputs/apk/release/app-release.apk`. Podpis można zweryfikować poleceniem `apksigner verify --verbose app/build/outputs/apk/release/app-release.apk`.
