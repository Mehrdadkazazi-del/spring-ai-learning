# Lesson 07 · Persistent Session Memory with PostgreSQL

The existing `MemoryController` and `MemoryService` use the same `DefaultSessionService` and, with inference enabled, the same `SessionAdvisors`. The active profile selects the `SessionRepository` injected by `MemoryConfig`.

| Profiles | Session storage | Model inference |
| --- | --- | --- |
| `dev` | `InMemorySessionRepository`. History lasts for the JVM lifetime. | Disabled |
| `dev,openai` | `InMemorySessionRepository` | Enabled |
| `dev,postgres-memory` | `JdbcSessionRepository`. History survives app restarts. | Disabled |
| `dev,openai,postgres-memory` | `JdbcSessionRepository` | Enabled |

With inference disabled, GET and DELETE still work and valid POST chat requests return HTTP 503.

## JDBC wiring and schema

`MemoryConfig` has mutually exclusive profile conditions for the repository beans. The PostgreSQL bean creates a local, unpooled `DriverManagerDataSource`, runs `org/springframework/ai/session/jdbc/schema-postgresql.sql` from the Spring AI 2.1.0 JAR, then calls `JdbcSessionRepository.builder().dataSource(dataSource).build()`. The builder detects the SQL dialect and configures its JDBC transaction manager. The project uses Spring JDBC directly, so there is no JDBC starter to trigger datasource auto-configuration in the in-memory profiles. The schema uses `IF NOT EXISTS`, so local app restarts can rerun it against the same volume. [Spring AI 2.1.0 JDBC API](https://docs.spring.io/spring-ai/docs/current/api/org/springframework/ai/session/jdbc/JdbcSessionRepository.html)

| Table | Contents |
| --- | --- |
| `AI_SESSION` | One row per conversation. `id` is the primary key. `created_at` and nullable `expires_at` describe its lifetime. `metadata` stores JSON as text. `event_version` advances as the log changes and supports version-checked appends. |
| `AI_SESSION_EVENT` | The ordered event log. `id` identifies an event, `session_id` references the session, and the database assigns `seq` for log order. `timestamp` records event time. `event_type`, `message_type`, `message_content`, and `payload` describe the event and any message. `synthetic` flags generated events and `metadata` holds event metadata. |
| `AI_SESSION_INDEX` | One row per indexed attribute name per session, keyed by `(session_id, attr_name)`. `attr_value` supports metadata lookups, such as by principal. This lesson sets no indexed attributes on conversations, so the table can be empty. |

Both child tables have foreign keys with `ON DELETE CASCADE`. Deleting a session removes its events and indexed attributes. PostgreSQL folds the unquoted table names to lowercase.

## Start PostgreSQL and the app

From the project root, copy `.env.example` to `.env` and fill in `MEMORY_DB_PASSWORD` with a local password. Use a shell-safe value if sourcing the file below. Compose creates the dedicated `spring_ai_learning` database, binds it to `127.0.0.1:5433`, and stores data in the `session-postgres-data` named volume. The initial database user and password apply when PostgreSQL first initializes an empty volume.

```bash
cp .env.example .env
# Fill in MEMORY_DB_PASSWORD before continuing.
docker compose up -d --wait
set -a
. ./.env
set +a
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev,postgres-memory
```

In IntelliJ, choose **Spring AI Learning - PostgreSQL** or **Spring AI Learning - OpenAI + PostgreSQL**. In **Run → Edit Configurations → Environment variables**, attach the local `.env` file or set `MEMORY_DB_URL`, `MEMORY_DB_USER` and `MEMORY_DB_PASSWORD` through your local environment. If entering credentials directly, use a local copy of the run configuration with **Store as project file** cleared. The OpenAI configuration reads the API key from the existing ignored `gapgpt.local.properties` and presets the GapGPT URL and model. For Maven inference, export the provider variables as in the README and run with `-Dspring-boot.run.profiles=dev,openai,postgres-memory`. [IntelliJ environment settings](https://www.jetbrains.com/help/idea/program-arguments-and-environment-variables.html)

## Postman restart exercise

Import the updated collection and open **Lesson 07 — Persistent Session Memory**. Use `http://127.0.0.1:8090` as `baseUrl`.

1. Start PostgreSQL and launch the app with `dev,openai,postgres-memory`.
2. Send **Start a persistent conversation** to `POST /api/v1/ai/memory/chat` with `{"conversationId":"persistent-demo","message":"My project codename is Juniper."}`.
3. Send **Ask a follow-up** with the same ID and `"message":"What codename did I give you?"`.
4. Inspect the stored rows with the SQL below.
5. Stop and restart only the app. Leave PostgreSQL running.
6. Send **Read history after restart** to `GET /api/v1/ai/memory/history/persistent-demo`. Expect four stored messages after two successful exchanges.
7. Send **Continue after restart** with the same ID and `"message":"Use the codename from your last reply in a short sentence."`.
8. Send **Delete the persistent conversation** to `DELETE /api/v1/ai/memory/history/persistent-demo`. Expect HTTP 204. Run the SQL again and verify all three queries return zero rows. The final GET should return `{"conversationId":"persistent-demo","messages":[]}`.

Open psql with `docker compose exec postgres sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB"'`.

```sql
SELECT id, created_at, expires_at, event_version FROM ai_session WHERE id = 'persistent-demo';
SELECT seq, "timestamp", event_type, message_type, message_content
FROM ai_session_event WHERE session_id = 'persistent-demo' ORDER BY seq;
SELECT attr_name, attr_value FROM ai_session_index WHERE session_id = 'persistent-demo';
```

`EventFilter.lastN(2)` controls how much prior history the advisor adds to a prompt. In the successful three-turn exercise, the third prompt includes the second user/assistant pair alongside the system instructions and current message. Spring AI can extend the window to preserve a turn boundary. The filter leaves the stored event log intact, so GET can still return the first exchange.

Set breakpoints in `MemoryConfig.postgresSessionRepository` for schema and wiring, `MemoryService.chat` for the conversation ID, `JdbcSessionRepository.findEvents` and `appendEvent` for memory reads and writes, and `MemoryService.delete` for the cascade entry point.

## Tests and operational limits

```bash
./mvnw clean test
# With PostgreSQL running and the .env values exported:
./mvnw -Dpostgres.memory.tests=true -Dtest=PostgresMemoryTests test
```

The opt-in test uses real PostgreSQL and the existing fake LLM provider. It checks profile selection, repository and service recreation, conversation isolation, deletion, and the prompt window.

Verification used JDK 25.0.5 with the Java 21 compilation target. The clean Maven suite passed 130 tests and skipped the opt-in PostgreSQL test. The separate PostgreSQL 17 run passed that test with no skips. Maven resolved Spring AI Session JDBC 2.1.0, Spring JDBC 7.1.0, and PostgreSQL JDBC 42.7.14 through the existing dependency management.

Shared storage does not serialize an entire conversation turn, which spans a history read, a provider call and separate writes. The existing `ConcurrentHashMap` guard is process-local. Multiple app instances need coordination for operations on the same conversation. Conversation IDs provide neither authentication nor authorization. Persistent history needs a retention policy and a cleanup process. The unpooled datasource and startup DDL are intended for the local lesson.
