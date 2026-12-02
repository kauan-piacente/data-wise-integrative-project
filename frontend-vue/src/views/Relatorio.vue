<script setup>
import { computed, onMounted, ref } from "vue";
import AppHeader from "../components/AppHeader.vue";
import LoadingSkeleton from "../components/LoadingSkeleton.vue";
import SeletorPlanilha from "../components/SeletorPlanilha.vue";
import { useUploadStore } from "../store/uploadStore.js";

const upload = useUploadStore();
const carregando = ref(false);

onMounted(async () => {
    if (!upload.estatisticasAtivas) {
        carregando.value = true;
        try {
            await upload.carregarUltimoLote();
        } finally {
            carregando.value = false;
        }
    }
});

const qualidadeEtl = computed(() => upload.estatisticasAtivas?.qualidade || null);
const rejeitadasServidor = computed(() => qualidadeEtl.value?.rejeitadasEtl || []);
</script>

<template>
    <AppHeader />

    <main class="bg-palette-offwhite min-h-screen px-page py-8 sm:py-10">
        <div class="flex flex-col sm:flex-row sm:justify-between sm:items-end gap-4 mb-6">
            <div>
                <h1 class="page-title">Relatório de <span class="text-palette-mid-green">Validação</span></h1>
                <p class="page-subtitle">
                    Arquivo: <strong class="font-medium text-palette-chumbo">{{ upload.nomeArquivo || 'Nenhum' }}</strong>
                    <span v-if="upload.dataUploadFormatada"> · {{ upload.dataUploadFormatada }}</span>
                </p>
            </div>
            <RouterLink to="/uploads" class="text-sm font-semibold text-[#3f5f5a] hover:text-palette-mid-green hover:underline">
                ← Voltar para Upload
            </RouterLink>
        </div>

        <LoadingSkeleton v-if="carregando" variant="relatorio" />

        <div v-else-if="!upload.temDados" class="card p-10 text-center">
            <p class="text-sm font-light text-gray-500">Nenhum dado para exibir. Volte e envie uma planilha.</p>
        </div>

        <template v-else>
            <SeletorPlanilha />

            <div :class="{ 'opacity-60 pointer-events-none transition-opacity duration-200': upload.trocandoPlanilha }">
                <!-- Resumo (Cards) -->
                <div class="grid grid-cols-1 md:grid-cols-3 gap-4 mb-6">
                    <div class="card p-5 text-center">
                        <p class="text-xs font-medium text-gray-500 uppercase tracking-wide">Total de Registros</p>
                        <p class="text-3xl font-extrabold text-palette-chumbo mt-1">{{ Number(upload.totalRegistros).toLocaleString('pt-BR') }}</p>
                    </div>
                    <div class="card p-5 text-center">
                        <p class="text-xs font-medium text-[#3f5f5a] uppercase tracking-wide">Registros Válidos</p>
                        <p class="text-3xl font-extrabold text-palette-mid-green mt-1">{{ Number(upload.registrosValidos).toLocaleString('pt-BR') }}</p>
                    </div>
                    <div class="card p-5 text-center">
                        <p class="text-xs font-medium text-red-500 uppercase tracking-wide">Registros Recusados</p>
                        <p class="text-3xl font-extrabold text-red-600 mt-1">{{ Number(upload.registrosComErro).toLocaleString('pt-BR') }}</p>
                    </div>
                </div>

                <!-- Padronizações automáticas realizadas -->
                <div v-if="qualidadeEtl" class="card p-6 mb-6">
                    <h2 class="section-title mb-4">Ajustes automáticos realizados na importação</h2>
                    <div class="grid grid-cols-1 sm:grid-cols-3 gap-4 mb-4">
                        <div class="bg-palette-offwhite p-4 rounded-xl border border-gray-100">
                            <p class="text-xs font-light text-gray-500">Segmentos padronizados</p>
                            <p class="text-2xl font-extrabold text-[#3f5f5a]">{{ Number(qualidadeEtl.correcoesSegmento || 0).toLocaleString('pt-BR') }}</p>
                        </div>
                        <div class="bg-palette-offwhite p-4 rounded-xl border border-gray-100">
                            <p class="text-xs font-light text-gray-500">Consultores padronizados</p>
                            <p class="text-2xl font-extrabold text-[#3f5f5a]">{{ Number(qualidadeEtl.correcoesConsultor || 0).toLocaleString('pt-BR') }}</p>
                        </div>
                        <div class="bg-palette-offwhite p-4 rounded-xl border border-gray-100">
                            <p class="text-xs font-light text-gray-500">Níveis padronizados</p>
                            <p class="text-2xl font-extrabold text-[#3f5f5a]">{{ Number(qualidadeEtl.correcoesNivel || 0).toLocaleString('pt-BR') }}</p>
                        </div>
                    </div>
                    <ul v-if="qualidadeEtl.avisos?.length" class="space-y-1 text-xs font-light text-gray-600">
                        <li v-for="(aviso, i) in qualidadeEtl.avisos" :key="i">· {{ aviso }}</li>
                    </ul>
                </div>

                <!-- Resumo de tipos de ocorrência (quando validado nesta sessão) -->
                <div v-if="upload.totalErros > 0" class="card p-6 mb-6">
                    <h2 class="section-title mb-4">Quantidade por tipo de ocorrência</h2>
                    <ul class="space-y-2">
                        <li v-for="(quantidade, tipo) in upload.errosPorTipo" :key="tipo" class="flex justify-between text-sm border-b border-gray-100 pb-2">
                            <span class="text-gray-700">{{ tipo }}</span>
                            <span class="font-bold text-[#3f5f5a]">{{ Number(quantidade).toLocaleString('pt-BR') }} ocorrência(s)</span>
                        </li>
                    </ul>
                </div>

                <!-- Tabela detalhada de ocorrências -->
                <div class="card p-5 sm:p-6">
                    <h2 class="section-title mb-4">Tabela detalhada de validação</h2>

                    <div class="overflow-x-auto">
                        <table class="w-full text-left text-sm text-gray-700">
                            <thead class="text-xs uppercase text-gray-500 border-b border-gray-200">
                                <tr>
                                    <th class="py-2.5 pr-4 w-24">Linha</th>
                                    <th class="py-2.5 pr-4 w-48">Campo</th>
                                    <th class="py-2.5 pr-4 w-48">Tipo</th>
                                    <th class="py-2.5">Descrição</th>
                                </tr>
                            </thead>
                            <tbody class="divide-y divide-gray-100">
                                <template v-if="upload.erros.length > 0">
                                    <tr v-for="(erro, index) in upload.erros" :key="index" class="hover:bg-palette-offwhite/60">
                                        <td class="py-3 pr-4 font-bold text-palette-chumbo">{{ erro.linha }}</td>
                                        <td class="py-3 pr-4">{{ erro.campo }}</td>
                                        <td class="py-3 pr-4 font-semibold" :class="erro.bloqueante === false ? 'text-amber-600' : 'text-red-600'">
                                            {{ erro.tipo }}
                                        </td>
                                        <td class="py-3 text-gray-600">{{ erro.descricao }}</td>
                                    </tr>
                                </template>
                                <template v-else-if="rejeitadasServidor.length > 0">
                                    <tr v-for="(rej, index) in rejeitadasServidor" :key="index" class="hover:bg-palette-offwhite/60">
                                        <td class="py-3 pr-4 font-bold text-palette-chumbo">{{ rej.linha || '—' }}</td>
                                        <td class="py-3 pr-4">{{ rej.codigo || '—' }}</td>
                                        <td class="py-3 pr-4 font-semibold text-red-600">Recusado na importação</td>
                                        <td class="py-3 text-gray-600">{{ rej.motivo }}</td>
                                    </tr>
                                </template>
                                <tr v-else-if="upload.registrosComErro > 0">
                                    <td colspan="4" class="py-8 text-center text-amber-800 bg-amber-50/70 rounded-xl">
                                        Esta planilha teve <strong>{{ Number(upload.registrosComErro).toLocaleString('pt-BR') }} registro(s) recusado(s)</strong> na validação inicial antes do salvamento na nuvem. Os detalhes linha a linha ficam disponíveis logo após o envio.
                                    </td>
                                </tr>
                                <tr v-else>
                                    <td colspan="4" class="py-8 text-center text-gray-500">
                                        Nenhum erro encontrado. Todos os registros da planilha foram validados com sucesso.
                                    </td>
                                </tr>
                            </tbody>
                        </table>
                    </div>
                </div>
            </div>
        </template>
    </main>
</template>
