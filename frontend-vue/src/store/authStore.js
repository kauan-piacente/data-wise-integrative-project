import { defineStore } from "pinia"
import { API_URL, ETL_API_URL, MODO_SEM_BACKEND } from "../config/env"
import { authService } from "../services/authService"
import { ehErroDeRede, extrairMensagemErro } from "../services/api"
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
                // Formato retornado pelo Spring: { token: "...", tipo: "Bearer", usuario: { ... } }
                const dados = await authService.login(email, senha)
                this.token = dados.token
                this.usuario = dados.usuario ?? { nome: email.split("@")[0], email }
                localStorage.setItem("token", this.token)
                localStorage.setItem("usuario", JSON.stringify(this.usuario))
                return true
            } catch (error) {
                if (ehErroDeRede(error)) {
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
                }

                const status = error.response.status
                const detalhe = extrairMensagemErro(error)
                if (detalhe) {
                    this.erro = detalhe
                } else if (status === 401 || status === 404) {
                    this.erro = "E-mail ou senha incorretos."
                } else if (status === 403) {
                    this.erro = "Seu cadastro aguarda aprovação do administrador."
                } else {
                    this.erro = "Erro ao realizar login. Tente novamente."
                }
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
                await authService.cadastrar(nome, email, senha)
                return true
            } catch (error) {
                if (ehErroDeRede(error)) {
                    if (MODO_SEM_BACKEND) {
                        return true
                    }
                    this.erro = "Não foi possível conectar ao servidor. Tente novamente em instantes."
                    return false
                }

                this.erro = extrairMensagemErro(error) || (error.response.status === 409
                    ? "Este e-mail já está cadastrado."
                    : "Erro ao criar conta. Verifique os dados informados.")
                return false
            } finally {
                this.carregando = false
            }
        },

        // Busca os dados completos do usuário logado (id, perfil, status, criadoEm) em /api/auth/me
        async carregarPerfil() {
            if (!this.token || this.token === "token-local") return { ok: false, expirada: false }
            try {
                const dados = await authService.buscarPerfil()
                this.usuario = { ...this.usuario, ...dados }
                localStorage.setItem("usuario", JSON.stringify(this.usuario))
                return { ok: true, expirada: false }
            } catch (error) {
                if (error?.response?.status === 401) return { ok: false, expirada: true }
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
                const dados = await authService.atualizarPerfil(nomeLimpo, emailLimpo)
                if (dados.token) {
                    this.token = dados.token
                    localStorage.setItem("token", this.token)
                }
                this.usuario = dados.usuario
                    ? { ...this.usuario, ...dados.usuario }
                    : { ...this.usuario, nome: nomeLimpo, email: emailLimpo }
                localStorage.setItem("usuario", JSON.stringify(this.usuario))
                return { ok: true, local: false }
            } catch (error) {
                if (ehErroDeRede(error)) {
                    if (MODO_SEM_BACKEND) {
                        this.usuario = { ...this.usuario, nome: nomeLimpo, email: emailLimpo }
                        localStorage.setItem("usuario", JSON.stringify(this.usuario))
                        return { ok: true, local: true }
                    }
                    return { ok: false, erro: "Não foi possível conectar ao servidor." }
                }

                const status = error.response.status
                const detalhe = extrairMensagemErro(error)
                if (status === 409) {
                    return { ok: false, erro: detalhe || "Este e-mail já está em uso por outra conta." }
                }
                if (status === 401) {
                    return { ok: false, expirada: true, erro: "Sua sessão expirou. Faça login novamente para salvar as alterações." }
                }
                if (status === 400) {
                    return { ok: false, erro: detalhe || "Dados inválidos. Verifique nome e e-mail." }
                }
                return { ok: false, erro: detalhe || "Erro ao atualizar perfil. Tente novamente." }
            }
        },

        // Solicita um código temporário para redefinir a senha (/api/auth/esqueci-senha)
        async solicitarRecuperacao(email) {
            this.carregando = true
            this.erro = ""

            try {
                const dados = await authService.solicitarRecuperacao(email)
                return {
                    ok: true,
                    mensagem: dados.mensagem,
                    codigoTeste: import.meta.env.DEV ? (dados.codigoTeste || null) : null,
                }
            } catch (error) {
                this.erro = ehErroDeRede(error)
                    ? "Não foi possível conectar ao servidor."
                    : extrairMensagemErro(error, "Não foi possível solicitar a recuperação de senha.")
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
                const dados = await authService.redefinirSenha(email, codigo, novaSenha)
                return { ok: true, mensagem: dados.mensagem }
            } catch (error) {
                this.erro = ehErroDeRede(error)
                    ? "Não foi possível conectar ao servidor."
                    : extrairMensagemErro(error, "Código inválido ou expirado.")
                return { ok: false }
            } finally {
                this.carregando = false
            }
        },

        // Lista usuários para aprovação administrativa (GET /api/admin/usuarios)
        async listarUsuarios(status = "") {
            try {
                const dados = await authService.listarUsuarios(status)
                return { ok: true, usuarios: Array.isArray(dados) ? dados : [] }
            } catch (error) {
                if (ehErroDeRede(error)) {
                    return { ok: false, erro: "Não foi possível conectar ao servidor." }
                }
                if (error.response.status === 401) {
                    return { ok: false, expirada: true, erro: "Sua sessão expirou. Faça login novamente." }
                }
                if (error.response.status === 403) {
                    return { ok: false, erro: "Acesso restrito a administradores." }
                }
                return { ok: false, erro: "Não foi possível carregar a lista de usuários." }
            }
        },

        // Altera status de um usuário (APROVADO / BLOQUEADO) via PATCH /api/admin/usuarios/{id}/status
        async alterarStatusUsuario(id, status) {
            try {
                const dados = await authService.alterarStatusUsuario(id, status)
                return { ok: true, usuario: dados }
            } catch (error) {
                if (ehErroDeRede(error)) {
                    return { ok: false, erro: "Não foi possível conectar ao servidor." }
                }
                if (error.response.status === 401) {
                    return { ok: false, expirada: true, erro: "Sua sessão expirou. Faça login novamente." }
                }
                return { ok: false, erro: extrairMensagemErro(error, "Não foi possível alterar o status do usuário.") }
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
