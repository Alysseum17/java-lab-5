# Лабораторна робота №5 — Двосторонній бінарний та синтаксичний інтероп між мовами Java 25 LTS та Kotlin

## Опис проєкту

Проєкт реалізує мультивалютний банківський агрегатор та оцінку ризиків (варіант 0) у вигляді двошарового Java/Kotlin-модуля. Java-репозиторій надає валютні курси та політику комісій, а Kotlin-сервіс `CurrencyRiskProcessor` конкурентно обробляє пакет запитів на конвертацію валют і повертає результати з урахуванням комісії.

- **Java Records** використовуються для незмінних моделей запиту на конвертацію та політики комісій із валідацією в компактних конструкторах.
- **JSpecify та Null Safety** забезпечують явний контракт допустимості `null` на межі Java і Kotlin. Відсутній валютний курс обробляється оператором Elvis (`?:`).
- **Kotlin Coroutines** забезпечують структуровану конкурентність через `coroutineScope`, `async()` та `awaitAll()`.
- **Віртуальні потоки Java 25** використовуються як основа диспетчера корутин для блокуючих I/O-операцій репозиторію.
- **Java-friendly ABI** реалізовано через `CompletableFuture` та анотації `@JvmStatic`, `@JvmOverloads`, `@JvmName`, `@Throws`.
- **Extension Function** розширює синтаксис роботи з Java-репозиторієм у Kotlin та доступна з Java як статичний метод згенерованого класу `RepositoryExtensionsKt`.
- **Збірка та тести** налаштовані через Gradle Kotlin DSL і Version Catalogs із генерацією байткоду Java 25 для обох мов.

### Використані можливості Java та Kotlin

| Можливість | Де застосовано |
|---|---|
| `record`, `BigDecimal`, `Objects.requireNonNull()` | Незмінні моделі, точна десяткова арифметика та валідація |
| `Map.of()`, `ThreadLocalRandom`, `Thread.sleep()` | Імітація блокуючого доступу до валютних курсів |
| `@NullMarked`, `@Nullable` (JSpecify) | Контракт Null Safety Java-репозиторію |
| `BigDecimal?`, оператор `?:` | Обробка відсутнього курсу в Kotlin |
| `suspend`, `coroutineScope`, `async()`, `awaitAll()` | Конкурентна пакетна обробка запитів |
| `Executors.newVirtualThreadPerTaskExecutor()`, `asCoroutineDispatcher()` | Диспетчер корутин на віртуальних потоках |
| `CoroutineScope`, `SupervisorJob()` | Керування життєвим циклом та ізоляція незалежних пакетів |
| `scope.future`, `CompletableFuture` | Асинхронний міст між Kotlin та Java |
| `companion object`, JVM-анотації | Статичні методи, перевантаження та керування ABI |
| Extension Functions, string interpolation | Формування заголовка провайдера |
| `AutoCloseable`, `try-with-resources`, `use` | Керування ресурсами процесора |
| `javap` | Верифікація JVM-дескрипторів та версії байткоду |

## Розрахунок варіанта

Залікової книжки немає, тому, згідно із завданням, використано порядковий номер студента у списку групи ІМ-42.

N = 21

```text
V = N mod 3 = 21 mod 3 = 0
```

Отже, виконано **варіант 0** — мультивалютний банківський агрегатор та оцінка ризиків.

## Структура проєкту

```text
java-lab-5/
├── build.gradle.kts
├── settings.gradle.kts
├── gradlew
├── gradlew.bat
├── gradle/
│   ├── libs.versions.toml
│   └── wrapper/
│       ├── gradle-wrapper.jar
│       └── gradle-wrapper.properties
├── README.md
└── src/
    ├── main/
    │   ├── java/ua/kpi/comsys/
    │   │   ├── java/
    │   │   │   └── HybridApp.java
    │   │   └── polyglot/java/
    │   │       ├── package-info.java
    │   │       ├── ConversionRequest.java
    │   │       ├── RateFeePolicy.java
    │   │       └── JavaRateRepository.java
    │   └── kotlin/ua/kpi/comsys/polyglot/kotlin/
    │       ├── CurrencyRiskProcessor.kt
    │       └── RepositoryExtensions.kt
    └── test/
        ├── java/ua/kpi/comsys/polyglot/
        │   ├── ConversionRequestTest.java
        │   ├── JavaRateRepositoryTest.java
        │   ├── CurrencyRiskProcessorTest.java
        │   └── InteropTest.java
        └── kotlin/ua/kpi/comsys/polyglot/
            └── KotlinInteropTest.kt
```

