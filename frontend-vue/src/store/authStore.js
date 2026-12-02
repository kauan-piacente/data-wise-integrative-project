import { defineStore } from "pinia"
import { API_URL, ETL_API_URL, MODO_SEM_BACKEND } from "../config/env"
import { useUploadStore } from "./uploadStore"

export { API_URL, ETL_API_URL, MODO_SEM_BACKEND }

function lerUsuarioSalvo() {
    try {
        return JSON.parse(localStorage.getItem("usuario") || "null")
    } catch {
        localStorage.removeItem("usuario")
        return null
    }
}

function tokenExpirado(token) {
    if (!token) return true
    if (token === "token-local") return !MODO_SEM_BACKEND
    const partes = String(token).split(".")
    if (partes.length !== 3) return false
    try {
        const base64 = partes[1].replace(/-/g, "+").replace(/_/g, "/")
        const payload = JSON.parse(atob(base64))
        return typeof payload.exp === "number" && payload.exp * 1000 <= Date.now()
    } catch {
        return false
    }
}

export const useAuthStore = defineStore("auth", {
    state: () => ({
        token: localStorage.getItem("token") || null,
        usuario: lerUsuarioSalvo(),
        carregando: false,
        erro: "",
    }),

    getters: {
        estaAutenticado: (state) => !!state.token && !tokenExpirado(state.token),
        isAdmin: (state) => state.usuario?.perfil === "ADMIN",
    },

    actions: {
        // Envia as credenciais para o backend Java (/api/auth/login) e salva o token JWT
        async login(email, senha) {
            this.carregando = true
            this.erro = ""

            try {
                const resposta = await fetch(`${API_URL}/auth/login`, {
                    method: "POST",
                    headers: { "Content-Type": "application/json" },
                    body: JSON.stringify({ email, senha }),
                })

                if (!resposta.ok) {
                    let detalhe = ""
                    try {
                        const errJson = await resposta.json()
                        detalhe = errJson.mensagem || errJson.erro || ""
                    } catch {
                        // ignora erro de parse
                    }
                    if (detalhe) {
                        this.erro = detalhe
                    } else if (resposta.status === 401 || resposta.status === 404) {
                        this.erro = "E-mail ou senha incorretos."
                    } else if (resposta.status === 403) {
                        this.erro = "Seu cadastro aguarda aprovação do administrador."
                    } else {
                        this.erro = "Erro ao realizar login. Tente novamente."
                    }
                    return false
                }

                // Formato retornado pelo Spring: { token: "...", tipo: "Bearer", usuario: { ... } }
                const dados = await resposta.json()
                this.token = dados.token
                this.usuario = dados.usuario ?? { nome: email.split("@")[0], email }
                localStorage.setItem("token", this.token)
                localStorage.setItem("usuario", JSON.stringify(this.usuario))
                return true
            } catch {
                // Se o backend Java estiver desligado e MODO_SEM_BACKEND estiver ativo em DEV, permite login local
                if (MODO_SEM_BACKEND) {
                    this.token = "token-local"
                    this.usuario = { nome: email.split("@")[0], email, perfil: "USER" }
                    localStorage.setItem("token", this.token)
                    localStorage.setItem("usuario", JSON.stringify(this.usuario))
                    return true
                }
                this.erro = "Não foi possível conectar ao servidor. Tente novamente em instantes."
                return false
            } finally {
                this.carregando = false
            }
        },

        // Cria uma nova conta no backend Java (/api/auth/cadastro)
        async cadastrar(nome, email, senha) {
            this.carregando = true
            this.erro = ""

            try {
                const resposta = await fetch(`${API_URL}/auth/cadastro`, {
                    method: "POST",
                    headers: { "Content-Type": "application/json" },
                    body: JSON.stringify({ nome, email, senha }),
                })

                if (!resposta.ok) {
                    let detalhe = ""
                    try {
                        const errJson = await resposta.json()
                        detalhe = errJson.erro || errJson.mensagem || ""
                    } catch {
                        // ignora erro de parse
                    }
                    this.erro = detalhe || (resposta.status === 409
                        ? "Este e-mail já está cadastrado."
                        : "Erro ao criar conta. Verifique os dados informados.")
                    return false
                }
                return true
            } catch {
                if (MODO_SEM_BACKEND) {
                    return true
                }
                this.erro = "Não foi possível conectar ao servidor. Tente novamente em instantes."
                return false
            } finally {
                this.carregando = false
            }
        },

        // Busca os dados completos do usuário logado (id, perfil, status, criadoEm) em /api/auth/me
        async carregarPerfil() {
            if (!this.token || this.token === "token-local") return { ok: false, expirada: false }
            try {
                const resposta = await fetch(`${API_URL}/auth/me`, { headers: { Authorization: `Bearer ${this.token}` } })
                if (resposta.status === 401) return { ok: false, expirada: true }
                if (!resposta.ok) return { ok: false, expirada: false }
                const dados = await resposta.json()
                this.usuario = { ...this.usuario, ...dados }
                localStorage.setItem("usuario", JSON.stringify(this.usuario))
                return { ok: true, expirada: false }
            } catch {
                return { ok: false, expirada: false }
            }
        },

        // Atualiza nome e e-mail no backend Java (PUT /api/auth/me) e renova o token JWT quando retornado
        async atualizarPerfil(nome, email) {
            const nomeLimpo = String(nome ?? "").trim()
            const emailLimpo = String(email ?? "").trim().toLowerCase()

            if (!this.token || this.token === "token-local") {
                if (MODO_SEM_BACKEND) {
                    this.usuario = { ...this.usuario, nome: nomeLimpo, email: emailLimpo }
                    localStorage.setItem("usuario", JSON.stringify(this.usuario))
                    return { ok: true, local: true }
                }
                return { ok: false, erro: "Sessão não autenticada. Faça login novamente." }
            }

            try {
                const resposta = await fetch(`${API_URL}/auth/me`, {
                    method: "PUT",
                    headers: {
                        "Content-Type": "application/json",
                        Authorization: `Bearer ${this.token}`,
                    },
                    body: JSON.stringify({ nome: nomeLimpo, email: emailLimpo }),
                })

                if (!resposta.ok) {
                    let detalhe = ""
                    try {
                        const errJson = await resposta.json()
                        detalhe = errJson.erro || errJson.mensagem || ""
                    } catch {
                        // ignora erro de parse
                    }
                    if (resposta.status === 409) {
                        return { ok: false, erro: detalhe || "Este e-mail já está em uso por outra conta." }
                    }
                    if (resposta.status === 401) {
                        return { ok: false, expirada: true, erro: "Sua sessão expirou. Faça login novamente para salvar as alterações." }
                    }
                    if (resposta.status === 400) {
                        return { ok: false, erro: detalhe || "Dados inválidos. Verifique nome e e-mail." }
                    }
                    return { ok: false, erro: detalhe || "Erro ao atualizar perfil. Tente novamente." }
                }

                const dados = await resposta.json()
                if (dados.token) {
                    this.token = dados.token
                    localStorage.setItem("token", this.token)
                }
                this.usuario = dados.usuario
                    ? { ...this.usuario, ...dados.usuario }
                    : { ...this.usuario, nome: nomeLimpo, email: emailLimpo }
                localStorage.setItem("usuario", JSON.stringify(this.usuario))
                return { ok: true, local: false }
            } catch {
                if (MODO_SEM_BACKEND) {
                    this.usuario = { ...this.usuario, nome: nomeLimpo, email: emailLimpo }
                    localStorage.setItem("usuario", JSON.stringify(this.usuario))
                    return { ok: true, local: true }
                }
                return { ok: false, erro: "Não foi possível conectar ao servidor." }
            }
        },

        // Solicita um código temporário para redefinir a senha (/api/auth/esqueci-senha)
        async solicitarRecuperacao(email) {
            this.carregando = true
            this.erro = ""

            try {
                const resposta = await fetch(`${API_URL}/auth/esqueci-senha`, {
                    method: "POST",
                    headers: { "Content-Type": "application/json" },
                    body: JSON.stringify({ email }),
                })

                const dados = await resposta.json().catch(() => ({}))
                if (!resposta.ok) {
                    this.erro = dados.erro || dados.mensagem || "Não foi possível solicitar a recuperação de senha."
                    return { ok: false }
                }
                return {
                    ok: true,
                    mensagem: dados.mensagem,
                    codigoTeste: import.meta.env.DEV ? (dados.codigoTeste || null) : null,
                }
            } catch {
                this.erro = "Não foi possível conectar ao servidor."
                return { ok: false }
            } finally {
                this.carregando = false
            }
        },

        // Valida o código e define a nova senha (/api/auth/redefinir-senha)
        async redefinirSenha(email, codigo, novaSenha) {
            this.carregando = true
            this.erro = ""

            try {
                const resposta = await fetch(`${API_URL}/auth/redefinir-senha`, {
                    method: "POST",
                    headers: { "Content-Type": "application/json" },
                    body: JSON.stringify({ email, codigo, novaSenha }),
                })

                const dados = await resposta.json().catch(() => ({}))
                if (!resposta.ok) {
                    this.erro = dados.erro || dados.mensagem || "Código inválido ou expirado."
                    return { ok: false }
                }
                return { ok: true, mensagem: dados.mensagem }
            } catch {
                this.erro = "Não foi possível conectar ao servidor."
                return { ok: false }
            } finally {
                this.carregando = false
            }
        },

        // Lista usuários para aprovação administrativa (GET /api/admin/usuarios)
        async listarUsuarios(status = "") {
            const query = status ? `?status=${encodeURIComponent(status)}` : ""
            try {
                const resposta = await fetch(`${API_URL}/admin/usuarios${query}`, {
                    headers: { Authorization: `Bearer ${this.token}` },
                })
                if (resposta.status === 401) {
                    return { ok: false, expirada: true, erro: "Sua sessão expirou. Faça login novamente." }
                }
                if (resposta.status === 403) {
                    return { ok: false, erro: "Acesso restrito a administradores." }
                }
                if (!resposta.ok) {
                    return { ok: false, erro: "Não foi possível carregar a lista de usuários." }
                }
                const dados = await resposta.json()
                return { ok: true, usuarios: Array.isArray(dados) ? dados : [] }
            } catch {
                return { ok: false, erro: "Não foi possível conectar ao servidor." }
            }
        },

        // Altera status de um usuário (APROVADO / BLOQUEADO) via PATCH /api/admin/usuarios/{id}/status
        async alterarStatusUsuario(id, status) {
            try {
                const resposta = await fetch(`${API_URL}/admin/usuarios/${id}/status`, {
                    method: "PATCH",
                    headers: {
                        "Content-Type": "application/json",
                        Authorization: `Bearer ${this.token}`,
                    },
                    body: JSON.stringify({ status }),
                })
                const dados = await resposta.json().catch(() => ({}))
                if (resposta.status === 401) {
                    return { ok: false, expirada: true, erro: "Sua sessão expirou. Faça login novamente." }
                }
                if (!resposta.ok) {
                    return { ok: false, erro: dados.mensagem || dados.erro || "Não foi possível alterar o status do usuário." }
                }
                return { ok: true, usuario: dados }
            } catch {
                return { ok: false, erro: "Não foi possível conectar ao servidor." }
            }
        },

        logout() {
            this.token = null
            this.usuario = null
            this.erro = ""
            localStorage.removeItem("token")
            localStorage.removeItem("usuario")
            useUploadStore().resetarEstado()
        },
    },
})
