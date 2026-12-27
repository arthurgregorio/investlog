<script setup lang="ts">
import LogoMark from '@/components/icons/LogoMark.vue'

const DECORATION_BAR_HEIGHTS = [34, 52, 46, 68, 60, 84, 76, 100]
</script>

<template>
  <aside class="auth-aside">
    <div class="auth-aside-top">
      <div class="auth-logo">
        <span class="auth-logo-mark"><LogoMark :size="26" /></span>
        <span class="auth-logo-name">Invest<b>Log</b></span>
      </div>
    </div>
    <div class="auth-aside-mid">
      <h2 class="auth-headline">Seu diário de<br />investimentos,<br />sempre em dia.</h2>
      <p class="auth-tagline">
        Registre aportes, acompanhe carteiras em várias moedas e veja seu patrimônio evoluir — tudo
        em um só lugar.
      </p>
    </div>
    <ul class="auth-points">
      <li><span class="ap-dot" />Carteiras multi-moeda consolidadas</li>
      <li><span class="ap-dot" />Resultado por ativo, tipo e período</li>
      <li><span class="ap-dot" />Histórico completo de cada aporte</li>
    </ul>
    <div class="auth-deco" aria-hidden="true">
      <span
        v-for="(barHeight, index) in DECORATION_BAR_HEIGHTS"
        :key="index"
        :style="{ height: `${barHeight}%` }"
      />
    </div>
  </aside>
</template>

<style scoped>
.auth-aside {
  position: relative;
  width: 46%;
  max-width: 540px;
  flex-shrink: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  padding: 44px 48px;
  color: var(--bulma-white);
  background: linear-gradient(160deg, var(--primary) 0%, var(--primary-d) 78%);
}

.auth-aside-top {
  flex-shrink: 0;
}

.auth-logo {
  display: flex;
  align-items: center;
  gap: 11px;
}

.auth-logo-mark {
  width: 42px;
  height: 42px;
  border-radius: 12px;
  background: color-mix(in srgb, var(--bulma-white) 16%, transparent);
  display: grid;
  place-items: center;
  backdrop-filter: blur(4px);
}

.auth-logo-name {
  font-size: 21px;
  font-weight: 700;
  letter-spacing: -0.02em;
}

.auth-logo-name b {
  font-weight: 800;
}

.auth-aside-mid {
  flex: 1;
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 18px;
  position: relative;
  z-index: 2;
}

.auth-headline {
  font-size: 38px;
  line-height: 1.12;
  font-weight: 800;
  letter-spacing: -0.035em;
  margin: 0;
}

.auth-tagline {
  font-size: 15px;
  line-height: 1.6;
  color: color-mix(in srgb, var(--bulma-white) 85%, transparent);
  max-width: 380px;
  margin: 0;
}

.auth-points {
  list-style: none;
  margin: 0 0 4px;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 11px;
  position: relative;
  z-index: 2;
}

.auth-points li {
  display: flex;
  align-items: center;
  gap: 11px;
  font-size: 14px;
  color: color-mix(in srgb, var(--bulma-white) 90%, transparent);
  font-weight: 500;
}

.ap-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--bulma-white);
  flex-shrink: 0;
  box-shadow: 0 0 0 4px color-mix(in srgb, var(--bulma-white) 18%, transparent);
}

.auth-deco {
  position: absolute;
  right: -10px;
  bottom: -2px;
  display: flex;
  align-items: flex-end;
  gap: 10px;
  height: 160px;
  opacity: 0.16;
  z-index: 1;
}

.auth-deco span {
  width: 22px;
  border-radius: 6px 6px 0 0;
  background: var(--bulma-white);
}

@media (width <= 860px) {
  .auth-aside {
    display: none;
  }
}
</style>
