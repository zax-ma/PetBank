# 🛡️ PETBank Antifraud Platform

Высокопроизводительный прототип антифрод-платформы, рассчитанный на обработку потоков событий в реальном времени с целевой нагрузкой **1000+ TPS**.

Проект построен на микросервисной архитектуре с разделением на высокоскоростной неблокирующий шлюз приема событий (`antifraud-gateway`) и асинхронную обработку через Apache Kafka.

---

## 🏗 Архитектура и модули

Платформа организована как многомодульный Maven-проект:

* **`antifraud-gateway`** *(реализован)* — неблокирующий HTTP-шлюз на базе Spring Boot 4 (Java 17) и `DeferredResult`. Отвечает за прием контекста авторизации и преавторизационной поведенческой телеметрии, защиту от флуда (Rate Limiting), проверку черных списков, инициализацию сессий в Redis и потоковую отправку событий в Kafka.
* **`antifraud-processor-service`** *(в разработке)* — сервис-консьюмер для вычитки событий из Kafka, запуска движка антифрод-правил и обновления скоринговых профилей.
* **`antifraud-transaction-service`** *(в планах)* — сервис анализа транзакционной активности.

### Поток обработки запросов в `antifraud-gateway`

```text
[Client / Mobile App]
        │
        ├─► POST /api/v1/login/login-binding
        │     ├── 1. IP Rate Limit Check ────────────────────────► [Redis]
        │     ├── 2. Parallel Blacklist Checks (IP, Device, Apps) ─► [Redis / Caffeine]
        │     ├── 3. Atomic Session & Risk Profile Init (EVALSHA) ─► [Redis]
        │     └── 4. Async Produce (key=retailId) ─────────────────► [Kafka: af-login-events]
        │
        └─► POST /api/v1/login/preauth-telemetry
              ├── 1. Payload Validation & Session Rate Limit ──────► [Redis]
              └── 2. Fast Fire-and-Forget Produce (key=sessionId) ─► [Kafka: af-telemetry-events]
```

---

## ⚡ Ключевые инженерные решения

* **Полностью неблокирующий пайплайн:** Связка `DeferredResult` + `CompletableFuture` с изоляцией CPU-bound операций (парсинг JSON) в выделенный пул потоков `antifraudExecutor` с защитой от перегрузок (`503 Service Unavailable` при `RejectedExecutionException`).
* **Оптимизированная работа с JSON:** Использование **Jackson 3 + BlackbirdModule** для минимизации накладных расходов на рефлексию при десериализации входящих пакетов.
* **Продвинутый Redis (Lettuce):**
  * Мультиплексирование команд через единое TCP-соединение с отключенным алгоритмом Нейгла (`tcpNoDelay=true`).
  * **Атомарный Lua-скрипт (`EVALSHA`):** Инициализация маппинга сессии, статики устройства и профиля риска выполняется за **1 сетевой RTT** с автоматическим перезапуском при `NOSCRIPT`.
  * **Поддержка Redis Cluster:** Использование Hash Tags (`retail:{retailId}:risk_profile`) для гарантированного попадания связанных ключей в один слот шардирования.
  * **Гибридная отказоустойчивость:** *Fail-Open* с локальным кэшем **Caffeine** при проверке черных списков и *Fail-Closed* при сбое инициализации сессии.
* **Высокопроизводительный Kafka Producer:** Передача сырых байтов (`byte[]`) без повторной сериализации, батчинг (`batch.size=64KB`, `linger.ms=5ms`), сжатие **LZ4** и защита от блокировки потоков (`max.block.ms=100ms`).

---

## 🔌 API Endpoints

### 1. Инициализация сессии при входе (`POST /api/v1/login/login-binding`)
Принимает контекст устройства и геолокации клиента, проверяет IP, `deviceId` и список установленных приложений (`suspiciousAppsFlags`) по черным спискам, создает профиль риска в Redis и публикует событие в `af-login-events`.

* **Коды ответа:** `200 OK` (сессия создана), `400 Bad Request` (невалидный JSON), `429 Too Many Requests` (превышен IP-лимит), `503 Service Unavailable` (перегрузка или таймаут).

