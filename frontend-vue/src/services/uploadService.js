import { api, etlApi } from "./api"

export const uploadService = {
    async listarLotes() {
        const { data } = await api.get("/uploads/lotes")
        return data
    },

    async removerLote(id) {
        await api.delete(`/uploads/${id}`)
        return true
    },

    async buscarLote(id) {
        const { data } = await api.get(`/uploads/${id}`)
        return data
    },

    async enviarPlanilhaValidada(payload) {
        const { data } = await api.post("/uploads/validadas", payload)
        return data
    },

    async buscarUltimoLote() {
        const { data } = await api.get("/uploads/ultimo")
        return data
    },

    async listarLotesEtl() {
        const { data } = await etlApi.get("/lotes")
        return data
    },

    async removerLoteEtl(id) {
        await etlApi.delete(`/lotes/${id}`)
        return true
    },

    async buscarLoteEtl(id) {
        const { data } = await etlApi.get(`/lotes/${id}`)
        return data
    },

    async enviarPlanilhaEtl(payload) {
        const { data } = await etlApi.post("/etl", payload)
        return data
    },

    async buscarUltimoLoteEtl() {
        const { data } = await etlApi.get("/lotes/ultimo")
        return data
    },
}

export default uploadService
