import api from "./api"

export const authService = {
    async login(email, senha) {
        const { data } = await api.post("/auth/login", { email, senha }, { skipAuth: true })
        return data
    },

    async cadastrar(nome, email, senha) {
        const { data } = await api.post("/auth/cadastro", { nome, email, senha }, { skipAuth: true })
        return data
    },

    async buscarPerfil() {
        const { data } = await api.get("/auth/me")
        return data
    },

    async atualizarPerfil(nome, email) {
        const { data } = await api.put("/auth/me", { nome, email })
        return data
    },

    async solicitarRecuperacao(email) {
        const { data } = await api.post("/auth/esqueci-senha", { email }, { skipAuth: true })
        return data
    },

    async redefinirSenha(email, codigo, novaSenha) {
        const { data } = await api.post("/auth/redefinir-senha", { email, codigo, novaSenha }, { skipAuth: true })
        return data
    },

    async listarUsuarios(status = "") {
        const { data } = await api.get("/admin/usuarios", {
            params: status ? { status } : undefined,
        })
        return data
    },

    async alterarStatusUsuario(id, status) {
        const { data } = await api.patch(`/admin/usuarios/${id}/status`, { status })
        return data
    },
}

export default authService
