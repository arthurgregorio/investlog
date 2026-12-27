<script setup lang="ts">
import AuthAside from '@/components/auth/AuthAside.vue'
import LogoMark from '@/components/icons/LogoMark.vue'

defineProps<{
  title: string
  subtitle?: string
}>()
</script>

<template>
  <div class="auth-root">
    <AuthAside />

    <main class="auth-main">
      <div class="auth-card">
        <div class="auth-card-brand">
          <span class="brand-mark"><LogoMark :size="20" /></span>
          <span class="brand-name">Invest<b>Log</b></span>
        </div>

        <div class="auth-head">
          <h1 class="auth-title">{{ title }}</h1>
          <p v-if="subtitle" data-testid="auth-subtitle" class="auth-sub">{{ subtitle }}</p>
        </div>

        <slot />
      </div>
    </main>
  </div>
</template>
