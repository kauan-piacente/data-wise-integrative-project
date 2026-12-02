<script setup>
import { computed, onMounted, ref } from 'vue'
import router from '../router'
import AppHeader from '../components/AppHeader.vue'
import LoadingSkeleton from '../components/LoadingSkeleton.vue'
import SeletorPlanilha from '../components/SeletorPlanilha.vue'
import { useAuthStore } from '../store/authStore'
import { useUploadStore } from '../store/uploadStore.js'

const auth = useAuthStore()
const store = useUploadStore()
const carregando = ref(false)

onMounted(async () => {
  if (!store.estatisticasAtivas) {
    carregando.value = true
    try {
      await store.carregarUltimoLote()
    } finally {
      carregando.value = false
    }
  }
})

function irParaLogin() {
  auth.logout()
  router.push('/login')
}

function normalizarCidade(nome) {
  return String(nome || '').trim().toLowerCase().replace(/\b\w/g, (c) => c.toUpperCase())
}

// Combina os insights estruturados gerados pelo servidor com fallback local de linhas válidas
const insights = computed(() => {
  const lista = []
  const est = store.estatisticasAtivas

  if (est?.insights?.length) {
    const titulosPadrao = [
      'Concentração por segmento',
      'Distribuição de faturamento',
      'Participação da carteira nível A',
      'Liderança comercial por consultor',
      'Serviço de maior adesão',
      'Sazonalidade de contratações',
      'Relação entre serviços e faturamento',
    ]
    est.insights.forEach((item, idx) => {
      if (item && typeof item === 'object' && item.texto) {
        lista.push({
          tipo: item.tipo || 'oportunidade',
          titulo: item.titulo || `Destaque #${idx + 1}`,
          texto: item.texto,
        })
        return
      }
      const frase = String(item || '')
      const isAtencao = frase.toLowerCase().includes('puxam a média') || frase.toLowerCase().includes('negativa')
      lista.push({
        tipo: isAtencao ? 'atencao' : 'oportunidade',
        titulo: titulosPadrao[idx] || `Destaque #${idx + 1}`,
        texto: frase,
      })
    })
  } else if (store.dadosTratados.length) {
    const bloqueadas = new Set(store.erros.filter((e) => e.bloqueante !== false).map((e) => e.linha))
    const clientes = store.dadosTratados.filter((c) => !bloqueadas.has(c.numeroLinha))
    const total = clientes.length

    if (total > 0) {
      const cidades = {}
      clientes.forEach((c) => {
        if (c.cidade) {
          const cid = normalizarCidade(c.cidade)
          cidades[cid] = (cidades[cid] || 0) + 1
        }
      })
      const [cidadeTop, qtdTop] = Object.entries(cidades).sort((a, b) => b[1] - a[1])[0] || []
      if (cidadeTop) {
        lista.push({
          tipo: 'oportunidade',
          titulo: `${cidadeTop} é seu principal mercado`,
          texto: `${qtdTop} ${qtdTop === 1 ? 'cliente' : 'clientes'} (${Math.round((qtdTop / total) * 100)}% da carteira) estão em ${cidadeTop}. Considere ações regionais de fidelização.`,
        })
      }

      const nivelC = clientes.filter((c) => c.nivel_cliente === 'C').length
      if (nivelC / total >= 0.3) {
        lista.push({
          tipo: 'atencao',
          titulo: 'Muitos clientes no nível C',
          texto: `${nivelC} ${nivelC === 1 ? 'cliente' : 'clientes'} (${Math.round((nivelC / total) * 100)}%) estão no nível C. Há espaço para campanhas de upgrade.`,
        })
      }
    }
  }

  if (est?.qualidade) {
    const q = est.qualidade
    const totalPadronizacoes = (q.correcoesSegmento || 0) + (q.correcoesConsultor || 0) + (q.correcoesNivel || 0)
    if (totalPadronizacoes > 0) {
      lista.push({
        tipo: 'atencao',
        titulo: 'Padronização automática dos dados',
        texto: `Ajustamos automaticamente ${q.correcoesSegmento || 0} segmento(s), ${q.correcoesConsultor || 0} nome(s) de consultor e ${q.correcoesNivel || 0} nível(is) para manter seus relatórios consistentes.`,
      })
    }
  }

  if (lista.length > 0) {
    const errosLocais = store.erros.filter((e) => e.bloqueante !== false).length
    const invalidasServidor = est?.qualidade?.linhasInvalidas || 0
    const totalProblemas = errosLocais > 0 ? errosLocais : invalidasServidor

    lista.push(totalProblemas > 0
      ? {
          tipo: 'alerta',
          titulo: 'Qualidade dos dados',
          texto: `Foram encontrados ${totalProblemas} registro(s) com problema na planilha. Consulte o Relatório de Validação para ver os detalhes.`,
          linkRelatorio: true,
        }
      : {
          tipo: 'oportunidade',
          titulo: 'Dados consistentes e validados',
          texto: 'Todos os registros válidos foram analisados e salvos com segurança.',
        })
  }

  return lista
})

