# PIX Backend API

> [Versão em Português](README.pt-BR.md)

Ruby on Rails 8.1 API for the PIX (RuBank) instant payment platform.

## Stack

- **Ruby:** `3.3.14` (see [`.ruby-version`](.ruby-version))
- **Framework:** Ruby on Rails 8.1 (API-only + static Admin Dashboard & Swagger UI)
- **Database:** PostgreSQL 15
- **Background Jobs:** Solid Queue (`config/recurring.yml` for scheduled transfers)
- **Observability:** Prometheus metrics endpoint (`/metrics`)

## Running Locally

The recommended setup is via Docker Compose from the repository root (`docker compose up --build`). See the root [`README.md`](../README.md) for environment variable configuration and test credentials.

To run commands inside the backend container:

```bash
docker compose exec backend bin/rails db:prepare
docker compose exec backend bin/rails db:seed
```

## Tests & Quality Checks

The same checks executed in GitHub Actions (`.github/workflows/ci.yml`) can be run inside `backend/`:

```bash
bin/rubocop
bin/bundler-audit
bin/brakeman --quiet --no-pager --exit-on-warn --exit-on-error --except EOLRuby
bin/rails test
```

## API Documentation & Admin Panel

With the server running:

- **Swagger UI:** `GET /api-docs`
- **OpenAPI Spec:** `GET /openapi.yaml` (versioned in [`docs/openapi.yaml`](docs/openapi.yaml))
- **Admin Dashboard:** `GET /admin`
- **Health Check:** `GET /up`

## Security & Deployment

See [`docs/security-deployment.md`](docs/security-deployment.md) and [`docs/security-manual-smoke-tests.md`](docs/security-manual-smoke-tests.md) for authentication, TLS, webhook signing, and deployment guidelines.
