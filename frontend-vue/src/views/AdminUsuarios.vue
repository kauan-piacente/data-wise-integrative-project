<script setup>
import { computed, onMounted, ref } from 'vue'
import router from '../router'
import AppHeader from '../components/AppHeader.vue'
import ConfirmModal from '../components/ConfirmModal.vue'
import LoadingSkeleton from '../components/LoadingSkeleton.vue'
import { useAuthStore } from '../store/authStore'
import { formatarDataHora } from '../store/uploadStore.js'

const auth = useAuthStore()
const usuarios = ref([])
const carregando = ref(true)
const erro = ref('')
const sessaoExpirada = ref(false)
const busca = ref('')
const filtroStatus = ref('TODOS')
const processandoId = ref(null)
const modalConfirmacao = ref(null)

async function carregar() {
  carregando.value = true
  erro.value = ''
  sessaoExpirada.value = false
  try {
    const res = await auth.listarUsuarios()
    if (!res.ok) {
      erro.value = res.erro || 'Não foi possível carregar os usuários.'
      sessaoExpirada.value = Boolean(res.expirada)
      return
    }
    usuarios.value = res.usuarios
  } finally {
    carregando.value = false
  }
}

onMounted(carregar)

const STATUS = {
  PENDENTE: { rotulo: 'Aguardando aprovação', classe: 'bg-amber-50 text-amber-800 border-amber-200' },
  APROVADO: { rotulo: 'Ativo', classe: 'bg-green-50 text-green-700 border-green-200' },
  BLOQUEADO: { rotulo: 'Bloqueado', classe: 'bg-red-50 text-red-600 border-red-200' },
}

const resumo = computed(() => ({
  total: usuarios.value.length,
  pendentes: usuarios.value.filter((u) => u.status === 'PENDENTE').length,
  aprovados: usuarios.value.filter((u) => u.status === 'APROVADO').length,
  bloqueados: usuarios.value.filter((u) => u.status === 'BLOQUEADO').length,
}))

const usuariosFiltrados = computed(() => {
  const termo = busca.value.trim().toLowerCase()
  return usuarios.value.filter((u) => {
    const bateStatus = filtroStatus.value === 'TODOS' || u.status === filtroStatus.value
    const bateTexto = !termo || (u.nome || '').toLowerCase().includes(termo) || (u.email || '').toLowerCase().includes(termo)
    return bateStatus && bateTexto
  })
})

async function alterarStatus(usuario, novoStatus) {
  erro.value = ''
  processandoId.value = usuario.id
  try {
    const res = await auth.alterarStatusUsuario(usuario.id, novoStatus)
    if (!res.ok) {
      erro.value = res.erro
      sessaoExpirada.value = Boolean(res.expirada)
      return
    }
    const idx = usuarios.value.findIndex((u) => u.id === usuario.id)
    if (idx !== -1) usuarios.value[idx] = res.usuario
  } finally {
    processandoId.value = null
  }
}

function pedirBloqueio(usuario) {
  modalConfirmacao.value = {
    usuario,
    titulo: 'Bloquear acesso',
    mensagem: `Tem certeza de que deseja bloquear o acesso de "${usuario.nome}" (${usuario.email})? A sessão ativa será encerrada imediatamente.`,
    textoConfirmar: 'Bloquear',
  }
}

async function confirmarBloqueio() {
  const alvo = modalConfirmacao.value?.usuario
  if (!alvo) return
  await alterarStatus(alvo, 'BLOQUEADO')
  modalConfirmacao.value = null
}

function irParaLogin() {
  auth.logout()
  router.push('/login')
}
</script>