| Пакет | Призначення |
|---|---|
| `ua.kpi.comsys.polyglot.java` | Java-моделі та репозиторій даних |
| `ua.kpi.comsys.polyglot.kotlin` | Kotlin-сервіс і функція-розширення |
| `ua.kpi.comsys.java` | Демонстраційний Java-клієнт `HybridApp` згідно зі специфікацією |

## Формат вхідних та вихідних даних

Запит на конвертацію представлений записом `ConversionRequest`:

```java
public record ConversionRequest(
        String sourceCurrency,
        String targetCurrency,
        BigDecimal amount
) {
    public ConversionRequest {
        Objects.requireNonNull(sourceCurrency, "Source currency required");
        Objects.requireNonNull(targetCurrency, "Target currency required");
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Amount must be positive");
        }
    }
}
```

| Поле | Тип | Призначення та допустимі значення |
|---|---|---|
| `sourceCurrency` | `String` | Вихідна валюта, не `null` |
| `targetCurrency` | `String` | Цільова валюта, не `null` |
| `amount` | `BigDecimal` | Строго позитивна сума, не `null` |

Відсутні валютні коди призводять до `NullPointerException`, а відсутня, нульова чи від'ємна сума — до `IllegalArgumentException`. Формат валютних кодів додатково не обмежується: невідомі валютні пари обробляються через резервний курс.

Політика комісії представлена записом `RateFeePolicy`:

```java
public record RateFeePolicy(BigDecimal feePercent, boolean isVip) {
    public RateFeePolicy {
        Objects.requireNonNull(feePercent, "Fee percent required");
    }
}
```

| Поле | Тип | Призначення |
|---|---|---|
| `feePercent` | `BigDecimal` | Частка комісії; `0.01` відповідає 1% |
| `isVip` | `boolean` | Ознака VIP-клієнта |

Компактний конструктор RateFeePolicy додано для забезпечення контракту @NullMarked та виконання загальної вимоги щодо валідації Java Records.

### Результат обробки

Результат обробки пакета — `List<BigDecimal>`, що містить
суми після конвертації та застосування комісії у порядку
вхідних запитів. Для Java-клієнта цей список доступний
через `CompletableFuture<List<BigDecimal>>`.

## Архітектура та алгоритм обробки

```mermaid
flowchart TD
    A[HybridApp — Java] --> B[CurrencyRiskProcessor — Kotlin]
    A --> E[RepositoryExtensionsKt]
    B --> F[scope.future]
    F --> C[processBatchConversions]
    C --> D[coroutineScope + async на LoomDispatcher]
    D --> R[JavaRateRepository — Java]
    E --> R
    D --> G[awaitAll]
    G --> H[CompletableFuture зі списком результатів]
    H --> A
```

### `JavaRateRepository` — шар доступу до даних

Репозиторій зберігає курси у вкладеній незмінюваній `Map<String, Map<String, BigDecimal>>`. Обидва рівні карти створено через `Map.of()`, що дозволяє конкурентно читати дані без їх модифікації.

| Вихідна валюта | Цільова валюта | Курс |
|---|---|---:|
| USD | EUR | 0.90 |
| EUR | UAH | 45.00 |
| Інші пари | — | `null` |

Метод `findExchangeRate(String from, String to)` перевіряє аргументи на `null`, імітує запит до бази даних через `Thread.sleep()` із випадковою затримкою від 150 до 250 мс та повертає курс або `null`. Якщо потік перервано, метод відновлює прапорець переривання та передає причину через `IllegalStateException`.

Метод `getFeePolicy(String clientTier)` повертає комісію `0.01` та визначає VIP-статус за допомогою `equalsIgnoreCase()`. Відповідно до завдання ставка комісії не залежить від VIP-статусу. Ідентифікатор модуля — `FX-RISK-25`.

Курси є демонстраційними, а не актуальними ринковими даними. Реальна база даних або банківські API не використовуються.

### `CurrencyRiskProcessor` — паралельний Kotlin-сервіс

Для виконання корутин створюється один диспетчер на весь життєвий цикл процесора:

```kotlin
private val LoomDispatcher =
    Executors.newVirtualThreadPerTaskExecutor().asCoroutineDispatcher()

private val scope = CoroutineScope(SupervisorJob() + LoomDispatcher)
```

