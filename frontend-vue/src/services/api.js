import axios from "axios"
import { API_URL, ETL_API_URL } from "../config/env"

export const api = axios.create({
    baseURL: API_URL,
    timeout: 60000,
    headers: {
        "Content-Type": "application/json",
    },
})

api.interceptors.request.use((config) => {
    if (!config.skipAuth) {
        const token = localStorage.getItem("token")
        if (token && token !== "token-local") {
            config.headers = config.headers || {}
            config.headers.Authorization = `Bearer ${token}`
        }
    }
    return config
})

// Instância opcional para fallback direto ao serviço Python (apenas em DEV)
export const etlApi = axios.create({
    baseURL: ETL_API_URL || undefined,
    timeout: 60000,
    headers: {
        "Content-Type": "application/json",
    },
})

export function ehErroDeRede(error) {
    return !error?.response
}

export function extrairMensagemErro(error, fallback = "") {
    const data = error?.response?.data
    if (data && typeof data === "object") {
        return data.erro || data.mensagem || fallback
    }
    return fallback
}

export default api
