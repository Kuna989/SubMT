# SubMT

Aplikacja mobilna na Androida do zarządzania subskrypcjami (Netflix, Spotify i inne).

Autorzy: Jakub Łasiński, Bartłomiej Kieżun

## Funkcje

- Lista subskrypcji z sumą miesięczną (w walucie bazowej, przeliczaną kursami NBP), wyszukiwaniem i sortowaniem (nazwa, najbliższa płatność, cena)
- Dodawanie i edycja subskrypcji z walidacją (nazwa, kwota, waluta, cykl, data pierwszej płatności, kategoria, przypomnienie, notatki)
- Szczegóły subskrypcji: koszt miesięczny i roczny, trzy najbliższe płatności, oznaczanie jako anulowana
- Usuwanie gestem przesunięcia z możliwością cofnięcia (Snackbar „Cofnij”) albo z ekranu szczegółów z potwierdzeniem
- Przypomnienia przed płatnością (powiadomienia, WorkManager)
- Statystyki miesięczne i roczne wg kategorii
- Kalendarz nadchodzących płatności
- Eksport do pliku CSV (użytkownik wybiera miejsce zapisu – Storage Access Framework)
- Ustawienia: waluta bazowa, domyślne przypomnienie, motyw, blokada biometryczna
- Interfejs po polsku i angielsku, tryb ciemny, obsługa TalkBack, układ dla tabletów

## Technologie

| Obszar | Rozwiązanie |
|---|---|
| Język | Kotlin |
| UI | Jetpack Compose, Material Design 3 |
| Architektura | MVVM + warstwy data / domain / ui |
| Wstrzykiwanie zależności | Hilt (KSP) |
| Asynchroniczność | Kotlin Coroutines, Flow |
| Baza danych | Room (SQLite), schematy w `app/schemas/` |
| Sieć | Retrofit + kotlinx.serialization (kursy walut z API NBP) |
| Ustawienia / zadania w tle | DataStore Preferences, WorkManager |
| Nawigacja | Navigation Compose (type-safe routes), pasek nawigacji / rail zależnie od szerokości ekranu |
| Testy | JUnit 4, Robolectric (Room i UI Compose na JVM), Compose UI Test, MockK, Turbine, Hilt testing |
| Build | Gradle (Kotlin DSL) + version catalog (`gradle/libs.versions.toml`) |

Konfiguracja: `minSdk 26` (Android 8.0), `targetSdk 37`, `compileSdk 37.2`, Java 17.

## Uruchomienie

Wymagania: aktualne stabilne **Android Studio** (z obsługą Android Gradle Plugin 9.4) oraz JDK 17 lub nowszy (wbudowany w Android Studio).

1. Sklonuj repozytorium:
   ```bash
   git clone https://github.com/Kuna989/SubMT.git
   ```
2. Otwórz katalog `SubMT` w Android Studio (*File → Open*) i poczekaj na synchronizację Gradle. Jeśli Studio poprosi o doinstalowanie SDK Platform 37.2, zaakceptuj.
3. Uruchom konfigurację `app` na emulatorze lub telefonie (Android 8.0+).

Z linii poleceń:

```bash
./gradlew assembleDebug
```

```bash
./gradlew test
```

Testy jednostkowe, testy ViewModeli, bazy danych oraz testy UI i nawigacji (Robolectric) – nie wymagają emulatora. Raport: `app/build/reports/tests/testDebugUnitTest/index.html`. Opis testów: [ARCHITEKTURA.md – Testy](docs/ARCHITEKTURA.md#6-testy).

```bash
./gradlew connectedAndroidTest
```

Testy instrumentalne – wymagają uruchomionego emulatora lub podłączonego telefonu.

APK debug: `app/build/outputs/apk/debug/app-debug.apk`.

## Struktura projektu

```
app/src/main/java/pl/submt/
├── SubMtApplication.kt   # klasa Application (@HiltAndroidApp)
├── MainActivity.kt       # jedyna aktywność, hostuje Compose, blokada biometryczna
├── di/                   # moduły Hilt (dispatchery, zegar, baza, sieć, repozytoria)
├── data/
│   ├── local/            # Room: baza, encje, DAO, konwertery, migracje
│   ├── remote/           # Retrofit: API NBP
│   ├── repository/       # implementacje repozytoriów
│   ├── settings/         # DataStore (ustawienia)
│   └── export/           # zapis pliku CSV przez ContentResolver (SAF)
├── domain/
│   ├── model/            # Subscription, Money, BillingCycle, DataResult…
│   ├── repository/       # interfejsy repozytoriów
│   ├── usecase/          # use case'y (zapis, usuwanie, statystyki, eksport…)
│   ├── validation/       # walidacja formularza, parsowanie kwot
│   ├── payment/          # wyliczanie dat płatności i przypomnień
│   └── export/           # budowanie pliku CSV
├── reminders/            # WorkManager + powiadomienia
├── security/             # blokada aplikacji
└── ui/
    ├── subscriptions/    # lista, formularz, szczegóły (ekrany + ViewModele)
    ├── calendar/, statistics/, settings/
    ├── navigation/       # trasy i NavHost
    ├── components/, format/  # wspólne komponenty, formatowanie kwot i dat
    └── theme/            # motyw Material 3
```

Diagram warstw, ERD bazy danych, przepływ danych i opis bibliotek: [docs/ARCHITEKTURA.md](docs/ARCHITEKTURA.md).

## Dokumentacja

- [Architektura, baza danych, biblioteki, testy](docs/ARCHITEKTURA.md)
- [Wymagania projektowe](docs/WYMAGANIA.md)
- [Podział zadań i harmonogram](docs/PODZIAL_ZADAN.md)