`asCoroutineDispatcher()` адаптує Java-виконавець до Kotlin Coroutines. Блокуючі виклики репозиторію виконуються на віртуальних потоках; під час `Thread.sleep()` віртуальний потік може звільнити платформний потік-носій.

Основний алгоритм реалізовано у suspend-функції:

```kotlin
suspend fun processBatchConversions(
    requests: List<ConversionRequest>,
    fallbackRate: BigDecimal,
    clientTier: String = "STANDARD"
): List<BigDecimal> = coroutineScope {
    val feePolicy = repository.getFeePolicy(clientTier)
    val feeMultiplier = BigDecimal.ONE.add(feePolicy.feePercent())
    requests.map { req ->
        async(LoomDispatcher) {
            val rate: BigDecimal = repository.findExchangeRate(
                req.sourceCurrency(), req.targetCurrency()
            ) ?: fallbackRate
            val baseAmount = req.amount().multiply(rate)
            baseAmount.multiply(feeMultiplier)
        }
    }.awaitAll()
}
```

1. Один раз отримується політика комісії для всього пакета та обчислюється множник `1 + feePercent`.
2. Для кожного запиту запускається дочірня корутина через `async(LoomDispatcher)`.
3. Java-репозиторій повертає валютний курс або `null`. За відсутності курсу використовується `fallbackRate`.
4. Обчислюється результат за формулою `amount × rate × (1 + feePercent)` без додаткового округлення.
5. `awaitAll()` очікує всі результати без блокування потоку очікування та повертає їх у порядку вхідних запитів.

Для порожнього пакета повертається порожній список без пошуку валютних курсів. Необроблена помилка дочірньої корутини скасовує інші підзадачі її `coroutineScope`. `SupervisorJob` ізолює незалежні виклики асинхронного фасаду, щоб збій одного пакета не скасовував інші пакети.

Процесор реалізує `AutoCloseable`: `close()` скасовує власний scope і закриває диспетчер. Клієнт очікує потрібний результат до закриття ресурсу. Скасування є кооперативним і не гарантує негайного переривання довільної блокуючої Java-операції.

## Контракт JSpecify та Null Safety

У файлі `package-info.java` встановлено контракт non-null за замовчуванням:

```java
@NullMarked
package ua.kpi.comsys.polyglot.java;

import org.jspecify.annotations.NullMarked;
```

Метод пошуку курсу явно допускає відсутній результат:

```java
public @Nullable BigDecimal findExchangeRate(String from, String to)
```

Kotlin-компілятор інтерпретує результат як `BigDecimal?`, а параметри — як non-null типи. Сувора обробка JSpecify налаштовується у `build.gradle.kts`:

```kotlin
freeCompilerArgs.add("-Xnullability-annotations=@org.jspecify.annotations:strict")
```

У Kotlin потенційно відсутній курс перетворюється на гарантовано non-null значення через Elvis:

```kotlin
val rate: BigDecimal = repository.findExchangeRate(
    req.sourceCurrency(), req.targetCurrency()
) ?: fallbackRate
```

### Верифікація Null Safety на етапі компіляції

Для перевірки тимчасово видалено `?: fallbackRate`, після чого виконано:

```bash
./gradlew compileKotlin
```

Компіляція очікувано завершилася помилкою:

```text
Initializer type mismatch: expected 'BigDecimal', actual 'BigDecimal?'.
BUILD FAILED
```

Це підтверджує, що Kotlin-компілятор враховує контракт Java-репозиторію і не дозволяє присвоїти nullable-результат змінній non-null типу.

**Скриншот помилки компіляції без обробки `null`:**

<img width="1231" height="931" alt="image" src="https://github.com/user-attachments/assets/6ae6a7f5-97fc-47ca-a8bf-3f27f9034486" />


Після відновлення оператора Elvis збірка класів успішна:

```bash
./gradlew classes
```

**Скриншот успішної збірки після відновлення обробки `null`:**

<img width="1254" height="352" alt="image" src="https://github.com/user-attachments/assets/8b2623b1-5cbd-40f1-9557-041e2cc504bf" />


## Java-friendly ABI та асинхронний фасад

Suspend-функції Kotlin на рівні JVM мають додатковий параметр `Continuation` і повертають `Object`. Для зручного виклику з Java реалізовано асинхронний фасад:

```kotlin
@JvmOverloads
@Throws(IllegalArgumentException::class)
fun convertBatchAsync(
    requests: List<ConversionRequest>,
    fallbackRate: BigDecimal = BigDecimal.ONE,
    clientTier: String = "STANDARD"
): CompletableFuture<List<BigDecimal>> = scope.future {
    processBatchConversions(requests, fallbackRate, clientTier)
}
```

