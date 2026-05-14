# Project Architecture and Learning Plan

> A test assignment: two Spring Boot applications (`auth-api` + `data-api`) + Postgres in `docker-compose`.

---

## 1. High-Level Architecture

```
                ┌────────────────────────────────────────────────────┐
                │                     Docker network                 │
                │                                                    │
   ┌────────┐   │   ┌──────────────┐         ┌──────────────┐        │
   │ Client │───┼──▶│   auth-api   │────────▶│   data-api   │        │
   │ (curl) │   │   │  (Service A) │ X-Inter │  (Service B) │        │
   └────────┘   │   │  port 8080   │ -nal-   │  port 8081   │        │
                │   └──────┬───────┘ Token   └──────────────┘        │
                │          │                                         │
                │          ▼                                         │
                │   ┌──────────────┐                                 │
                │   │  postgres    │                                 │
                │   │  port 5432   │                                 │
                │   └──────────────┘                                 │
                └────────────────────────────────────────────────────┘
```

**Step-by-step walkthrough (using `/api/process` as an example):**

1. The client registers and logs in via `auth-api`, receiving a **JWT token**.
2. The client sends `POST /api/process` with the `Authorization: Bearer <token>` header and body `{"text":"hello"}`.
3. `auth-api` validates the JWT via **Spring Security** and retrieves `userId`.
4. `auth-api` makes an **internal HTTP call** to `http://data-api:8081/api/transform` with the `X-Internal-Token: <secret>` header.
5. `data-api` validates the token (via a filter), transforms the text (e.g., reverse + UPPERCASE), returns `{"result":"OLLEH"}`.
6. `auth-api` writes a row to the `processing_log` table (who, what was sent, what was returned, when) and returns the result to the client.

---

## 2. Tech Stack and Why Each Part Exists

| Technology | What It Does | Minimum You Need to Know |
|---|---|---|
| **Java 17** | Programming language | Classes, methods, annotations, `Optional`, lambdas |
| **Spring Boot 3.x** | Framework that "glues" everything together | What `@SpringBootApplication` and `application.yml` are |
| **Spring Web (MVC)** | REST controllers | `@RestController`, `@PostMapping`, `@RequestBody` |
| **Spring Security** | JWT validation, endpoint protection | `SecurityFilterChain`, `OncePerRequestFilter` |
| **Spring Data JPA** | Working with the DB via objects | `@Entity`, `JpaRepository` |
| **PostgreSQL** | Database | Basic SQL: `SELECT/INSERT`, types `UUID`, `TEXT`, `TIMESTAMP` |
| **Flyway** (optional) | DB schema versioning | `V1__*.sql` files in `db/migration` |
| **JJWT** (library) | JWT issuance and validation | How to sign/verify a token |
| **BCrypt** | Password hashing | Why we **never** store passwords in plaintext |
| **Maven** | Building `.jar` files | `pom.xml`, `mvn clean package` |
| **Docker / docker-compose** | Running everything in containers | `Dockerfile`, `docker-compose.yml`, networking, `depends_on` |
| **WebClient or RestTemplate** | HTTP call from A→B | How to send a POST with a header |

> **Tip for beginners:** Don't try to understand everything at once. Work in layers: first get a "hello world" running, then add the DB, then Security, then the second service, then Docker.

---

## 3. Repository Structure

```
WinWinJava/
├── ARCHITECTURE.md              ← this file
├── README.md                    ← how to run and test
├── docker-compose.yml           ← postgres + auth-api + data-api
│
├── auth-api/                    ← Service A
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/main/
│       ├── java/com/example/authapi/
│       │   ├── AuthApiApplication.java
│       │   ├── config/
│       │   │   ├── SecurityConfig.java
│       │   │   └── WebClientConfig.java
│       │   ├── auth/
│       │   │   ├── AuthController.java       ← /api/auth/register, /login
│       │   │   ├── AuthService.java
│       │   │   ├── dto/RegisterRequest.java
│       │   │   ├── dto/LoginRequest.java
│       │   │   └── dto/TokenResponse.java
│       │   ├── user/
│       │   │   ├── User.java                 ← @Entity
│       │   │   └── UserRepository.java
│       │   ├── jwt/
│       │   │   ├── JwtService.java           ← generation + parsing
│       │   │   └── JwtAuthFilter.java        ← validation on every request
│       │   └── process/
│       │       ├── ProcessController.java    ← /api/process
│       │       ├── ProcessService.java       ← calls data-api + saves log
│       │       ├── ProcessingLog.java        ← @Entity
│       │       └── ProcessingLogRepository.java
│       └── resources/
│           ├── application.yml
│           └── db/migration/
│               └── V1__init.sql              ← Flyway migration
│
└── data-api/                    ← Service B
    ├── Dockerfile
    ├── pom.xml
    └── src/main/
        ├── java/com/example/dataapi/
        │   ├── DataApiApplication.java
        │   ├── TransformController.java       ← /api/transform
        │   └── InternalTokenFilter.java       ← X-Internal-Token check
        └── resources/
            └── application.yml
```

