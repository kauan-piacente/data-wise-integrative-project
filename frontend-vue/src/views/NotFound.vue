<script setup>
import { useAuthStore } from '../store/authStore'

const auth = useAuthStore()
</script>

<template>
  <main class="min-h-screen flex items-center justify-center bg-palette-offwhite px-6 py-12">
    <section class="card max-w-md w-full p-8 sm:p-10 text-center">
      <p class="text-sm font-bold text-[#3f5f5a] uppercase tracking-wider mb-2">Erro 404</p>
      <h1 class="page-title mb-3">Página não encontrada</h1>
      <p class="text-sm font-light text-gray-600 mb-6">
        O endereço que você acessou não existe ou foi movido.
      </p>
      <RouterLink :to="auth.estaAutenticado ? '/dashboard' : '/'"
        class="inline-block bg-palette-mid-green text-white font-semibold px-6 py-2.5 rounded-lg hover:bg-[#6ba88a] transition-colors">
        {{ auth.estaAutenticado ? 'Voltar para o Dashboard' : 'Voltar para o início' }}
      </RouterLink>
    </section>
  </main>
</template>
