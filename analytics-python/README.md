# Analytics / ETL em Python (`analytics-python`)

Microsserviço de Ciência de Dados e ETL construído com **FastAPI**, **Pandas** e **SciPy**. Recebe os registros validados pelo backend Java, executa limpeza e padronização, calcula indicadores estatísticos e correlações, gera insights em linguagem natural e persiste tudo em transação única no PostgreSQL.

---

## Arquitetura dos Módulos

```text
analytics-python/
├── api.py                  # API FastAPI (rotas /saude, /etl, /lotes, /testar)
├── main.py                 # Orquestrador processar_lote() e execução via CLI
├── limpeza.py              # Limpeza de textos, aliases de colunas, padronização e validação defensiva
├── analise.py              # Estatísticas descritivas, agrupamentos, série mensal e correlações
├── insights.py             # Geração de frases estratégicas em português a partir dos indicadores
├── banco.py                # Conexão SQLAlchemy, criação automática do schema e persistência transacional
├── config.py               # Leitura do .env / DATABASE_URL / variáveis DB_*
├── testar_conexao.py       # Script rápido de verificação da conexão com o PostgreSQL
├── amostras/
│   ├── clientes.json       # Base de clientes de exemplo para estudo e testes
│   └── clientes_exemplo.csv
├── requirements.txt        # Dependências Python
├── Dockerfile              # Imagem pronta para deploy no Render
└── .env-example            # Modelo de variáveis de ambiente
```

---

## Fluxo do Pipeline ETL

1. **Entrada (`api.py` / `main.py`):** recebe o lote de clientes em JSON (`POST /etl`) ou via arquivo local (`.json`, `.csv`, `.xlsx`).
2. **Registro do lote (`banco.criar_lote`):** insere o lote em `upload_lote` com status `PROCESSANDO`.
3. **Transformação (`limpeza.py`):**
   * Normaliza nomes de colunas (camelCase, snake_case, acentos e aliases).
   * Remove espaços duplicados, padroniza segmentos (`IND.` → `Indústria`, `TI` → `Tecnologia`, etc.), formata nomes de consultores e cidades em formato Título e converte moedas (`R$ 1.850.000,50`) e datas (`dd/mm/aaaa` ou `aaaa-mm-dd`).
   * Executa validação defensiva (campos obrigatórios, nível `A/B/C`, faturamento `> 0`, duplicidade de código).
4. **Análise Estatística (`analise.py`):**
   * Calcula soma, média, mediana, moda, desvio padrão, mínimo, máximo, quartis (`Q1`, `Q3`) e coeficiente de variação.
   * Agrupa por segmento, nível, consultor, cidade, serviço contratado e série mensal contínua.
   * Calcula correlações de **Pearson** e **Spearman** entre quantidade de serviços contratados e faturamento anual.
5. **Insights (`insights.py`):** gera frases objetivas sobre concentração de carteira, assimetria média vs. mediana, peso do nível A, líder comercial, serviço mais contratado, pico mensal e correlação.
6. **Persistência (`banco.gravar_resultado`):** salva `consultor`, `segmento`, `servico`, `cliente`, `contrato` e o JSON completo em `estatistica_lote` dentro de uma única transação, marcando `upload_lote.status = 'PROCESSADO'` (ou `'ERRO'` em caso de falha).

---

## Endpoints da API FastAPI

| Método | Rota | Cabeçalho (quando `ETL_API_KEY` ativa) | Descrição |
| :--- | :--- | :--- | :--- |
| `GET` | `/saude` | — | Healthcheck (`{"status": "ok"}`) |
| `POST` | `/etl` | `X-ETL-Key` | Processa o lote completo e grava no PostgreSQL |
| `GET` | `/lotes` | `X-ETL-Key` | Lista os últimos lotes processados |
| `GET` | `/lotes/ultimo` | `X-ETL-Key` | Retorna o último lote `PROCESSADO` e suas estatísticas |
| `GET` | `/lotes/{lote_id}` | `X-ETL-Key` | Retorna estatísticas de um lote específico |
| `DELETE` | `/lotes/{lote_id}` | `X-ETL-Key` | Remove um lote e registros vinculados (`CASCADE`) |
| `POST` | `/testar` | `X-ETL-Key` | Executa limpeza e análise em memória sem gravar no banco |

---

## Variáveis de Ambiente

Copie `.env-example` para `.env`:

```env
DB_HOST=SEU-SERVIDOR.postgres.database.azure.com
DB_PORT=5432
DB_NAME=data-wize
DB_USER=seu_usuario
DB_PASSWORD=sua_senha
DB_SSLMODE=require

# Opcional: aceita tambem uma string unica DATABASE_URL
# DATABASE_URL=postgresql://usuario:senha@host:5432/data-wize?sslmode=require

ETL_API_KEY=
CORS_ORIGINS=http://localhost:3000,http://localhost:5173
```

---

## Como Rodar Localmente

### 1. Criar o ambiente virtual e instalar dependências

```powershell
cd analytics-python
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
```

### 2. Testar conexão com o banco PostgreSQL

```powershell
.\.venv\Scripts\python.exe testar_conexao.py
```

*(Na primeira conexão, `banco.py` garante automaticamente a existência do banco e das tabelas definidas em `database/schema.sql`.)*

### 3. Iniciar a API HTTP (FastAPI)

```powershell
.\.venv\Scripts\uvicorn.exe api:app --reload --port 8000
```

* Documentação interativa Swagger: `http://localhost:8000/docs`

### 4. Modo CLI (execução direta no terminal para estudo/teste)

```powershell
# Apenas limpa, calcula e exibe o resumo no terminal (sem gravar no banco)
.\.venv\Scripts\python.exe main.py

# Executa com outro arquivo CSV/JSON/XLSX e grava no PostgreSQL
.\.venv\Scripts\python.exe main.py amostras/clientes_exemplo.csv --gravar
```

---

## Deploy com Docker / Render

O [Dockerfile](Dockerfile) (usado com `dockerContext: .` no [../render.yaml](../render.yaml)) empacota o código Python junto com `database/schema.sql` e inicia o Uvicorn respeitando a variável `PORT` do provedor.
