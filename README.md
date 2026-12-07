# Astrozamykator

Aplikacja na Androida do zapisywania, kiedy zamykam i otwieram samochód, i czy auto przy otwieraniu
było nadal zamknięte, czy otworzyło się samo.

Projekt zaliczeniowy z przedmiotu *Bazy danych dla urządzeń mobilnych z elementami NoRel*,
w formie aplikacji typu „przyda mi się”: powstała, bo naprawdę była mi potrzebna.

## Dlaczego była mi potrzebna

Mój samochód czasem sam się otwiera. Zamykam go, odchodzę, a kiedy wracam, okazuje się, że jest
otwarty. Nie dzieje się to za każdym razem, tylko co jakiś czas, więc bez notatek nie da się
powiedzieć, jak często to się zdarza, ani czy po naprawie albo zmianie nawyków problem zniknął.

Chciałem mieć prosty dziennik w telefonie:

- klikam **LOCK**, kiedy zamykam auto;
- klikam **UNLOCK**, kiedy do niego wracam, i odpowiadam, czy auto było **nadal zamknięte**,
  czy **otworzyło się samo**.

## Jaki problem rozwiązuje

- **Każda anomalia jest zapisana z datą i godziną.** Nie muszę pamiętać, kiedy auto się otworzyło.
- **Widać, jak długo auto „nie świruje”.** Filtr „Self-unlocked only” pokazuje tylko otwarcia,
  przy których auto nie było zamknięte, więc odstępy między nimi widać od razu.
- **Każde otwarcie jest połączone z zamknięciem, którego dotyczy.** Na karcie zdarzenia widać, kiedy
  auto zostało zamknięte i kiedy je otworzyłem, czyli ile czasu stało.
- **Historia nie przepada.** Można ją wyeksportować do pliku JSON i przywrócić, np. po zmianie
  telefonu albo ponownej instalacji aplikacji.

## Założenia zadania

Treść zadania: zaprojektować i wdrożyć aplikację, która ułatwia życie codzienne, pracę albo naukę,
czyli coś, co „przydałoby mi się, ale nie mam czasu napisać ani znaleźć w necie”. Warunki
i to, jak aplikacja je spełnia:

| Warunek | Jak jest spełniony |
|---|---|
| Aplikacja przydatna w życiu codziennym | Prowadzi dziennik zamknięć i otwarć auta, które czasem samo się otwiera (opis wyżej). |
| Projekt pod telefon, opcjonalnie PC | Natywna aplikacja na Androida: duże przyciski do obsługi jedną ręką przy aucie. Historię można wyeksportować do pliku JSON i otworzyć na PC. Przeniesienie samej aplikacji na PC opisuje sekcja „Rozbudowa i zmiana platformy”. |
| Operuje na danych, a nie tylko je prezentuje | Dodawanie zdarzeń (LOCK/UNLOCK z odpowiedzią), automatyczne łączenie ich w pary (zapis w bazie), usuwanie, filtrowanie, eksport i import całej historii. |
| Łatwa rozbudowa i przystosowanie do innego środowiska | Warstwy oddzielone od siebie, logika w czystym Kotlinie, przenośny format danych (szczegóły niżej). |

## Funkcje

- Dwa duże przyciski: **LOCK** i **UNLOCK**. Po UNLOCK aplikacja pyta, w jakim stanie było auto:
  *STILL LOCKED* albo *UNLOCKED ITSELF!*.
- Historia zdarzeń od najnowszego. Samoczynne otwarcia są wyróżnione na czerwono
  („SELF-UNLOCKED!”), a lista sama przewija się do nowego wpisu.
- Parowanie zdarzeń: UNLOCK łączy się z najnowszym zamknięciem, które nastąpiło po ostatnim
  otwarciu. Stare, „osierocone” zamknięcia nie są doklejane do nowych otwarć.
- Filtry:
  - typ: wszystkie, tylko LOCK, tylko UNLOCK albo tylko anomalie („Self-unlocked only”);
  - zakres dat: dowolny, ostatnie 7 dni, ostatnie 30 dni albo własny zakres z kalendarza.
- Usuwanie pomyłkowych wpisów, z potwierdzeniem. Usunięcie zdarzenia odłącza je też od pary.
- Eksport i import całej historii (plik JSON, systemowy wybór pliku, bez dodatkowych uprawnień).
  Import najpierw sprawdza plik, a potem pyta o potwierdzenie przed zastąpieniem historii.
