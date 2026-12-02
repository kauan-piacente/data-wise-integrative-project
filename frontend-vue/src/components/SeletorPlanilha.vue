<script setup>
import { computed, onMounted, ref } from 'vue'
import { useUploadStore, formatarDataHora } from '../store/uploadStore.js'

const store = useUploadStore()
const erroTroca = ref('')

onMounted(() => {
  if (!store.lotesCarregando) {
    store.carregarLotes()
  }
})

const origemLocal = computed(() => store.estatisticasAtivas?.origem === 'local')

const opcoes = computed(() => {
  const lista = store.lotesProcessados.map((lote) => ({
    value: String(lote.id),
    label: `${lote.arquivoNome} · ${formatarDataHora(lote.enviadoEm)} (${lote.linhasValidas} ${lote.linhasValidas === 1 ? 'cliente' : 'clientes'})`,
  }))

  if (origemLocal.value) {
    lista.unshift({
      value: '__local__',
      label: `${store.nomeArquivo || 'Planilha'} · Visualização temporária`,
    })
  } else if (store.loteId != null && !store.lotesProcessados.some((l) => l.id === store.loteId)) {
    lista.unshift({
      value: String(store.loteId),
      label: `${store.nomeArquivo || 'Planilha'}${store.dataUpload ? ' · ' + formatarDataHora(store.dataUpload) : ''}`,
    })
  }

  return lista
})

const valorAtual = computed(() => {
  if (origemLocal.value) return '__local__'
  return store.loteId != null ? String(store.loteId) : ''
})

async function aoTrocar(event) {
  const valor = event.target.value
  erroTroca.value = ''

  if (!valor || valor === '__local__' || Number(valor) === store.loteId) {
    return
  }

  const ok = await store.abrirLote(Number(valor))
  if (!ok) {
    erroTroca.value = 'Não foi possível carregar a planilha selecionada. Tente novamente.'
    event.target.value = valorAtual.value
  }
}
</script>

<template>
  <div class="flex flex-col sm:flex-row sm:items-center gap-3 px-4 py-3 rounded-xl border mb-6"
    :class="origemLocal ? 'bg-palette-light-yellow/50 border-palette-mid-yellow text-palette-brown' : 'bg-white border-gray-200/80 text-gray-600'">

    <template v-if="store.lotesProcessados.length > 0">
      <div class="flex flex-col sm:flex-row sm:items-center gap-2 flex-1 min-w-0">
        <label for="seletor-planilha" class="text-xs font-semibold uppercase tracking-wide text-gray-500 shrink-0">
          Planilha:
        </label>
        <select
          id="seletor-planilha"
          :value="valorAtual"
          :disabled="store.trocandoPlanilha"
          @change="aoTrocar"
          class="w-full sm:w-auto sm:min-w-[260px] sm:max-w-[460px] flex-1 h-9 px-3 rounded-lg bg-palette-offwhite border border-gray-200 text-sm font-medium text-palette-chumbo outline-none focus:ring-2 focus:ring-palette-mid-green/50 focus:border-palette-mid-green disabled:opacity-60 disabled:cursor-wait transition truncate"
        >
          <option v-for="op in opcoes" :key="op.value" :value="op.value">
            {{ op.label }}
          </option>
        </select>
      </div>

      <div class="flex items-center gap-2 sm:ml-auto shrink-0">
        <span v-if="store.trocandoPlanilha"
          class="inline-flex items-center gap-1.5 text-xs font-medium px-2.5 py-0.5 rounded-full bg-gray-100 text-gray-600">
          <span class="w-3 h-3 border-2 border-gray-300 border-t-palette-mid-green rounded-full animate-spin"></span>
          Carregando planilha...
        </span>
        <span v-else
          class="inline-flex items-center gap-1.5 text-xs font-medium px-2.5 py-0.5 rounded-full"
          :class="origemLocal ? 'bg-amber-100 text-amber-800' : 'bg-palette-mid-green/15 text-[#3f5f5a]'">
          <span class="w-1.5 h-1.5 rounded-full" :class="origemLocal ? 'bg-amber-500' : 'bg-palette-mid-green'"></span>
          {{ origemLocal ? 'Visualização temporária (não salva na nuvem)' : 'Dados sincronizados' }}
        </span>
      </div>
    </template>

    <template v-else>
      <div class="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs sm:text-sm flex-1 min-w-0">
        <span class="font-medium text-palette-chumbo truncate max-w-full">{{ store.nomeArquivo || 'Planilha' }}</span>
        <span v-if="store.dataUpload" class="text-gray-300">·</span>
        <span v-if="store.dataUpload" class="font-light text-gray-500">{{ formatarDataHora(store.dataUpload) }}</span>
      </div>
      <span class="sm:ml-auto inline-flex items-center gap-1.5 text-xs font-medium px-2.5 py-0.5 rounded-full shrink-0"
        :class="origemLocal ? 'bg-amber-100 text-amber-800' : 'bg-palette-mid-green/15 text-[#3f5f5a]'">
        <span class="w-1.5 h-1.5 rounded-full" :class="origemLocal ? 'bg-amber-500' : 'bg-palette-mid-green'"></span>
        {{ origemLocal ? 'Visualização temporária (não salva na nuvem)' : 'Dados sincronizados' }}
      </span>
    </template>
  </div>

  <p v-if="erroTroca" class="text-xs sm:text-sm text-red-600 bg-red-50 border border-red-200 rounded-lg px-3 py-2 -mt-3 mb-5">
    {{ erroTroca }}
  </p>
</template>
