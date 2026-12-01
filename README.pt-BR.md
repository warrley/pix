# Projeto PIX (RuBank)

> [English version](README.md)

Projeto universitário para a disciplina de **Gestão de Configuração (GC)**: plataforma completa de pagamentos instantâneos PIX composta por API em Ruby on Rails 8, aplicativo Android nativo (Jetpack Compose), painel administrativo, pipelines de CI/CD e observabilidade com Prometheus + Grafana.

## Estrutura do Projeto

- [`/backend`](backend): API em Ruby on Rails 8.1, PostgreSQL, jobs com Solid Queue, documentação Swagger UI (`/api-docs`) e Painel Administrativo (`/admin`).
- [`/mobile`](mobile): Aplicativo Android nativo (**RuBank**) em Kotlin, Jetpack Compose, Ktor, biometria, geração/leitura de QR Code Pix e comprovantes em PDF.
- [`/ops`](ops): Stack de observabilidade (configuração do Prometheus, dashboard pré-provisionado do Grafana e script simulador de tráfego).
- [`/docs`](docs): Documentação de arquitetura, modelagem de banco, padrões da API e especificações de funcionalidades.
- [`postman_pix_master_suite.json`](postman_pix_master_suite.json): Coleção do Postman cobrindo os fluxos da API v1.

## Como Executar (Docker)

### 1. Variáveis de Ambiente
Antes de executar o projeto, crie um arquivo `.env` na raiz do repositório a partir do [`.env.example`](.env.example) (o `.env` é ignorado pelo Git por segurança):

```bash
cp .env.example .env
```

Preencha as variáveis locais obrigatórias no `.env` (incluindo as variáveis do Grafana e de métricas exigidas pelo `docker-compose.yml`):

```env
POSTGRES_USER=postgres
POSTGRES_PASSWORD=postgres
POSTGRES_DB=backend_development
SECRET_KEY_BASE=local_development_secret_key
METRICS_BEARER_TOKEN=local_metrics_token
GRAFANA_ADMIN_USER=admin
GRAFANA_ADMIN_PASSWORD=admin
```

### 2. Iniciar os Serviços
Certifique-se de ter o Docker instalado e em execução. O PostgreSQL 15, a API Rails, o Prometheus, o PostgreSQL Exporter e o Grafana sobem juntos com:

```bash
docker compose up --build
```

### 3. Corrigindo Erros Comuns de Permissão (Usuários Linux)
Se estiver no Linux e receber erro de `Permission denied` nas pastas `backend/tmp` ou `backend/log`, ajuste as permissões com:

```bash
sudo chmod -R 777 backend/tmp backend/log
```

Se receber erro de permissão em `backend/config/master.key`, execute:

```bash
sudo chmod 644 backend/config/master.key
```

### 4. Verificar os Serviços
Com os contêineres em execução, acesse:

- **Health Check:** [http://localhost:3000/up](http://localhost:3000/up)
- **Documentação da API (Swagger UI):** [http://localhost:3000/api-docs](http://localhost:3000/api-docs) (contrato OpenAPI em `/openapi.yaml`)
- **Painel Administrativo:** [http://localhost:3000/admin](http://localhost:3000/admin)
- **Prometheus:** [http://127.0.0.1:9090](http://127.0.0.1:9090)
- **Grafana:** [http://127.0.0.1:3001](http://127.0.0.1:3001) (já pré-provisionado com o datasource Prometheus e o dashboard **PIX — Observabilidade Completa** em `ops/grafana/`)
- **Métricas da API (`/metrics`):** `http://localhost:3000/metrics` (protegido via header `Authorization: Bearer <METRICS_BEARER_TOKEN>`)
- **PostgreSQL Exporter:** `http://127.0.0.1:9187/metrics`

### 5. Alimentando o Banco de Dados (Seeds de Teste)
Na primeira execução do `docker compose up --build`, o comando `rails db:prepare` roda as migrações e popula o banco automaticamente. Para recarregar os seeds posteriormente:

```bash
docker compose exec backend bundle exec rails db:seed
```

#### Usuários Pré-configurados
| Usuário | E-mail | Senha | Papel (Role) | Chave Pix | Saldo Inicial |
|---|---|---|---|---|---|
| **Alice Silva** | `alice.test@example.com` | `password123` | `operator` (Acesso total / Admin) | `alice.test@example.com` | R$ 1.500,00 |
| **Bob Santos** | `bob.test@example.com` | `password123` | `customer` | `bob.test@example.com` | R$ 800,00 |

O seed também cria movimentações concluídas, canceladas, estornadas e com falha nos últimos sete dias, além de um pedido de estorno e uma denúncia de fraude pendentes para demonstração.

### 6. Painel Administrativo
Acesse [http://localhost:3000/admin](http://localhost:3000/admin) e entre com a conta operadora (`alice.test@example.com` / `password123`). O painel utiliza os endpoints protegidos `/api/v1/admin/*` e exige papel `operator` com os escopos `users:admin`, `accounts:admin` e `reports:read`.

---

## Aplicativo Mobile (Android)

O aplicativo Android está em [`/mobile`](mobile) e pode ser aberto no Android Studio ou compilado via Gradle (JDK 25):

```bash
cd mobile
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

Por padrão, `API_BASE_URL` em [`mobile/app/build.gradle.kts`](mobile/app/build.gradle.kts) aponta para a API publicada (`https://pix.warley.xyz/api/v1/`). Para testar contra o backend local no Docker usando o emulador Android, altere para `http://10.0.2.2:3000/api/v1/`.

---

## Testes de API com o Postman

Disponibilizamos uma coleção do Postman cobrindo os principais fluxos da API v1:

- **Arquivo:** [`postman_pix_master_suite.json`](postman_pix_master_suite.json)
- **Cobertura:** 29 requisições cobrindo health/docs, cadastro e autenticação Bearer, usuários, contas, extratos, bloqueio antifraude, chaves Pix, transferências, estornos e agendamentos.

### Como executar no VS Code / Postman
1. Abra a extensão do **Postman** no VS Code ou o aplicativo desktop do Postman.
2. Clique em **Import** e selecione `postman_pix_master_suite.json` na raiz do repositório.
3. Certifique-se de que a variável da coleção `base_url` esteja apontando para `http://localhost:3000` (padrão).
4. Execute a coleção via **Collection Runner** (ou execute Login + Listar Contas primeiro). Os tokens e IDs são propagados automaticamente entre as requisições.

---

## Contribuindo
Consulte [`CONTRIBUTING.pt-BR.md`](CONTRIBUTING.pt-BR.md) (ou [`CONTRIBUTING.md`](CONTRIBUTING.md)) para conhecer as regras de branches, commits e pull requests da equipe.