const estilos = {
  oportunidade: { badge: 'bg-palette-mid-green/15 text-[#3f5f5a]', dot: 'bg-palette-mid-green', rotulo: 'Oportunidade' },
  atencao: { badge: 'bg-palette-light-yellow text-palette-brown', dot: 'bg-amber-400', rotulo: 'Ponto de atenção' },
  alerta: { badge: 'bg-red-50 text-red-600', dot: 'bg-red-400', rotulo: 'Alerta' },
}
</script>

<template>
  <AppHeader />

  <main class="bg-palette-offwhite min-h-screen px-page py-8 sm:py-10">
    <div class="flex flex-col sm:flex-row sm:items-end justify-between gap-4 mb-6">
      <div class="min-w-0">
        <h1 class="page-title">
          <span class="text-palette-mid-green">Insights</span> Estratégicos
        </h1>
        <p class="page-subtitle">
          Padrões e oportunidades identificados automaticamente a partir da sua carteira de clientes
        </p>
      </div>
      <div class="flex flex-wrap gap-2 shrink-0">
        <RouterLink to="/historico" class="text-sm font-medium text-gray-700 bg-white border border-gray-200 px-4 py-2 rounded-lg hover:bg-gray-50 transition-colors">Histórico</RouterLink>
        <RouterLink to="/dashboard" class="text-sm font-semibold text-white bg-palette-mid-green px-4 py-2 rounded-lg hover:bg-[#6ba88a] transition-colors">Ver Dashboard →</RouterLink>
      </div>
    </div>

    <div v-if="store.sessaoExpirada"
      class="mb-5 flex flex-col sm:flex-row sm:items-center justify-between gap-3 px-4 py-3 rounded-xl bg-amber-50 border border-amber-200 text-amber-900 text-xs sm:text-sm">
      <span>Sua sessão expirou. Faça login novamente para atualizar seus insights.</span>
      <button type="button" @click="irParaLogin"
        class="self-start sm:self-auto bg-amber-600 text-white font-semibold px-4 py-1.5 rounded-lg hover:bg-amber-700 transition-colors cursor-pointer shrink-0">
        Fazer login novamente
      </button>
    </div>

    <LoadingSkeleton v-if="carregando" variant="insights" />

    <template v-else-if="store.temDados || insights.length">
      <SeletorPlanilha />

      <div v-if="!insights.length" class="card p-8 sm:p-12 text-center">
        <p class="text-lg font-semibold text-palette-chumbo mb-2">Ainda não há insights disponíveis</p>
        <p class="text-sm font-light text-gray-500 mb-6">Importe uma planilha de clientes para gerarmos análises sobre a sua carteira.</p>
        <RouterLink to="/uploads"
          class="inline-block bg-palette-mid-green text-white font-semibold px-8 py-3 rounded-lg hover:bg-[#6ba88a] transition-colors">
          Importar planilha
        </RouterLink>
      </div>

      <section v-else class="grid grid-cols-1 md:grid-cols-2 gap-4"
        :class="{ 'opacity-60 pointer-events-none transition-opacity duration-200': store.trocandoPlanilha }">
        <article v-for="(insight, idx) in insights" :key="idx"
          class="card p-6 hover:border-palette-mid-green/50 transition-colors">
          <span class="inline-flex items-center gap-1.5 text-xs font-semibold px-2.5 py-1 rounded-full mb-3" :class="(estilos[insight.tipo] || estilos.oportunidade).badge">
            <span class="w-1.5 h-1.5 rounded-full" :class="(estilos[insight.tipo] || estilos.oportunidade).dot"></span>
            {{ (estilos[insight.tipo] || estilos.oportunidade).rotulo }}
          </span>
          <h2 class="section-title mb-2">{{ insight.titulo }}</h2>
          <p class="text-sm font-light text-gray-600 leading-relaxed">{{ insight.texto }}</p>
          <RouterLink v-if="insight.linkRelatorio" to="/relatorio"
            class="inline-block mt-3 text-xs font-semibold text-[#3f5f5a] hover:underline">
            Abrir Relatório de Validação →
          </RouterLink>
        </article>
      </section>
    </template>

    <div v-else class="card p-8 sm:p-12 text-center">
      <p class="text-lg font-semibold text-palette-chumbo mb-2">Ainda não há insights disponíveis</p>
      <p class="text-sm font-light text-gray-500 mb-6">Importe uma planilha de clientes para gerarmos análises sobre a sua carteira.</p>
      <RouterLink to="/uploads"
        class="inline-block bg-palette-mid-green text-white font-semibold px-8 py-3 rounded-lg hover:bg-[#6ba88a] transition-colors">
        Importar planilha
      </RouterLink>
    </div>
  </main>
</template>
