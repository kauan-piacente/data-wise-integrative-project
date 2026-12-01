# Backend Java (`backend-java`)

API REST construída com **Java 21** e **Spring Boot**, atuando como gateway autenticado do **DataWise**: gerencia contas de usuários, autenticação via JWT, recuperação de senha, revalidação das planilhas enviadas pelo frontend, integração HTTP com o serviço Python de ETL e consulta/remoção de lotes no PostgreSQL.

---

## Stack Utilizada

* **Java 21 (JDK 21)**
* **Spring Boot 4** (Web MVC, Security, Validation, Data JPA, JDBC)
* **JWT (`jjwt`)** com assinatura HMAC-SHA256
* **BCrypt** para hash de senhas e códigos de recuperação
* **PostgreSQL Driver** + **HikariCP**

---

## Estrutura de Pacotes (`src/main/java/com/senai/backend_java/`)

* **`config/`** — `SecurityConfig` (CORS e regras de autorização), `AppProperties`, `AdminInicial` (cria o admin padrão na primeira subida) e `ApiException`.
* **`controllers/`**:
  * `AuthController` (`/api/auth/*`, `/api/saude`, `/api/public`, `/api/privado`)
  * `UploadController` (`/api/uploads/*`)
  * `ClienteValidacaoController` (`/api/clientes/validar`)
  * `UsuarioAdminController` (`/api/admin/usuarios/*`)
  * `ErroHandler` (tratamento global padronizado de exceções em JSON)
* **`services/`**:
  * `AuthService` — cadastro, login, edição de perfil e recuperação/redefinição de senha com código temporário de 6 dígitos (validade de 15 min)
  * `UploadService` — revalidação de planilhas, encaminhamento ao ETL Python e consultas/exclusão em `upload_lote` e `estatistica_lote`
  * `ClienteValidacaoService`, `Colunas`, `Padronizacao` — regras de validação de campos, duplicidade, datas, valores numéricos e segmentos
  * `PythonEtlService` — cliente HTTP que envia lotes para `POST /etl` com cabeçalho `X-ETL-Key`
  * `UsuarioService`, `ClienteService`, `ConsultorService`
* **`models/` & `repositories/`** — entidades JPA alinhadas ao `database/schema.sql` (`Usuario`, `TokenRecuperacaoSenha`, `Cliente`, `Consultor`, `Segmento`, `Servico`, `Contrato`, `Insight`, `Telemetria`).
* **`security/`** — `JwtService` e `JwtAuthenticationFilter`.

---

## Principais Endpoints

| Método | Rota | Acesso | Descrição |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/saude` | Público | Healthcheck do serviço (`{"status":"ok"}`) |
| `POST` | `/api/auth/cadastro` | Público | Cria uma nova conta de usuário |
| `POST` | `/api/auth/login` | Público | Autentica e retorna `{ token, tipo, usuario }` |
| `POST` | `/api/auth/esqueci-senha` | Público | Gera código temporário de 6 dígitos (15 min) |
| `POST` | `/api/auth/redefinir-senha` | Público | Valida código e redefine a senha |
| `GET` | `/api/auth/me` | JWT | Retorna dados do usuário autenticado |
| `PUT` | `/api/auth/me` | JWT | Atualiza nome/e-mail e renova o JWT |
| `POST` | `/api/uploads/validadas` | JWT | Revalida linhas e envia ao serviço Python (`/etl`) |
| `GET` | `/api/uploads/lotes` | JWT | Lista os 20 lotes mais recentes |
| `GET` | `/api/uploads/ultimo` | JWT | Retorna o último lote `PROCESSADO` e suas estatísticas |
| `GET` | `/api/uploads/{id}` | JWT | Retorna um lote específico com suas estatísticas |
| `DELETE` | `/api/uploads/{id}` | JWT | Remove um lote e seus registros vinculados (`CASCADE`) |
| `POST` | `/api/clientes/validar` | JWT | Valida e padroniza uma lista tipada de clientes |
| `GET` | `/api/admin/usuarios` | `ADMIN` | Lista usuários (com filtro opcional por `status`) |
| `PATCH` | `/api/admin/usuarios/{id}/status` | `ADMIN` | Altera status (`PENDENTE`, `APROVADO`, `BLOQUEADO`) |

---

## Variáveis de Ambiente

Copie `.env.example` para `.env` na pasta `backend-java/` (o arquivo `src/main/resources/application.properties` importa `.env` automaticamente via `optional:file:.env[.properties]`):

```env
DB_URL=jdbc:postgresql://SEU-SERVIDOR.postgres.database.azure.com:5432/data-wize?sslmode=require
DB_USER=seu_usuario
DB_PASSWORD=sua_senha

JWT_SECRET=QGNjUmZVallYbjJyNXU4eC9BP0QoRytLYlBkU2dWa1k=
JWT_EXPIRATION_MINUTES=60
EXPOR_CODIGO_RECUPERACAO=false

CORS_ORIGINS=http://localhost:3000,http://localhost:5173

ADMIN_EMAIL=seu-admin@dominio.com
ADMIN_PASSWORD=defina-uma-senha-forte

ETL_URL=http://localhost:8000/etl
ETL_KEY=
```

> **Importante:** `JWT_SECRET` precisa ser uma string **Base64 válida com pelo menos 32 bytes** (gere com `openssl rand -base64 32`).

---

## Como Rodar Localmente

### Com Maven Wrapper (Windows)
```powershell
cd backend-java
.\mvnw.cmd spring-boot:run
```

### Com Maven Wrapper (Linux / macOS)
```bash
cd backend-java
chmod +x mvnw
./mvnw spring-boot:run
```

### Gerar o JAR de produção
```powershell
.\mvnw.cmd clean package -DskipTests
```

---

## Deploy com Docker / Render

O arquivo [Dockerfile](Dockerfile) realiza build multi-stage (JDK 21 → JRE 21 Alpine) e respeita automaticamente a variável `PORT` injetada pelo Render. Veja a configuração completa em [../render.yaml](../render.yaml) e [../DEPLOY.md](../DEPLOY.md).