---

## 4. Data Model

### Table `users`

| Column | Type | Notes |
|---|---|---|
| `id` | UUID | PK |
| `email` | TEXT | UNIQUE, NOT NULL |
| `password_hash` | TEXT | NOT NULL (BCrypt) |

### Table `processing_log`

| Column | Type | Notes |
|---|---|---|
| `id` | UUID | PK |
| `user_id` | UUID | FK → users.id |
| `input_text` | TEXT | NOT NULL |
| `output_text` | TEXT | NOT NULL |
| `created_at` | TIMESTAMP | DEFAULT now() |

> **Note:** Never store passwords or JWT tokens in logs.

---

## 5. API Contract

### `auth-api` (port 8080)

| Method | Path | What It Does | Authorization |
|---|---|---|---|
| POST | `/api/auth/register` | Create a user | — |
| POST | `/api/auth/login` | Issue a JWT | — |
| POST | `/api/process` | Call data-api, save log, return result | `Bearer <JWT>` |

### `data-api` (port 8081)

| Method | Path | What It Does | Authorization |
|---|---|---|---|
| POST | `/api/transform` | Transform text (reverse + UPPERCASE) | `X-Internal-Token` header |

### Request/Response Examples

```http
POST /api/auth/register
Content-Type: application/json

{ "email": "a@a.com", "password": "pass" }

→ 201 Created
{ "id": "uuid", "email": "a@a.com" }
```

```http
POST /api/auth/login
{ "email": "a@a.com", "password": "pass" }

→ 200 OK
{ "token": "eyJhbGciOi..." }
```

```http
POST /api/process
Authorization: Bearer eyJhbGciOi...
{ "text": "hello" }

→ 200 OK
{ "result": "OLLEH" }
```

---

## 6. Key Logic (Without Code — To Understand What Needs to Be Done)

### 6.1 Registration
1. Accept email + password.
2. Check that the email doesn't already exist (otherwise 409).
3. Hash the password via `BCryptPasswordEncoder`.
4. Save `User` to the DB.
5. Return 201.

### 6.2 Login
1. Find the user by email (404/401 if not found).
2. Compare the password via `BCryptPasswordEncoder.matches()`.
3. If OK — generate a JWT with `userId` inside (claim `sub`), with a TTL of e.g. 1 hour.
4. Return `{ "token": "..." }`.

### 6.3 JWT Filter (`JwtAuthFilter`)
Executes **before every protected request**:
1. Extract the `Authorization` header.
2. If it starts with `Bearer ` — take the token.
3. Validate the signature and expiry via `JwtService`.
4. If valid — put an `Authentication` object with `userId` into the `SecurityContext`.
5. If not — pass it along (Spring Security will block it).

### 6.4 `/api/process`
1. Get `userId` from the `SecurityContext` (the filter put it there).
2. Call `data-api` via `WebClient`:
   ```
   POST http://data-api:8081/api/transform
   Header: X-Internal-Token: <env INTERNAL_TOKEN>
   Body: { "text": "hello" }
   ```
3. Receive `{ "result": "..." }`.
4. Save a record to `processing_log`.
5. Return the result to the client.

### 6.5 `data-api` — Token Filter
1. Before all requests to `/api/transform`, check the `X-Internal-Token` header.
2. If missing or doesn't match — 403.
3. Otherwise — pass it along.

### 6.6 `data-api` — Transformation
Example: `reverse(text).toUpperCase()`. Couldn't be simpler.

---

## 7. Configuration via Environment Variables

