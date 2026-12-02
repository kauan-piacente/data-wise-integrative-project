<script setup>
import { ref } from "vue";
import AppHeader from "../components/AppHeader.vue";
import ConfirmModal from "../components/ConfirmModal.vue";
import uploadIcon from "../assets/upload_images/upload_icon.png";
import { useAuthStore } from "../store/authStore";
import { useUploadStore, formatarTamanho, formatarDataHora, formatarMoeda, parseNumero } from "../store/uploadStore.js";

const auth = useAuthStore();
const upload = useUploadStore();
const fileInput = ref(null);
const arrastando = ref(false);
const removendoId = ref(null);
const arquivoParaRemover = ref(null);
const erroRemocao = ref("");

function abrirSeletor() {
    if (!upload.carregando) fileInput.value?.click();
}

async function aoSelecionaArquivo(event) {
    const file = event.target.files?.[0];
    event.target.value = ""; // limpa o input para permitir reenviar o mesmo arquivo
    if (file) {
        erroRemocao.value = "";
        await upload.processarPlanilha(file);
    }
}

async function aoSoltarArquivo(event) {
    arrastando.value = false;
    if (upload.carregando) return;
    const file = event.dataTransfer?.files?.[0];
    if (file) {
        erroRemocao.value = "";
        await upload.processarPlanilha(file);
    }
}

function pedirRemocao(arq) {
    erroRemocao.value = "";
    arquivoParaRemover.value = arq;
}

async function confirmarRemocao() {
    const arq = arquivoParaRemover.value;
    if (!arq) return;

    erroRemocao.value = "";
    removendoId.value = arq.id;
    try {
        if (arq.loteId) {
            const ok = await upload.removerLote(arq.loteId);
            if (!ok) {
                erroRemocao.value = upload.sessaoExpirada
                    ? "Sua sessão expirou. Faça login novamente para remover a planilha."
                    : `Não foi possível remover "${arq.nome}.${arq.extensao.toLowerCase()}". Verifique sua conexão e tente novamente.`;
                return;
            }
        } else {
            upload.removerArquivoLocal(arq.id);
        }
    } finally {
        removendoId.value = null;
        arquivoParaRemover.value = null;
    }
}
</script>