- Wszystkie teksty są w `res/values/strings.xml`, więc aplikację można przetłumaczyć, dodając
  np. `res/values-pl/strings.xml`.

## Technologie

- **Kotlin**: cała aplikacja jest napisana w Kotlinie, z korutynami i `Flow`.
- **Jetpack Compose + Material 3**: interfejs użytkownika.
- **Room**: lokalna baza danych SQLite (szczegóły niżej).
- **Architektura MVVM**: `CarViewModel` łączy bazę z interfejsem i wystawia dane jako `StateFlow`.
- **KSP**: generowanie kodu Room podczas kompilacji.
- **org.json**: zapis i odczyt kopii zapasowej.
- **JUnit**: testy jednostkowe filtrów, dat, parowania i kopii zapasowej.

Wymagania: Android 14 (API 34) lub nowszy.

## Baza danych (Room)

Dane są przechowywane lokalnie na telefonie w bazie SQLite obsługiwanej przez bibliotekę **Room**.

### Encja `CarEvent` (tabela `car_events`)

| Kolumna         | Typ             | Opis                                                                 |
|-----------------|-----------------|----------------------------------------------------------------------|
| `id`            | `Int` (PK)      | Klucz główny, generowany automatycznie.                              |
| `type`          | `String`        | `LOCK` albo `UNLOCK`.                                                |
| `timestamp`     | `Long`          | Czas zdarzenia (milisekundy od 1970-01-01 UTC).                      |
| `wasLocked`     | `Boolean?`      | Tylko dla UNLOCK: `true` = auto było zamknięte; `false` lub brak = samo się otworzyło. |
| `linkedEventId` | `Int?`          | Id zdarzenia z pary: dla LOCK następny UNLOCK, dla UNLOCK poprzedni LOCK. |

### DAO (`CarEventDao`)

- `getAllEvents()` zwraca `Flow`, więc lista na ekranie odświeża się sama po każdej zmianie w bazie.
- `insertUnlockAndPair()` to **transakcja**: zapisuje UNLOCK, wyszukuje zapytaniem SQL zamknięcie
  do sparowania i łączy oba zdarzenia w obie strony. Albo wykonuje się wszystko, albo nic.
- `deleteAndUnlink()` to transakcja: usuwa zdarzenie i czyści odwołania do niego.
- `replaceAll()` to transakcja używana przy imporcie: zastępuje całą historię naraz.

### Schemat i migracje

- Baza ma wersję 2. Room eksportuje jej schemat do
  `app/schemas/com.warpik.astrozamykator.data.AppDatabase/2.json`.
- Aplikacja **nie** kasuje bazy przy zmianie schematu (brak `fallbackToDestructiveMigration`).
  Każda zmiana struktury tabeli wymaga napisania migracji, żeby historia zawsze się zachowała.

### Kopia zapasowa (JSON)

Eksport zapisuje wszystkie zdarzenia do pliku `astrozamykator-backup-RRRR-MM-DD.json`:

```json
{
  "app": "astrozamykator",
  "formatVersion": 1,
  "exportedAt": 1765123456789,
  "events": [
    { "id": 1, "type": "LOCK", "timestamp": 1765100000000, "wasLocked": null, "linkedEventId": 2 },
    { "id": 2, "type": "UNLOCK", "timestamp": 1765120000000, "wasLocked": true, "linkedEventId": 1 }
  ]
}
```

Przy imporcie plik jest sprawdzany: musi pochodzić z tej aplikacji i mieć znaną wersję formatu,
znane typy zdarzeń i unikalne id. Zachowywane są tylko poprawne pary, czyli takie, gdzie LOCK
i UNLOCK wskazują na siebie nawzajem.

## Struktura projektu

```
app/src/main/java/com/warpik/astrozamykator/
├── MainActivity.kt        punkt wejścia, uruchamia ekran Compose
├── MainScreen.kt          cały interfejs: przyciski, lista, filtry, okna dialogowe
├── CarViewModel.kt        logika ekranu, filtry, eksport i import
├── EventRow.kt            wiersz listy: zdarzenie + zdarzenie z pary
├── EventFilter.kt         filtrowanie po typie, anomaliach i dacie
├── DateRangeUtils.kt      przeliczanie dat z kalendarza na zakresy czasu
├── UiMessage.kt           komunikaty dla użytkownika (zasoby tekstowe)
├── data/
│   ├── CarEvent.kt        encja Room
│   ├── CarEventDao.kt     zapytania i transakcje
│   ├── AppDatabase.kt     definicja bazy danych
│   └── EventBackup.kt     format i walidacja kopii zapasowej JSON
└── ui/theme/              kolory i typografia
```