`scope.future` запускає корутину та повертає Java-сумісний `CompletableFuture`. Необроблена помилка обчислення завершує future винятково; під час `join()` її можна отримати як причину `CompletionException`.

Статичний фасад у `companion object` делегує виконання вже створеному процесору:

```kotlin
companion object {
    @JvmStatic
    @JvmOverloads
    @JvmName("convertBatchAsync")
    @Throws(IllegalArgumentException::class)
    fun convertWithProcessor(
        processor: CurrencyRiskProcessor,
        requests: List<ConversionRequest>,
        fallbackRate: BigDecimal = BigDecimal.ONE,
        clientTier: String = "STANDARD"
    ): CompletableFuture<List<BigDecimal>> =
        processor.convertBatchAsync(requests, fallbackRate, clientTier)
}
```

| Анотація | Призначення |
|---|---|
| `@JvmStatic` | Статичний виклик у Java без звернення до `.Companion` |
| `@JvmOverloads` | Генерація перевантажень для параметрів за замовчуванням |
| `@JvmName` | Встановлення JVM-імені `convertBatchAsync` для функції `convertWithProcessor` |
| `@Throws` | Додавання оголошення `IllegalArgumentException` до JVM-атрибута `Exceptions` |

`IllegalArgumentException` є unchecked exception, тому анотація `@Throws` не робить обробку цього винятку обов'язковою в Java.

Доступні три екземплярні та три статичні перевантаження:

```java
service.convertBatchAsync(requests);
service.convertBatchAsync(requests, fallbackRate);
service.convertBatchAsync(requests, fallbackRate, clientTier);

CurrencyRiskProcessor.convertBatchAsync(service, requests);
CurrencyRiskProcessor.convertBatchAsync(service, requests, fallbackRate);
CurrencyRiskProcessor.convertBatchAsync(service, requests, fallbackRate, clientTier);
```

За замовчуванням `fallbackRate = BigDecimal.ONE`, а `clientTier = "STANDARD"`. Усі перевантаження використовують одну реалізацію алгоритму та один процесор.

### Верифікація ABI через `javap`

```bash
javap -public -s build/classes/kotlin/main/ua/kpi/comsys/polyglot/kotlin/CurrencyRiskProcessor.class
```

У виводі підтверджено наявність шести звичайних перевантажень `convertBatchAsync`, типу результату `CompletableFuture<List<BigDecimal>>`, оголошення `throws java.lang.IllegalArgumentException` та параметра `Continuation` у suspend-функції.

**Скриншот верифікації ABI — частина 1:**

<img width="1280" height="646" alt="image" src="https://github.com/user-attachments/assets/bccc326a-0bb3-44d1-9a39-2cf17a261b24" />


**Скриншот верифікації ABI — частина 2:**

<img width="1280" height="547" alt="image" src="https://github.com/user-attachments/assets/29f7490a-fb94-46e1-9895-00c7162ba536" />


## Extension Function

У `RepositoryExtensions.kt` реалізовано Kotlin-розширення для Java-класу репозиторію:

```kotlin
fun JavaRateRepository.formattedHeader(): String =
    "[PROVIDER: ${JavaRateRepository.MODULE_CODE}]"
```

Виклик з Kotlin:

```kotlin
val badge = repo.formattedHeader()
```

Виклик з Java:

```java
String badge = RepositoryExtensionsKt.formattedHeader(repo);
```

Kotlin-компілятор генерує клас `RepositoryExtensionsKt`, у якому extension-функція є статичним методом із Java-репозиторієм як явним параметром. Вихідний клас `JavaRateRepository` не модифікується.

Для перевірки:

```bash
javap -public -s build/classes/kotlin/main/ua/kpi/comsys/polyglot/kotlin/RepositoryExtensionsKt.class
```

**Скриншот верифікації статичного методу `formattedHeader()`:**

<img width="1149" height="183" alt="image" src="https://github.com/user-attachments/assets/d9dfbc75-b2be-4bae-9d03-a76b60a456bf" />


## Вимоги до середовища

- JDK **25**
- **Gradle 9.8.0** (постачається через Gradle Wrapper, окреме встановлення не потрібне)

Перевірити Java й Gradle можна командами:

```bash
java -version
./gradlew --version
```

У конфігурації Gradle використано Java Toolchain із JDK 25, `options.release.set(25)` та Kotlin `JvmTarget.JVM_25`. Залежності й версії плагінів визначено в `gradle/libs.versions.toml`.

