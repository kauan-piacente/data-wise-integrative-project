# Frontend Vue 3 (`frontend-vue`)

Interface web do **DataWise**, responsável pela experiência pública, autenticação de usuários, importação e validação prévia de planilhas no navegador e visualização interativa dos dashboards, gráficos, relatórios e insights estratégicos.

---

## Stack Utilizada

* **Vue 3** (`<script setup>`) + **Vite**
* **Tailwind CSS v4**
* **Pinia** (gerenciamento de estado de autenticação e uploads)
* **Vue Router** (`createWebHistory` com guarda de autenticação)
* **Axios** (cliente HTTP centralizado com interceptors de autenticação)
* **SheetJS (`xlsx`)** (leitura local de arquivos `.xlsx`, `.xls` e `.csv`)
* **Chart.js** (gráficos responsivos via `BaseChart.vue`)

---

## Estrutura da Pasta

```text
frontend-vue/
├── public/
│   └── planilha-modelo-clientes.csv   # Planilha de exemplo pronta para download
├── src/
│   ├── components/
│   │   ├── AppHeader.vue              # Barra superior da área logada com confirmação de saída
│   │   ├── BaseChart.vue              # Wrapper reutilizável do Chart.js
│   │   ├── ConfirmModal.vue           # Modal acessível para ações destrutivas/importantes
│   │   ├── Footer.vue                 # Rodapé institucional
│   │   ├── Header.vue                 # Cabeçalho das páginas públicas
│   │   └── LoadingSkeleton.vue        # Skeletons de carregamento por tela
│   ├── config/
│   │   └── env.js                     # URLs da API e flags de ambiente
│   ├── router/
│   │   └── index.js                   # Definição de rotas públicas/protegidas e guardas
│   ├── services/
│   │   ├── api.js                     # Instâncias Axios, interceptor JWT e helpers de erro
│   │   ├── authService.js             # Chamadas HTTP de autenticação, perfil e administração
│   │   └── uploadService.js           # Chamadas HTTP de uploads e lotes (Java + fallback ETL)
│   ├── store/
│   │   ├── authStore.js               # Login, cadastro, perfil, recuperação de senha e JWT
│   │   └── uploadStore.js             # Leitura de planilhas, validação, envio ao backend e histórico
│   └── views/
│       ├── Home.vue                   # Página inicial (/)
│       ├── Functionality.vue          # Funcionalidades (/functionality)
│       ├── Contact.vue                # Contato (/contact)
│       ├── Login.vue                  # Autenticação (/login)
│       ├── Cadastro.vue               # Criação de conta (/cadastro)
│       ├── EsqueciSenha.vue           # Recuperação e redefinição de senha (/esqueci-senha)
│       ├── Dashboard.vue              # KPIs e gráficos da carteira (/dashboard)
│       ├── Upload.vue                 # Importação de planilhas (/uploads)
│       ├── Relatorio.vue              # Relatório de validação e padronizações (/relatorio)
│       ├── Insights.vue               # Insights estratégicos gerados (/insights)
│       ├── Historico.vue              # Histórico de lotes processados (/historico)
│       └── Perfil.vue                 # Edição dos dados da conta (/perfil)
├── vercel.json                        # Rewrite de SPA para rotas do Vue Router na Vercel
├── vite.config.js                     # Configuração do Vite (porta padrão 3000)
└── .env.example                       # Modelo de variáveis de ambiente
```

---

## Fluxo de Funcionamento no Frontend

1. **Autenticação (`authStore.js`):**
   * Envia credenciais para `POST /api/auth/login` ou `POST /api/auth/cadastro` no backend Java.
   * Salva o token JWT e os dados do usuário no `localStorage`, enviando `Authorization: Bearer <token>` nas rotas autenticadas.
   * Por segurança, `MODO_SEM_BACKEND` é `false` por padrão em produção (só ativa se `VITE_MODO_SEM_BACKEND=true`).
2. **Importação e Validação (`uploadStore.js`):**
   * Ao selecionar um arquivo `.xlsx`, `.xls` ou `.csv` em `/uploads`, o navegador lê a primeira aba com `xlsx`, normaliza os cabeçalhos (aceitando acentos, maiúsculas e aliases) e valida linha a linha.
   * As linhas válidas são enviadas para `POST /api/uploads/validadas` no backend Java, que aciona o ETL em Python e retorna o `loteId` e o objeto completo de `estatisticas`.
   * Em desenvolvimento local (quando `VITE_ETL_API_URL` está definida), há fallback automático para o serviço Python ou cálculo local em memória.
3. **Visualização:**
   * Ao abrir `/dashboard`, `/insights`, `/relatorio` ou `/historico`, a store carrega automaticamente o último lote salvo no servidor (`GET /api/uploads/ultimo` e `GET /api/uploads/lotes`), permitindo alternar entre planilhas anteriores ou excluir lotes (`DELETE /api/uploads/{id}`).

---

## Variáveis de Ambiente

Copie `.env.example` para `.env`:

```env
VITE_MODO_SEM_BACKEND=false
VITE_API_URL=http://localhost:8080/api
VITE_ETL_API_URL=http://localhost:8000
```

> Em produção na **Vercel**, configure apenas `VITE_API_URL` (URL do backend Java no Render terminando em `/api`) e `VITE_MODO_SEM_BACKEND=false`. Deixe `VITE_ETL_API_URL` vazio para que todas as requisições passem pelo backend Java.

---

## Como Rodar Localmente

```powershell
cd frontend-vue
npm install
npm run dev
```

A aplicação abrirá em **`http://localhost:3000`**.

### Build de produção e pré-visualização

```powershell
npm run build
npm run preview
```

---

## Deploy na Vercel

* **Root Directory:** `frontend-vue`
* **Framework Preset:** `Vite`
* **Build Command:** `npm run build`
* **Output Directory:** `dist`
* O arquivo [vercel.json](vercel.json) redireciona todas as rotas para `/index.html`, garantindo que recarregar `/dashboard`, `/uploads` ou qualquer rota interna não retorne erro 404.
