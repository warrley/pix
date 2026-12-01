# PIX Backend API

> [English version](README.md)

API em Ruby on Rails 8.1 para a plataforma de pagamentos instantâneos PIX (RuBank).

## Stack

- **Ruby:** `3.3.14` (veja [`.ruby-version`](.ruby-version))
- **Framework:** Ruby on Rails 8.1 (API-only + Painel Administrativo e Swagger UI estáticos)
- **Banco de Dados:** PostgreSQL 15
- **Jobs em Background:** Solid Queue (`config/recurring.yml` para transferências agendadas)
- **Observabilidade:** Endpoint de métricas Prometheus (`/metrics`)

## Executando Localmente

A forma recomendada é via Docker Compose a partir da raiz do repositório (`docker compose up --build`). Consulte o [`README.pt-BR.md`](../README.pt-BR.md) da raiz para configuração das variáveis de ambiente e credenciais de teste.

Para rodar comandos dentro do container do backend:

```bash
docker compose exec backend bin/rails db:prepare
docker compose exec backend bin/rails db:seed
```

## Testes e Verificações de Qualidade

As mesmas checagens executadas no GitHub Actions (`.github/workflows/ci.yml`) podem ser rodadas em `backend/`:

```bash
bin/rubocop
bin/bundler-audit
bin/brakeman --quiet --no-pager --exit-on-warn --exit-on-error --except EOLRuby
bin/rails test
```

## Documentação da API e Painel Administrativo

Com a aplicação em execução:

- **Swagger UI:** `GET /api-docs`
- **Especificação OpenAPI:** `GET /openapi.yaml` (contrato versionado em [`docs/openapi.yaml`](docs/openapi.yaml))
- **Painel Administrativo:** `GET /admin`
- **Health Check:** `GET /up`

## Segurança e Deploy

Consulte [`docs/security-deployment.md`](docs/security-deployment.md) e [`docs/security-manual-smoke-tests.md`](docs/security-manual-smoke-tests.md) para diretrizes de autenticação, TLS, assinatura de webhooks e deploy.