## Збірка та запуск застосунку

Для повної збірки проєкту:

```bash
./gradlew build
```

Для запуску демонстраційного Java-клієнта:

```bash
./gradlew run
```

У Windows замість `./gradlew` можна використовувати `gradlew.bat`.

### Приклад використання

Java-клас `HybridApp` створює репозиторій, викликає Kotlin extension-функцію, формує пакет запитів і використовує статичний асинхронний фасад із параметрами за замовчуванням:

```java
var repo = new JavaRateRepository();
System.out.println(RepositoryExtensionsKt.formattedHeader(repo));

try (var service = new CurrencyRiskProcessor(repo)) {
    var requests = List.of(
            new ConversionRequest("USD", "EUR", new BigDecimal("100")),
            new ConversionRequest("GBP", "UAH", new BigDecimal("10")),
            new ConversionRequest("EUR", "UAH", new BigDecimal("2"))
    );
    CompletableFuture<List<BigDecimal>> future =
            CurrencyRiskProcessor.convertBatchAsync(service, requests);
    System.out.println(future.join());
}
```

### Результати виконання

| Запит | Курс | Сума після конвертації | Множник комісії | Результат |
|---|---:|---:|---:|---:|
| 100 USD → EUR | 0.90 | 90.00 | 1.01 | 90.9000 |
| 10 GBP → UAH | 1 (fallback) | 10 | 1.01 | 10.10 |
| 2 EUR → UAH | 45.00 | 90.00 | 1.01 | 90.9000 |

Фактичний консольний вивід:

```text
=== Java 25 - Kotlin Polyglot Interop Application ===
Extension Result: [PROVIDER: FX-RISK-25]
Processed result; [90.9000, 10.10, 90.9000]
```

Результати детерміновані для наведених даних, хоча затримки репозиторію випадкові. Різна кількість десяткових знаків пояснюється правилами масштабу `BigDecimal` під час множення. Резервний курс 1 використовується лише для демонстрації обробки відсутнього значення.

**Скриншот успішного запуску `HybridApp`:**

<img width="1230" height="470" alt="image" src="https://github.com/user-attachments/assets/24e2fe2c-5806-4427-8ab9-b28b27d30433" />


## Верифікація версії байткоду Java 25

Після збірки виконується передбачена методичкою перевірка Kotlin-класів:

```bash
javap -v build/classes/kotlin/main/ua/kpi/comsys/polyglot/kotlin/*.class \
    | grep "major version"
```

Додатково перевіряються Java-класи:

```bash
find build/classes/java/main -name '*.class' -exec javap -v {} + \
    | grep "major version"
```

Для всіх перевірених `.class`-файлів обох мов отримано `major version: 69`, що відповідає Java 25. Таким чином, сумісність цільової версії байткоду підтверджено не лише конфігурацією Gradle, а й перевіркою результатів компіляції.

**Скриншот верифікації Java та Kotlin bytecode:**

<img width="1025" height="426" alt="image" src="https://github.com/user-attachments/assets/059ed35b-e162-4679-845e-367d43b57932" />


## Запуск тестів

Для запуску тестів **JUnit 5**:

```bash
./gradlew clean test
```

Набір містить **46 тестових випадків JUnit 5**, включаючи окремі виконання параметризованих тестів. Тести написано на Java та Kotlin.

| Тестовий клас | Кількість | Що перевіряється |
|---|---:|---|
| `ConversionRequestTest` | 11 | Валідація валютних кодів і суми, `null`, нульові та від'ємні суми, десяткова точність, політика комісій |
| `JavaRateRepositoryTest` | 15 | Відомі й відсутні валютні пари, ідентифікатор модуля, VIP-статус, null-аргументи, переривання та збереження причини винятку |
| `CurrencyRiskProcessorTest` | 15 | Усі шість перевантажень, fallback, порядок результатів, порожні пакети, точність, конкурентність, віртуальні потоки, ізоляція помилок та закриття процесора |
| `InteropTest` | 4 | Extension-функція, рефлексивна перевірка Java-friendly ABI та консольний запуск `HybridApp` |
| `KotlinInteropTest` | 1 | Прямий виклик suspend-функції з Kotlin та параметр `clientTier` за замовчуванням |
| **Усього** | **46** | |

