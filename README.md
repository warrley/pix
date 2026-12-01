# PIX Project (RuBank)

> [Versão em Português](README.pt-BR.md)

University project for the **Configuration Management** course: a full-stack PIX instant payment platform featuring a Ruby on Rails 8 API, a native Android app (Jetpack Compose), an administrative backoffice, automated CI/CD, and Prometheus + Grafana observability.

## Project Structure

- [`/backend`](backend): Ruby on Rails 8.1 API, PostgreSQL persistence, Solid Queue jobs, Swagger UI (`/api-docs`), and the Administrative Dashboard (`/admin`).
- [`/mobile`](mobile): Native Android application (**RuBank**) built with Kotlin, Jetpack Compose, Ktor, Biometrics, QR Code generation/scanning, and PDF receipts.
- [`/ops`](ops): Observability stack (Prometheus scrape config, pre-provisioned Grafana dashboard, and traffic simulator script).
- [`/docs`](docs): Architecture, database design, API patterns, and feature specifications.
- [`postman_pix_master_suite.json`](postman_pix_master_suite.json): Postman collection covering the API v1 flows.

## How to Run (Docker)

### 1. Environment Variables
Before starting the project, create a `.env` file in the repository root based on [`.env.example`](.env.example) (`.env` is ignored by Git for security):

```bash
cp .env.example .env
```

Fill in the required local development values in `.env` (including the Grafana and metrics variables required by `docker-compose.yml`):

```env
POSTGRES_USER=postgres
POSTGRES_PASSWORD=postgres
POSTGRES_DB=backend_development
SECRET_KEY_BASE=local_development_secret_key
METRICS_BEARER_TOKEN=local_metrics_token
GRAFANA_ADMIN_USER=admin
GRAFANA_ADMIN_PASSWORD=admin
```

### 2. Start the Stack
Make sure Docker is installed and running. PostgreSQL 15, the Rails API, Prometheus, PostgreSQL Exporter, and Grafana are started with:

```bash
docker compose up --build
```

### 3. Fixing Common Permission Errors (Linux Users)
If you are on Linux and get a `Permission denied` error on `backend/tmp` or `backend/log`, fix ownership/permissions with:

```bash
sudo chmod -R 777 backend/tmp backend/log
```

If you get a permission error on `backend/config/master.key`, run:

```bash
sudo chmod 644 backend/config/master.key
```

### 4. Verify Services
With the containers running, you can access:

- **Health Check:** [http://localhost:3000/up](http://localhost:3000/up)
- **API Docs (Swagger UI):** [http://localhost:3000/api-docs](http://localhost:3000/api-docs) (OpenAPI YAML at `/openapi.yaml`)
- **Administrative Dashboard:** [http://localhost:3000/admin](http://localhost:3000/admin)
- **Prometheus:** [http://127.0.0.1:9090](http://127.0.0.1:9090)
- **Grafana:** [http://127.0.0.1:3001](http://127.0.0.1:3001) (pre-provisioned with the Prometheus datasource and the **PIX — Observabilidade Completa** dashboard under `ops/grafana/`)
- **API Metrics (`/metrics`):** `http://localhost:3000/metrics` (requires `Authorization: Bearer <METRICS_BEARER_TOKEN>`)
- **PostgreSQL Exporter:** `http://127.0.0.1:9187/metrics`

### 5. Seeding the Database (Test Data)
On the first run of `docker compose up --build`, `rails db:prepare` automatically runs migrations and seeds the database. To reload the test seeds later:

```bash
docker compose exec backend bundle exec rails db:seed
```

#### Pre-configured Test Users
| User | Email | Password | Role | Pix Key | Initial Balance |
|---|---|---|---|---|---|
| **Alice Silva** | `alice.test@example.com` | `password123` | `operator` (Full access / Admin) | `alice.test@example.com` | R$ 1,500.00 |
| **Bob Santos** | `bob.test@example.com` | `password123` | `customer` | `bob.test@example.com` | R$ 800.00 |

The seed also populates sample completed, cancelled, refunded, and failed transactions, a pending refund request, and a pending fraud report for demo purposes.

### 6. Administrative Dashboard
Open [http://localhost:3000/admin](http://localhost:3000/admin) and sign in with the test operator (`alice.test@example.com` / `password123`). The dashboard consumes `/api/v1/admin/*` and requires an `operator` account with the `users:admin`, `accounts:admin`, and `reports:read` scopes.

---

## Mobile App (Android)

The Android client lives in [`/mobile`](mobile) and can be opened directly in Android Studio or built via Gradle (JDK 25):

```bash
cd mobile
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

By default, `API_BASE_URL` in [`mobile/app/build.gradle.kts`](mobile/app/build.gradle.kts) points to the hosted API (`https://pix.warley.xyz/api/v1/`). To test against a local Docker backend from an Android Emulator, change it to `http://10.0.2.2:3000/api/v1/`.

---

## API Testing with Postman

We provide a Postman test collection covering the main API v1 flows:

- **File:** [`postman_pix_master_suite.json`](postman_pix_master_suite.json)
- **Coverage:** 29 requests covering health/docs, signup & Bearer token auth, users, accounts, statements, fraud blocking, Pix keys, transfers, refunds, and scheduled transfers.

### How to run in VS Code / Postman
1. Open the **Postman** extension in VS Code or Postman Desktop.
2. Click **Import** and select `postman_pix_master_suite.json` from the repository root.
3. Ensure the `base_url` collection variable points to `http://localhost:3000` (default).
4. Run the collection via **Collection Runner** (or run Login + List Accounts first). Tokens and resource IDs are propagated automatically across requests.

---

## Contributing
Check [`CONTRIBUTING.md`](CONTRIBUTING.md) (or [`CONTRIBUTING.pt-BR.md`](CONTRIBUTING.pt-BR.md)) for our branching, commit, and pull request rules.
