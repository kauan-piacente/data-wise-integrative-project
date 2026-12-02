// URL base da API do backend Java (garante o sufixo /api mesmo se omitido em VITE_API_URL)
const rawApiUrl = (import.meta.env.VITE_API_URL || "http://localhost:8080/api").trim().replace(/\/+$/, "")
export const API_URL = rawApiUrl.endsWith("/api") ? rawApiUrl : `${rawApiUrl}/api`

// Fallback direto ao serviço Python permitido apenas em desenvolvimento local (DEV)
export const ETL_API_URL = import.meta.env.DEV
    ? (import.meta.env.VITE_ETL_API_URL || "http://localhost:8000").replace(/\/+$/, "")
    : ""

// Modo offline restrito a ambiente de desenvolvimento local
export const MODO_SEM_BACKEND = import.meta.env.DEV && import.meta.env.VITE_MODO_SEM_BACKEND === "true"