### 2. Сбор преавторизационной телеметрии (`POST /api/v1/login/preauth-telemetry`)
Принимает батчи поведенческой телеметрии (нажатия, свайпы, гироскоп, ввод текста на экране логина) до завершения авторизации. Проверяет лимит частоты запросов по ключу `preauth:{sessionId}` и в режиме *fire-and-forget* отправляет сырой пакет в топик `af-telemetry-events` для дальнейшего анализа на ботов и эмуляторы.

* **Коды ответа:** `202 Accepted` (пакет принят в очередь отправки), `400 Bad Request` (отсутствует `sessionId`), `429 Too Many Requests` (превышен лимит батчей на сессию).

---

## 🛠 Технологический стек

* **Язык и фреймворк:** Java 17 (ZGC), Spring Boot 4.0.6, Lombok
* **Брокер сообщений:** Apache Kafka 3.8 (KRaft mode, без Zookeeper)
* **Кэш и хранилище состояний:** Redis 7.4 (Lettuce, Lua scripting), Caffeine Cache
* **Сериализация:** Jackson 3 (`jackson-module-blackbird`)
* **Мониторинг и тестирование:** Spring Boot Actuator, Micrometer + Prometheus, Grafana k6
* **Инфраструктура:** Docker, Docker Compose (Multi-stage build)

---

## 🚀 Быстрый старт (Docker)

### 1. Запуск инфраструктуры и шлюза
В корневой директории проекта выполните:
```bash
docker compose up --build -d
```
Будут запущены:
* `af-redis` (порт `6379`)
* `af-kafka` (внутренний порт `9092`, внешний `9095`) + `af-kafka-init` (автосоздание топиков `af-login-events` и `af-telemetry-events` на 6 партиций)
* `af-gateway` (порт `8085`)

### 2. Наполнение тестовых черных списков в Redis
```bash
docker exec -it af-redis redis-cli SADD af:blacklist:ips "10.0.0.66"
docker exec -it af-redis redis-cli SADD af:blacklist:apps "com.anydesk.anydeskandroid"
```

### 3. Проверка эндпоинтов

**Отправка события логина:**
```bash
curl -i -X POST http://localhost:8085/api/v1/login/login-binding \
  -H "Content-Type: application/json" \
  -H "X-Forwarded-For: 10.0.0.66" \
  -d '{
    "sessionId": "sess-alpha-01",
    "retailId": "retail-1001",
    "loginTimestampMs": 1796505600000,
    "ipAddress": "10.0.0.66",
    "appBuildVersion": 210,
    "fingerPrint": "fp-xyz-789",
    "deviceContext": {
      "deviceId": "clean-device-123",
      "osName": "Android",
      "osVersion": "15",
      "deviceModel": "Samsung S25",
      "suspiciousAppsFlags": ["org.telegram.messenger", "com.anydesk.anydeskandroid"]
    },
    "locationMetrics": {
      "latitude": 53.9045,
      "longitude": 27.5615,
      "locationAccuracyMeters": 12.5
    }
  }'
```

**Отправка батча преавторизационной телеметрии:**
```bash
curl -i -X POST http://localhost:8085/api/v1/login/preauth-telemetry \
  -H "Content-Type: application/json" \
  -d '{
    "sessionId": "sess-alpha-01",
    "events": []
  }'
```

---

## 📊 Результаты нагрузочного тестирования (k6)

Тестирование проводилось в Docker-окружении с профилем нагрузки **1000 RPS** на плато (с генерацией уникальных IP и идентификаторов сессий):

| Метрика | Значение |
| :--- | :--- |
| **Пиковая нагрузка (Target TPS)** | `1000 req/s` |
| **Всего обработано запросов** | `42 958` |
| **Процент ошибок (`http_req_failed`)** | **`0.00%`** |
| **Медиана времени ответа (`med`)** | **`6.39 ms`** |
| **Среднее время ответа (`avg`)** | `15.21 ms` |
| **90-й перцентиль (`p90`)** | `34.83 ms` |

Запуск нагрузочного теста локально:
```bash
docker run --rm -i --network antifraud-stack_antifraud-net -v "\${PWD}:/scripts" grafana/k6 run /scripts/load-test.js
```

