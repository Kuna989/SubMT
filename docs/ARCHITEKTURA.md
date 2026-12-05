# Architektura SubMT

Dokument opisuje budowę aplikacji: warstwy, przepływ danych, bazę danych, użyte biblioteki i testy.
Diagramy są w formacie [Mermaid](https://mermaid.js.org/) – GitHub wyświetla je bezpośrednio w przeglądarce.

## 1. Przypadki użycia

```mermaid
flowchart LR
    U(("Użytkownik"))
    NBP[("API NBP")]

    subgraph SubMT
        UC1["Dodaj / edytuj subskrypcję"]
        UC2["Przeglądaj listę, szukaj, sortuj"]
        UC3["Zobacz szczegóły i najbliższe płatności"]
        UC4["Usuń subskrypcję (z cofnięciem)"]
        UC5["Oznacz jako anulowaną"]
        UC6["Zobacz sumę miesięczną i statystyki"]
        UC7["Przeglądaj kalendarz płatności"]
        UC8["Eksportuj do CSV"]
        UC9["Ustaw walutę, przypomnienia, motyw, blokadę"]
        UC10["Otrzymaj przypomnienie o płatności"]
    end

    U --- UC1 & UC2 & UC3 & UC4 & UC5 & UC6 & UC7 & UC8 & UC9
    UC10 --- U
    UC6 -. kursy walut .- NBP
```

## 2. Warstwy (MVVM + Clean Architecture)

```mermaid
flowchart TB
    subgraph UI["ui – Jetpack Compose"]
        S["Ekrany (Composable)<br/>SubscriptionsScreen, SubscriptionEditScreen,<br/>SubscriptionDetailsScreen, Calendar, Statistics, Settings"]
        VM["ViewModele (@HiltViewModel)<br/>StateFlow&lt;UiState&gt; + jednorazowe zdarzenia"]
        S -- "akcje użytkownika" --> VM
        VM -- "UiState (StateFlow)" --> S
    end

    subgraph DOMAIN["domain – czysty Kotlin, bez Androida"]
        UC["Use case'y<br/>Save / Delete / Restore / Observe,<br/>CalculateStatistics, ConvertMoney, Export"]
        M["Modele: Subscription, Money,<br/>BillingCycle, DataResult"]
        V["SubscriptionValidator, AmountParser,<br/>PaymentSchedule, SubscriptionCsv"]
        RI["Interfejsy: SubscriptionRepository,<br/>ExchangeRateRepository, DocumentWriter"]
    end

    subgraph DATA["data – implementacje"]
        R1["OfflineSubscriptionRepository"]
        R2["NbpExchangeRateRepository"]
        R3["ContentResolverDocumentWriter (SAF)"]
        SR["SettingsRepository (DataStore)"]
        DB[("Room: SubMtDatabase")]
        API["Retrofit: NbpApi"]
    end

    VM --> UC
    UC --> V
    UC --> RI
    R1 -. implementuje .-> RI
    R2 -. implementuje .-> RI
    R3 -. implementuje .-> RI
    R1 --> DB
    R2 --> DB
    R2 --> API
    VM --> SR
```

Zasady:

- **Zależności idą tylko w dół**: `ui → domain ← data`. Warstwa `domain` nie zna Androida, Room ani Retrofitu, dlatego jej testy to zwykłe testy JUnit.
- **Jedno źródło prawdy**: lista subskrypcji pochodzi z Room jako `Flow`, więc każda zmiana (dodanie, edycja, usunięcie, cofnięcie) automatycznie odświeża wszystkie ekrany.
- **Stan ekranu** to jeden niemutowalny obiekt `UiState` w `StateFlow`. Ekran jest bezstanowy – dostaje stan i callbacki, dzięki czemu da się go testować i podglądać.
- **Zdarzenia jednorazowe** (Snackbar „Usunięto – Cofnij”, „Zapisano”, błąd zapisu pliku) idą przez `Channel`, żeby nie wyświetlały się ponownie po obrocie ekranu.
- **Błędy** nie przechodzą jako wyjątki do UI: operacje zwracają `DataResult` / `SaveSubscriptionResult` z typem błędu (`NOT_FOUND`, `DATABASE`, `FILE_WRITE`), który UI zamienia na komunikat. `CancellationException` jest zawsze przepuszczany dalej.
- **Wstrzykiwanie zależności** – Hilt. Zegar (`Clock`) i dispatchery są wstrzykiwane, więc testy mogą ustawić stałą datę i wykonywać kod synchronicznie.

### Przepływ: dodanie subskrypcji

```mermaid
sequenceDiagram
    actor U as Użytkownik
    participant S as SubscriptionEditScreen
    participant VM as SubscriptionEditViewModel
    participant UC as SaveSubscriptionUseCase
    participant V as SubscriptionValidator
    participant R as OfflineSubscriptionRepository
    participant DB as Room

    U->>S: wpisuje dane, „Zapisz”
    S->>VM: save()
    VM->>V: validate(formularz)
    alt błędy walidacji
        VM-->>S: UiState.errors (komunikaty pod polami)
    else poprawne dane
        VM->>UC: invoke(subscription)
        UC->>V: validate() – ponownie, w domenie
        UC->>R: addSubscription()
        R->>DB: INSERT (Dispatchers.IO)
        DB-->>R: id
        UC-->>VM: Success(id)
        VM-->>S: zdarzenie Saved → powrót do listy
        DB-->>S: Flow emituje nową listę (SubscriptionsViewModel)
    end
```

## 3. Nawigacja

```mermaid
flowchart LR
    L["Lista subskrypcji<br/>(start)"] -- "FAB +" --> E["Formularz<br/>(nowa)"]
    L -- "klik w wiersz" --> D["Szczegóły"]
    D -- "Edytuj" --> E2["Formularz<br/>(edycja)"]
    D -- "Usuń" --> L
    L <-- "pasek / rail" --> K["Kalendarz"]
    L <-- "pasek / rail" --> ST["Statystyki"]
    L <-- "pasek / rail" --> SE["Ustawienia"]
```

Trasy są klasami `@Serializable` (type-safe Navigation Compose), np. `SubscriptionDetailsRoute(subscriptionId)`. Na wąskich ekranach nawigacja główna to dolny pasek, na szerokich (tablet, poziomo) – navigation rail.

## 4. Baza danych (ERD)

```mermaid
erDiagram
    subscriptions {
        INTEGER id PK "autoincrement"
        TEXT name "1–50 znaków"
        INTEGER amount_minor "kwota w groszach/centach, > 0"
        TEXT currency "kod ISO 4217, np. PLN"
        TEXT billing_cycle "WEEKLY | MONTHLY | QUARTERLY | YEARLY"
        INTEGER first_payment_date "epoch day"
        TEXT category "STREAMING | MUSIC | ..."
        INTEGER reminder_days_before "NULL = bez przypomnienia"
        TEXT notes "NULL, do 500 znaków"
        INTEGER is_active "1 aktywna, 0 anulowana"
        INTEGER created_at "epoch millis"
    }

    exchange_rates {
        TEXT code PK "np. EUR"
        TEXT plnPerUnit "kurs średni NBP (BigDecimal jako tekst)"
        TEXT effectiveDate "data tabeli NBP"
        INTEGER fetchedAtMillis "kiedy pobrano"
    }

    subscriptions }o..o| exchange_rates : "currency = code (logicznie, bez klucza obcego)"
```

- Indeksy: `is_active`, `category` (filtrowanie statystyk i list).
- Kwoty są zapisywane jako liczby całkowite w jednostkach podrzędnych (`Money(amountMinor, currencyCode)`), żeby uniknąć błędów zaokrągleń `Double`.
- **Data następnej płatności nie jest zapisywana** – liczy ją `PaymentSchedule` z `first_payment_date` i `billing_cycle` (z obsługą końca miesiąca i 29 lutego), więc nigdy się nie przeterminuje.
- `exchange_rates` to cache kursów NBP – aplikacja liczy sumy także bez internetu (z ostatnich zapisanych kursów).
- Wersja bazy: 2 (migracja automatyczna 1 → 2 dodała `exchange_rates`). Schematy JSON są w `app/schemas/` (commitowane, potrzebne do migracji automatycznych).

## 5. Biblioteki

| Biblioteka | Do czego |
|---|---|
| Jetpack Compose + Material 3 | Cały interfejs, motyw jasny/ciemny, dynamic color (Android 12+) |
| material3-adaptive-navigation-suite | Dolny pasek albo navigation rail zależnie od szerokości okna |
| Navigation Compose | Nawigacja między ekranami, type-safe routes (`kotlinx.serialization`) |
| Lifecycle ViewModel + `collectAsStateWithLifecycle` | MVVM, przetrwanie obrotu ekranu, `SavedStateHandle` (wyszukiwanie i sortowanie przeżywają śmierć procesu) |
| Hilt (Dagger) | Wstrzykiwanie zależności, `@HiltViewModel` |
| Kotlin Coroutines + Flow | Asynchroniczność; operacje na bazie i plikach na `Dispatchers.IO` |
| Room | Lokalna baza SQLite, `Flow` z DAO, migracje |
| Retrofit + kotlinx.serialization | Pobieranie kursów walut z API NBP |
| DataStore Preferences | Ustawienia (waluta bazowa, domyślne przypomnienie, motyw, blokada) |
| WorkManager | Codzienne sprawdzanie i powiadomienia o zbliżających się płatnościach |
| Biometric | Blokada aplikacji odciskiem palca / PIN-em urządzenia |
| Storage Access Framework | Eksport CSV – użytkownik sam wybiera miejsce zapisu, aplikacja nie potrzebuje uprawnień do pamięci |
| JUnit 4, Robolectric, Compose UI Test | Testy jednostkowe, testy Room i UI na JVM (bez emulatora) |
| MockK, Turbine, kotlinx-coroutines-test | Atrapy, testowanie `Flow`, sterowanie czasem w testach |

## 6. Testy

Uruchomienie: `./gradlew test` (wszystkie testy poniżej działają na JVM, bez emulatora).

| Obszar | Klasy testowe | Co sprawdzają |
|---|---|---|
| Logika domenowa | `PaymentScheduleTest`, `PaymentRemindersTest`, `SubscriptionCostTest`, `SubscriptionValidatorTest`, `AmountParserTest`, `SubscriptionCsvTest` | Daty płatności i przypomnień (koniec miesiąca, rok przestępny), koszt miesięczny/roczny, reguły walidacji, parsowanie kwot „29,99” / „29.99”, format CSV (cudzysłowy, polskie znaki, ochrona przed formułami w arkuszu) |
| Use case'y | `SaveSubscriptionUseCaseTest`, `DeleteAndRestoreSubscriptionUseCaseTest`, `ExportSubscriptionsUseCaseTest`, `CalculateStatisticsUseCaseTest`, `ConvertMoneyUseCaseTest`, `ObserveUpcomingPaymentsUseCaseTest` | Poprawne dane są zapisywane, błędne odrzucane; błędy bazy i zapisu pliku zamieniane na `DataError` |
| Dane | `SubscriptionDaoTest`, `ConvertersTest`, `OfflineSubscriptionRepositoryTest`, `NbpExchangeRateRepositoryTest`, `SettingsRepositoryTest` | Room in-memory (CRUD, Flow, sortowanie), konwertery typów, obsługa błędów sieci, DataStore |
| ViewModele | `SubscriptionsViewModelTest`, `SubscriptionEditViewModelTest`, `SubscriptionDetailsViewModelTest`, `StatisticsViewModelTest` | Lista, wyszukiwanie, sortowanie, suma miesięczna w walucie bazowej, usuwanie z cofnięciem, eksport; formularz (błędy po pierwszej próbie zapisu, edycja zachowuje id); szczegóły (najbliższe płatności, anulowanie, usuwanie) |
| UI / nawigacja | `SubMtNavigationTest`, `CalendarScreenTest` | Pasek nawigacji, formularz bez paska, pełny scenariusz CRUD przez interfejs (dodaj → lista → szczegóły → edytuj → usuń), błędy walidacji w formularzu |

Testy UI z Hilt używają `HiltTestActivity` (tylko w buildzie debug) i modułów testowych z `pl.submt.testing.di`: baza w pamięci, stała data (21.11.2026) i stałe kursy walut zamiast sieci.

### Wyniki testów

Ostatnie uruchomienie: **5.12.2026**, polecenie `./gradlew assembleDebug assembleDebugAndroidTest testDebugUnitTest lintDebug`.

| Obszar | Liczba testów | Wynik |
|---|---|---|
| Logika domenowa (daty płatności, przypomnienia, koszty, walidacja, kwoty, CSV) | 51 | ✅ wszystkie zaliczone |
| Use case'y | 25 | ✅ wszystkie zaliczone |
| Dane (Room, konwertery, repozytoria, API NBP, DataStore) | 26 | ✅ wszystkie zaliczone |
| ViewModele | 30 | ✅ wszystkie zaliczone |
| UI i nawigacja (Compose + Robolectric) | 10 | ✅ wszystkie zaliczone |
| **Razem** | **142** | **142 zaliczone, 0 nieudanych, 0 pominiętych** |

- Czas wykonania testów: ok. 30 s (najdłużej trwają testy UI nawigacji – ok. 13 s – i testy DAO – ok. 7,5 s).
- Lint (`lintDebug`): 0 błędów.
- Testy instrumentalne (`app/src/androidTest`) kompilują się (`assembleDebugAndroidTest`); uruchamia się je na emulatorze lub telefonie poleceniem `./gradlew connectedAndroidTest`.
- Szczegółowy raport HTML po uruchomieniu testów: `app/build/reports/tests/testDebugUnitTest/index.html`.