## Rozbudowa i zmiana platformy

Przy wyborze technologii brałem pod uwagę, żeby aplikację dało się później rozbudować i przenieść
w inne środowisko bez pisania jej od nowa.

### Podział na warstwy

```
UI (Jetpack Compose)  ->  ViewModel (stan ekranu)  ->  Room (DAO + SQLite)
                               |
             logika w czystym Kotlinie: EventFilter, EventRow, DateRangeUtils, EventBackup
```

- **Interfejs** (`MainScreen.kt`) nie zna bazy danych, tylko wyświetla stan z ViewModelu.
  Wymiana wyglądu albo całego UI nie dotyka danych.
- **Logika** (filtrowanie, parowanie wierszy, zakresy dat, format kopii) nie zależy od Androida
  i jest pokryta testami jednostkowymi uruchamianymi na zwykłej JVM, bez telefonu.
- **Dane** są dostępne tylko przez DAO, a operacje złożone z kilku zapisów są transakcjami.

### Jak rozbudować aplikację

- **Nowe dane o zdarzeniu** (np. lokalizacja, notatka, numer auta): nowa kolumna w `CarEvent`,
  wersja bazy 3 i `Migration(2, 3)`. Room wygeneruje `3.json`, a migrację da się przetestować
  na zapisanym schemacie `2.json`. Historia zostaje.
- **Nowe filtry i statystyki** (np. najdłuższy okres bez anomalii, liczba anomalii w miesiącu):
  nowe funkcje obok `EventFilter`, testowane jak obecne filtry.
- **Kilka samochodów**: osobna encja `Car` i klucz obcy w `CarEvent`, czyli zwykła relacja
  w Room.
- **Nowe języki**: plik `res/values-XX/strings.xml`, bez zmian w kodzie.
- **Zmiana formatu kopii**: plik ma pole `formatVersion`, więc nowa wersja aplikacji może nadal
  czytać stare kopie.

### Przeniesienie na inną platformę

- **Dane przechodzą bez zmian.** Kopia zapasowa to zwykły JSON z wersją formatu, niezależny od
  Androida. Wersja na inną platformę (albo arkusz kalkulacyjny na PC) może wczytać tę samą
  historię.
- **Kotlin Multiplatform** to naturalna droga na iOS i PC (Windows/macOS/Linux):
  - Room od wersji 2.7 działa w Kotlin Multiplatform (Android, iOS, JVM na desktopie), więc
    encja, DAO i zapytania mogą zostać prawie bez zmian;
  - Jetpack Compose ma odpowiednik Compose Multiplatform, więc ekran da się w dużej części
    przenieść;
  - `EventFilter` i `EventRow` to czysty Kotlin i przechodzą do wspólnego kodu bez zmian.
- **Co trzeba by wymienić przy przenosinach** (zależności tylko od Androida albo JVM):
  - `DateRangeUtils` używa `java.time`, więc w kodzie wspólnym zastąpiłby go `kotlinx-datetime`;
  - `EventBackup` używa `org.json`, więc zastąpiłby go `kotlinx.serialization` (format pliku
    zostaje ten sam);
  - wybór pliku (Storage Access Framework) i zasoby tekstowe (`UiMessage`) są androidowe
    i każda platforma ma tu własną implementację.
- **Synchronizacja lub wersja w chmurze**: ViewModel korzysta dziś bezpośrednio z DAO. Pierwszym
  krokiem byłoby wydzielenie interfejsu repozytorium, za którym może stać Room, serwer albo jedno
  i drugie (Room jako pamięć podręczna offline).

## Budowanie i uruchamianie

Projekt otwiera się w Android Studio (wymaga Android Gradle Plugin 9.2 i JDK 17+; wystarczy JDK
wbudowane w Android Studio).

Z wiersza poleceń:

```
./gradlew assembleDebug        # buduje APK: app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # uruchamia testy jednostkowe
```
