# Guia de Deploy — DataWise (Vercel + Render + Azure PostgreSQL)

Este guia descreve a publicação em produção dos 4 módulos do projeto:

```
[Frontend Vue — Vercel] ──▶ [Backend Java — Render] ──▶ [Analytics Python — Render]
                                      │                            │
                                      └──▶ [PostgreSQL Azure] ◀────┘
```

---

## Pré-requisito: Azure Database for PostgreSQL

1. No portal da Azure, abra o servidor **`data-wize.postgres.database.azure.com`** → menu **Networking (Rede)**.
2. Libere o acesso para que os servidores do Render consigam conectar ao PostgreSQL:
   - Adicione os **Outbound IP Addresses** exibidos na aba *Connect* de cada serviço no Render, **ou** (para ambiente acadêmico/demonstração) libere temporariamente a regra `0.0.0.0` até `255.255.255.255` mantendo `SSL/TLS` obrigatório (`sslmode=require`).
3. Confirme que o banco **`data-wize`** possui todas as tabelas definidas em `database/schema.sql` (incluindo `token_recuperacao_senha`).

---

## Etapa 1: Deploy dos Backends no Render (Python + Java)

Você pode subir ambos automaticamente com o Blueprint `render.yaml`:

1. Acesse [dashboard.render.com](https://dashboard.render.com) → **New** → **Blueprint**.
2. Conecte este repositório GitHub (`data-wise-integrative-project`) na branch `main`.
3. O Render detectará o arquivo `render.yaml` e criará dois serviços:
   - **`datawise-analytics-python`** (healthcheck: `/saude`)
   - **`datawise-backend-java`** (healthcheck: `/api/saude`)
4. Gere duas chaves fortes antes de preencher as variáveis (no PowerShell ou Git Bash):
   ```bash
   # Chave Base64 para JWT_SECRET (mínimo 32 bytes)
   openssl rand -base64 32

   # Chave compartilhada entre Java (ETL_KEY) e Python (ETL_API_KEY)
   openssl rand -hex 32
   ```

### Variáveis do serviço `datawise-analytics-python`
| Variável | Valor |
| :--- | :--- |
| `DB_HOST` | `data-wize.postgres.database.azure.com` |
| `DB_PORT` | `5432` |
| `DB_NAME` | `data-wize` |
| `DB_USER` | *(usuário do Azure PostgreSQL)* |
| `DB_PASSWORD` | *(senha do Azure PostgreSQL)* |
| `DB_SSLMODE` | `require` |
| `ETL_API_KEY` | *(mesma chave gerada para `ETL_KEY` no Java)* |
| `CORS_ORIGINS` | `https://SEU-DOMINIO.vercel.app` *(atualize após a Etapa 2)* |

### Variáveis do serviço `datawise-backend-java`
| Variável | Valor |
| :--- | :--- |
| `DB_URL` | `jdbc:postgresql://data-wize.postgres.database.azure.com:5432/data-wize?sslmode=require` |
| `DB_USER` | *(usuário do Azure PostgreSQL)* |
| `DB_PASSWORD` | *(senha do Azure PostgreSQL)* |
| `JWT_SECRET` | *(chave Base64 gerada com `openssl rand -base64 32`)* |
| `JWT_EXPIRATION_MINUTES` | `60` |
| `EXPOR_CODIGO_RECUPERACAO` | `false` |
| `CORS_ORIGINS` | `https://SEU-DOMINIO.vercel.app` *(atualize após a Etapa 2)* |
| `ADMIN_EMAIL` | *(defina o e-mail do administrador inicial)* |
| `ADMIN_PASSWORD` | *(defina uma senha forte para o admin)* |
| `ETL_URL` | `https://datawise-analytics-python.onrender.com/etl` *(use a URL real do serviço Python)* |
| `ETL_KEY` | *(mesma chave configurada em `ETL_API_KEY` no Python)* |

> **Verificação rápida após o deploy no Render:**
> - Abra `https://<seu-python>.onrender.com/saude` → deve retornar `{"status":"ok"}`.
> - Abra `https://<seu-java>.onrender.com/api/saude` → deve retornar `{"status":"ok"}`.

---

## Etapa 2: Deploy do Frontend na Vercel

1. Acesse [vercel.com](https://vercel.com) → **Add New Project** → importe o repositório `data-wise-integrative-project`.
2. Configure o projeto:
   - **Framework Preset:** `Vite`
   - **Root Directory:** `frontend-vue`
   - **Build Command:** `npm run build`
   - **Output Directory:** `dist`
   *(O arquivo `frontend-vue/vercel.json` já está configurado com rewrite para SPA, evitando erro 404 ao recarregar rotas como `/dashboard` ou `/uploads`.)*
3. Em **Environment Variables**, adicione:

| Variável | Valor |
| :--- | :--- |
| `VITE_API_URL` | `https://<seu-java>.onrender.com/api` *(sem barra no final)* |
| `VITE_MODO_SEM_BACKEND` | `false` |

*(Não defina `VITE_ETL_API_URL` em produção — todas as requisições do navegador passam com segurança pelo backend Java autenticado por JWT.)*

4. Clique em **Deploy**.

---

## Etapa 3: Finalizar CORS e Validar em Produção

1. Copie a URL gerada pela Vercel (ex.: `https://datawise.vercel.app`, sem barra no final).
2. Volte ao painel do Render e atualize `CORS_ORIGINS` em **`datawise-backend-java`** e **`datawise-analytics-python`** com a URL da Vercel.
3. Teste o fluxo completo:
   - Cadastro e login (`/cadastro` → `/login`)
   - Upload da planilha modelo (`/uploads`)
   - Visualização de gráficos e indicadores (`/dashboard`, `/insights`, `/historico`, `/relatorio`)

> **Observação sobre plano Free do Render:** serviços no plano gratuito hibernam após ~15 minutos sem tráfego; a primeira requisição após o repouso pode levar 30 a 50 segundos para acordar o container.
