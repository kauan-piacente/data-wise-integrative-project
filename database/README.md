# Banco de Dados (`database`)

Contém a definição da estrutura relacional em **PostgreSQL** (`schema.sql`), compartilhada entre o **Backend Java (Spring Boot)** e o **Serviço de Analytics / ETL (Python)**.

---

## Modelo de Dados

```mermaid
erDiagram
    usuarios ||--o{ token_recuperacao_senha : "gera"
    upload_lote ||--o{ cliente : "contem"
    upload_lote ||--|| estatistica_lote : "consolida"
    consultor ||--o{ cliente : "atende"
    segmento ||--o{ cliente : "classifica"
    cliente ||--o{ contrato : "possui"
    servico ||--o{ contrato : "contratado_em"
```

### Tabelas definidas em [`schema.sql`](schema.sql)

| Tabela | Responsável pela escrita | Finalidade |
| :--- | :--- | :--- |
| **`usuarios`** | Backend Java | Contas de acesso, senha com hash BCrypt, perfil (`USER`/`ADMIN`) e status (`APROVADO`/`PENDENTE`/`BLOQUEADO`) |
| **`token_recuperacao_senha`** | Backend Java | Códigos temporários de 6 dígitos (hash BCrypt) para redefinição de senha (`ON DELETE CASCADE`) |
| **`upload_lote`** | Analytics Python | Registro de cada planilha importada (nome, data UTC, status, contagens e resumo) |
| **`consultor`** | Analytics Python | Lista padronizada e única (`UNIQUE(nome)`) de consultores comerciais |
| **`segmento`** | Analytics Python | Lista padronizada e única (`UNIQUE(nome)`) de segmentos empresariais |
| **`servico`** | Analytics Python | Catálogo padronizado e único (`UNIQUE(nome)`) de serviços contratados |
| **`cliente`** | Analytics Python | Clientes tratados vinculados ao `lote_id`, com `UNIQUE(lote_id, codigo_cti)` e `ON DELETE CASCADE` |
| **`contrato`** | Analytics Python | Relação cliente × serviço contratado com data de contratação (`ON DELETE CASCADE`) |
| **`estatistica_lote`** | Analytics Python | JSON consolidado com KPIs, agrupamentos, correlações, qualidade e insights do lote (`ON DELETE CASCADE`) |

### Integridade e Índices

* **Exclusão em cascata (`ON DELETE CASCADE`):** ao remover um lote em `upload_lote`, o PostgreSQL remove automaticamente todos os registros ligados em `cliente`, `contrato` e `estatistica_lote`.
* **Índices criados:** `idx_cliente_lote`, `idx_contrato_cliente` e `idx_upload_lote_enviado_em` para acelerar consultas de histórico e dashboards.

---

## Como Aplicar o `schema.sql`

Você pode criar/atualizar as tabelas de três formas (o script é idempotente com `CREATE TABLE IF NOT EXISTS`):

### Opção 1 — Automática via Python (recomendada)
Ao rodar qualquer script do `analytics-python` (`testar_conexao.py` ou `uvicorn api:app`), a função `garantir_schema()` em `analytics-python/banco.py` executa `database/schema.sql` automaticamente.

```powershell
cd analytics-python
.\.venv\Scripts\python.exe testar_conexao.py
```

### Opção 2 — Via `psql` (linha de comando)
```bash
psql "postgresql://USUARIO:SENHA@SEU-SERVIDOR.postgres.database.azure.com:5432/data-wize?sslmode=require" -f database/schema.sql
```

### Opção 3 — Via DBeaver
1. Conecte-se ao servidor PostgreSQL especificando **Database:** `data-wize`.
2. Na aba **PostgreSQL** da conexão, marque **Show all databases** (*Mostrar todos os bancos de dados*) para enxergar `data-wize` além do banco padrão `postgres`.
3. Abra o arquivo `database/schema.sql` no SQL Editor apontado para o banco `data-wize` e execute (`Alt + X`).