| Variable | Service | Example Value | Purpose |
|---|---|---|---|
| `POSTGRES_URL` | auth-api | `jdbc:postgresql://postgres:5432/appdb` | DB connection |
| `POSTGRES_USER` | auth-api | `app` | — |
| `POSTGRES_PASSWORD` | auth-api | `app_password` | — |
| `JWT_SECRET` | auth-api | random string (≥32 bytes) | JWT signing |
| `INTERNAL_TOKEN` | auth-api + data-api | random string | Shared secret between A↔B |
| `DATA_API_URL` | auth-api | `http://data-api:8081` | Where A calls B |

> **Important:** The hostname `data-api` only works within the docker network (Docker resolves it automatically). It won't work with `localhost`.

---

## 8. Why Things Are Done This Way

- **Why two services instead of one?** To simulate a real architecture: one service handles users, another handles business logic. This demonstrates the ability to work with inter-service communication.
- **Why JWT instead of sessions?** JWT is stateless — no need to store sessions. Each request proves itself.
- **Why `X-Internal-Token`?** So that `data-api` doesn't accept requests from the internet directly. In a real system there would be mTLS / Service Mesh, but a shared secret is sufficient for a test.
- **Why BCrypt?** It's the only acceptable way to store passwords. A plain hash like SHA-256 is cracked instantly via rainbow tables.
- **Why Flyway?** So the DB schema is in code, not applied manually. In a review, this shows you're thinking about production.

---


## 9. Common Mistakes (Where Beginners Get Stuck)

| Symptom | Cause | Fix |
|---|---|---|
| `Connection refused` between containers | Connecting via `localhost` from inside a container | Use the service name from docker-compose: `http://data-api:8081` |
| `auth-api` crashes on startup | Postgres isn't ready yet | `depends_on: condition: service_healthy` + healthcheck on postgres |
| 401 on a protected endpoint even though the token is correct | JWT filter not added before `UsernamePasswordAuthenticationFilter` in `SecurityFilterChain` | `http.addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class)` |
| Password stored in plaintext | Forgot to call `passwordEncoder.encode()` | Always hash in the registration service |
| `JWT_SECRET` too short — JJWT throws an exception | HS256 requires ≥32 bytes | Generate a long string: `openssl rand -base64 32` |
| Flyway doesn't find migrations | Files not in `src/main/resources/db/migration/` or wrong naming | Must be `V<number>__<description>.sql`, two underscores |
| 403 on `/api/transform` even with the correct token | Conflicts with default Spring Security | Configure Security in `data-api`, or disable it entirely and validate manually in the filter |

---

## 11. Key Concepts to Internalize

1. **Spring isn't magic — it just creates objects via annotations and injects them through constructors.** If you see `private final FooService foo` + `@RequiredArgsConstructor` (Lombok) — Spring created `FooService` and passed it in.

2. **Controller → Service → Repository** — this is the standard three-layer architecture.
   - Controller: HTTP only (accepts JSON, returns JSON).
   - Service: business logic.
   - Repository: DB interaction.

3. **Security works through filters.** A request passes through a chain of filters *before* it reaches the controller. The JWT filter is one of them.

4. **JPA isn't magic.** `userRepository.save(user)` is an `INSERT`. `findById` is a `SELECT`. If you see unexpected behavior, enable `spring.jpa.show-sql=true` and check the SQL.

5. **Docker network is a virtual subnet.** Containers in the same network see each other by the **service name** from compose, not by IP or localhost.

---

## 12. Self-Checklist Before Submission

- [ ] `docker compose up --build` brings up all three services without errors.
- [ ] `curl` to register → 201 and a record in `users`.
- [ ] `curl` to login with correct password → 200 and a token.
- [ ] `curl` to login with wrong password → 401.
- [ ] `curl` to `/api/process` without token → 401.
- [ ] `curl` to `/api/process` with token → 200 and transformed text.
- [ ] A row appears in `processing_log` in the DB.
- [ ] `curl` directly to `data-api/api/transform` without `X-Internal-Token` → 403.
- [ ] `curl` directly to `data-api/api/transform` with correct `X-Internal-Token` → 200.
- [ ] Passwords in the DB are in `$2a$10$...` format (BCrypt), not plaintext.
- [ ] `JWT_SECRET` and `INTERNAL_TOKEN` come from env, not hardcoded.
- [ ] No passwords or tokens appear in logs.
- [ ] README has clear commands for building and testing.