<template>
  <AppHeader />

  <main class="bg-palette-offwhite min-h-screen px-page py-8 sm:py-10">
    <div class="flex flex-col sm:flex-row sm:items-end justify-between gap-4 mb-6">
      <div>
        <h1 class="page-title">Gestão de <span class="text-palette-mid-green">Usuários</span></h1>
        <p class="page-subtitle">Aprove novos cadastros e gerencie o acesso à plataforma</p>
      </div>
      <button type="button" @click="carregar" :disabled="carregando"
        class="self-start sm:self-auto text-sm font-medium text-gray-700 bg-white border border-gray-200 px-4 py-2 rounded-lg hover:bg-gray-50 transition-colors cursor-pointer disabled:opacity-50">
        Atualizar lista
      </button>
    </div>

    <div v-if="sessaoExpirada"
      class="mb-5 flex flex-col sm:flex-row sm:items-center justify-between gap-3 px-4 py-3 rounded-xl bg-red-50 border border-red-200 text-red-700 text-xs sm:text-sm">
      <span>Sua sessão expirou. Faça login novamente para gerenciar usuários.</span>
      <button type="button" @click="irParaLogin"
        class="self-start sm:self-auto font-semibold text-white bg-red-600 hover:bg-red-700 px-4 py-1.5 rounded-lg transition-colors cursor-pointer shrink-0">
        Fazer login novamente
      </button>
    </div>

    <LoadingSkeleton v-if="carregando" variant="historico" />

    <template v-else>
      <!-- Cards de resumo -->
      <section class="grid grid-cols-2 lg:grid-cols-4 gap-4 mb-6">
        <div class="card p-4 sm:p-5">
          <p class="text-xs font-medium text-gray-500">Total de usuários</p>
          <p class="text-2xl font-extrabold text-palette-chumbo mt-1">{{ resumo.total.toLocaleString('pt-BR') }}</p>
        </div>
        <div class="card p-4 sm:p-5">
          <p class="text-xs font-medium text-amber-700">Aguardando aprovação</p>
          <p class="text-2xl font-extrabold text-amber-600 mt-1">{{ resumo.pendentes.toLocaleString('pt-BR') }}</p>
        </div>
        <div class="card p-4 sm:p-5">
          <p class="text-xs font-medium text-[#3f5f5a]">Ativos</p>
          <p class="text-2xl font-extrabold text-palette-mid-green mt-1">{{ resumo.aprovados.toLocaleString('pt-BR') }}</p>
        </div>
        <div class="card p-4 sm:p-5">
          <p class="text-xs font-medium text-red-600">Bloqueados</p>
          <p class="text-2xl font-extrabold text-red-500 mt-1">{{ resumo.bloqueados.toLocaleString('pt-BR') }}</p>
        </div>
      </section>

      <!-- Filtros -->
      <div class="flex flex-col sm:flex-row gap-3 mb-5">
        <div class="flex-1">
          <label for="busca-usuarios" class="sr-only">Buscar usuário por nome ou e-mail</label>
          <input id="busca-usuarios" v-model="busca" type="search" placeholder="Buscar por nome ou e-mail..."
            class="w-full h-10 px-4 rounded-lg bg-white text-sm border border-gray-200 outline-none focus:ring-2 focus:ring-palette-mid-green/50 focus:border-palette-mid-green transition" />
        </div>
        <div class="flex flex-wrap gap-1.5 bg-white border border-gray-200/80 p-1 rounded-lg">
          <button v-for="op in [
              { id: 'TODOS', label: `Todos (${resumo.total})` },
              { id: 'PENDENTE', label: `Pendentes (${resumo.pendentes})` },
              { id: 'APROVADO', label: `Ativos (${resumo.aprovados})` },
              { id: 'BLOQUEADO', label: `Bloqueados (${resumo.bloqueados})` },
            ]" :key="op.id" type="button" @click="filtroStatus = op.id"
            class="px-3 py-1.5 rounded-md text-xs font-semibold transition-colors cursor-pointer"
            :class="filtroStatus === op.id ? 'bg-palette-mid-green text-white' : 'text-gray-600 hover:bg-gray-100'">
            {{ op.label }}
          </button>
        </div>
      </div>

      <p v-if="erro && !sessaoExpirada" role="alert"
        class="mb-4 text-sm text-red-600 bg-red-50 p-3 rounded-lg border border-red-200">{{ erro }}</p>

      <div v-if="!usuariosFiltrados.length" class="card p-10 text-center text-sm font-light text-gray-500">
        Nenhum usuário encontrado com os filtros atuais.
      </div>

      <!-- Tabela desktop -->
      <div v-else class="hidden md:block card overflow-x-auto">
        <table class="w-full text-left text-sm">
          <thead class="text-xs uppercase text-gray-500 border-b border-gray-200">
            <tr>
              <th class="py-3.5 px-5">Nome</th>
              <th class="py-3.5 px-4">E-mail</th>
              <th class="py-3.5 px-4">Perfil</th>
              <th class="py-3.5 px-4">Status</th>
              <th class="py-3.5 px-4">Cadastro</th>
              <th class="py-3.5 px-5 text-right">Ações</th>
            </tr>
          </thead>
          <tbody class="divide-y divide-gray-100">
            <tr v-for="u in usuariosFiltrados" :key="u.id" class="hover:bg-palette-offwhite/60">
              <td class="py-3.5 px-5 font-semibold text-palette-chumbo">{{ u.nome }}</td>
              <td class="py-3.5 px-4 text-gray-600">{{ u.email }}</td>
              <td class="py-3.5 px-4 text-xs font-semibold text-[#3f5f5a]">{{ u.perfil === 'ADMIN' ? 'Administrador' : 'Usuário' }}</td>
              <td class="py-3.5 px-4">
                <span class="text-xs font-medium px-2.5 py-0.5 rounded-full border" :class="STATUS[u.status]?.classe">
                  {{ STATUS[u.status]?.rotulo || u.status }}
                </span>
              </td>
              <td class="py-3.5 px-4 text-xs font-light text-gray-500">{{ formatarDataHora(u.criadoEm) }}</td>
              <td class="py-3.5 px-5 text-right">
                <span v-if="u.id === auth.usuario?.id" class="text-xs font-light text-gray-400">Sua conta</span>
                <div v-else class="inline-flex items-center gap-2">
                  <button v-if="u.status !== 'APROVADO'" type="button" :disabled="processandoId === u.id"
                    @click="alterarStatus(u, 'APROVADO')"
                    class="px-3 py-1.5 rounded-lg text-xs font-semibold bg-palette-mid-green text-white hover:bg-[#6ba88a] transition-colors disabled:opacity-50 cursor-pointer">
                    {{ u.status === 'PENDENTE' ? 'Aprovar' : 'Reativar' }}
                  </button>
                  <button v-if="u.status !== 'BLOQUEADO'" type="button" :disabled="processandoId === u.id"
                    @click="pedirBloqueio(u)"
                    class="px-3 py-1.5 rounded-lg text-xs font-semibold text-red-600 bg-red-50 border border-red-200 hover:bg-red-100 transition-colors disabled:opacity-50 cursor-pointer">
                    Bloquear
                  </button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <!-- Cards mobile -->
      <ul v-if="usuariosFiltrados.length" class="md:hidden space-y-3">
        <li v-for="u in usuariosFiltrados" :key="u.id" class="card p-4 space-y-3">
          <div class="flex items-start justify-between gap-2">
            <div class="min-w-0">
              <p class="font-semibold text-palette-chumbo truncate">{{ u.nome }}</p>
              <p class="text-xs text-gray-500 truncate">{{ u.email }}</p>
            </div>
            <span class="shrink-0 text-xs font-medium px-2.5 py-0.5 rounded-full border" :class="STATUS[u.status]?.classe">
              {{ STATUS[u.status]?.rotulo || u.status }}
            </span>
          </div>
          <div class="flex items-center justify-between text-xs text-gray-500 pt-2 border-t border-gray-100">
            <span>{{ u.perfil === 'ADMIN' ? 'Administrador' : 'Usuário' }} · {{ formatarDataHora(u.criadoEm) }}</span>
          </div>
          <div v-if="u.id !== auth.usuario?.id" class="flex gap-2">
            <button v-if="u.status !== 'APROVADO'" type="button" :disabled="processandoId === u.id"
              @click="alterarStatus(u, 'APROVADO')"
              class="flex-1 py-2 rounded-lg text-xs font-semibold bg-palette-mid-green text-white hover:bg-[#6ba88a] transition-colors disabled:opacity-50 cursor-pointer">
              {{ u.status === 'PENDENTE' ? 'Aprovar' : 'Reativar' }}
            </button>
            <button v-if="u.status !== 'BLOQUEADO'" type="button" :disabled="processandoId === u.id"
              @click="pedirBloqueio(u)"
              class="flex-1 py-2 rounded-lg text-xs font-semibold text-red-600 bg-red-50 border border-red-200 hover:bg-red-100 transition-colors disabled:opacity-50 cursor-pointer">
              Bloquear
            </button>
          </div>
        </li>
      </ul>
    </template>
  </main>

  <ConfirmModal
    :aberto="!!modalConfirmacao"
    :titulo="modalConfirmacao?.titulo || ''"
    :mensagem="modalConfirmacao?.mensagem || ''"
    :texto-confirmar="modalConfirmacao?.textoConfirmar || 'Confirmar'"
    variante="danger"
    :carregando="!!processandoId"
    @confirmar="confirmarBloqueio"
    @cancelar="modalConfirmacao = null"
  />
</template>
