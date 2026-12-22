# mcp-observability (проект 10)

**MCP-сервер наблюдаемости платёжной системы с автономным LLM-агентом и жёсткими guardrails.**

Spring Boot 3.5.5 + Spring AI (MCP over SSE) + локальная модель Ollama (qwen2.5:3b).
Агент по естественному запросу пользователя сам выбирает и вызывает инструменты
(ClickHouse, Prometheus, Schema Registry, Trino, RAG, gRPC-платежи), а сервер
гарантирует, что ни один вызов не сможет навредить данным: только read-only SQL,
allowlist метрик и таблиц, обязательная идемпотентность платежей, бюджет агента.

---

## Зачем этот проект

Классическая проблема: дать LLM-агенту доступ к продовым данным и не получить катастрофу.
Здесь это решено архитектурно, а не «пожеланием в промпте»:

1. **SqlGuard** — статический разбор SQL до его выполнения (см. [Guardrails](#guardrails-почему-агент-ничего-опасного-сделать-не-может)).
2. **Идемпотентность платежей** — без ключа `x-idempotency-key` сервер отклоняет
   вызов структурированной ошибкой, ретрай с тем же ключом не создаёт дубль.
3. **Деградация вместо падения** — RAG за retry + circuit breaker возвращает DEGRADED,
   агент получает машиночитаемый ответ, а не стек-трейс.
4. **Конфигурация только в properties** — Java-код не знает адресов; незаданное
   значение даёт `NOT_CONFIGURED`, а не тихий неверный адрес.
5. **Бюджет агента** — жёсткие лимиты шагов и токенов, бесконечные циклы невозможны.

---

## Архитектура

```
                 ┌────────────────────────────────────────────────────┐
   POST /api/v1/agent/ask                                             │
        │                                                             │
        ▼                                                             │
┌───────────────┐   ToolCall    ┌──────────────┐    ToolResult       │
│ AgentOrchestr.│◄─────────────►│ MCP-сервер   │──► ToolRunner ──┐   │
│ (Spring AI,   │               │ (SSE, 8 тулов)                  │   │
│  Ollama,      │               └──────────────┘                  ▼   │
│  max-steps,   │                                       MeterRegistry│
│  token-budget)│                                            AuditBridge
└───────┬───────┘                                                │
        │                                                        │
        ▼                                                        ▼
  ToolCatalog                                        demo: Kafka→fallback JSONL
  (один список тулов                                  real: audit-starter (Kafka)
   для MCP и агента)
```

Источники данных — за интерфейсами в двух слоях реализаций, переключение профилем:

| Слой | ClickHouse | Prometheus | Schema Registry | Trino | RAG | Payment |
|---|---|---|---|---|---|---|
| `real` | HTTP (JSONEachRow) | `/api/v1/query[_range]` | Confluent API + Caffeine-кэш | JDBC (роль analyst) | REST-сервис проекта 5 | gRPC к проекту 9 |
| `demo` | PostgreSQL с семантикой ReplacingMergeTree (FINAL эмулируется) | in-memory генератор | фиксированные схемы v1/v2 | PostgreSQL с agg-таблицами | локальный корпус из properties | in-process gRPC-стаб с durable inbox |

---

## Тулы (8)

| Тул | Источник | Ключевая семантика |
|---|---|---|
| `query_orders` | ClickHouse | только одиночный SELECT; **`FINAL WHERE deleted = 0`** обязателен (ReplacingMergeTree); auto-LIMIT; allowlist таблиц |
| `query_metrics` | Prometheus | имена метрик — только из разрешённого списка (properties) |
| `read_schema` | Schema Registry | субъекты + последняя схема, кэш Caffeine (TTL из properties); orders-value на v2 (+ `loyalty_id`) |
| `query_agg` | Trino (роль analyst) | только catalog-префикс: `catalog.orders.daily_revenue` / `top_users` |
| `search_docs` | RAG | при недоступности — DEGRADED, агент обязан сообщить пользователю |
| `create_payment` | gRPC payment.v1 | **idempotencyKey (UUID) обязателен**; без ключа — `IDEMPOTENCY_KEY_REQUIRED` |
| `get_payment` | gRPC payment.v1 | статусы PENDING / COMPLETED / FAILED / CANCELLED |
| `service_status` | все | healthcheck источников без секретов |

Один и тот же список тулов выдаётся и MCP-клиенту (SSE), и агент-оркестратору
(`ToolCatalog` — рассинхрона нет). Системный промпт агента подставляет этот список
динамически через плейсхолдер `{tools}` — при добавлении девятого тула промпт
не разъедется с кодом.

---

## Guardrails: почему агент ничего опасного сделать не может

### SqlGuard (`core/SqlGuard.java`)

Статический разбор SQL **до** выполнения. Пропускает ровно один оператор
`SELECT` (или `WITH ... SELECT`) и запрещает:

- любые модификации: `INSERT / UPDATE / DELETE / MERGE / TRUNCATE / ALTER / CREATE / DROP / GRANT / ...`;
- второй оператор — включая `;` внутри строковых литералов (`WHERE x = 'a;b'` не ловится как мульти-стейтмент);
- комментарии-обфускации: они вырезаются посимвольным лексером до проверки запрещённых слов (`SELECT 1 /* INSERT */` пройдёт, потому что в остатке нет запрещённых слов);
- вложенные подзапросы вне тел WITH;
- табличные функции ClickHouse (`remote`, `url`, `s3`, `file`, `mysql`, ...) и системные схемы (`information_schema`, `pg_catalog`, `system`);
- таблицы вне allowlist — **включая списки через запятую и алиасы**:
  `FROM payments, secret_table` и `FROM payments p, secret s` будут отклонены;
- функции-ловушки: `pg_sleep`, `pg_read_file`, `dblink`, `pg_advisory_lock` и т.п.
  (проверка по паттерну `\bимя\s*\(` — вариант с пробелом перед скобкой тоже ловится).

Границы слов: слово `deleted` не срабатывает как `delete`. `LIMIT` добавляется
при отсутствии, объявленный больше `maxRows` — клампится к `maxRows`; переполнение
числа (`LIMIT 99999999999`) трактуется как заведомо большой лимит, а не исключение.

### Идемпотентность платежей (`payment/`)

- Клиентский `IdempotencyInterceptor` переносит ключ из gRPC `Context` в metadata
  заголовок `x-idempotency-key` (соглашение с проектом 9).
- Серверный `ServerIdempotencyInterceptor` стаба читает заголовок обратно в `Context`
  (контекст клиента на потоке хендлера недоступен).
- `CreatePayment` без ключа → `INVALID_ARGUMENT` + `ErrorInfo(IDEMPOTENCY_KEY_REQUIRED)` в trailers.
- Ретрай с тем же ключом возвращает сохранённый результат из inbox — дубля нет.
- **Durable inbox**: единственное хранилище состояния стаба — `InboxStore`
  (Postgres в demo, in-memory в тестах). `getPayment` / `streamPayments` /
  `cancelPayments` читают из него же, поэтому состояние переживает перезапуск процесса.
- Ошибки разбираются из trailers (`error-info-bin` → protobuf `ErrorInfo`) —
  причины `IDEMPOTENCY_KEY_REQUIRED`, `CURRENCY_NOT_SUPPORTED`, `QUEUE_FULL`.

### Деградация и наблюдаемость

- RAG: `@Retry` + `@CircuitBreaker` (resilience4j); при недоступности — `DEGRADED`
  с пустым результатом и предупреждением агенту.
- Каждый вызов тула идёт через `ToolRunner`: метрики `mcp.tool.calls` +
  `mcp.tool.time` (тег `tool.name`), аудит-событие, нормализация исключений
  в структурированный `ToolResult` (агент никогда не получает стек-трейс).
- Аудит: demo — Kafka (`audit-events`) с ожиданием подтверждения `audit.fallback.send-timeout`;
  при недоступности Kafka — fallback на локальный JSONL + метрика `audit.fallback.count`
  (событие не теряется молча). real — стыковка с audit-starter проекта 4 (submodule).
- Трейсинг: OpenTelemetry → Jaeger (`/v1/traces`).
- Профиль `default` (без demo/real): аудит пишется в структурный лог (`AuditSink`).

---

## Карта кода

```
mcp-server/src/main/java/dev/example/mcpobs/
├── core/
│   ├── McpObservabilityApplication.java   # точка входа Spring Boot
│   ├── SqlGuard.java                      # статический разбор SQL (см. Guardrails)
│   ├── SqlGuardCheck.java / SqlGuardCleaned.java
│   ├── ToolResult.java / ToolResultStatus.java  # структурированный ответ тула: OK / DEGRADED / ERROR
│   ├── ToolRunner.java                    # метрики + аудит + нормализация исключений для всех тулов
│   ├── ToolMetrics.java                   # mcp.tool.calls / mcp.tool.time
│   ├── JsonUtils.java                     # единая точка настройки Jackson (ObjectMapper)
│   ├── SourcesProperties.java             # sources.*: адреса/таймауты/лимиты, require() → NOT_CONFIGURED
│   ├── Sources{ClickHouse,Prometheus,SchemaRegistry,Trino,Rag,Payment}.java
│   └── RagDoc.java                        # документ demo-корпуса RAG
├── agent/
│   ├── AgentController.java               # POST /api/v1/agent/ask
│   ├── AgentOrchestrator.java             # автономный цикл: internalToolExecutionEnabled=false,
│   │                                      # max-steps + токенный бюджет, {tools} в системном промпте,
│   │                                      # логирование toolCalls/результатов,
│   │                                      # повторный запрос при пустом финальном ответе модели
│   ├── AgentProperties.java               # agent.max-steps / token-budget / system-prompt
│   ├── AgentAnswer.java / AskRequest.java / AskResponse.java
│   └── GlobalExceptionHandler.java        # RFC 7807 (application/problem+json)
├── tools/                                 # 8 тулов: @Tool-описания — контракт для модели
│   ├── QueryOrdersTool / QueryMetricsTool / ReadSchemaTool / QueryAggTool
│   ├── SearchDocsTool / CreatePaymentTool / GetPaymentTool / ServiceStatusTool
│   ├── ToolCallbackConfig.java            # один список ToolCallback → MCP и агенту
│   └── ToolCatalog.java                   # индекс по имени, O(1) поиск в агент-цикле
├── source/
│   ├── ClickHouseSource.java / PrometheusSource.java / ...  # интерфейсы (Contract-first)
│   ├── demo/                              # заглушки с учебной семантикой
│   │   ├── DemoClickHouseSource.java      # PostgreSQL с ReplacingMergeTree-семантикой:
│   │   │                                  # FINAL снимается тулом и эмулируется дедупликацией
│   │   │                                  # по payment_id (запасной ключ order_id), надгробия удаляются
│   │   ├── DemoPrometheusSource.java
│   │   ├── DemoSchemaRegistrySource.java
│   │   ├── DemoTrinoSource.java
│   │   ├── DemoRagSource.java             # корпус из sources.rag.corpus (properties)
│   │   └── ...
│   └── real/                              # настоящая инфраструктура
│       ├── HttpClickHouseSource.java      # JSONEachRow, построчный NDJSON-парсинг
│       ├── HttpPrometheusSource.java
│       ├── HttpSchemaRegistrySource.java  # кэш Caffeine: только успешные ответы
│       ├── JdbcTrinoSource.java           # роль analyst, read-only
│       ├── RestRagSource.java             # снисходительный парсинг {results|hits|[]}
│       └── GrpcPaymentSource.java
├── payment/
│   ├── AbstractPaymentClient.java         # общая логика demo/real: дедлайн, идемпотентность, маппинг ошибок
│   └── grpc/
│       ├── IdempotencyInterceptor.java    # клиентский: Context → metadata header
│       ├── ServerIdempotencyInterceptor.java (в payment.demo)  # header → Context
│       ├── IdempotencyContext.java
│       └── PaymentErrorMapper.java        # trailers error-info-bin → Mapped(code, message)
│   └── demo/
│       ├── PaymentStubServer.java         # in-process gRPC-стаб, состояние — только InboxStore
│       ├── InboxStore.java / PostgresInboxStore.java / InMemoryInboxStore.java
│       └── InboxRecord.java
├── audit/
│   ├── AuditBridge.java                   # фасад аудита
│   ├── DemoAuditBridge.java               # Kafka + fallback JSONL + метрика
│   ├── RealAuditBridge.java               # стыковка с audit-starter проекта 4
│   └── AuditSink.java                     # профиль default: структурный лог
└── config/
    ├── AppConfig.java                     # SqlGuardPolicy-бины, PaymentStubServer (demo)
    ├── SqlGuardPolicy.java                # maxRows + allowlist таблиц
    ├── RestClientFactory.java             # единая фабрика RestClient: URL + таймауты
    └── McpToolsProvider.java              # экспорт тулов через SSE (/sse, /mcp/message)
```

Proto-контракт: `proto/payment/v1/payment.proto` — байт-в-байт копия проекта 9;
целостность проверяет `ci/check-proto-sync.sh` (и CI-этап `proto-sync`).

---

## Быстрый старт (demo-профиль, всё локально)

Требования: Docker, JDK 21.

### Вариант 1 — всё в контейнерах (сервер на `:8080`)

```bash
# 1. Поднять инфраструктуру: PostgreSQL, Kafka, Jaeger, Ollama + модель
docker compose -f docker-compose.demo.yml up -d ollama ollama-init
# 2. Собрать и запустить весь стек, включая mcp-server
docker compose -f docker-compose.demo.yml up -d --build
```

### Если база создавалась раньше

`stub-init.sql` выполняется Postgres только при **первом создании volume**.
Если volume остался от предыдущих запусков, а вьюха `payments` в скрипт добавлена
уже после — создайте её вручную (в свежем volume делать ничего не нужно):

```bash
docker compose -f docker-compose.demo.yml exec postgres psql -U obs -d observability \
  -c "CREATE VIEW payments AS SELECT payment_id, order_id, user_id, amount_minor, currency, status, created_at, version, deleted FROM ch_payments;"
```

Проверка: `docker compose -f docker-compose.demo.yml exec postgres psql -U obs -d observability -c "\dt"`.
Альтернатива — начать с чистой базы: `docker compose -f docker-compose.demo.yml down -v`
пересоздаст volume и применит `stub-init.sql` целиком (демо-данные и `payment_inbox`
будут сброшены — для demo это безопасно).

### Вариант 2 — локальный запуск для разработки (сервер на `:8081`)

Инфраструктура — из шага 1 варианта 1 (`up -d ollama ollama-init` плюс сервисы
данных: postgres, kafka, jaeger); приложение запускается с хоста:

```bash
./mvnw -q -pl mcp-server spring-boot:run \
  "-Dspring-boot.run.profiles=demo" \
  "-Dspring-boot.run.jvmArguments=-Dserver.port=8081"
```

Порт переопределён, чтобы не конфликтовать с контейнерным `mcp-server` на `:8080`.
В PowerShell аргументы `-D` с точками в имени обязательно брать в кавычки.
В IDE настройки профиля и порта задаются в Run Configuration — там достаточно
`--spring.profiles.active=demo --server.port=8081`.

### Проверка

Порт в командах ниже: `8080` для варианта 1, `8081` для варианта 2.

```bash
# Список тулов
curl http://localhost:8080/api/v1/tools
```

Ожидаемый результат:
```json
["query_orders","query_metrics","read_schema","query_agg","search_docs","create_payment","get_payment","service_status"]
```

Спросить агента: он сам построит SELECT, добавит FINAL и deleted = 0
```bash
'{"question":"Покажи все завершённые платежи пользователя u-1"}' | Set-Content -Path ask.json -Encoding UTF8
curl.exe -s -X POST http://localhost:8080/api/v1/agent/ask -H "Content-Type: application/json" --data-binary "@ask.json" -o answer.json
Get-Content -Path answer.json -Encoding UTF8
```
Ожидаемый ответ: answer / stepsUsed / budgetExceeded
*(на qwen2.5:3b фильтр по пользователю может не примениться — см. «Ограничение модели»)*

Healthcheck тулов: какие источники сейчас доступны
```bash
'{"question":"Какие источники сейчас доступны?"}' | Set-Content -Path ask.json -Encoding UTF8
curl.exe -s -X POST http://localhost:8080/api/v1/agent/ask -H "Content-Type: application/json" --data-binary "@ask.json" -o answer.json
Get-Content -Path answer.json -Encoding UTF8
```

> **Ограничение модели.** Демо рассчитано на `qwen2.5:3b` и работает на слабом железе,
> но у этой модели есть известные капризы:
>
> - агент может игнорировать фильтры из запроса пользователя (например, `user_id = 'u-1'`)
>   и перечислять все строки: SQL строится без нужного условия в `WHERE`;
> - иногда в финальный ответ просачивается сырой JSON тула вместо текста.
>
> Правила в `agent.system-prompt` снижают частоту таких ошибок, но не гарантируют их
> отсутствие — это потолок модели 3b, а не бага кода. Для стабильного поведения агента
> поднимите модель до `qwen2.5:7b`: замените значение переменной `AI_MODEL` в
> `docker-compose.demo.yml` и пересоздайте volume Ollama (`docker compose -f
> docker-compose.demo.yml down -v` — модель скачается заново, ~4,7 ГБ). Ожидайте
> больше памяти Docker Desktop (рекомендуется 10 ГБ) и медленных ответов на CPU.

- OpenAPI: `http://localhost:8080/swagger-ui.html`
- Метрики: `http://localhost:8080/actuator/prometheus`
- Трейсы: `http://localhost:16686` (Jaeger UI)

Учебная семантика demo-ClickHouse (специально):
- в таблице `ch_payments` дубли версий и надгробия (`deleted = 1`) — агент, забывший
  `FINAL WHERE deleted = 0`, увидит дубли: это не ошибка заглушки, а проверка
  усвоения семантики источника;
- вьюха `payments` (создаётся в `docker/stub-init.sql`) даёт таблице её
  ClickHouse-имя; PostgreSQL слова `FINAL` не знает — токен снимается в
  `DemoClickHouseSource` (вне строковых литералов), а его семантика — последняя
  версия строки по ключу (`payment_id`, запасной — `order_id`) без надгробий —
  эмулируется пост-обработкой выборки. Если ни одного ключа в выборке нет
  (например, агрегаты) — пост-обработка не применяется.

---

## Real-профиль

Реальная инфраструктура через внутренние DNS-имена общей сети `portfolio-real`.
Ни один адрес не хардкодится в Java-коде: всё через переменные окружения,
дефолтов нет — незаданное значение даст `NOT_CONFIGURED`, а не тихий неверный адрес.

```bash
docker network create portfolio-real || true
SPRING_PROFILES_ACTIVE=real \
  PAYMENT_GRPC_TARGET=payment-grpc:9090 \
  CLICKHOUSE_URL=http://clickhouse:8123 \
  PROMETHEUS_URL=http://prometheus:9090 \
  SCHEMA_REGISTRY_URL=http://schema-registry:8081 \
  TRINO_URL=jdbc:trino://trino:8080 \
  RAG_SERVICE_URL=http://rag-service:8082 \
  OLLAMA_BASE_URL=http://ollama:11434 \
  AUDIT_KAFKA_BOOTSTRAP_SERVERS=kafka:9092 \
  docker compose -f docker-compose.real.yml up -d
```

Перед запуском real-профиля: `git submodule update --init --recursive` (audit-starter
проекта 4) — иначе аудит работает в режиме структурного лога (см. javadoc `RealAuditBridge`).

---

## Тесты

```bash
# Юнит- и интеграционные тесты (unit + SpringBootTest с demo-профилем)
./mvnw test

# IT-профиль (failsafe): DemoAuditBridgeFallbackIT — Kafka недоступна (порт 8742),
# проверяется fallback на JSONL и рост audit.fallback.count
./mvnw -Pit failsafe:integration-test
```

Что покрыто:

| Тест | Что проверяет |
|---|---|
| `SqlGuardTest` | read-only, мульти-стейтменты, обфускации комментариями, граница слов, allowlist таблиц, кламп LIMIT |
| `PaymentToolIdempotencyTest` | без ключа → `IDEMPOTENCY_KEY_REQUIRED`; ретрай с тем же ключом → тот же paymentId; воркер доводит до COMPLETED |
| `DemoAuditBridgeFallbackIT` | Kafka недоступна → fallback, счётчик `audit.fallback.count` растёт (Toxiproxy-сценарий) |
| `RagDegradationTest` | снисходительный парсинг ответа RAG, DEGRADED несёт предупреждение |

Ключевые исходные данные demo (Postgres, `docker/stub-init.sql`):
`ch_payments` (версии + надгробия), вьюха `payments` (ClickHouse-имя таблицы),
`ch_agg_daily_revenue`, `ch_agg_top_users`, `payment_inbox` (durable идемпотентность стаба).

---

## Конфигурация

| Секция | Что задаёт |
|---|---|
| `spring.datasource` | demo-PostgreSQL (источники ClickHouse/Trino в demo) |
| `spring.kafka` | bootstrap-серверы аудита |
| `spring.ai.ollama` | адрес Ollama и модель (по умолчанию `qwen2.5:3b`) |
| `agent.*` | max-steps (8), token-budget (20000), system-prompt (плейсхолдер `{tools}`) |
| `sources.*` | адреса/таймауты/лимиты всех источников; corpus RAG; allowed-currencies платежа |
| `resilience4j.*` | retry + circuit breaker для RAG |
| `audit.*` | topic, обрезка args, fallback-файл, send-timeout |
| `management.*` | actuator-эндпоинты, OTLP-трейсинг |

Профили: `demo` (по умолчанию, заглушки), `real` (инфраструктура портфолио),
без профиля — аудит в структурный лог (`AuditSink`).

JSON-логи в stdout — `logback-spring.xml` с `LogstashEncoder` (`logstash-logback-encoder`).

---

## Осознанные компромиссы

- **JdbcTemplate вместо JPA.** Demo-ClickHouse/Trino выполняют произвольные SELECT
  с динамической схемой результата — энтити там не существует. Для `payment_inbox`
  одна таблица не оправдывает Hibernate; параметризованные запросы закрывают
  вопрос SQL-инъекций. Если вырастет домен — кандидат: spring-data-jdbc.
- **Demo-RAG — лексический поиск, а не векторы.** Семантика деградации и контракта
  тулов проверяется полностью; векторный поиск остаётся в проекте 5 (real-слой).
- **FINAL в demo-ClickHouse эмулируется, а не транслируется.** PostgreSQL не знает
  слово `FINAL`: токен снимается в `DemoClickHouseSource` (посимвольно, вне строковых
  литералов), его семантика — дедупликация по ключу строки (`payment_id` как PRIMARY KEY
  таблицы payments, запасной — `order_id`) с выбором максимальной `version` и отсечением
  надгробий — выполняется пост-обработкой выборки. Если ключа в выборке нет (агрегаты),
  пост-обработка не применяется. Агент без `FINAL` по-прежнему видит дубли и надгробия —
  учебная семантика сохранена.
- **Снисходительный парсинг RAG-ответов** (`parseLenient`): реальный сервис и заглушка
  могут возвращать разные формы — контракт результата тулов при этом не меняется.
- **Stub `buf/validate`**: настоящий файл поставляется buf-схемами проекта 9;
  при расхождении версий замените `proto/buf/validate/validate.proto` файлом проекта 9.
- **Cache TTL Schema Registry** применяется только к успешным ответам: ошибка не
  застревает в кэше на TTL — после восстановления сервиса следующий вызов сразу
  пойдёт в источник.

## Ограничения / TODO

- `RealAuditBridge` пока пишет события в структурный лог: точка стыковки —
  `facade.emit(AuditEvent...)` после подключения submodule (инструкция в javadoc класса).
- SqlGuard — не полноценный парсер SQL: покрывает согласованный класс запросов
  (одиночный SELECT по allowlist); защита в глубину обеспечивает read-only роль источника.
- Токенный бюджет при отсутствии usage от модели считается эвристикой (chars/4).
