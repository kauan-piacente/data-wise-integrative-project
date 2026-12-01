# DataWise — Plataforma de Análise e Inteligência de Carteira de Clientes

O **DataWise** é uma aplicação full-stack de ingestão, validação, limpeza, análise estatística e geração automática de insights a partir de planilhas de clientes (`.xlsx`, `.xls` e `.csv`).

---

## Arquitetura e Fluxo do Projeto

O sistema é dividido em **4 módulos integrados**:

```mermaid
flowchart LR
    U["Usuário (Navegador)"] --> FE["Frontend Vue 3\n(frontend-vue :3000)"]
    FE -- "HTTP + JWT Bearer\n(/api/auth, /api/uploads)" --> BE["Backend Java / Spring Boot\n(backend-java :8080)"]
    BE -- "HTTP + X-ETL-Key\n(POST /etl)" --> PY["Analytics / ETL Python\n(analytics-python :8000)"]
    BE -- "JPA / JDBC" --> DB[("PostgreSQL\n(database / Azure)")]
    PY -- "SQLAlchemy / psycopg" --> DB
```

### Fluxo ponta a ponta

1. **Autenticação:** o usuário cria uma conta (`/cadastro`), realiza login (`/login`) ou recupera a senha (`/esqueci-senha`) via **Backend Java**, recebendo um token **JWT**.
2. **Upload e pré-validação:** em `/uploads`, o **Frontend Vue** lê a planilha no navegador com SheetJS (`xlsx`), normaliza cabeçalhos, aponta erros/avisos e separa as linhas válidas.
3. **Revalidação e orquestração:** o frontend envia as linhas válidas para `POST /api/uploads/validadas` no **Backend Java**, que aplica novamente todas as regras de negócio no servidor e encaminha o lote para `POST /etl` no **Analytics Python**.
4. **ETL e Ciência de Dados:** o **Analytics Python** cria o lote em `upload_lote`, limpa e padroniza os textos (`limpeza.py`), calcula estatísticas descritivas e correlações (`analise.py`), gera frases estratégicas em português (`insights.py`) e persiste clientes, contratos e o JSON consolidado no **PostgreSQL** (`banco.py`).
5. **Visualização:** o **Frontend Vue** exibe os gráficos, KPIs, rankings, insights estratégicos, relatório de qualidade e histórico completo de planilhas importadas (`/dashboard`, `/insights`, `/relatorio` e `/historico`).

---

## Estrutura de Pastas

| Pasta / Arquivo | Descrição | Documentação |
| :--- | :--- | :--- |
| **`frontend-vue/`** | Interface web em Vue 3, Vite, Tailwind CSS v4, Pinia e Chart.js | [frontend-vue/README.md](frontend-vue/README.md) |
| **`backend-java/`** | API REST em Java 21 + Spring Boot (Auth JWT, validação e lotes) | [backend-java/README.md](backend-java/README.md) |
| **`analytics-python/`** | Microsserviço FastAPI de ETL, estatística (Pandas/SciPy) e insights | [analytics-python/README.md](analytics-python/README.md) |
| **`database/`** | Script DDL PostgreSQL compartilhado entre Java e Python | [database/README.md](database/README.md) |
| **`render.yaml`** | Blueprint de deploy dos serviços Java e Python no Render | [DEPLOY.md](DEPLOY.md) |
| **`DEPLOY.md`** | Guia passo a passo de publicação (Vercel + Render + Azure) | [DEPLOY.md](DEPLOY.md) |
| **`CONTEXTO_PROJETO.md`** | Referência técnica e funcional detalhada do projeto | [CONTEXTO_PROJETO.md](CONTEXTO_PROJETO.md) |

---

## Pré-requisitos para Rodar Localmente

* **PostgreSQL** (local ou Azure Database for PostgreSQL)
* **Python 3.11+** (testado com Python 3.13)
* **Java 21 (JDK 21)**
* **Node.js 20+** e **npm**

---

## Configuração dos Arquivos de Ambiente

Antes da primeira execução, copie os arquivos de exemplo e preencha suas credenciais (arquivos `.env` nunca são enviados ao Git):

1. **`analytics-python/.env`** — copie de `analytics-python/.env-example` e configure `DB_HOST`, `DB_NAME`, `DB_USER`, `DB_PASSWORD` e `DB_SSLMODE`.
2. **`backend-java/.env`** — copie de `backend-java/.env.example` e configure `DB_URL`, `DB_USER`, `DB_PASSWORD`, `JWT_SECRET` (Base64 de 32+ bytes), `ADMIN_EMAIL` e `ADMIN_PASSWORD`.
3. **`frontend-vue/.env`** — copie de `frontend-vue/.env.example` (`VITE_API_URL=http://localhost:8080/api`, `VITE_MODO_SEM_BACKEND=false`).

> **Dica para gerar chaves seguras (PowerShell / terminal):**
> ```bash
> python -c "import secrets, base64; print('ETL_KEY =', secrets.token_hex(32)); print('JWT_SECRET =', base64.b64encode(secrets.token_bytes(32)).decode())"
> ```

---

## Como Rodar o Projeto Completo (3 Terminais)

Inicie os serviços nesta ordem para que o banco, a API de análise, o backend e o frontend conversem entre si:

### Terminal 1 — Analytics / ETL Python (porta `8000`)

```powershell
cd analytics-python
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
.\.venv\Scripts\python.exe testar_conexao.py
.\.venv\Scripts\uvicorn.exe api:app --reload --port 8000
```

* Healthcheck: `http://localhost:8000/saude`
* Swagger/OpenAPI: `http://localhost:8000/docs`

*(No Linux/macOS, use `.venv/bin/python` e `.venv/bin/uvicorn`.)*

### Terminal 2 — Backend Java / Spring Boot (porta `8080`)

```powershell
cd backend-java
.\mvnw.cmd spring-boot:run
```

* Healthcheck: `http://localhost:8080/api/saude`
* Administrador inicial criado automaticamente na primeira subida usando `ADMIN_EMAIL` e `ADMIN_PASSWORD` configurados no `backend-java/.env`.

*(No Linux/macOS, use `./mvnw spring-boot:run`.)*

### Terminal 3 — Frontend Vue 3 (porta `3000`)

```powershell
cd frontend-vue
npm install
npm run dev
```

* Aplicação web: `http://localhost:3000`
* Planilha pronta para teste: clique em **"Baixar planilha modelo (.csv)"** na tela `/uploads` ou use `analytics-python/amostras/clientes_exemplo.csv`.

---

## Deploy em Produção

O projeto está preparado para publicação em **Vercel** (`frontend-vue`) + **Render** (`backend-java` e `analytics-python` via `render.yaml` e Dockerfiles) + **Azure PostgreSQL**. Consulte o passo a passo completo em [DEPLOY.md](DEPLOY.md).
