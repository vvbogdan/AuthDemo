# WinWin Java — Two Spring Boot Apps with Postgres and Docker

A test assignment: two Spring Boot applications (`auth-api` and `data-api`) + Postgres in `docker-compose`.

- **`auth-api`** (port `8080`) — registration/login with JWT, a protected endpoint `/api/process` that calls `data-api` and saves a log to Postgres.
- **`data-api`** (port `8081`) — accepts requests only with the `X-Internal-Token` header, returns transformed text (reverse + UPPERCASE).
- **`postgres`** (port `5432`) — tables `users`, `processing_log` (created automatically via Flyway).

> For architecture, tech stack, and learning plan see [`ARCHITECTURE.md`](./ARCHITECTURE.md).

---

## Quick Start

### 1. Prepare `.env`

```bash
cp .env.example .env
# edit .env and replace JWT_SECRET / INTERNAL_TOKEN with random strings
# example generation:
openssl rand -base64 32
```

> **Requirements:** `JWT_SECRET` must be at least 32 bytes (HS256). `INTERNAL_TOKEN` — any unique string.

### 2. Start everything at once

```bash
docker compose up -d --build
```

Check status:

```bash
docker compose ps
docker compose logs -f auth-api   # auth-api logs
docker compose logs -f data-api   # data-api logs
```

### 3. Stop

```bash
docker compose down            # stop
docker compose down -v         # stop and remove postgres data volume
```

---

## Local Run Without Docker (optional)

```bash
# 1) Postgres
docker run -d --name pg -e POSTGRES_USER=app -e POSTGRES_PASSWORD=app_password \
  -e POSTGRES_DB=appdb -p 5432:5432 postgres:16-alpine

# 2) data-api
INTERNAL_TOKEN=secret123 mvn -f data-api/pom.xml spring-boot:run

# 3) auth-api (in another terminal)
JWT_SECRET=please-change-me-please-change-me-32+chars \
INTERNAL_TOKEN=secret123 \
DATA_API_URL=http://localhost:8081 \
POSTGRES_URL=jdbc:postgresql://localhost:5432/appdb \
POSTGRES_USER=app POSTGRES_PASSWORD=app_password \
mvn -f auth-api/pom.xml spring-boot:run
```

---

## Testing with `curl`

### Register

```bash
curl -i -X POST http://localhost:8080/api/auth/register \
  -H "Content-Type: application/json" \
  -d '{"email":"a@a.com","password":"pass1234"}'
# → 201 Created
# {"id":"<uuid>","email":"a@a.com"}
```

### Login

```bash
TOKEN=$(curl -s -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"a@a.com","password":"pass1234"}' | jq -r .token)

echo "$TOKEN"
```

### Protected call `/api/process`

```bash
curl -i -X POST http://localhost:8080/api/process \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"text":"hello"}'
# → 200 OK
# {"result":"OLLEH"}
```

### Verify that `data-api` is truly closed

```bash
# Without X-Internal-Token → 403
curl -i -X POST http://localhost:8081/api/transform \
  -H "Content-Type: application/json" \
  -d '{"text":"hello"}'

# With correct token → 200
curl -i -X POST http://localhost:8081/api/transform \
  -H "Content-Type: application/json" \
  -H "X-Internal-Token: <value from .env>" \
  -d '{"text":"hello"}'
```

### Check the DB record

```bash
docker exec -it winwin-postgres psql -U app -d appdb -c \
  "SELECT id, user_id, input_text, output_text, created_at FROM processing_log ORDER BY created_at DESC LIMIT 5;"
```

---

## Project Structure

```
WinWinJava/
├── ARCHITECTURE.md              ← architecture + learning plan
├── README.md                    ← this file
├── docker-compose.yml
├── .env.example
├── .gitignore
│
├── auth-api/                    ← Service A
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/main/
│       ├── java/com/example/authapi/
│       │   ├── AuthApiApplication.java
│       │   ├── config/{SecurityConfig,WebClientConfig}.java
│       │   ├── auth/{AuthController,AuthService,dto/*}.java
│       │   ├── user/{User,UserRepository}.java
│       │   ├── jwt/{JwtService,JwtAuthFilter}.java
│       │   ├── process/{ProcessController,ProcessService,ProcessingLog,*Repository,dto/*}.java
│       │   └── error/GlobalExceptionHandler.java
│       └── resources/
│           ├── application.yml
│           └── db/migration/V1__init.sql
│
└── data-api/                    ← Service B
    ├── Dockerfile
    ├── pom.xml
    └── src/main/
        ├── java/com/example/dataapi/
        │   ├── DataApiApplication.java
        │   ├── TransformController.java
        │   └── InternalTokenFilter.java
        └── resources/application.yml
```

---

## Key Components

| Component | Purpose |
|---|---|
| **Spring Web** | REST controllers (`@RestController`, `@PostMapping`) |
| **Spring Security** | Protecting `/api/process` via JWT filter |
| **Spring Data JPA + Flyway** | `User`, `ProcessingLog`, auto-migrations |
| **JJWT** | JWT generation and validation (HS256) |
| **BCryptPasswordEncoder** | Password hashing |
| **WebClient** | HTTP call `auth-api` → `data-api` |
| **`OncePerRequestFilter`** | `X-Internal-Token` check in `data-api` |
| **Docker multi-stage** | Build jar in Maven image, run in lightweight JRE image |

For more details — see [`ARCHITECTURE.md`](./ARCHITECTURE.md).

---

## Common Issues

| Error | Cause & Solution |
|---|---|
| `auth-api` crashes with `JWT secret must be at least 32 bytes` | `JWT_SECRET` in `.env` is shorter than 32 bytes. Generate: `openssl rand -base64 32` |
| `Connection refused` to `data-api` | Connecting via `localhost` from inside a container. Must use `http://data-api:8081` |
| Postgres not ready, `auth-api` crashes | Healthcheck issue — run `docker compose down -v` then `up -d --build` again |
| `Validation failed for object='registerRequest'` | Password shorter than 4 characters or invalid email |
| 401 on `/api/process` | Token expired (TTL 1 hour) or missing `Authorization: Bearer ...` header |
| 403 on `/api/transform` directly | Expected — `data-api` rejects external requests without `X-Internal-Token` |

---

## License

Test assignment, no license.