Для перевірки конкурентності використовуються `CountDownLatch`, `ConcurrentLinkedQueue` та атомарні змінні. Тести підтверджують перекриття блокуючих викликів, виконання на віртуальних потоках (`Thread.isVirtual()`), ізоляцію помилки одного пакета від іншого активного пакета та коректну обробку виняткового завершення future. Конкурентність перевіряється за синхронізацією подій, а не за припущеннями про швидкість виконання.

Усі 46 тестів завершилися успішно, без помилок та пропусків. Тривалість тестового запуску за звітом — 3.168 с.

HTML-звіт із результатами тестування знаходиться за шляхом:

```text
build/reports/tests/test/index.html
```

**Скриншот результатів JUnit 5:**

<img width="1195" height="683" alt="image" src="https://github.com/user-attachments/assets/52bbc6da-e529-4d3c-b688-5acc5c9f6fb6" />


## Покриття коду

Для оцінювання покриття використовується **JaCoCo**. Генерація звіту запускається автоматично після виконання тестів. Звіт можна відкрити за шляхом:

```text
build/reports/jacoco/test/html/index.html
```

За потреби звіт можна згенерувати окремою командою:

```bash
./gradlew jacocoTestReport
```

### Загальне покриття

| Метрика | Покрито | Усього | Покриття |
|---|---:|---:|---:|
| Instructions | 479 | 497 | 96.38% |
| Branches | 15 | 18 | 83.33% |
| Lines | 66 | 67 | 98.51% |
| Methods | 21 | 22 | 95.45% |
| Classes | 10 | 10 | 100% |

Відсотки обчислено за лічильниками фінального звіту JaCoCo; HTML-звіт відображає цілі відсотки.

**Скриншот загального звіту JaCoCo:**

<img width="1158" height="243" alt="image" src="https://github.com/user-attachments/assets/0fb6e608-a611-45a0-bddc-3c1312ce5837" />


### Аналіз покриття Kotlin-компонентів

Усі Java-моделі та `JavaRateRepository` мають 100% покриття інструкцій і гілок за звітом. Класи `CurrencyRiskProcessor`, його `Companion` та `RepositoryExtensionsKt` також мають 100% покриття інструкцій. Покриття всіх рядків Kotlin-пакета — **32 із 32 (100%)**.

Три непокриті гілки локалізовані в методах `invokeSuspend()` трьох класів, автоматично згенерованих Kotlin-компілятором для корутин. Вони належать до байткоду реалізації корутин; точне призначення кожної непокритої гілки окремо не встановлювалося. Тести перевіряють функціональні сценарії, зокрема обидва варіанти обробки курсу (наявний та `null`), а не штучне покриття внутрішніх станів компілятора.

Єдиний непокритий рядок Java-клієнта пов'язаний із невикористаним конструктором `HybridApp`: застосунок запускається статичним методом `main()`, який перевіряється тестом. Згенеровані класи корутин та демонстраційний клієнт не виключено зі звіту заради підвищення відсотків.

**Скриншот детального покриття Kotlin-пакета:**

<img width="1332" height="301" alt="image" src="https://github.com/user-attachments/assets/b8fa2f22-8e22-4f3f-bd54-e393d5c672d4" />

## Висновки

Реалізовано двосторонню взаємодію Java 25 і Kotlin в межах одного JVM-проєкту. Java-клієнт використовує Kotlin-сервіс через асинхронний фасад і статичну extension-функцію, а Kotlin-сервіс безпосередньо працює з Java Records та репозиторієм.

Контракт JSpecify забезпечує перевірку Null Safety на етапі компіляції, а оператор Elvis коректно обробляє відсутні курси. Корутини на віртуальних потоках дозволяють конкурентно виконувати блокуючі операції зі структурованим керуванням життєвим циклом. JVM-анотації формують зручний Java-friendly ABI, перевірений через `javap` та тести. Для обох мов підтверджено байткод Java 25 (major version 69). Усі 46 тестових випадків пройдено успішно.

## Технології

- Java 25 LTS (Records, BigDecimal, Virtual Threads, CompletableFuture)
- Kotlin 2.5.0 (JVM, Null Safety, Extension Functions, JVM-анотації)
- Kotlin Coroutines 1.11.0 (`kotlinx-coroutines-core`, `kotlinx-coroutines-jdk8`)
- JSpecify 1.0.0
- Gradle 9.8.0 (Kotlin DSL, Gradle Wrapper, Application Plugin, Java Toolchain)
- Gradle Version Catalogs (`gradle/libs.versions.toml`)
- JUnit 5.14.4
- JaCoCo 0.8.15