<template>
    <AppHeader />

    <main class="bg-palette-offwhite min-h-screen px-page pb-12">
        <!-- Section para importar arquivos -->
        <section class="py-8 sm:py-10">
            <input ref="fileInput" type="file" class="hidden" accept=".xlsx, .xls, .csv" @change="aoSelecionaArquivo" />
            <div class="flex flex-wrap items-end justify-between gap-4 mb-6">
                <div>
                    <h1 class="page-title">Upload de <span class="text-palette-mid-green">planilha</span></h1>
                    <p class="page-subtitle">
                        Envie sua planilha de clientes para atualizar seus indicadores e gráficos automaticamente
                    </p>
                </div>
                <a href="/planilha-modelo-clientes.csv" download="planilha-modelo-clientes.csv"
                    title="Arquivo de exemplo com as colunas esperadas para você preencher antes de importar"
                    class="inline-flex items-center gap-2 text-sm font-semibold text-[#3f5f5a] bg-white border border-gray-200 hover:border-palette-mid-green/60 hover:bg-palette-mid-green/5 px-4 py-2 rounded-lg transition-colors">
                    Baixar modelo de exemplo (.csv)
                </a>
            </div>

            <div
                role="button"
                tabindex="0"
                :aria-disabled="upload.carregando"
                aria-label="Escolher ou arrastar planilha de clientes (.xlsx, .xls ou .csv, máximo 5 MB)"
                class="flex flex-col items-center justify-center bg-white rounded-2xl border-2 border-dashed cursor-pointer py-12 px-4 transition-colors outline-none focus-visible:ring-2 focus-visible:ring-palette-mid-green"
                :class="[
                    upload.carregando ? 'opacity-50 cursor-wait border-palette-mid-green/70' : (arrastando ? 'bg-palette-mid-green/10 border-[#3f5f5a]' : 'border-palette-mid-green/70 hover:bg-palette-mid-green/5')
                ]"
                @click="abrirSeletor"
                @keydown.enter.prevent="abrirSeletor"
                @keydown.space.prevent="abrirSeletor"
                @dragover.prevent="arrastando = true"
                @dragleave.prevent="arrastando = false"
                @drop.prevent="aoSoltarArquivo"
            >
                <img :src="uploadIcon" alt="" aria-hidden="true" class="mb-4">
                <p class="font-light text-palette-chumbo text-center">
                    <span class="text-[#3f5f5a] font-semibold underline">Escolha um arquivo</span> ou arraste e solte aqui
                </p>
                <p class="text-xs text-gray-500 mt-2">Formatos aceitos: XLSX, XLS e CSV (máx. 5 MB)</p>
            </div>

            <p v-if="upload.mensagemErro" role="alert" class="mt-4 text-red-600 bg-red-50 p-3 rounded-lg border border-red-200 text-sm">
                {{ upload.mensagemErro }}
            </p>

            <p v-if="erroRemocao" role="alert" class="mt-4 text-red-600 bg-red-50 p-3 rounded-lg border border-red-200 text-sm">
                {{ erroRemocao }}
            </p>

            <p v-if="upload.mensagemSucesso" role="status" class="mt-4 text-[#2f5e4e] bg-[#e6f4ee] p-3 rounded-lg border border-palette-mid-green text-sm font-medium">
                ✓ {{ upload.mensagemSucesso }}
            </p>

            <!-- Barra de Progresso -->
            <div v-if="(upload.progresso > 0 && upload.progresso < 100) && upload.carregando" class="mt-8">
                <div class="flex justify-between text-sm text-palette-chumbo mb-1">
                    <span>Processando {{ upload.nomeArquivo }}...</span>
                    <span>{{ upload.progresso }}%</span>
                </div>
                <div class="w-full bg-gray-200 rounded-full h-2.5">
                    <div class="bg-palette-mid-green h-2.5 rounded-full transition-all duration-300" :style="{ width: upload.progresso + '%' }"></div>
                </div>
            </div>

            <!-- Cards de Histórico de Arquivos -->
            <div class="grid grid-cols-1 md:grid-cols-2 gap-4 mt-8" v-if="upload.historicoArquivos.length > 0">
                <div v-for="arq in upload.historicoArquivos.slice(0, 4)" :key="arq.id" class="card p-4 flex items-center gap-4">
                    <div class="bg-palette-mid-green/15 text-[#3f5f5a] text-[10px] font-bold rounded-lg flex items-center justify-center w-10 h-10 uppercase shrink-0">
                        {{ arq.extensao }}
                    </div>
                    <div class="flex-1 min-w-0">
                        <p class="text-sm font-semibold text-palette-chumbo truncate">{{ arq.nome }}</p>
                        <div class="flex flex-wrap items-center text-xs text-gray-500 mt-1 gap-2">
                            <span v-if="arq.status !== 'Carregando'">
                                {{ formatarTamanho(arq.tamanhoBytes) }}
                            </span>
                            <span v-else>
                                {{ formatarTamanho(arq.tamanhoBytes * (arq.progresso / 100)) }} de {{ formatarTamanho(arq.tamanhoBytes) }}
                            </span>

                            <span class="flex items-center gap-1 font-medium" :class="arq.status === 'Completo' ? 'text-green-700' : (arq.status === 'Erro' ? 'text-red-500' : 'text-gray-500')">
                                <template v-if="arq.status === 'Carregando'">
                                    <span class="inline-block w-3 h-3 border-2 border-gray-300 border-t-gray-600 rounded-full animate-spin"></span>
                                    Carregando
                                </template>
                                <template v-else-if="arq.status === 'Completo'">
                                    <span class="inline-flex items-center justify-center w-3.5 h-3.5 bg-palette-mid-green text-white rounded-full text-[9px]">✓</span>
                                    Enviado
                                </template>
                                <template v-else>
                                    Erro
                                </template>
                            </span>

                            <span v-if="arq.dataUpload">· {{ formatarDataHora(arq.dataUpload) }}</span>
                        </div>
                        <p v-if="arq.status === 'Erro' && arq.mensagemErro" class="text-xs text-red-500 mt-1">
                            {{ arq.mensagemErro }}
                        </p>
                    </div>
                    <button type="button" @click="pedirRemocao(arq)" :disabled="removendoId === arq.id"
                        :aria-label="`Remover ${arq.nome}`" title="Remover planilha"
                        class="p-2 rounded-lg text-gray-400 hover:text-red-600 hover:bg-red-50 transition-colors shrink-0 disabled:opacity-40 cursor-pointer">
                        <svg class="w-4 h-4" fill="none" viewBox="0 0 24 24" stroke="currentColor" stroke-width="2">
                            <path stroke-linecap="round" stroke-linejoin="round" d="M19 7l-.867 12.142A2 2 0 0116.138 21H7.862a2 2 0 01-1.995-1.858L5 7m5 4v6m4-6v6M9 7V4a1 1 0 011-1h4a1 1 0 011 1v3M4 7h16" />
                        </svg>
                    </button>
                </div>
            </div>
            <RouterLink v-if="upload.historicoArquivos.length > 0" to="/historico" class="inline-block mt-4 text-sm font-semibold text-[#3f5f5a] hover:underline">Ver histórico completo →</RouterLink>
        </section>

        <!-- Tabela de Apresentação de Dados -->
        <section v-if="upload.dadosTratados.length > 0" class="card p-5 sm:p-6">
            <div class="flex flex-wrap justify-between items-center gap-3 mb-4">
                <h2 class="section-title">Dados importados (amostra)</h2>
                <div class="flex flex-wrap items-center gap-3">
                    <RouterLink to="/dashboard" class="bg-palette-mid-green text-white px-4 py-2 rounded-lg text-sm font-semibold hover:bg-[#6ba88a] transition-colors">
                        Ir para Dashboard
                    </RouterLink>
                    <RouterLink to="/relatorio" class="bg-[#3f5f5a] text-white px-4 py-2 rounded-lg text-sm font-semibold hover:bg-[#324c48] transition-colors">
                        Ver Relatório de Validação
                    </RouterLink>
                </div>
            </div>

            <div class="overflow-x-auto">
                <table class="w-full text-left text-sm text-gray-700">
                    <thead class="text-xs uppercase text-gray-500 border-b border-gray-200">
                        <tr>
                            <th class="py-2.5 pr-4">Código</th>
                            <th class="py-2.5 pr-4">Nome</th>
                            <th class="py-2.5 pr-4">Consultor</th>
                            <th class="py-2.5 pr-4">Segmento</th>
                            <th class="py-2.5 pr-4">Nível</th>
                            <th class="py-2.5 pr-4">Faturamento</th>
                            <th class="py-2.5 pr-4">Cidade / UF</th>
                            <th class="py-2.5">Data</th>
                        </tr>
                    </thead>
                    <tbody class="divide-y divide-gray-100">
                        <tr v-for="(cliente, index) in upload.dadosTratados.slice(0, 10)" :key="index"
                            class="hover:bg-palette-offwhite/60">
                            <td class="py-3 pr-4 font-medium text-palette-chumbo">{{ cliente.codigo_cliente || '—' }}</td>
                            <td class="py-3 pr-4">{{ cliente.nome_cliente || '—' }}</td>
                            <td class="py-3 pr-4">{{ cliente.consultor || '—' }}</td>
                            <td class="py-3 pr-4">{{ cliente.segmento || '—' }}</td>
                            <td class="py-3 pr-4 font-bold text-[#3f5f5a]">{{ cliente.nivel_cliente || '—' }}</td>
                            <td class="py-3 pr-4">{{ parseNumero(cliente.faturamento_anual) !== null ? formatarMoeda(parseNumero(cliente.faturamento_anual)) : (cliente.faturamento_anual || '—') }}</td>
                            <td class="py-3 pr-4">{{ [cliente.cidade, cliente.uf].filter(Boolean).join(' / ') || '—' }}</td>
                            <td class="py-3">{{ cliente.data_contratacao || '—' }}</td>
                        </tr>
                    </tbody>
                </table>
            </div>
            <p class="text-xs text-gray-500 mt-3 text-right">Mostrando amostra dos dados (até 10 linhas).</p>
        </section>
    </main>

    <ConfirmModal
        :aberto="!!arquivoParaRemover"
        titulo="Remover planilha"
        :mensagem="arquivoParaRemover?.loteId
            ? (auth.isAdmin
                ? `Tem certeza de que deseja remover permanentemente '${arquivoParaRemover.nome}.${arquivoParaRemover.extensao.toLowerCase()}'? Os dados e indicadores desta planilha serão excluídos para todos os usuários.`
                : `Remover '${arquivoParaRemover.nome}.${arquivoParaRemover.extensao.toLowerCase()}' da sua visualização? A planilha continuará preservada no banco para os demais usuários.`)
            : `Remover '${arquivoParaRemover?.nome}.${arquivoParaRemover?.extensao?.toLowerCase()}' da lista de envios recentes?`"
        texto-confirmar="Remover"
        variante="danger"
        :carregando="!!removendoId"
        @confirmar="confirmarRemocao"
        @cancelar="arquivoParaRemover = null"
    />
</template>
